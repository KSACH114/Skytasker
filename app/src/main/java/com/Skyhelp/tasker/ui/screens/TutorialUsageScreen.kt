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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.core.Prefs

/** 教程第二篇：《Skytasker 怎么用》—— 三步上手 + 常见问题 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorialUsageScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val lowBeta = remember(ver) { Prefs.scheme(ctx) == Prefs.Scheme.LOW_BETA }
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
            if (lowBeta) {
                Section(
                    title = "第 1 步 · 开启悬浮窗",
                    body = "低门槛方案只需要「悬浮窗」权限，不需要 Shizuku。\n" +
                            "在 设置 → 权限与隐私 授权「悬浮窗」后，主页的「显示悬浮窗」按钮可以开启悬浮按钮；" +
                            "也可以在 设置 → 软件行为设置 里打开「自动打开悬浮窗」。"
                )

                Section(
                    title = "第 2 步 · 选择任务显示方式",
                    body = "主页 / 设置 → 软件行为设置 里的「任务常驻显示」：\n" +
                            "• 关闭（默认）：点一下悬浮图标弹出任务面板，再点一下收起；\n" +
                            "• 开启：任务条一直显示在屏幕上，通知栏可临时显示/隐藏。"
                )

                Section(
                    title = "第 3 步 · 在游戏里使用",
                    body = "任务面板显示在屏幕左侧偏上，和游戏内任务条样式一致，点击可穿透到游戏，不会挡住操作。\n" +
                            "悬浮图标可以拖到任意位置；拖到左右边缘松手会收成窄条，点一下呼出并打开面板。\n" +
                            "低门槛方案暂只支持国服，任务数据当前为示例数据。"
                )

                Section(
                    title = "常见问题",
                    body = "• 面板没出来？请确认已开启悬浮窗，并点了主页的「显示悬浮窗」。\n" +
                            "• 面板挡住了想点的东西？面板点击可穿透，不会拦截游戏点击；也可以把悬浮按钮拖到别处。\n" +
                            "• 切回 Shizuku 方案后功能没变？在 设置 → 方案设置 切换，同意注意事项后 App 会自动重启。"
                )
            } else {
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
                            "• 点悬浮按钮后游戏卡顿？一次按键约 1 秒，连续点击会等一下，属于正常。\n" +
                            "• 什么是 Shizuku？看教程里的《什么是 Shizuku？》。"
                )
            }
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
