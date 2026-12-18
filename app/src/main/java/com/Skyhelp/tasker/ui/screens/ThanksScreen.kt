package com.Skyhelp.tasker.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.Skyhelp.tasker.core.AppLog

/**
 * 设置 → 感谢列表：特别感谢 + 开源项目与框架。
 * 名单增补直接改 [SPECIAL_THANKS] / [OPEN_SOURCE] 两个列表（不写进文档/群公告，只在软件内展示）。
 * 带 [Credit.url] 的条目可点击跳转到对应主页（外部浏览器 / 对应 App）。
 */
private val SPECIAL_THANKS = listOf(
    Credit(
        name = "sky言午",
        source = "抖音",
        url = "https://www.douyin.com/user/MS4wLjABAAAAbwUgI7_owKrAQlpTnMN5THYR-lKeoWhOGE75TEMK0tM"
    )
)

private val OPEN_SOURCE = listOf(
    Credit("Shizuku", "RikkaApps", note = "免 root 特权执行与授权框架"),
    Credit("Jetpack Compose · Material 3", "Google", note = "界面框架与设计规范"),
    Credit("Kotlin · kotlinx.coroutines", "JetBrains", note = "开发语言与协程"),
    Credit("UHID 虚拟输入设备", "Linux Kernel / AOSP", note = "内核虚拟键盘（/dev/uhid）")
)

private data class Credit(
    val name: String,
    val source: String,
    val note: String? = null,
    val url: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThanksScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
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
            SPECIAL_THANKS.forEach { CreditCard(it) { url -> openUrl(ctx, url) } }

            SectionLabel("开源项目与框架")
            OPEN_SOURCE.forEach { CreditCard(it) { url -> openUrl(ctx, url) } }
        }
    }
}

private fun openUrl(ctx: Context, url: String) {
    try {
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    } catch (t: Throwable) {
        AppLog.e("无法打开感谢链接：$t")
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
private fun CreditCard(c: Credit, onOpenUrl: (String) -> Unit) {
    val clickable = c.url != null
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = clickable) { c.url?.let(onOpenUrl) },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(text = c.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = if (c.note == null) c.source else "${c.source} · ${c.note}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (clickable) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "打开主页",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
