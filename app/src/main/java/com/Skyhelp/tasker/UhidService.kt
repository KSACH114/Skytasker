package com.Skyhelp.tasker

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.ContextThemeWrapper
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.CandleInterceptOverlay
import com.Skyhelp.tasker.core.GameWatcher
import com.Skyhelp.tasker.core.IconStore
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.core.ServiceState
import com.Skyhelp.tasker.core.TaskPanelOverlay
import com.Skyhelp.tasker.core.tasks.TaskRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlin.math.abs
import java.util.concurrent.Executors

/**
 * 前台服务：持有悬浮图标按钮（发键触发器）+ 蜡烛守护遮挡层。
 *
 * 图标直接使用 icon.png 的透明通道，**不叠加底色** —— 它悬浮在所有应用最上层，
 * 加底衬等于在游戏画面上糊一块色块。
 *
 * 悬浮窗用 FLAG_NOT_FOCUSABLE，点击时不会抢走《光·遇》的窗口焦点，
 * 这样通过 Shizuku 发出去的键才能被游戏收到。
 *
 * 交互：单击 = 左 Shift（任务面板）；长按 = C 键（历史消息）；
 *       拖到左右边缘松手 = 收成窄条，点窄条呼出（贴边收纳）。
 */
class UhidService : Service() {

    companion object {
        const val ACTION_START = "com.Skyhelp.tasker.action.START"
        const val ACTION_STOP = "com.Skyhelp.tasker.action.STOP"
        const val ACTION_SEND_SHIFT = "com.Skyhelp.tasker.action.SEND_SHIFT"
        const val ACTION_TOGGLE_OVERLAY = "com.Skyhelp.tasker.action.TOGGLE_OVERLAY"
        const val ACTION_TOGGLE_TASK_PANEL = "com.Skyhelp.tasker.action.TOGGLE_TASK_PANEL"

        /** vkbd 协议键值（见 vkbd.c） */
        const val KEY_SHIFT: Byte = 0x01
        const val KEY_C: Byte = 0x02

        private const val TAG = "SkyUhid"
        private const val CHANNEL_ID = "uhid_fgs"
        private const val NOTIF_ID = 101
        /** 两次发送的最小间隔：vkbd 一次完整执行约 1~2s，间隔太短会前后重叠 */
        private const val DEBOUNCE_MS = 2000L
        /** 长按判定时长 */
        private const val LONG_PRESS_MS = 500L
        /** 贴边收纳：窄条宽 / 高（dp）；松手时 relX 落在此阈值内即收纳 */
        private const val EDGE_STRIP_W_DP = 18
        private const val EDGE_STRIP_H_DP = 44
        private const val EDGE_SNAP_THRESHOLD = 0.07f
        /** 退出光遇轮询间隔 */
        private const val GAME_POLL_MS = 5000L
        /** 任务面板切换防抖 */
        private const val PANEL_TOGGLE_DEBOUNCE_MS = 300L
        /** 竖屏提示防抖（连点不刷屏） */
        private const val PORTRAIT_HINT_DEBOUNCE_MS = 2500L
    }

    private var wm: WindowManager? = null
    private var overlayView: ImageView? = null
    private var overlayLp: WindowManager.LayoutParams? = null
    private var positioner: OverlayPositioner? = null
    private var dragListener: DragClickTouchListener? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var candleGuard: CandleInterceptOverlay? = null
    private var prefListener: SharedPreferences.OnSharedPreferenceChangeListener? = null

    /** 低门槛方案：任务面板 + 任务仓库 + 方案偏好快照 */
    private var taskPanel: TaskPanelOverlay? = null
    private var taskRepo: TaskRepository? = null
    private var lastScheme: Prefs.Scheme? = null
    private var lastAlways: Boolean? = null
    private var lastPanelToggleAt = 0L
    private var lastPortraitHintAt = 0L
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** 贴边收起状态（不持久化，重启服务默认展开） */
    private var collapsed = false
    private var collapsedRight = true

