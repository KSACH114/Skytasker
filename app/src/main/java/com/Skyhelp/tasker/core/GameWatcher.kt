package com.Skyhelp.tasker.core

import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.os.Process
import android.provider.Settings
import android.util.Log
import com.Skyhelp.tasker.ShizukuBridge

/**
 * 《光·遇》相关的探测与跳转。
 *
 * 包名：国服 com.netease.sky / 国际服 com.tgc.sky.android
 *
 * ⚠️ 不使用 PackageManager 的 getPackageInfo / getLaunchIntentForPackage：
 * Android 11+ 包可见性会过滤掉未声明的第三方包，而 manifest 里又不加 `<queries>` 声明。
 * 改为「显式 ComponentName Intent + try/catch 直接启动」，失败再按包名回退一次。
 */
object GameWatcher {

    private const val TAG = "SkyUhid"

    const val PKG_CN = "com.netease.sky"
    const val PKG_GLOBAL = "com.tgc.sky.android"

    /** 国服启动入口：adb `cmd package resolve-activity --brief com.netease.sky` 实测 = com.netease.sky/.MainActivity */
    private const val CN_ACTIVITY = "com.netease.sky.MainActivity"
    /** 国际服入口名未经实机确认，显式启动失败时走 setPackage 回退 */
    private const val GLOBAL_ACTIVITY = "com.tgc.sky.android.MainActivity"

    private fun activityName(pkg: String): String =
        if (pkg == PKG_CN) CN_ACTIVITY else GLOBAL_ACTIVITY

    /**
     * 检测设备上已安装的光遇版本（国服 / 国际服）。
     * 依赖 AndroidManifest 里的 <queries> 声明（Android 11+ 包可见性）；检测失败按未安装处理。
     */
    fun installedTargets(c: Context): List<Prefs.GameTarget> {
        val out = ArrayList<Prefs.GameTarget>(2)
        val pm = c.applicationContext.packageManager
        if (runCatching { pm.getPackageInfo(PKG_CN, 0) }.isSuccess) out.add(Prefs.GameTarget.CN)
        if (runCatching { pm.getPackageInfo(PKG_GLOBAL, 0) }.isSuccess) out.add(Prefs.GameTarget.GLOBAL)
        Log.i(TAG, "[GAME] 检测已安装光遇版本: $out")
        return out
    }

    /** 按「目标版本」偏好得到要尝试的包名（按优先级） */
    fun targetPackages(c: Context): List<String> = when (Prefs.gameTarget(c)) {
        Prefs.GameTarget.CN -> listOf(PKG_CN)
        Prefs.GameTarget.GLOBAL -> listOf(PKG_GLOBAL)
        // 自动：先国服后国际服（不做已安装枚举，避免依赖包可见性）
        Prefs.GameTarget.AUTO -> listOf(PKG_CN, PKG_GLOBAL)
    }

    /**
     * 打开（或切回）光遇。
     * 显式 Intent 直接 try：成功返回 true；都失败记日志返回 false。
     */
    fun launch(c: Context): Boolean {
        for (pkg in targetPackages(c)) {
            if (tryLaunch(c, pkg)) {
                AppLog.i("已跳转到《光·遇》（$pkg）")
                return true
            }
        }
        AppLog.e("打开《光·遇》失败：未安装，或启动入口不匹配")
        return false
    }

    private fun tryLaunch(c: Context, pkg: String): Boolean {
        // 1) 显式 ComponentName（不需要任何包可见性声明）
        val explicit = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(pkg, activityName(pkg)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            c.startActivity(explicit)
            return true
        } catch (t: Throwable) {
            Log.w(TAG, "[GAME] 显式启动失败 pkg=$pkg: $t")
        }

        // 2) 回退：包名限定的 LAUNCHER Intent（仍不需要 <queries>）
        val byPkg = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            c.startActivity(byPkg)
            true
        } catch (t: Throwable) {
            Log.w(TAG, "[GAME] 回退启动失败 pkg=$pkg: $t")
            false
        }
    }

    /** 游戏进程是否还在（Shizuku 侧 pidof）。阻塞调用，勿在主线程用 */
    fun isRunning(pkg: String): Boolean {
        if (!ShizukuBridge.isAlive() || !ShizukuBridge.hasPermission()) return false
        val out = ShizukuBridge.execAndWait(arrayOf("pidof", pkg), 3)
        if (!out.startsWith("EXIT=0")) return false
        val stdout = out.substringAfter("--stdout--", "").substringBefore("--stderr--", "").trim()
        return stdout.isNotEmpty() && stdout.any { it.isDigit() }
    }

    /** 目标包中任意一个在运行即算「光遇还在」。阻塞调用 */
    fun isAnyRunning(pkgs: List<String>): Boolean = pkgs.any { isRunning(it) }

    // ================================================================
    // 退出光遇检测：使用情况访问（低门槛方案用；Shizuku 方案走上面的 pidof）
    //
    // 走「特殊应用访问 → 使用情况访问」判断光遇是否退到后台/退出，不依赖 Shizuku。
    // 已接入：UhidService.gamePoll 在 scheme == LOW_BETA 时调 isGameForeground(...)；
    // 权限页（PermissionChecklist）展示「使用情况访问」项；
    // AndroidManifest.xml 已声明 PACKAGE_USAGE_STATS（tools:ignore="ProtectedPermissions"）。
    // ================================================================

    /** 是否已授予「使用情况访问」权限 */
    fun hasUsageAccess(c: Context): Boolean = try {
        val appOps = c.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager
        val mode = appOps?.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            c.packageName
        )
        mode == AppOpsManager.MODE_ALLOWED
    } catch (t: Throwable) {
        Log.w(TAG, "[USAGE] 检查使用情况访问权限失败: $t")
        false
    }

    /** 跳到系统「使用情况访问」设置页（让用户手动给本 App 开权限） */
    fun openUsageAccessSettings(c: Context) {
        try {
            c.startActivity(
                Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (t: Throwable) {
            AppLog.e("无法打开使用情况访问设置页：$t")
        }
    }

    /**
     * 用 UsageStatsManager 判断光遇当前是否在前台（备用，未接入）。
     * 看最近 [lookbackMs] 内置顶事件：目标包最近一次 RESUMED 之后没有 PAUSED/STOPPED 即认为在前台。
     */
    fun isGameForeground(c: Context, pkgs: List<String>, lookbackMs: Long = 120_000L): Boolean {
        if (pkgs.isEmpty() || !hasUsageAccess(c)) return false
        return try {
            val usm = c.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return false
            val now = System.currentTimeMillis()
            val events = usm.queryEvents(now - lookbackMs, now) ?: return false
            val lastByPkg = HashMap<String, Int>() // 1=resumed/foreground, 0=paused/stopped
            val ev = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(ev)
                val pkg = ev.packageName ?: continue
                if (pkg !in pkgs) continue
                when (ev.eventType) {
                    UsageEvents.Event.ACTIVITY_RESUMED -> lastByPkg[pkg] = 1
                    UsageEvents.Event.ACTIVITY_PAUSED,
                    UsageEvents.Event.ACTIVITY_STOPPED -> lastByPkg[pkg] = 0
                }
            }
            lastByPkg.values.any { it == 1 }
        } catch (t: Throwable) {
            Log.w(TAG, "[USAGE] 查询使用情况事件失败: $t")
            false
        }
    }
}
