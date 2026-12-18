package com.Skyhelp.tasker.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.R
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.ui.components.GameTargetDialog
import com.Skyhelp.tasker.ui.components.LogPanel
import com.Skyhelp.tasker.ui.components.ShizukuStatusCard
import com.Skyhelp.tasker.ui.components.SwitchRow

/**
 * 主界面。
 *
 * - Shizuku 方案：Shizuku 状态 → 悬浮窗开关 → 行为开关 → 运行日志（保持原样）
 * - 低门槛方案（beta）：大卡片式主页（大按钮 + 大图标 + 背景色填充），不放任何描述文字；
 *   横屏/宽屏自动改为左右分栏；自动跳转光遇开启后才显示「目标版本」选择入口。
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
    val taskAlways = remember(ver) { Prefs.isTaskAlwaysVisible(context) }
    val target = remember(ver) { Prefs.gameTarget(context) }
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

    if (lowBeta) {
        LowBetaHome(
            overlayRunning = overlayRunning,
            autoOpen = autoOpen,
            autoLaunch = autoLaunch,
            taskAlways = taskAlways,
            target = target,
            onToggleOverlay = { if (overlayRunning) vm.stopOverlay() else vm.startOverlay() },
            onTaskAlways = { Prefs.setTaskAlwaysVisible(context, it) },
            onAutoOpen = { Prefs.setAutoOpenOverlay(context, it) },
            onAutoLaunch = { on ->
                if (on) showTargetDialog = true else Prefs.setAutoLaunchGame(context, false)
            },
            onEditTarget = { showTargetDialog = true },
            modifier = modifier
        )
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---- Shizuku 状态（主体=授权，箭头=教程）----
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

        // ---- 悬浮窗开关（单按钮 + 状态小字）----
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = { if (overlayRunning) vm.stopOverlay() else vm.startOverlay() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text(if (overlayRunning) "关闭悬浮窗" else "显示悬浮窗")
            }
            Text(
                text = if (overlayRunning) "当前悬浮窗已开启" else "当前悬浮窗已关闭",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // ---- 两个行为开关（与 设置 → 软件行为设置 同一份偏好，两处同步）----
        SwitchRow(
            title = "自动打开悬浮窗",
            description = "下次打开 Skytasker 时自动显示悬浮按钮",
            checked = autoOpen,
            onCheckedChange = { Prefs.setAutoOpenOverlay(context, it) }
        )
        SwitchRow(
            title = "打开 Skytasker 后自动跳转光遇",
            description = "启动后直接切到所选版本的《光·遇》",
            checked = autoLaunch,
            onCheckedChange = { on ->
                if (on) showTargetDialog = true
                else Prefs.setAutoLaunchGame(context, false)
            }
        )

        // ---- 运行日志 ----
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

// ================================================================
// 低门槛方案主页：大卡片 / 大图标 / 背景色填充，无描述文字，横屏自适应
// ================================================================

@Composable
private fun LowBetaHome(
    overlayRunning: Boolean,
    autoOpen: Boolean,
    autoLaunch: Boolean,
    taskAlways: Boolean,
    target: Prefs.GameTarget,
    onToggleOverlay: () -> Unit,
    onTaskAlways: (Boolean) -> Unit,
    onAutoOpen: (Boolean) -> Unit,
    onAutoLaunch: (Boolean) -> Unit,
    onEditTarget: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        if (wide) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                OverlayHeroCard(
                    running = overlayRunning,
                    onToggle = onToggleOverlay,
                    modifier = Modifier
                        .weight(0.9f)
                        .height(240.dp)
                )
                Column(
                    modifier = Modifier.weight(1.1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BigToggleCard(
                        title = "任务常驻显示",
                        icon = Icons.AutoMirrored.Filled.List,
                        checked = taskAlways,
                        onCheckedChange = onTaskAlways
                    )
                    BigToggleCard(
                        title = "自动打开悬浮窗",
                        icon = Icons.Filled.Home,
                        checked = autoOpen,
                        onCheckedChange = onAutoOpen
                    )
                    BigToggleCard(
                        title = "自动跳转光遇",
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        checked = autoLaunch,
                        onCheckedChange = onAutoLaunch
                    )
                    if (autoLaunch) {
                        TargetSelector(target = target, onClick = onEditTarget)
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                OverlayHeroCard(
                    running = overlayRunning,
                    onToggle = onToggleOverlay,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                )
                BigToggleCard(
                    title = "任务常驻显示",
                    icon = Icons.AutoMirrored.Filled.List,
                    checked = taskAlways,
                    onCheckedChange = onTaskAlways
                )
                BigToggleCard(
                    title = "自动打开悬浮窗",
                    icon = Icons.Filled.Home,
                    checked = autoOpen,
                    onCheckedChange = onAutoOpen
                )
                BigToggleCard(
                    title = "自动跳转光遇",
                    icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    checked = autoLaunch,
                    onCheckedChange = onAutoLaunch
                )
                if (autoLaunch) {
                    TargetSelector(target = target, onClick = onEditTarget)
                }
            }
        }
    }
}

/** 悬浮窗大卡片：整卡可点，背景色随运行状态变化，大图标 + 大标题 + 大开关 */
@Composable
private fun OverlayHeroCard(
    running: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val container: Color = if (running) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val onContainer: Color = if (running) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    Card(
        modifier = modifier.clickable(onClick = onToggle),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(76.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colorResource(R.color.ic_launcher_background)),
                contentAlignment = Alignment.Center
            ) {
                Image(
                    painter = painterResource(R.drawable.icon),
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(0.79f),
                    contentScale = ContentScale.Fit
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (running) "关闭悬浮窗" else "显示悬浮窗",
                    style = MaterialTheme.typography.headlineSmall,
                    color = onContainer,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = running,
                    onCheckedChange = { onToggle() }
                )
            }
        }
    }
}

/** 大号开关卡片：大图标 + 标题 + 开关，整卡可点，背景色填充，无描述文字 */
@Composable
private fun BigToggleCard(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val container: Color = if (checked) MaterialTheme.colorScheme.secondaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val onContainer: Color = if (checked) MaterialTheme.colorScheme.onSecondaryContainer
    else MaterialTheme.colorScheme.onSurface
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) },
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = onContainer,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange
            )
        }
    }
}

/** 自动跳转光遇开启后才出现的目标版本选择入口 */
@Composable
private fun TargetSelector(target: Prefs.GameTarget, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("目标版本：${target.label}（点击修改）")
    }
}