    /** 退出光遇检测 */
    private var gameWasRunning = false
    private var pendingExit: Runnable? = null
    private var usageWarned = false

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    @Volatile
    private var lastSendAt = 0L

    /** 常驻 vkbd 进程会话：键盘挂一次，点键只写 stdin，避免游戏反复插拔卡顿 */
    @Volatile
    private var vkbdSession: VkbdSession? = null

    private val gamePoll = object : Runnable {
        override fun run() {
            main.postDelayed(this, GAME_POLL_MS)
            val ctx = this@UhidService
            if (!Prefs.isAutoExitAfterGame(ctx)) {
                gameWasRunning = false
                return
            }
            val lowBeta = Prefs.scheme(ctx) == Prefs.Scheme.LOW_BETA
            // Shizuku 方案：Shizuku pidof 检测；低门槛方案：使用情况访问（UsageStatsManager）检测
            if (lowBeta && !GameWatcher.hasUsageAccess(ctx)) {
                if (!usageWarned) {
                    usageWarned = true
                    AppLog.w("低门槛方案需要开启「使用情况访问」权限，才能检测光遇退出（设置 → 权限与隐私）")
                }
                return
            }
            val pkgs = GameWatcher.targetPackages(ctx)
            worker.execute {
                val running = if (lowBeta) GameWatcher.isGameForeground(ctx, pkgs)
                else GameWatcher.isAnyRunning(pkgs)
                main.post { onGamePoll(running) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createChannel()
        registerDisplayListener()
        candleGuard = CandleInterceptOverlay(this)
        registerPrefListener()
        // 告诉 UI「服务已起来」——主页开关按钮据此显示真实状态
        ServiceState.setRunning(true)
        ServiceState.setOverlayVisible(true)
        lastScheme = Prefs.scheme(this)
        lastAlways = Prefs.isTaskAlwaysVisible(this)
        taskRepo = TaskRepository.get(this)
        serviceScope.launch {
            TaskRepository.get(this@UhidService).state.collect { st ->
                taskPanel?.updateState(st)
            }
        }
        Log.i(TAG, "[SVC] onCreate thread=${Thread.currentThread().name}")
        main.postDelayed(gamePoll, GAME_POLL_MS)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        Log.i(TAG, "[POS] onConfigurationChanged orientation=${newConfig.orientation}")
        // 竖屏：蜡烛守护仅「不生效」（拦截层 refresh 会因非横屏自动移除），不改守护开关偏好，
        // 否则在竖屏 App 里开开关会被立刻改回 false，造成开-关-开死循环；悬浮按钮与 Shift 不受影响。
        if (newConfig.orientation == Configuration.ORIENTATION_PORTRAIT && Prefs.isCandleGuard(this)) {
            Log.i(TAG, "[CANDLE] 竖屏：遮挡层暂停拦截（开关保留，横屏恢复）")
        }
        applyScreenChange()
        // 低门槛：转竖屏隐藏面板、转回横屏按常驻开关恢复
        if (Prefs.scheme(this) == Prefs.Scheme.LOW_BETA) {
            applyTaskPanelPrefs()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForegroundCompat(buildNotification())

        val action = intent?.action ?: ACTION_START
        Log.i(TAG, "[SVC] onStartCommand action=$action startId=$startId")
        val lowBeta = Prefs.scheme(this) == Prefs.Scheme.LOW_BETA

        if (action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        when (action) {
            ACTION_TOGGLE_OVERLAY -> {
                ServiceState.setOverlayVisible(!ServiceState.overlayVisible.value)
                applyOverlayVisibility()
                updateNotification()
            }
        }

        addOverlayIfNeeded()
        applyOverlayPrefs()
        candleGuard?.refresh()

        if (lowBeta) {
            // 低门槛方案：零 Shizuku 依赖 —— 不启动 vkbd、不读 Shizuku 状态
            when (action) {
                ACTION_START -> applyTaskPanelPrefs()
                ACTION_TOGGLE_TASK_PANEL, ACTION_SEND_SHIFT -> toggleTaskPanel()
            }
        } else {
            ensureKeyboardAsync()
            Log.i(TAG, "[SVC] Shizuku alive=${ShizukuBridge.isAlive()} vkbd=${ShizukuBridge.vkbdPath(this)}")
            if (action == ACTION_SEND_SHIFT) {
                sendKeyAsync(KEY_SHIFT, "intent")
            }
        }
        return START_STICKY
    }

    // ---------------------------------------------------------------- 偏好监听

    private fun registerPrefListener() {
        val sp = getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)
        val l = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            main.post {
                applyOverlayPrefs()
                candleGuard?.refresh()
                val schemeNow = Prefs.scheme(this@UhidService)
                val alwaysNow = Prefs.isTaskAlwaysVisible(this@UhidService)
                if (schemeNow != lastScheme || alwaysNow != lastAlways) {
                    lastScheme = schemeNow
                    lastAlways = alwaysNow
                    applyTaskPanelPrefs()
                }
            }
        }
        sp.registerOnSharedPreferenceChangeListener(l)
        prefListener = l
    }

    private fun unregisterPrefListener() {
        val l = prefListener ?: return
        getSharedPreferences(Prefs.FILE, Context.MODE_PRIVATE)
            .unregisterOnSharedPreferenceChangeListener(l)
        prefListener = null
    }

    // ---------------------------------------------------------------- 键盘常驻

    /** 启动（或复用）常驻 vkbd 进程，键盘挂载一次后不销毁 */
    private fun ensureKeyboardAsync() {
        worker.execute {
            val s = vkbdSession
            if (s != null && s.isAlive()) {
                Log.i(TAG, "[SVC] vkbd 常驻进程已存活，无需重建")
                return@execute
            }
            Log.i(TAG, "[SVC] 启动常驻 vkbd…")
            val session = ShizukuBridge.startVkbdSession(this@UhidService)
            if (session == null) {
                Log.e(TAG, "[SVC] 常驻 vkbd 启动失败（Shizuku 未连/未授权？）")
                AppLog.e("虚拟键盘启动失败：请先在 App 内连接 Shizuku")
                return@execute
            }
            vkbdSession = session
            Log.i(TAG, "[SVC] 常驻 vkbd 已启动")
            AppLog.i("虚拟键盘已就绪")
        }
    }

    // ---------------------------------------------------------------- 前台服务

    private fun startForegroundCompat(notif: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
                Log.i(TAG, "[SVC] startForeground ok type=SPECIAL_USE sdk=${Build.VERSION.SDK_INT}")
            } else {
                startForeground(NOTIF_ID, notif)
                Log.i(TAG, "[SVC] startForeground ok (无类型) sdk=${Build.VERSION.SDK_INT}")
            }
        } catch (t: Throwable) {
            Log.e(TAG, "[SVC] startForeground 抛异常！", t)
        }
    }

    private fun createChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notif_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        ch.description = getString(R.string.notif_channel_desc)
        nm.createNotificationChannel(ch)
        Log.i(TAG, "[SVC] 通知渠道已创建 channelId=$CHANNEL_ID")
    }

