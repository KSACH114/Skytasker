package com.Skyhelp.tasker.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.R
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.core.tasks.TaskRepository
import com.Skyhelp.tasker.core.tasks.TaskUiState
import com.Skyhelp.tasker.ui.components.GameTargetDialog
import com.Skyhelp.tasker.ui.components.LogPanel
import com.Skyhelp.tasker.ui.components.ShizukuStatusCard
import com.Skyhelp.tasker.ui.components.SwitchRow
import com.Skyhelp.tasker.ui.theme.LocalSuccessColor

/**
 * 主界面。
 *
 * - Shizuku 方案：Shizuku 状态 → 悬浮窗开关 → 行为开关 → 运行日志（保持原样）
 * - 低门槛方案（beta）：大卡片式主页（无开关、整卡可点、大图标 + 背景色填充），
 *   顶部标题 + 今日任务同步进度圈；大卡片面积 = 三个小卡片面积；横屏左右分栏。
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
    // 自动跳转光遇弹窗（开启/修改版本/关闭）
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
            onAutoLaunchClick = {
                if (autoLaunch) {
                    // 关闭时直接关掉，不再弹窗询问
                    Prefs.setAutoLaunchGame(context, false)
                    AppLog.i("已关闭自动跳转光遇")
                } else {
                    showTargetDialog = true
                }
            },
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
                    shizuku.connected -> Unit
                    shizuku.alive -> vm.requestShizukuPermission()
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

        Text(
            text = "运行日志",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LogPanel(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        )
    }
}

// ================================================================
// 低门槛方案主页：标题 + 同步进度圈 + 大卡片（无开关），横屏自适应
// ================================================================

/** 小卡片高度 & 间距；大卡片高度 = 3 张小卡片 + 2 个间距 → 面积相等 */
private val SMALL_CARD_H: Dp = 84.dp
private val CARD_GAP: Dp = 12.dp
private val HERO_CARD_H: Dp = SMALL_CARD_H * 3 + CARD_GAP * 2

/** MD3 语义色：开启（高亮）底色 —— 亮色用 primary（深色），暗色/纯黑用 primaryContainer（深色容器） */
@Composable
private fun md3ActiveContainer(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.primary
}

/** MD3 语义色：开启（高亮）前景色 */
@Composable
private fun md3ActiveContent(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onPrimary
}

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
    onAutoLaunchClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val taskState by TaskRepository.get(ctx).state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        TaskRepository.get(ctx).ensureLoaded()
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 标题 + 今日任务同步进度圈
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "主页",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f)
                )
                TaskSyncIndicator(state = taskState)
            }

            if (wide) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    OverlayHeroCard(
                        running = overlayRunning,
                        onToggle = onToggleOverlay,
                        modifier = Modifier
                            .weight(0.9f)
                            .height(HERO_CARD_H)
                    )
                    Column(
                        modifier = Modifier.weight(1.1f),
                        verticalArrangement = Arrangement.spacedBy(CARD_GAP)
                    ) {
                        BigToggleCard(
                            title = "任务常驻显示",
                            icon = Icons.AutoMirrored.Filled.List,
                            checked = taskAlways,
                            onClick = { onTaskAlways(!taskAlways) },
                            modifier = Modifier.height(SMALL_CARD_H)
                        )
                        BigToggleCard(
                            title = "自动打开悬浮窗",
                            icon = Icons.Filled.Home,
                            checked = autoOpen,
                            onClick = { onAutoOpen(!autoOpen) },
                            modifier = Modifier.height(SMALL_CARD_H)
                        )
                        BigToggleCard(
                            title = if (autoLaunch) "自动跳转光遇 · ${target.label}" else "自动跳转光遇",
                            icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            checked = autoLaunch,
                            onClick = onAutoLaunchClick,
                            modifier = Modifier.height(SMALL_CARD_H)
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(CARD_GAP)) {
                    OverlayHeroCard(
                        running = overlayRunning,
                        onToggle = onToggleOverlay,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(HERO_CARD_H)
                    )
                    BigToggleCard(
                        title = "任务常驻显示",
                        icon = Icons.AutoMirrored.Filled.List,
                        checked = taskAlways,
                        onClick = { onTaskAlways(!taskAlways) },
                        modifier = Modifier.height(SMALL_CARD_H)
                    )
                    BigToggleCard(
                        title = "自动打开悬浮窗",
                        icon = Icons.Filled.Home,
                        checked = autoOpen,
                        onClick = { onAutoOpen(!autoOpen) },
                        modifier = Modifier.height(SMALL_CARD_H)
                    )
                    BigToggleCard(
                        title = if (autoLaunch) "自动跳转光遇 · ${target.label}" else "自动跳转光遇",
                        icon = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        checked = autoLaunch,
                        onClick = onAutoLaunchClick,
                        modifier = Modifier.height(SMALL_CARD_H)
                    )
                }
            }
        }
    }
}

