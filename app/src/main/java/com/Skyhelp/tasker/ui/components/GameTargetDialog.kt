package com.Skyhelp.tasker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.Skyhelp.tasker.core.Prefs

/**
 * 「打开 Skytasker 后自动跳转光遇」开启时的版本选择弹窗。
 *
 * 每次打开该开关都会弹一次，要求用户明确选启动版本（国服 / 国际服）。
 * 不做包可见性检测，因此附带隐藏类应用提示。
 */
@Composable
fun GameTargetDialog(
    onSelect: (Prefs.GameTarget) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择要启动的光遇版本") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "每次打开 Skytasker 后自动启动这个版本：",
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedButton(
                    onClick = { onSelect(Prefs.GameTarget.CN) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("国服（com.netease.sky）") }
                OutlinedButton(
                    onClick = { onSelect(Prefs.GameTarget.GLOBAL) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("国际服（com.tgc.sky.android）") }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "如果设备已经安装光遇，请检查是否被隐藏类应用隐藏",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
