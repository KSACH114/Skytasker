package com.Skyhelp.tasker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.ui.components.PermissionChecklist

/**
 * OOBE 第 2 步：权限引导。
 *
 * 权限清单本身走共用组件 [PermissionChecklist]（与 设置 → 权限与隐私 同一套逻辑）。
 * 「完成」仅在当前模式的必需项都拿到时才可点，否则置灰：
 * 游戏内面板 = Shizuku + 悬浮窗；悬浮任务面板 = 悬浮窗。
 * 底部留弱化的「暂不设置，先进主界面」出口，避免没装 Shizuku 的用户被永久卡死。
 */
@Composable
fun PermissionOnboardingScreen(
    vm: MainViewModel,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier
) {
    val perms by vm.perms.collectAsStateWithLifecycle()
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val lowBeta = remember(ver) { Prefs.scheme(ctx) == Prefs.Scheme.LOW_BETA }
    var showGuide by rememberSaveable { mutableStateOf(false) }

    if (showGuide) {
        ShizukuGuideScreen(onBack = {
            showGuide = false
            vm.refresh()
        })
        return
    }

    // 「完成」的置灰条件按模式：游戏内面板要 Shizuku + 悬浮窗；悬浮任务面板只要悬浮窗
    val canFinish = if (lowBeta) perms.overlay else perms.shizuku && perms.overlay

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "开始前，先完成权限设置",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "点击下方条目前往授权，完成后会显示 ✔",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))

        PermissionChecklist(
            vm = vm,
            modifier = Modifier.fillMaxWidth(),
            guideLink = {
                TextButton(onClick = { showGuide = true }) {
                    Text("什么是 Shizuku？")
                }
            }
        )

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onFinish,
            enabled = canFinish,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("完成")
        }

        // 弱化出口：避免没装 Shizuku 的用户永远进不去主界面
        TextButton(
            onClick = onFinish,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("暂不设置，先进主界面")
        }
    }
}
