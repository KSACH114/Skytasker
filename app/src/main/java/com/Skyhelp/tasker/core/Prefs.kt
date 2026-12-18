package com.Skyhelp.tasker.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 轻量偏好存储。
 *
 * 数据量很小，用 SharedPreferences 足够（不必上 DataStore）。
 * 写入后 [changed] 自增，UI 通过 collectAsStateWithLifecycle + remember(version) 刷新，
 * Service 侧用 OnSharedPreferenceChangeListener 重载悬浮窗参数。
 */
object Prefs {

    /** 偏好文件名（Service 侧注册 OnSharedPreferenceChangeListener 也要用） */
    const val FILE = "skytasker_prefs"

    /** 带版本号：将来引导流程改版时可换成 v2 重新触发 */
    private const val KEY_OOBE_DONE = "oobe_done_v1"

    /**
     * 欢迎页（界面1）是否已看过。
     * 用途：权限没给全就退出 App 时，下次直接停在权限页（界面2），不必重看欢迎页。
     */
    private const val KEY_WELCOME_SEEN = "welcome_seen_v1"

    /** OOBE 里是否已完成「选择方案」步骤（界面 1）；用于退出重进时跳过已完成的步骤 */
    private const val KEY_SCHEME_CHOSEN = "scheme_chosen_v1"

    // ---- v1.1 新增 ----
    private const val KEY_AUTO_OPEN_OVERLAY = "auto_open_overlay"
    private const val KEY_AUTO_LAUNCH_GAME = "auto_launch_game"
    private const val KEY_GAME_TARGET = "game_target"
    private const val KEY_AUTO_EXIT_AFTER_GAME = "auto_exit_after_game"
    private const val KEY_EXIT_DELAY_SEC = "exit_delay_sec"
    private const val KEY_OVERLAY_SIZE = "overlay_size"
    private const val KEY_OVERLAY_ALPHA = "overlay_alpha"
    private const val KEY_EDGE_SNAP = "edge_snap"
    private const val KEY_OVERLAY_ICON = "overlay_icon_path"
    private const val KEY_CANDLE_GUARD = "candle_guard_enabled"
    private const val KEY_CANDLE_L = "candle_guard_l"
    private const val KEY_CANDLE_T = "candle_guard_t"
    private const val KEY_CANDLE_R = "candle_guard_r"
    private const val KEY_CANDLE_B = "candle_guard_b"
    // 调整中的草稿区域（未点「保存」前不进入拦截层）
    private const val KEY_DRAFT_L = "candle_draft_l"
    private const val KEY_DRAFT_T = "candle_draft_t"
    private const val KEY_DRAFT_R = "candle_draft_r"
    private const val KEY_DRAFT_B = "candle_draft_b"
    // 正在「调整遮挡区域」页（期间拦截层暂停生效）
    private const val KEY_CANDLE_ADJUSTING = "candle_adjusting"
    private const val KEY_SCHEME = "scheme"
    private const val KEY_TASK_ALWAYS_VISIBLE = "task_always_visible"
    private const val KEY_THEME_MODE = "theme_mode"

    /** 悬浮按钮大小三档（dp） */
    enum class OverlaySize(val id: String, val dp: Int) {
        SMALL("small", 44),
        MEDIUM("medium", 60),
        LARGE("large", 76);

        /** 对应 IconStore 里缓存规格名 */
        val iconSpec: String
            get() = when (this) {
                SMALL -> IconStore.SPEC_S
                MEDIUM -> IconStore.SPEC_M
                LARGE -> IconStore.SPEC_L
            }

        companion object {
            fun parse(id: String?): OverlaySize =
                entries.firstOrNull { it.id == id } ?: MEDIUM
        }
    }

    /** 自动跳转光遇时的目标版本 */
    enum class GameTarget(val id: String, val label: String) {
        AUTO("auto", "自动"),
        CN("cn", "国服"),
        GLOBAL("global", "国际服");

        companion object {
            fun parse(id: String?): GameTarget =
                entries.firstOrNull { it.id == id } ?: AUTO
        }
    }

    /** 全局外观：亮色 / 暗色 / 纯黑（AMOLED 暗色），手动选择 */
    enum class ThemeMode(val id: String, val label: String) {
        LIGHT("light", "亮色"),
        DARK("dark", "暗色"),
        BLACK("black", "纯黑");

        companion object {
            fun parse(id: String?): ThemeMode =
                entries.firstOrNull { it.id == id } ?: DARK
        }
    }

    /** 方案：低门槛方案目前只在 UI 展示，不可选 */
    enum class Scheme(val id: String) {
        SHIZUKU("shizuku"),
        LOW_BETA("low_beta");

        companion object {
            fun parse(id: String?): Scheme =
                entries.firstOrNull { it.id == id } ?: SHIZUKU
        }
    }

