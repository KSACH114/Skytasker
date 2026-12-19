package com.Skyhelp.tasker

import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.GameWatcher
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.core.ServiceState
import com.Skyhelp.tasker.permission.PermUi
import com.Skyhelp.tasker.permission.readPerms
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku

data class ShizukuState(
    val alive: Boolean = false,
    val granted: Boolean = false
) {
    /** 服务在跑 + 已授权 = 可用 */
    val connected: Boolean get() = alive && granted
}

/**
 * 主界面 / OOBE 的状态源：Shizuku 状态、权限快照、悬浮键盘服务开关。
 */
class MainViewModel(app: Application) : AndroidViewModel(app) {

    companion object {
        const val REQ_SHIZUKU = 1001
    }

    private val _shizuku = MutableStateFlow(ShizukuState())
    val shizuku: StateFlow<ShizukuState> = _shizuku.asStateFlow()

    private val _perms = MutableStateFlow(PermUi(false, false, false, false))
    val perms: StateFlow<PermUi> = _perms.asStateFlow()

    /** 悬浮键盘服务是否在跑（真实状态，由 UhidService 在 onCreate/onDestroy 里写） */
    val overlayRunning: StateFlow<Boolean> = ServiceState.running

    /** 以下两个标记随 ViewModel 存活，Activity 重建不会重置（修复 issue #1：重复自动开启） */
    private var autoStartHandled = false
    private var launchGameHandled = false

    /**
     * 冷启动自动开启悬浮窗：每个进程只尝试一次，且受「自动打开悬浮窗」偏好控制（默认关）。
     * 用户手动关闭后不会因为界面重建而重新打开。
     */
    fun requestAutoStartIfNeeded() {
        if (autoStartHandled) return
        autoStartHandled = true
        val ctx = getApplication<Application>()
        if (Prefs.isAutoOpenOverlay(ctx)) {
            startOverlay()
        } else {
            AppLog.i("未开启「自动打开悬浮按钮」，跳过自动启动")
        }
    }

    /** 打开 Skytasker 后自动跳转光遇：每个进程只触发一次（受偏好控制，默认关） */
    fun tryLaunchGameOnce() {
        if (launchGameHandled) return
        launchGameHandled = true
        val ctx = getApplication<Application>()
        if (Prefs.isAutoLaunchGame(ctx)) GameWatcher.launch(ctx)
    }

    // ---- Shizuku 状态监听 ----
    private val onBinderReceived = Shizuku.OnBinderReceivedListener {
        AppLog.i("Shizuku 服务已连接")
        refresh()
    }
    private val onBinderDead = Shizuku.OnBinderDeadListener {
        AppLog.w("Shizuku 服务已断开")
        refresh()
    }
    private val onPermResult = Shizuku.OnRequestPermissionResultListener { _, result ->
        val granted = result == PackageManager.PERMISSION_GRANTED
        if (granted) {
            AppLog.i("Shizuku 授权结果：已授权")
        } else {
            // 两种常见成因给不同提示，否则用户无从下手
            AppLog.e(
                if (ShizukuBridge.isBlockedByUser())
                    "Shizuku 授权被拒绝。系统此前已拒绝过授权弹窗，请重启 Shizuku 服务或重启手机后再试"
                else
                    "Shizuku 授权被拒绝。若设备装有 SUI，请到 KernelSU / ReSukiSU 管理器里给 SkyTasker 授权，SUI 不会弹出系统授权框"
            )
        }
        refresh()
    }

    init {
        // sticky：注册时立刻回填一次当前状态，避免界面初始为「未连接」
        Shizuku.addBinderReceivedListenerSticky(onBinderReceived)
        Shizuku.addBinderDeadListener(onBinderDead)
        Shizuku.addRequestPermissionResultListener(onPermResult)
        refresh()
    }

    /** 刷新 Shizuku + 全部权限状态（Activity.onResume 也应调用一次） */
    fun refresh() {
        _shizuku.value = ShizukuState(
            alive = ShizukuBridge.isAlive(),
            granted = ShizukuBridge.hasPermission()
        )
        _perms.value = readPerms(getApplication())
    }

    /** 发起 Shizuku 授权请求（结果由 onPermResult 刷新） */
    fun requestShizukuPermission() {
        if (ShizukuBridge.isPreV11()) {
            AppLog.e("Shizuku 版本过旧（低于 v11），请升级 Shizuku App")
            return
        }
        if (!ShizukuBridge.isAlive()) {
            AppLog.e("Shizuku 服务未运行：请先打开 Shizuku App 启动服务")
            return
        }
        if (ShizukuBridge.isBlockedByUser()) {
            // 「永久拒绝」状态：再点也不会弹窗（HyperOS/ColorOS 上点一次拒绝就进入此状态）
            AppLog.e("授权已被系统阻止（此前拒绝过）：请重启 Shizuku 服务或重启手机后再试")
        }
        try {
            ShizukuBridge.requestPermission(REQ_SHIZUKU)
            AppLog.i("已发送授权请求，请在弹窗中选「允许」")
        } catch (t: Throwable) {
            AppLog.e("请求 Shizuku 授权失败：$t")
        }
    }

    /** 开启悬浮键盘（前台服务） */
    fun startOverlay() {
        val ctx = getApplication<Application>()
        try {
            ctx.startForegroundService(
                Intent(ctx, UhidService::class.java).setAction(UhidService.ACTION_START)
            )
            AppLog.i("已请求打开悬浮按钮")
        } catch (t: Throwable) {
            AppLog.e("打开悬浮按钮失败：$t")
        }
    }

    /** 关闭悬浮键盘 */
    fun stopOverlay() {
        val ctx = getApplication<Application>()
        try {
            ctx.stopService(Intent(ctx, UhidService::class.java))
            AppLog.i("已请求关闭悬浮按钮")
        } catch (t: Throwable) {
            AppLog.e("关闭悬浮按钮失败：$t")
        }
    }

    /**
     * 重启悬浮窗服务（约 0.4s 后重新拉起）：
     * 蜡烛守护开关切换时调用，让悬浮窗 + 遮挡层整套窗口重新加载，避免动态增删窗口的残留问题。
     */
    fun restartOverlay() {
        if (!ServiceState.running.value) {
            AppLog.i("悬浮按钮未开启，无需重启")
            return
        }
        AppLog.i("重启悬浮按钮服务以应用蜡烛守护设置")
        stopOverlay()
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            startOverlay()
        }, 400L)
    }

    override fun onCleared() {
        super.onCleared()
        Shizuku.removeBinderReceivedListener(onBinderReceived)
        Shizuku.removeBinderDeadListener(onBinderDead)
        Shizuku.removeRequestPermissionResultListener(onPermResult)
    }
}
