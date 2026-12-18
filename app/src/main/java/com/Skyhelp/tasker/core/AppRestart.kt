package com.Skyhelp.tasker.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.util.Log
import com.Skyhelp.tasker.MainActivity
import com.Skyhelp.tasker.UhidService
import kotlin.system.exitProcess

/**
 * 方案切换后重启 App（设置里运行中双向切换用；OOBE 选方案不重启）。
 *
 * 步骤：停悬浮窗服务 → AlarmManager 约 300ms 后拉起启动页 → 约 150ms 后杀当前进程。
 * 用非精确闹钟 set()，不需要 SCHEDULE_EXACT_ALARM 权限；进程死后系统按 PendingIntent 启动新进程。
 */
object AppRestart {

    private const val TAG = "SkyUhid"

    fun restart(ctx: Context) {
        val app = ctx.applicationContext
        Log.i(TAG, "[RESTART] 方案切换后重启 App")
        AppLog.i("正在重启以应用新方案…")

        try {
            app.stopService(Intent(app, UhidService::class.java))
        } catch (t: Throwable) {
            Log.w(TAG, "[RESTART] stopService 失败: $t")
        }

        val launch = (app.packageManager.getLaunchIntentForPackage(app.packageName)
            ?: Intent(app, MainActivity::class.java)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        val pi = PendingIntent.getActivity(
            app,
            0,
            launch,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (am != null) {
            try {
                am.set(AlarmManager.RTC, System.currentTimeMillis() + 300L, pi)
            } catch (t: Throwable) {
                Log.w(TAG, "[RESTART] alarm set 失败: $t")
                try { app.startActivity(launch) } catch (_: Throwable) {}
            }
        } else {
            try { app.startActivity(launch) } catch (_: Throwable) {}
        }

        Handler(Looper.getMainLooper()).postDelayed({
            Process.killProcess(Process.myPid())
            exitProcess(0)
        }, 150L)
    }
}