    /** 蜡烛遮挡区域（相对屏幕的矩形比例）；未确认保存过返回 null —— 不做任何猜测位置 */
    data class CandleRect(val l: Float, val t: Float, val r: Float, val b: Float)

    // ---- 变更通知 ----
    private val _changed = MutableStateFlow(0L)
    val changed: StateFlow<Long> = _changed.asStateFlow()

    private fun bump() {
        _changed.value = _changed.value + 1
    }

    private fun sp(c: Context): SharedPreferences =
        c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ---------------------------------------------------------------- OOBE

    /** 引导流程是否全部走完（走完才进主界面） */
    fun isOobeDone(c: Context): Boolean = sp(c).getBoolean(KEY_OOBE_DONE, false)

    fun markOobeDone(c: Context) {
        sp(c).edit().putBoolean(KEY_OOBE_DONE, true).apply()
        bump()
    }

    /** 欢迎页（界面1）是否看过 */
    fun isWelcomeSeen(c: Context): Boolean = sp(c).getBoolean(KEY_WELCOME_SEEN, false)

    fun markWelcomeSeen(c: Context) {
        sp(c).edit().putBoolean(KEY_WELCOME_SEEN, true).apply()
        bump()
    }

    /** OOBE 是否已选过方案（选过才允许直接停在权限页） */
    fun isSchemeChosen(c: Context): Boolean = sp(c).getBoolean(KEY_SCHEME_CHOSEN, false)

    fun markSchemeChosen(c: Context) {
        sp(c).edit().putBoolean(KEY_SCHEME_CHOSEN, true).apply()
        bump()
    }

    // ---------------------------------------------------------------- 软件行为

    /** 冷启动自动打开悬浮窗（默认关） */
    fun isAutoOpenOverlay(c: Context): Boolean =
        sp(c).getBoolean(KEY_AUTO_OPEN_OVERLAY, false)

    fun setAutoOpenOverlay(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(KEY_AUTO_OPEN_OVERLAY, v).apply()
        bump()
    }

    /** 打开 Skytasker 后自动跳转光遇（默认关） */
    fun isAutoLaunchGame(c: Context): Boolean =
        sp(c).getBoolean(KEY_AUTO_LAUNCH_GAME, false)

    fun setAutoLaunchGame(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(KEY_AUTO_LAUNCH_GAME, v).apply()
        bump()
    }

    fun gameTarget(c: Context): GameTarget =
        GameTarget.parse(sp(c).getString(KEY_GAME_TARGET, GameTarget.AUTO.id))

    fun setGameTarget(c: Context, t: GameTarget) {
        sp(c).edit().putString(KEY_GAME_TARGET, t.id).apply()
        bump()
    }

    /** 退出光遇后自动退出 Skytasker（默认关） */
    fun isAutoExitAfterGame(c: Context): Boolean =
        sp(c).getBoolean(KEY_AUTO_EXIT_AFTER_GAME, false)

    fun setAutoExitAfterGame(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(KEY_AUTO_EXIT_AFTER_GAME, v).apply()
        bump()
    }

    /** 退出倒计时秒数（默认 10） */
    fun exitDelaySec(c: Context): Int = sp(c).getInt(KEY_EXIT_DELAY_SEC, 10).coerceIn(3, 120)

    fun setExitDelaySec(c: Context, v: Int) {
        sp(c).edit().putInt(KEY_EXIT_DELAY_SEC, v.coerceIn(3, 120)).apply()
        bump()
    }

    // ---------------------------------------------------------------- 个性化

    fun overlaySize(c: Context): OverlaySize =
        OverlaySize.parse(sp(c).getString(KEY_OVERLAY_SIZE, OverlaySize.MEDIUM.id))

    fun setOverlaySize(c: Context, s: OverlaySize) {
        sp(c).edit().putString(KEY_OVERLAY_SIZE, s.id).apply()
        bump()
    }

    /** 悬浮按钮不透明度 0.3 ~ 1.0 */
    fun overlayAlpha(c: Context): Float =
        sp(c).getFloat(KEY_OVERLAY_ALPHA, 1f).coerceIn(0.3f, 1f)

    fun setOverlayAlpha(c: Context, a: Float) {
        sp(c).edit().putFloat(KEY_OVERLAY_ALPHA, a.coerceIn(0.3f, 1f)).apply()
        bump()
    }

    fun isEdgeSnap(c: Context): Boolean = sp(c).getBoolean(KEY_EDGE_SNAP, true)

    fun setEdgeSnap(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(KEY_EDGE_SNAP, v).apply()
        bump()
    }

    fun overlayIconPath(c: Context): String = sp(c).getString(KEY_OVERLAY_ICON, "") ?: ""

    fun setOverlayIconPath(c: Context, p: String) {
        sp(c).edit().putString(KEY_OVERLAY_ICON, p).apply()
        bump()
    }

