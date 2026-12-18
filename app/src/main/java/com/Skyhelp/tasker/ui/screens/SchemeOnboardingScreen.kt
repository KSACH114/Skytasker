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
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.core.Prefs

/**
 * OOBE 第 1 步（界面 1）：让用户自己选方案。
 *
 * 选中即写入 Prefs.scheme（持久化）；点「下一步」进入权限引导页。
 * 此时前台服务 / vkbd / 悬浮窗 / 任务面板都还没启动，切换方案**不需要重启 App**。
 */
@Composable
fun SchemeOnboardingScreen(
    onNext: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val current = remember(ver) { Prefs.scheme(ctx) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "选择使用方案",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "两种方案随时可以在 设置 → 方案设置 里切换（切换会重启 App）。现在选好，接下来只初始化对应需要的东西。",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(Modifier.height(14.dp))

        SchemeCard(
            title = "Shizuku 方案",
            desc = "通过 Shizuku 授权，用 UHID 虚拟键盘发送 Shift；需要先安装并启动 Shizuku / SUI。",
            selected = current == Prefs.Scheme.SHIZUKU,
            enabled = true,
            onClick = { Prefs.setScheme(ctx, Prefs.Scheme.SHIZUKU) }
        )
        SchemeCard(
            title = "低门槛方案（beta）",
            desc = "只需要「悬浮窗」权限，不依赖 Shizuku；点悬浮按钮打开每日任务面板。暂只支持国服，任务为示例数据。",
            selected = current == Prefs.Scheme.LOW_BETA,
            enabled = true,
            onClick = { Prefs.setScheme(ctx, Prefs.Scheme.LOW_BETA) }
        )

        Spacer(Modifier.weight(1f))

        Button(
            onClick = onNext,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("下一步")
        }
        TextButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("上一步")
        }
    }
}
