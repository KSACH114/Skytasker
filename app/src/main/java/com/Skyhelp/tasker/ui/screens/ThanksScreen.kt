package com.Skyhelp.tasker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 设置 → 感谢列表：特别感谢 + 开源项目与框架。
 * 名单增补直接改 [SPECIAL_THANKS] / [OPEN_SOURCE] 两个列表（不写进文档/群公告，只在软件内展示）。
 */
private val SPECIAL_THANKS = listOf(
    Credit("sky言午", "抖音")
)

private val OPEN_SOURCE = listOf(
    Credit("Shizuku", "RikkaApps", "免 root 特权执行与授权框架"),
    Credit("Jetpack Compose · Material 3", "Google", "界面框架与设计规范"),
    Credit("Kotlin · kotlinx.coroutines", "JetBrains", "开发语言与协程"),
    Credit("UHID 虚拟输入设备", "Linux Kernel / AOSP", "内核虚拟键盘（/dev/uhid）")
)

private data class Credit(val name: String, val source: String, val note: String? = null)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThanksScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("感谢列表") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                }
            )
        }
    ) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "感谢以下个人、项目与框架对 Skytasker 的帮助与支持。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            SectionLabel("特别感谢")
            SPECIAL_THANKS.forEach { CreditCard(it) }

            SectionLabel("开源项目与框架")
            OPEN_SOURCE.forEach { CreditCard(it) }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun CreditCard(c: Credit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = c.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (c.note == null) c.source else "${c.source} · ${c.note}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
