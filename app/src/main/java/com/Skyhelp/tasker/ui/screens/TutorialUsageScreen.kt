package com.Skyhelp.tasker.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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

/** 教程第二篇：《Skytasker 怎么用》—— 三步上手 + 常见问题 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorialUsageScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Skytasker 怎么用") },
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
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Section(
                title = "第 1 步 · 连接 Shizuku",
                body = "安装并启动 Shizuku（或 SUI）。回到本 App 主页，点顶部的状态卡片发起授权，" +
                        "在弹窗里点「允许」。授权成功后状态卡片会显示「已连接」。"
            )

            Section(
                title = "第 2 步 · 开启悬浮窗",
                body = "在权限页授权「悬浮窗」后，主页的「显示悬浮窗」按钮可以开启悬浮按钮。\n" +
                        "也可以在 设置 → 软件行为设置 里打开「自动打开悬浮窗」，下次启动自动显示。"
            )

            Section(
                title = "第 3 步 · 在游戏里使用",
                body = "先在游戏里领取任务，然后点一下悬浮图标，即可查看任务列表。\n" +
                        "长按悬浮图标 = 发送 C 键（打开历史消息）。\n" +
                        "图标可以拖到任意位置，松手后会记住位置，横竖屏切换也不会跑出屏幕；" +
                        "拖到左右边缘松手会收成窄条，点一下呼出。"
            )

            Section(
                title = "常见问题",
                body = "• 按了没反应？请确认屏幕已解锁、游戏在前台，且已在游戏里领取过任务。\n" +
                        "• 重启手机后失效？重新启动一次 Shizuku 服务即可，这是它的正常机制。\n" +
                        "• 悬浮按钮不见了？可能被贴边收起（看屏幕左右边缘），或去通知栏点「显示悬浮按钮」。\n" +
                        "• 连点太快偶尔没反应？每次按键约 20ms 完成，但两次之间留约 0.1 秒防误触，稍等再点即可。\n" +
                        "• 什么是 Shizuku？看教程里的《什么是 Shizuku？》。"
            )
        }
    }
}

@Composable
private fun Section(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(8.dp))
    }
}
