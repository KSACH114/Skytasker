package com.Skyhelp.tasker.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.R
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.core.ServiceState
import com.Skyhelp.tasker.ui.components.SwitchRow
import com.Skyhelp.tasker.ui.theme.LocalSuccessColor

/**
 * 蜡烛守护（底栏一级页面）。
 *
 * 原理：在游戏蜡烛 UI 上方盖一层透明遮挡层（只用悬浮窗权限），
 * 让用户点不到真正的蜡烛按钮，从根本上避免误触收蜡烛。
 *
 * 布局：窄屏单栏；横屏/较宽时左右两栏（左游戏画面示意 + 右开关与操作），
 * 内容整体受导航层的 840dp 限宽约束，示意图自身再限 520dp。
 * 文案只保留：一句开关说明 + 开启后的一个状态。
 */
@Composable
fun CandleGuardScreen(
    vm: MainViewModel,
    onAdjust: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val enabled = remember(ver) { Prefs.isCandleGuard(ctx) }
    val hasRect = remember(ver) { Prefs.candleRect(ctx) != null }
    val showFrame = remember(ver) { Prefs.isCandleShowFrame(ctx) }
    val overlayRunning by ServiceState.running.collectAsStateWithLifecycle()
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

    val onToggle: (Boolean) -> Unit = { v ->
        Prefs.setCandleGuard(ctx, v)
        when {
            v && !hasRect -> AppLog.w("尚未设置保护区域：开启后也不会生效，请先点「调整保护区域」")
            v && !overlayRunning -> AppLog.w("悬浮按钮还没打开，保护层会在打开悬浮按钮后生效")
        }
        vm.restartOverlay()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val twoPane = maxWidth >= 640.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "蜡烛守护", style = MaterialTheme.typography.headlineSmall)

            if (twoPane) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    CandleGuardSchematic(
                        active = enabled,
                        modifier = Modifier.weight(1f).widthIn(max = 520.dp)
                    )
                    Column(
                        modifier = Modifier.width(300.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GuardControls(
                            enabled = enabled,
                            hasRect = hasRect,
                            portrait = portrait,
                            showFrame = showFrame,
                            onToggle = onToggle,
                            onAdjust = onAdjust,
                            onShowFrame = { Prefs.setCandleShowFrame(ctx, it) }
                        )
                    }
                }
            } else {
                CandleGuardSchematic(
                    active = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp)
                        .align(Alignment.CenterHorizontally)
                )
                GuardControls(
                    enabled = enabled,
                    hasRect = hasRect,
                    portrait = portrait,
                    showFrame = showFrame,
                    onToggle = onToggle,
                    onAdjust = onAdjust,
                    onShowFrame = { Prefs.setCandleShowFrame(ctx, it) }
                )
            }
        }
    }
}

@Composable
private fun GuardControls(
    enabled: Boolean,
    hasRect: Boolean,
    portrait: Boolean,
    showFrame: Boolean,
    onToggle: (Boolean) -> Unit,
    onAdjust: () -> Unit,
    onShowFrame: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SwitchRow(
            title = "开启蜡烛守护",
            description = "在蜡烛按钮上盖一层保护层，避免误触收蜡烛；打开悬浮按钮并在横屏时生效。",
            checked = enabled,
            onCheckedChange = onToggle
        )

        // 开启后才展示入口与「唯一」一条状态
        if (enabled) {
            OutlinedButton(
                onClick = onAdjust,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("调整保护区域")
            }
            val (status, color) = when {
                !hasRect -> "还没设置保护区域，蜡烛守护暂不生效" to MaterialTheme.colorScheme.tertiary
                portrait -> "当前是竖屏，切回横屏后自动生效" to MaterialTheme.colorScheme.primary
                else -> "保护层已生效" to LocalSuccessColor.current
            }
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall,
                color = color
            )
            // 调试边框（默认关）：开启后在拦截层外加红框 + 阴影，方便肉眼确认遮挡范围
            SwitchRow(
                title = "显示保护区域边框",
                description = "仅用于确认位置：用红框标出保护区域的实际范围（默认关闭）",
                checked = showFrame,
                onCheckedChange = onShowFrame
            )
        }
    }
}

/** 游戏画面示意：天空渐变 + 云 + 山丘 + 左上角蜡烛区遮挡（蜡烛图标 + 可收集红点；不画悬浮按钮） */
@Composable
private fun CandleGuardSchematic(active: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .aspectRatio(16f / 9f)
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF8DC5FF), Color(0xFFBCE1FF), Color(0xFFEAF7FF))
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            fun cloud(x: Float, y: Float, w: Float) {
                val h = w * 0.38f
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.68f),
                    topLeft = Offset(x, y),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(h / 2f)
                )
            }
            cloud(size.width * 0.06f, size.height * 0.14f, size.width * 0.22f)
            cloud(size.width * 0.58f, size.height * 0.10f, size.width * 0.16f)
            cloud(size.width * 0.22f, size.height * 0.42f, size.width * 0.26f)
            // 山丘
            drawOval(
                color = Color(0xFF7FB08A),
                topLeft = Offset(-size.width * 0.15f, size.height * 0.72f),
                size = Size(size.width * 0.80f, size.height * 0.60f)
            )
            drawOval(
                color = Color(0xFF619A7A),
                topLeft = Offset(size.width * 0.40f, size.height * 0.78f),
                size = Size(size.width * 0.85f, size.height * 0.55f)
            )
        }

        // 左上角：蜡烛区 —— 蜡烛图标（+ 右上角可收集红点）在底层，透明遮罩（虚线框）盖在蜡烛上方
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 12.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(width = 36.dp, height = 48.dp)
                    .padding(3.dp)
            ) {
                // 底层：蜡烛图标 + 右上角小红点（表示可收集）
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(R.drawable.ic_candle_hud),
                        contentDescription = null,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxSize()
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFE53935))
                    )
                }
                // 上层：透明遮挡层（半透明底 + 虚线框），盖住蜡烛
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color.White.copy(alpha = if (active) 0.55f else 0.20f))
                        .drawBehind {
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.92f),
                                style = Stroke(
                                    width = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                                ),
                                cornerRadius = CornerRadius(10.dp.toPx())
                            )
                        }
                )
            }
            Column {
                Text(
                    text = "蜡烛按钮",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF123A57)
                )
                Text(
                    text = if (active) "已保护 · 点不到" else "保护层未开启",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF0B3B8C)
                )
            }
        }
    }
}