    private fun buildNotification(): Notification {
        val visible = ServiceState.overlayVisible.value
        if (Prefs.scheme(this) == Prefs.Scheme.LOW_BETA) {
            val panelOn = taskPanel?.isShowing() == true
            val always = Prefs.isTaskAlwaysVisible(this)
            val togglePanel = PendingIntent.getService(
                this,
                2,
                Intent(this, UhidService::class.java).setAction(ACTION_TOGGLE_TASK_PANEL),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val toggleOverlay = PendingIntent.getService(
                this,
                1,
                Intent(this, UhidService::class.java).setAction(ACTION_TOGGLE_OVERLAY),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val builder = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(getString(R.string.notif_title_low))
                .setContentText(
                    getString(if (panelOn) R.string.notif_text_low_shown else R.string.notif_text_low_hidden)
                )
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .addAction(
                    R.mipmap.ic_launcher,
                    getString(if (panelOn) R.string.notif_action_panel_hide else R.string.notif_action_panel_show),
                    togglePanel
                )
            // 常驻显示时悬浮按钮被隐藏，通知栏只负责开关任务面板
            if (!always) {
                builder.addAction(
                    R.mipmap.ic_launcher,
                    getString(if (visible) R.string.notif_action_hide else R.string.notif_action_show),
                    toggleOverlay
                )
            }
            return builder.build()
        }
        val toggle = PendingIntent.getService(
            this,
            1,
            Intent(this, UhidService::class.java).setAction(ACTION_TOGGLE_OVERLAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(
                getString(if (visible) R.string.notif_title else R.string.notif_title_hidden)
            )
            .setContentText(getString(R.string.notif_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(
                R.mipmap.ic_launcher,
                getString(if (visible) R.string.notif_action_hide else R.string.notif_action_show),
                toggle
            )
            .build()
    }

    private fun updateNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        try {
            nm.notify(NOTIF_ID, buildNotification())
        } catch (t: Throwable) {
            Log.w(TAG, "[SVC] 更新通知失败: $t")
        }
    }

    private fun applyOverlayVisibility() {
        val v = overlayView ?: return
        // 低门槛 + 任务常驻显示：悬浮按钮隐藏，只能通过通知栏调整任务面板
        val show = ServiceState.overlayVisible.value && !isLowAlways()
        v.visibility = if (show) View.VISIBLE else View.GONE
    }

    // ---------------------------------------------------------------- 悬浮窗

    private fun sizePx(): Int {
        val density = resources.displayMetrics.density
        return (Prefs.overlaySize(this).dp * density).toInt().coerceAtLeast(1)
    }

    private fun addOverlayIfNeeded() {
        if (overlayView != null) {
            Log.i(TAG, "[OVERLAY] 悬浮窗已存在，跳过")
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "[OVERLAY] canDrawOverlays=false，拒绝 addView（未授权）")
            AppLog.e("未授予悬浮窗权限：请到 设置 → 权限与隐私 开启")
            return
        }
        val wm = getSystemService(WINDOW_SERVICE) as? WindowManager
        if (wm == null) {
            Log.e(TAG, "[OVERLAY] getSystemService(WINDOW_SERVICE) 为 null")
            return
        }
        this.wm = wm

        val themed = ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault)
        val listener = DragClickTouchListener()
        val btnPx = sizePx()

        // 纯透明图标：不加背景色，保留 icon.png 自带的透明通道
        val b = ImageView(themed).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "发送 Shift"
            setOnTouchListener(listener)
        }

        val lp = WindowManager.LayoutParams(
            btnPx,
            btnPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            // 坐标系从屏幕左上角起算（具体位置由 OverlayPositioner 按相对比例算）
            gravity = Gravity.TOP or Gravity.START
        }

        try {
            wm.addView(b, lp)
            overlayView = b
            overlayLp = lp
            dragListener = listener

            // 按上次保存的相对位置摆位（无记录则用默认值），不再硬编码绝对像素
            val p = OverlayPositioner(wm, b, lp)
            p.refresh()
            val (rx, ry) = p.loadRel(this)
            val (x0, y0) = p.relToAbs(rx, ry)
            lp.x = x0
            lp.y = y0
            wm.updateViewLayout(b, lp)
            positioner = p

            // 首次布局后 View 尺寸才有效，用真实尺寸再校正一次位置
            var sizeFixed = false
            b.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                if (!sizeFixed && positioner === p && view.width > 0) {
                    sizeFixed = true
                    val (cx, cy) = p.relToAbs(rx, ry)
                    if (cx != lp.x || cy != lp.y) p.applyNow(cx, cy)
                }
            }

            applyOverlayPrefs()
            applyOverlayVisibility()

            Log.i(TAG, "[OVERLAY] addView 成功 x=$x0 y=$y0 relX=$rx relY=$ry "
                    + "flags=0x${Integer.toHexString(lp.flags)}")
            AppLog.i("悬浮按钮已显示")
        } catch (t: Throwable) {
            Log.e(TAG, "[OVERLAY] addView 抛异常", t)
            AppLog.e("悬浮窗创建失败：$t")
        }
    }

    /** 应用个性化偏好：尺寸 / 透明度 / 自定义图标 */
    private fun applyOverlayPrefs() {
        val v = overlayView ?: return
        val lp = overlayLp ?: return

        if (!collapsed) {
            val px = sizePx()
            if (lp.width != px || lp.height != px) {
                val p = positioner
                val rel = p?.absToRel()
                lp.width = px
                lp.height = px
                try {
                    wm?.updateViewLayout(v, lp)
                } catch (t: Throwable) {
                    Log.w(TAG, "[OVERLAY] 更新尺寸失败: $t")
                }
                if (p != null && rel != null) {
                    v.post {
                        p.refresh()
                        val (x, y) = p.relToAbs(rel.first, rel.second)
                        p.applyNow(x, y)
                    }
                }
            }
            loadOverlayIcon()
        }
        v.alpha = Prefs.overlayAlpha(this)
    }

    private fun loadOverlayIcon() {
        val v = overlayView ?: return
        val spec = if (collapsed) IconStore.SPEC_EDGE else Prefs.overlaySize(this).iconSpec
        val bmp = IconStore.loadOverlay(this, spec)
        if (bmp != null) v.setImageBitmap(bmp) else v.setImageResource(R.drawable.icon)
    }

    // ---------------------------------------------------------------- 贴边收纳

    private fun collapseToEdge(right: Boolean) {
        val v = overlayView ?: return
        val lp = overlayLp ?: return
        val p = positioner ?: return
        val density = resources.displayMetrics.density
        collapsed = true
        collapsedRight = right
        val narrowW = (EDGE_STRIP_W_DP * density).toInt().coerceAtLeast(1)
        val edgeH = (EDGE_STRIP_H_DP * density).toInt().coerceAtLeast(1)
        lp.width = narrowW
        lp.height = edgeH
        p.refresh()
        val sw = p.screenWidth()
        lp.x = if (right) (sw - narrowW).coerceAtLeast(0) else 0
        lp.y = lp.y.coerceIn(p.safeTop(), (p.safeBottom() - edgeH).coerceAtLeast(p.safeTop()))
        try {
            wm?.updateViewLayout(v, lp)
        } catch (t: Throwable) {
            Log.w(TAG, "[EDGE] 收纳 updateViewLayout 失败: $t")
        }
        loadOverlayIcon()
        v.alpha = Prefs.overlayAlpha(this)
        Log.i(TAG, "[EDGE] 已收纳 side=${if (right) "right" else "left"} x=${lp.x} y=${lp.y}")
    }

    private fun expandFromEdge() {
        val v = overlayView ?: return
        val lp = overlayLp ?: return
        val p = positioner ?: return
        collapsed = false
        val px = sizePx()
        lp.width = px
        lp.height = px
        try {
            wm?.updateViewLayout(v, lp)
        } catch (t: Throwable) {
            Log.w(TAG, "[EDGE] 呼出 updateViewLayout 失败: $t")
        }
        loadOverlayIcon()
        v.alpha = Prefs.overlayAlpha(this)
        val (rx, ry) = p.loadRel(this)
        v.post {
            p.refresh()
            val (x, y) = p.relToAbs(rx, ry)
            p.applyNow(x, y)
        }
        Log.i(TAG, "[EDGE] 已呼出 relX=$rx relY=$ry")
    }

    // ---------------------------------------------------------------- 屏幕尺寸变化

    /** 兜底监听：捕获折叠屏/多窗口/外接屏的尺寸变化（主路径是 onConfigurationChanged） */
    private fun registerDisplayListener() {
        if (displayListener != null) return
        val dm = getSystemService(DISPLAY_SERVICE) as? DisplayManager ?: return
        val l = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) applyScreenChange()
            }
        }
        dm.registerDisplayListener(l, main)
        displayListener = l
        Log.i(TAG, "[POS] DisplayListener 已注册")
    }

    private fun unregisterDisplayListener() {
        val l = displayListener ?: return
        (getSystemService(DISPLAY_SERVICE) as? DisplayManager)?.unregisterDisplayListener(l)
        displayListener = null
        Log.i(TAG, "[POS] DisplayListener 已注销")
    }

    /** 屏幕尺寸/方向变化：按相对比例重算位置并平滑归位 */
    private fun applyScreenChange() {
        candleGuard?.refresh() // 遮挡层按比例重新对齐（窗口只覆盖矩形本身）
        taskPanel?.refreshLayout() // 任务面板固定位置按新屏幕尺寸重算
        val p = positioner ?: return
        // 先按「变化前」的尺寸算出相对比例
        val (rx, ry) = p.absToRel()
        // 刷新屏幕尺寸；没变就直接返回（吸收 config + display 双触发的冗余回调）
        if (!p.refresh()) return
        Log.i(TAG, "[POS] 屏幕尺寸变化 → 按比例归位 relX=$rx relY=$ry")
        dragListener?.resetDragging() // 打断拖动，避免松手时用旧坐标反算比例
        if (collapsed) {
            collapseToEdge(collapsedRight)
            return
        }
        val (x, y) = p.relToAbs(rx, ry)
        p.animateTo(x, y)
    }

    /** 按下反馈：纯透明图标没有背景可替换，改为透明度变化（基于当前不透明度） */
    private fun flashOverlay() {
        val v = overlayView ?: return
        val base = Prefs.overlayAlpha(this)
        v.alpha = base * 0.55f
        main.postDelayed({ if (overlayView === v) v.alpha = base }, 150L)
    }

    /** 拖动 + 点击 + 长按判定：位移超阈值算拖动，长按发 C，单击发 Shift，贴边松手收纳 */
    private inner class DragClickTouchListener : View.OnTouchListener {
        private var startX = 0
        private var startY = 0
        private var rawX = 0f
        private var rawY = 0f
        private var longPressed = false
        private val longPressRun = Runnable {
            if (dragging || collapsed) return@Runnable
            // 低门槛方案不发送 C 键（零 Shizuku 依赖）
            if (Prefs.scheme(this@UhidService) == Prefs.Scheme.LOW_BETA) return@Runnable
            longPressed = true
            flashOverlay()
            sendKeyAsync(KEY_C, "long-press")
        }

        var dragging = false
            private set

        /** 供旋转时打断拖动 */
        fun resetDragging() {
            dragging = false
            main.removeCallbacks(longPressRun)
        }

        override fun onTouch(v: View, e: MotionEvent): Boolean {
            val p = positioner ?: return true
            val lp = overlayLp ?: return true
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    p.cancelAnimation() // 拖动打断归位动画，保证跟手
                    startX = lp.x
                    startY = lp.y
                    rawX = e.rawX
                    rawY = e.rawY
                    dragging = false
                    longPressed = false
                    main.removeCallbacks(longPressRun)
                    if (!collapsed) main.postDelayed(longPressRun, LONG_PRESS_MS)
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (collapsed) return true // 收起态不响应拖动，点一下呼出
                    val dx = (e.rawX - rawX).toInt()
                    val dy = (e.rawY - rawY).toInt()
                    if (abs(dx) > 16 || abs(dy) > 16) {
                        if (!dragging) main.removeCallbacks(longPressRun)
                        dragging = true
                    }
                    if (dragging) {
                        p.applyNow(p.clampX(startX + dx), p.clampY(startY + dy))
                    }
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(longPressRun)
                    if (dragging) {
                        dragging = false
                        if (e.actionMasked == MotionEvent.ACTION_UP) {
                            p.saveRel(this@UhidService) // 拖动结束记住相对位置
                            if (Prefs.isEdgeSnap(this@UhidService) &&
                                Prefs.scheme(this@UhidService) == Prefs.Scheme.LOW_BETA
                            ) {
                                val (rx, _) = p.absToRel()
                                when {
                                    rx < EDGE_SNAP_THRESHOLD -> collapseToEdge(false)
                                    rx > 1f - EDGE_SNAP_THRESHOLD -> collapseToEdge(true)
                                }
                            }
                        }
                    } else if (e.actionMasked == MotionEvent.ACTION_UP) {
                        if (collapsed) {
                            expandFromEdge()
                            if (Prefs.scheme(this@UhidService) == Prefs.Scheme.LOW_BETA) {
                                showTaskPanel()
                            }
                        } else if (!longPressed) {
                            flashOverlay()
                            if (Prefs.scheme(this@UhidService) == Prefs.Scheme.LOW_BETA) {
                                // 低门槛：不发 Shift，切换任务面板
                                toggleTaskPanel()
                            } else {
                                sendKeyAsync(KEY_SHIFT, "overlay")
                            }
                        }
                    }
                    dragging = false
                    return true
                }
            }
            return false
        }
    }

    // ---------------------------------------------------------------- 任务面板（低门槛）

    private fun isLowAlways(): Boolean =
        Prefs.scheme(this) == Prefs.Scheme.LOW_BETA && Prefs.isTaskAlwaysVisible(this)

    private fun isPortrait(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    /** 竖屏不显示任务面板：提示用户横屏（防抖，连点不刷屏） */
    private fun showPortraitHint() {
        val now = SystemClock.uptimeMillis()
        if (now - lastPortraitHintAt < PORTRAIT_HINT_DEBOUNCE_MS) return
        lastPortraitHintAt = now
        Log.i(TAG, "[PANEL] 竖屏不显示任务面板，仅提示")
        AppLog.w("请横屏后再打开任务面板")
        try {
            Toast.makeText(applicationContext, "请横屏后使用任务面板", Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
        }
    }

    /** 偏好变化 / 服务启动 / 旋转：按「常驻显示」开关与方向重置面板与按钮显隐 */
    private fun applyTaskPanelPrefs() {
        applyOverlayVisibility()
        if (Prefs.scheme(this) != Prefs.Scheme.LOW_BETA) {
            hideTaskPanel()
            return
        }
        if (Prefs.isTaskAlwaysVisible(this)) {
            if (isPortrait()) hideTaskPanel() else showTaskPanel()
        } else {
            hideTaskPanel()
        }
    }

    private fun toggleTaskPanel() {
        if (Prefs.scheme(this) != Prefs.Scheme.LOW_BETA) return
        // 触摸/通知连点防抖
        val now = SystemClock.uptimeMillis()
        if (now - lastPanelToggleAt < PANEL_TOGGLE_DEBOUNCE_MS) return
        lastPanelToggleAt = now
        if (isPortrait()) {
            showPortraitHint()
            return
        }
        if (taskPanel?.isShowing() == true) hideTaskPanel() else showTaskPanel()
    }

    private fun showTaskPanel() {
        if (Prefs.scheme(this) != Prefs.Scheme.LOW_BETA) return
        if (isPortrait()) {
            showPortraitHint()
            return
        }
        val repo = taskRepo ?: TaskRepository.get(this).also { taskRepo = it }
        val panel = taskPanel ?: TaskPanelOverlay(this).also { taskPanel = it }
        panel.show(repo.state.value)
        serviceScope.launch { repo.ensureLoaded() }
        updateNotification()
    }

    private fun hideTaskPanel() {
        val wasShowing = taskPanel?.isShowing() == true
        taskPanel?.hide()
        if (wasShowing) updateNotification()
    }

    // ---------------------------------------------------------------- 发送

    private fun sendKeyAsync(key: Byte, source: String) {
        val now = SystemClock.uptimeMillis()
        if (now - lastSendAt < DEBOUNCE_MS) {
            Log.w(TAG, "[SEND] 去抖忽略 source=$source 距上次=${now - lastSendAt}ms")
            return
        }
        lastSendAt = now
        worker.execute {
            Log.i(TAG, "[SEND] 开始 source=$source key=0x${key.toString(16)} thread=${Thread.currentThread().name}")

            // 常驻会话不在（或已死）→ 尝试重建
            var s = vkbdSession
            if (s == null || !s.isAlive()) {
                Log.w(TAG, "[SEND] vkbd 常驻进程不在/已死，重建")
                s = ShizukuBridge.startVkbdSession(this@UhidService)
                vkbdSession = s
            }

            val cur = s
            if (cur == null) {
                Log.e(TAG, "[SEND] 无可用 vkbd 会话（Shizuku 未连/未授权？）")
                AppLog.e("无法发键：Shizuku 未连接或未授权")
                return@execute
            }

            val ok = cur.sendKey(key)
            val name = if (key == KEY_C) "C 键" else "Shift（左 Shift）"
            Log.i(TAG, "[SEND] sendKey 结果=$ok")
            AppLog.i(if (ok) "已发送 $name" else "发送 $name 失败")
        }
    }

    // ---------------------------------------------------------------- 退出光遇检测

    /** 在主线程序列回调：根据轮询结果维护「曾运行 → 倒计时退出」状态机 */
    private fun onGamePoll(running: Boolean) {
        if (running) {
            if (pendingExit != null) {
                pendingExit?.let { main.removeCallbacks(it) }
                pendingExit = null
                AppLog.i("《光·遇》又回来了，取消自动退出")
            }
            gameWasRunning = true
            return
        }
        if (!gameWasRunning || pendingExit != null) return
        val delaySec = Prefs.exitDelaySec(this)
        AppLog.i("检测到《光·遇》已退出，${delaySec} 秒后自动退出")
        val r = Runnable {
            pendingExit = null
            AppLog.i("自动退出 Skytasker（退出光遇后自动退出）")
            stopSelf()
        }
        pendingExit = r
        main.postDelayed(r, delaySec * 1000L)
    }

    // ---------------------------------------------------------------- 收尾

    override fun onDestroy() {
        Log.i(TAG, "[SVC] onDestroy thread=${Thread.currentThread().name}")
        AppLog.i("悬浮键盘服务已停止")
        // 先告诉 UI：服务没了（悬浮窗随之消失）
        ServiceState.setRunning(false)

        main.removeCallbacks(gamePoll)
        pendingExit?.let { main.removeCallbacks(it) }
        pendingExit = null
        unregisterPrefListener()
        candleGuard?.remove()
        taskPanel?.removeNow()
        taskPanel = null
        serviceScope.cancel()

        // 销毁常驻 vkbd 进程（关 stdin → vkbd EOF → destroy 键盘 → 退出）
        vkbdSession?.let { s ->
            Log.i(TAG, "[SVC] 关闭常驻 vkbd 进程")
            try {
                s.close()
            } catch (t: Throwable) {
                Log.e(TAG, "[SVC] 关闭 vkbd 会话异常", t)
            }
        }
        vkbdSession = null

        // 收起悬浮窗相关监听与动画（防泄漏）
        unregisterDisplayListener()
        positioner?.cancelAnimation()
        positioner = null
        dragListener = null

        overlayView?.let { v ->
            try {
                wm?.removeView(v)
                Log.i(TAG, "[OVERLAY] removeView 成功")
            } catch (t: Throwable) {
                Log.e(TAG, "[OVERLAY] removeView 抛异常", t)
            }
        }
        overlayView = null
        worker.shutdown()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
