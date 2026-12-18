package com.Skyhelp.tasker.ui.screens

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.core.ServiceState
import com.Skyhelp.tasker.ui.components.SwitchRow

/**
 * 蜡烛守护（底栏一级页面）。
 *
 * 原理：在游戏蜡烛 UI 上方盖一层透明遮挡层（只用悬浮窗权限），
 * 让用户点不到真正的蜡烛按钮，从根本上避免误触收蜡烛。
 *
 * 遮挡区域不预设（不猜位置）：首次使用需进「调整遮挡区域」页，在游戏里把浮框摆到蜡烛图标上保存。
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
    val overlayRunning by ServiceState.running.collectAsStateWithLifecycle()
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(text = "蜡烛守护", style = MaterialTheme.typography.headlineSmall)
        Text(
            text = "在游戏蜡烛 UI 上方盖一层透明遮挡，让手指点不到真正的蜡烛按钮，从根本上避免误触收蜡烛。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // 示意图：模拟游戏画面 + 蜡烛区遮挡
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "游戏画面（示意）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(12.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
                    .border(1.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "蜡烛区 · 点不到",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        SwitchRow(
            title = "开启蜡烛守护",
            description = "随着主页悬浮按钮打开而打开",
            checked = enabled,
            onCheckedChange = { v ->
                Prefs.setCandleGuard(ctx, v)
                when {
                    v && !hasRect ->
                        AppLog.w("尚未确认遮挡区域：开启后也不会拦截，请先点下方「调整遮挡区域」")
                    v && !overlayRunning ->
                        AppLog.w("悬浮窗服务未运行，遮挡层会在开启悬浮窗后显示")
                }
                // 开关切换后重启一次悬浮窗，让遮挡层整套窗口重新加载
                vm.restartOverlay()
            }
        )

        // 开启后才展示「调整遮挡区域」入口与相关说明
        if (enabled) {
            OutlinedButton(
                onClick = onAdjust,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("调整遮挡区域")
            }

            Text(
                text = if (hasRect) "遮挡区域已保存，开启后会拦截该区域内的触摸。"
                else "遮挡区域尚未保存：未保存前即使开启开关也不会拦截任何触摸。" +
                        "请进「调整遮挡区域」页，在截图上框选或在游戏里把浮框拖到蜡烛图标上并保存。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (portrait) {
                Text(
                    text = "当前是竖屏：遮挡层暂不拦截（悬浮按钮与 Shift 不受影响），" +
                            "进游戏横屏后自动生效，开关保持开启。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