    // ---------------------------------------------------------------- 蜡烛守护

    fun isCandleGuard(c: Context): Boolean = sp(c).getBoolean(KEY_CANDLE_GUARD, false)

    fun setCandleGuard(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(KEY_CANDLE_GUARD, v).apply()
        bump()
    }

    /** 未保存过 / 数值无效 → null（调用方据此不启用遮挡） */
    fun candleRect(c: Context): CandleRect? {
        val p = sp(c)
        if (!p.contains(KEY_CANDLE_L)) return null
        val rc = CandleRect(
            l = p.getFloat(KEY_CANDLE_L, 0f).coerceIn(0f, 1f),
            t = p.getFloat(KEY_CANDLE_T, 0f).coerceIn(0f, 1f),
            r = p.getFloat(KEY_CANDLE_R, 0f).coerceIn(0f, 1f),
            b = p.getFloat(KEY_CANDLE_B, 0f).coerceIn(0f, 1f)
        )
        return if (rc.r - rc.l < 0.05f || rc.b - rc.t < 0.05f) null else rc
    }

    fun setCandleRect(c: Context, rc: CandleRect) {
        sp(c).edit()
            .putFloat(KEY_CANDLE_L, rc.l)
            .putFloat(KEY_CANDLE_T, rc.t)
            .putFloat(KEY_CANDLE_R, rc.r)
            .putFloat(KEY_CANDLE_B, rc.b)
            .apply()
        bump()
    }

    /** 调整中的草稿区域：只给预览层用，点「保存」才会写入 candleRect（拦截层只认 candleRect） */
    fun candleDraftRect(c: Context): CandleRect? {
        val p = sp(c)
        if (!p.contains(KEY_DRAFT_L)) return null
        val rc = CandleRect(
            l = p.getFloat(KEY_DRAFT_L, 0f).coerceIn(0f, 1f),
            t = p.getFloat(KEY_DRAFT_T, 0f).coerceIn(0f, 1f),
            r = p.getFloat(KEY_DRAFT_R, 0f).coerceIn(0f, 1f),
            b = p.getFloat(KEY_DRAFT_B, 0f).coerceIn(0f, 1f)
        )
        return if (rc.r - rc.l < 0.05f || rc.b - rc.t < 0.05f) null else rc
    }

    fun setCandleDraftRect(c: Context, rc: CandleRect) {
        sp(c).edit()
            .putFloat(KEY_DRAFT_L, rc.l)
            .putFloat(KEY_DRAFT_T, rc.t)
            .putFloat(KEY_DRAFT_R, rc.r)
            .putFloat(KEY_DRAFT_B, rc.b)
            .apply()
        bump()
    }

    /** 清掉草稿 + 已保存的遮挡区域（恢复默认用） */
    fun clearCandleArea(c: Context) {
        sp(c).edit()
            .remove(KEY_CANDLE_L).remove(KEY_CANDLE_T).remove(KEY_CANDLE_R).remove(KEY_CANDLE_B)
            .remove(KEY_DRAFT_L).remove(KEY_DRAFT_T).remove(KEY_DRAFT_R).remove(KEY_DRAFT_B)
            .apply()
        bump()
    }

    /** 是否正在「调整遮挡区域」页（拦截层此期间暂停） */
    fun isCandleAdjusting(c: Context): Boolean = sp(c).getBoolean(KEY_CANDLE_ADJUSTING, false)

    fun setCandleAdjusting(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(KEY_CANDLE_ADJUSTING, v).apply()
        bump()
    }

    // ---------------------------------------------------------------- 方案

    fun scheme(c: Context): Scheme =
        Scheme.parse(sp(c).getString(KEY_SCHEME, Scheme.SHIZUKU.id))

    fun setScheme(c: Context, s: Scheme) {
        sp(c).edit().putString(KEY_SCHEME, s.id).apply()
        bump()
    }

    /** 低门槛方案：任务常驻显示（默认关 = 点悬浮按钮才弹出；开 = 任务条一直显示） */
    fun isTaskAlwaysVisible(c: Context): Boolean =
        sp(c).getBoolean(KEY_TASK_ALWAYS_VISIBLE, false)

    fun setTaskAlwaysVisible(c: Context, v: Boolean) {
        sp(c).edit().putBoolean(KEY_TASK_ALWAYS_VISIBLE, v).apply()
        bump()
    }

    // ---------------------------------------------------------------- 外观主题

    fun themeMode(c: Context): ThemeMode =
        ThemeMode.parse(sp(c).getString(KEY_THEME_MODE, ThemeMode.DARK.id))

    fun setThemeMode(c: Context, m: ThemeMode) {
        sp(c).edit().putString(KEY_THEME_MODE, m.id).apply()
        bump()
    }
}
