package com.Skyhelp.tasker.core

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * 触感反馈（适配现代设备）。
 *
 * 统一走 [View.performHapticFeedback]，让系统按 Android 版本映射到设备/厂商调校好的触感波形
 * （比固定时长 `Vibrator.vibrate` 更贴合现代线性马达），并自动遵守系统「触感反馈」开关，无需 VIBRATE 权限。
 *
 * - 短按 / 确认：`CONFIRM`（API 30+，本 App minSdk 30 起全支持）
 * - 长按阈值达成：Android 14（API 34）及以上用 `GESTURE_THRESHOLD_ACTIVATE`（手势达标专用触感），
 *   旧设备回退 `LONG_PRESS`
 * - 进度节点轻震：`CLOCK_TICK`
 */
object Haptics {

    /** 短按 / 确认动作 */
    fun confirm(v: View) {
        v.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }

    /** 长按阈值达成（触发长按动作的那一刻） */
    fun longPress(v: View) {
        val c = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            HapticFeedbackConstants.GESTURE_THRESHOLD_ACTIVATE
        } else {
            HapticFeedbackConstants.LONG_PRESS
        }
        v.performHapticFeedback(c)
    }

    /** 轻震一下（进度节点、边缘展开等次级反馈） */
    fun tick(v: View) {
        v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
    }
}
