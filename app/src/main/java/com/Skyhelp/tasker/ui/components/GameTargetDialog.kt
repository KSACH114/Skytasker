package com.Skyhelp.tasker.ui.components

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Skyhelp.tasker.core.GameWatcher
import com.Skyhelp.tasker.core.Prefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * 「打开 Skytasker 后自动跳转光遇」开启时的版本选择弹窗。
 *
 * 流程：先播至少 200ms 的寻找动画（进度圈 + 右侧「正在寻找您的光崽」），
 * 再按设备实际安装情况展示：
 *  - 找到：只列出已安装的版本（国服 / 国际服），不再显示隐藏类应用提示；
 *  - 一个都没找到：红字加粗提示未检测到光遇。
 * 已开启时可通过 [onDisable] 关闭自动跳转。
 */
@Composable
fun GameTargetDialog(
    onSelect: (Prefs.GameTarget) -> Unit,
    onDismiss: () -> Unit,
    onDisable: (() -> Unit)? = null
) {
    val ctx = LocalContext.current
    var phase by remember { mutableStateOf<Phase>(Phase.Searching) }

    LaunchedEffect(Unit) {
        val start = SystemClock.uptimeMillis()
        val found = withContext(Dispatchers.IO) { GameWatcher.installedTargets(ctx) }
        // 寻找动画至少播放 200ms
        val remain = 200L - (SystemClock.uptimeMillis() - start)
        if (remain > 0) delay(remain)
        phase = if (found.isEmpty()) Phase.NotFound else Phase.Found(found)
    }

    when (val p = phase) {
        is Phase.Searching -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("正在寻找您的光崽") },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(36.dp),
                        strokeWidth = 4.dp
                    )
                    Text(
                        text = "正在寻找您的光崽…",
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        )

        is Phase.NotFound -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("未找到《光·遇》") },
            text = {
                Text(
                    text = "未检测到已安装的《光·遇》（国服 / 国际服）",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            },
            confirmButton = {
                TextButton(onClick = onDismiss) { Text("知道了") }
            }
        )

        is Phase.Found -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("选择要启动的光遇版本") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    p.targets.forEach { t ->
                        OutlinedButton(
                            onClick = { onSelect(t) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                when (t) {
                                    Prefs.GameTarget.CN -> "国服（com.netease.sky）"
                                    Prefs.GameTarget.GLOBAL -> "国际服（com.tgc.sky.android）"
                                    else -> t.label
                                }
                            )
                        }
                    }
                    if (onDisable != null) {
                        Spacer(Modifier.height(2.dp))
                        TextButton(
                            onClick = onDisable,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("关闭自动跳转光遇")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        )
    }
}

private sealed interface Phase {
    data object Searching : Phase
    data class Found(val targets: List<Prefs.GameTarget>) : Phase
    data object NotFound : Phase
}
