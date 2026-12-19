package com.Skyhelp.tasker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.ui.components.GameTargetDialog
import com.Skyhelp.tasker.ui.components.LogPanel
import com.Skyhelp.tasker.ui.components.ShizukuStatusCard
import com.Skyhelp.tasker.ui.components.SwitchRow

/**
 * 主界面（Shizuku 方案）自上而下：Shizuku 状态 → 悬浮窗开关 → 两个行为开关 → 运行日志。
 *
 * 悬浮窗开关是**一个按钮**：文字随真实运行状态在「显示悬浮窗 / 关闭悬浮窗」之间切换，
 * 按钮下方小字标明当前状态（状态来自 ServiceState，不是本地 UI 状态）。
 *
 * 低门槛方案分支：不显示状态卡与日志，顶部显示 beta 提示（方案目前不可选，分支暂不可达）。
 * 权限补授权入口已移到 设置 → 权限与隐私（主页不再放「返回获取权限」）。
 *
 * 提示一律走日志（不弹 Toast）。
 */
@Composable
fun HomeScreen(
    vm: MainViewModel,
    onOpenPrivacy: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val shizuku by vm.shizuku.collectAsStateWithLifecycle()
    val overlayRunning by vm.overlayRunning.collectAsStateWithLifecycle()
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val scheme = remember(ver) { Prefs.scheme(context) }
    val autoOpen = remember(ver) { Prefs.isAutoOpenOverlay(context) }
    val autoLaunch = remember(ver) { Prefs.isAutoLaunchGame(context) }
    val lowBeta = scheme == Prefs.Scheme.LOW_BETA
    // 打开「自动跳转光遇」开关时弹一次版本选择弹窗
    var showTargetDialog by remember { mutableStateOf(false) }

    if (showTargetDialog) {
        GameTargetDialog(
            onSelect = { t ->
                Prefs.setGameTarget(context, t)
                Prefs.setAutoLaunchGame(context, true)
                showTargetDialog = false
                AppLog.i("自动跳转光遇：已选择${t.label}")
            },
            onDismiss = { showTargetDialog = false }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (lowBeta) {
            Text(
                text = "悬浮任务面板（beta）· 无需 Shizuku，开启「悬浮窗」权限即可使用；任务数据需要联网获取",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        // ---- Shizuku 状态（主体=授权，箭头=教程）；低门槛方案下不显示 ----
        if (!lowBeta) {
            ShizukuStatusCard(
                connected = shizuku.connected,
                onGrantClick = {
                    when {
                        // 已连接时卡片主体不可点，这里只是兜底
                        shizuku.connected -> Unit
                        // 服务在跑、只是本 App 未授权 → 弹系统授权框
                        shizuku.alive -> vm.requestShizukuPermission()
                        // 服务没跑 / 权限不足 → 统一去 设置 → 权限与隐私（不再跳教程页）
                        else -> {
                            AppLog.e("未连接 Shizuku：请先安装并启动 Shizuku / SUI 服务")
                            onOpenPrivacy()
                        }
                    }
                },
                onGuideClick = onOpenPrivacy
            )
        }

        // ---- 悬浮窗开关（单按钮 + 状态小字）----
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { if (overlayRunning) vm.stopOverlay() else vm.startOverlay() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(if (overlayRunning) "关闭悬浮按钮" else "打开悬浮按钮")
            }
            Text(
                text = if (overlayRunning) "当前悬浮按钮已打开" else "当前悬浮按钮已关闭",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // ---- 两个行为开关（与 设置 → 软件行为设置 同一份偏好，两处同步）----
        SwitchRow(
            title = "自动打开悬浮按钮",
            description = "下次打开 SkyTasker 时，自动显示悬浮按钮",
            checked = autoOpen,
            onCheckedChange = { Prefs.setAutoOpenOverlay(context, it) }
        )
        SwitchRow(
            title = "打开 SkyTasker 后自动跳转光遇",
            description = "启动后直接切到所选的《光·遇》版本",
            checked = autoLaunch,
            onCheckedChange = { on ->
                if (on) showTargetDialog = true
                else Prefs.setAutoLaunchGame(context, false)
            }
        )

        // ---- 运行日志（低门槛方案下不显示）----
        if (!lowBeta) {
            Text(
                text = "运行日志",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 日志区占据剩余空间
            LogPanel(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )
        }
    }
}
