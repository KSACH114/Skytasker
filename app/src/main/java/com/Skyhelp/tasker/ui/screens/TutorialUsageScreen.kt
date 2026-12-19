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

/**
 * 教程第二篇：《SkyTasker 怎么用》—— 步骤 + 常见问题。
 * 两种模式行为不同，整套步骤与 FAQ 按当前模式选择，不共用同一份文案。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TutorialUsageScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val lowBeta = remember(ver) { Prefs.scheme(ctx) == Prefs.Scheme.LOW_BETA }
    val sections = remember(lowBeta) {
        if (lowBeta) panelModeSections() else gameModeSections()
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("SkyTasker 怎么用") },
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
            sections.forEach { s -> Section(title = s.first, body = s.second) }
        }
    }
}

private fun gameModeSections(): List<Pair<String, String>> = listOf(
    "第 1 步 · 连接 Shizuku" to
            "安装并启动 Shizuku（或 SUI）。回到 SkyTasker 主页，点顶部的状态卡片发起授权，" +
            "在弹窗里点「允许」。授权成功后状态卡片会显示「已连接」。",
    "第 2 步 · 打开悬浮按钮" to
            "在权限页允许「悬浮窗」后，点主页的「打开悬浮按钮」即可显示它。\n" +
            "也可以打开「自动打开悬浮按钮」，下次启动时自动出现。",
    "第 3 步 · 在游戏里使用" to
            "先在《光·遇》里领取任务，然后点一下悬浮按钮，就能打开游戏里的任务面板。\n" +
            "长按悬浮按钮可以查看历史消息。\n" +
            "悬浮按钮可以拖到任意位置，松手后会记住。",
    "常见问题" to
            "• 按了没反应？请确认屏幕已解锁、《光·遇》在前台，并且已经领取了任务。\n" +
            "• 手机重启后失效？重新启动一次 Shizuku 服务即可。\n" +
            "• 悬浮按钮不见了？去通知栏点「显示悬浮按钮」即可找回。\n" +
            "• 什么是 Shizuku？看教程里的《什么是 Shizuku？》。"
)

private fun panelModeSections(): List<Pair<String, String>> = listOf(
    "第 1 步 · 授权悬浮窗" to
            "在权限设置里允许「悬浮窗」权限，用来显示悬浮按钮和任务面板。",
    "第 2 步 · 打开悬浮按钮" to
            "点主页的「打开悬浮按钮」即可显示；也可以打开「自动打开悬浮按钮」，下次启动时自动出现。",
    "第 3 步 · 查看任务" to
            "点一下悬浮按钮，显示 SkyTasker 自带的任务面板；再点一下收起。任务数据需要联网获取。\n" +
            "悬浮按钮可以拖到任意位置；拖到屏幕左右边缘松手会收成窄条，点一下即可展开。\n" +
            "这种模式下，悬浮按钮不会发送 Shift 或 C 键，也不会打开游戏的历史消息。",
    "常见问题" to
            "• 点悬浮按钮没反应？请确认已允许「悬浮窗」权限、打开了悬浮按钮，并保持联网。\n" +
            "• 面板没出现？竖屏时不会显示任务面板，切回横屏即可。\n" +
            "• 悬浮按钮不见了？它可能收在屏幕左右边缘，点一下即可展开；也可以去通知栏点「显示悬浮按钮」。"
)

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
