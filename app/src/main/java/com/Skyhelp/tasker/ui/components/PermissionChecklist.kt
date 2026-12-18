package com.Skyhelp.tasker.ui.components

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.Prefs

/**
 * 权限清单（共用组件）：
 * OOBE 权限引导页 与 设置 → 权限与隐私 共用这一套，避免两处重复维护逻辑。
 *
 * 顺序：Shizuku（+ 可选教程入口）→ 悬浮窗 → 通知 → 使用情况访问。
 */
@Composable
fun PermissionChecklist(
    vm: MainViewModel,
    modifier: Modifier = Modifier,
    guideLink: (@Composable () -> Unit)? = null
) {
    val ctx = LocalContext.current
    val perms by vm.perms.collectAsStateWithLifecycle()
    val shizukuState by vm.shizuku.collectAsStateWithLifecycle()
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val scheme = remember(ver) { Prefs.scheme(ctx) }
    val lowBeta = scheme == Prefs.Scheme.LOW_BETA

    val overlayLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { vm.refresh() }
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { vm.refresh() }
    val usageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { vm.refresh() }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 低门槛方案：完全隐藏 Shizuku 条目与 Shizuku 教程入口（K 拍板）
        if (!lowBeta) {
            PermissionTodoItem(
                title = "Shizuku",
                description = "当前方案必需，App 的全部功能都依赖它提供权限",
                granted = perms.shizuku,
                onGrant = {
                    if (shizukuState.alive) {
                        vm.requestShizukuPermission()
                    } else {
                        AppLog.e("未连接 Shizuku：请先安装并启动 Shizuku / SUI 服务")
                    }
                }
            )

            guideLink?.invoke()
        }

        PermissionTodoItem(
            title = "悬浮窗",
            description = "必需项，在游戏画面上方显示悬浮按钮（及蜡烛守护遮挡层）",
            granted = perms.overlay,
            onGrant = {
                overlayLauncher.launch(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${ctx.packageName}")
                    )
                )
            }
        )

        PermissionTodoItem(
            title = "通知（可选）",
            description = "显示常驻通知，可在通知栏直接开关悬浮按钮",
            granted = perms.notif,
            onGrant = {
                if (Build.VERSION.SDK_INT >= 33) {
                    notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    AppLog.i("当前系统（Android 12 及以下）无需申请通知权限")
                }
            }
        )

        PermissionTodoItem(
            title = "使用情况访问",
            description = if (lowBeta) "低门槛方案下用于检测《光·遇》是否退出"
            else "Shizuku 方案下用 Shizuku 检测光遇退出，此项不需要；切到低门槛方案才会用到",
            granted = perms.usageAccess,
            onGrant = {
                usageLauncher.launch(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
            }
        )
    }
}