/** 今日任务同步状态进度圈（MD3 CircularProgressIndicator + 进度缓动动画） */
@Composable
private fun TaskSyncIndicator(state: TaskUiState, modifier: Modifier = Modifier) {
    val loading = state is TaskUiState.Loading
    val progress: Float
    val color: Color
    val label: String
    when (state) {
        is TaskUiState.Loading -> {
            progress = 0f
            color = MaterialTheme.colorScheme.primary
            label = "同步中"
        }

        is TaskUiState.Ready -> {
            if (state.fromCache) {
                progress = 0.6f
                color = MaterialTheme.colorScheme.tertiary
                label = "使用缓存"
            } else {
                progress = 1f
                color = LocalSuccessColor.current
                label = "今日任务已同步"
            }
        }

        is TaskUiState.Empty -> {
            progress = 0.5f
            color = MaterialTheme.colorScheme.outline
            label = "暂无任务"
        }

        is TaskUiState.Error -> {
            progress = 0.25f
            color = MaterialTheme.colorScheme.error
            label = "同步失败"
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
                color = color
            )
        } else {
            val animated by animateFloatAsState(
                targetValue = progress,
                animationSpec = tween(durationMillis = 600),
                label = "taskSyncProgress"
            )
            CircularProgressIndicator(
                progress = { animated },
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
                color = color,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = color
        )
    }
}

/** 悬浮窗大卡片：整卡可点，背景色随运行状态 MD3 动画过渡，大图标 + 大标题（无开关） */
@Composable
private fun OverlayHeroCard(
    running: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBg = md3ActiveContainer()
    val activeFg = md3ActiveContent()
    val container by animateColorAsState(
        targetValue = if (running) activeBg else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(durationMillis = 400),
        label = "heroCardBg"
    )
    val onContainer: Color = if (running) activeFg else MaterialTheme.colorScheme.onSurfaceVariant
    Card(
        modifier = modifier.clickable(onClick = onToggle),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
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
            Text(
                text = if (running) "关闭悬浮窗" else "显示悬浮窗",
                style = MaterialTheme.typography.headlineSmall,
                color = onContainer
            )
        }
    }
}

/** 大号开关卡片：大图标 + 标题，整卡可点，背景色填充（无开关） */
@Composable
private fun BigToggleCard(
    title: String,
    icon: ImageVector,
    checked: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeBg = md3ActiveContainer()
    val activeFg = md3ActiveContent()
    val container by animateColorAsState(
        targetValue = if (checked) activeBg else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(durationMillis = 400),
        label = "cardBg"
    )
    val onContainer: Color = if (checked) activeFg else MaterialTheme.colorScheme.onSurfaceVariant
    val iconTint: Color = if (checked) activeFg else MaterialTheme.colorScheme.primary
    val iconBg: Color = if (checked) activeFg.copy(alpha = 0.20f)
    else MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = container)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(28.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = onContainer,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
