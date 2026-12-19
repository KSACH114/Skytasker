package com.Skyhelp.tasker.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Skyhelp.tasker.MainViewModel
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.IconStore
import com.Skyhelp.tasker.core.Prefs
import com.Skyhelp.tasker.ui.components.GameTargetDialog
import com.Skyhelp.tasker.ui.components.OverlayPreview
import com.Skyhelp.tasker.ui.components.PermissionChecklist
import com.Skyhelp.tasker.ui.components.SwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 设置子页（一级入口点进去的页面） */
enum class SettingsRoute(val title: String) {
    SCHEME("任务查看方式"),
    BEHAVIOR("软件行为设置"),
    PERSONALIZE("个性化"),
    PRIVACY("权限与隐私"),
    ABOUT("关于")
}

// ---------------------------------------------------------------- 一级菜单

@Composable
fun SettingsScreen(onOpen: (SettingsRoute) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(text = "设置", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))

        SettingsEntry(
            title = "任务查看方式",
            subtitle = "游戏内面板 / 悬浮任务面板",
            onClick = { onOpen(SettingsRoute.SCHEME) }
        )
        SettingsEntry(
            title = "软件行为设置",
            subtitle = "自动打开悬浮按钮、自动跳转光遇、退出后自动退出",
            onClick = { onOpen(SettingsRoute.BEHAVIOR) }
        )
        SettingsEntry(
            title = "个性化",
            subtitle = "悬浮按钮大小、透明度、贴边收纳、图标",
            onClick = { onOpen(SettingsRoute.PERSONALIZE) }
        )
        SettingsEntry(
            title = "权限与隐私",
            subtitle = "查看各项权限的用途",
            onClick = { onOpen(SettingsRoute.PRIVACY) }
        )
        SettingsEntry(
            title = "关于",
            subtitle = "版本、开发者与鸣谢",
            onClick = { onOpen(SettingsRoute.ABOUT) }
        )
    }
}

@Composable
private fun SettingsEntry(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ---------------------------------------------------------------- 子页骨架

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubScaffold(
    title: String,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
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
    ) { pad -> content(pad) }
}

@Composable
private fun ColumnScope.PrefBlock(title: String, desc: String) {
    Spacer(Modifier.height(8.dp))
    Text(text = title, style = MaterialTheme.typography.titleMedium)
    Text(
        text = desc,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(4.dp))
}

// ---------------------------------------------------------------- 方案设置

@Composable
fun SchemeSettingsPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val current = remember(ver) { Prefs.scheme(ctx) }

    SubScaffold("任务查看方式", onBack) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "选择平时查看《光·遇》任务的方式。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SchemeCard(
                title = "游戏内面板",
                desc = "使用《光·遇》自己的任务面板查看任务。\n需要 Shizuku 授权。",
                selected = current == Prefs.Scheme.SHIZUKU,
                enabled = true,
                onClick = {}
            )
            SchemeCard(
                title = "悬浮任务面板",
                desc = "使用 SkyTasker 自带的任务面板，模拟官方 UI，在游戏画面上查看任务。\n" +
                        "无需 Shizuku，开启「悬浮窗」权限即可使用；任务数据需要联网获取。（开发中，暂不可选）",
                selected = current == Prefs.Scheme.LOW_BETA,
                enabled = false,
                onClick = {}
            )
        }
    }
}

@Composable
private fun SchemeCard(
    title: String,
    desc: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        border = if (selected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) MaterialTheme.colorScheme.surfaceVariant
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = null, enabled = enabled)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (enabled) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 软件行为设置

@Composable
fun BehaviorSettingsPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val autoOpen = remember(ver) { Prefs.isAutoOpenOverlay(ctx) }
    val autoLaunch = remember(ver) { Prefs.isAutoLaunchGame(ctx) }
    val target = remember(ver) { Prefs.gameTarget(ctx) }
    val autoExit = remember(ver) { Prefs.isAutoExitAfterGame(ctx) }
    val delaySec = remember(ver) { Prefs.exitDelaySec(ctx) }
    val lowBeta = remember(ver) { Prefs.scheme(ctx) == Prefs.Scheme.LOW_BETA }
    var delayDraft by remember(delaySec) { mutableFloatStateOf(delaySec.toFloat()) }
    // 打开「自动跳转光遇」开关时弹一次版本选择弹窗
    var showTargetDialog by remember { mutableStateOf(false) }

    if (showTargetDialog) {
        GameTargetDialog(
            onSelect = { t ->
                Prefs.setGameTarget(ctx, t)
                Prefs.setAutoLaunchGame(ctx, true)
                showTargetDialog = false
                AppLog.i("自动跳转光遇：已选择${t.label}")
            },
            onDismiss = { showTargetDialog = false }
        )
    }

    SubScaffold("软件行为设置", onBack) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            SwitchRow(
                title = "自动打开悬浮按钮",
                description = "下次打开 SkyTasker 时，自动显示悬浮按钮",
                checked = autoOpen,
                onCheckedChange = { Prefs.setAutoOpenOverlay(ctx, it) }
            )
            HorizontalDivider()

            SwitchRow(
                title = "打开 SkyTasker 后自动跳转光遇",
                description = "启动后直接切到所选的《光·遇》版本；开启时需选择版本",
                checked = autoLaunch,
                onCheckedChange = { on ->
                    if (on) showTargetDialog = true
                    else Prefs.setAutoLaunchGame(ctx, false)
                }
            )
            if (autoLaunch) {
                TextButton(onClick = { showTargetDialog = true }) {
                    Text("当前目标版本：${target.label}（点击修改）")
                }
            }
            HorizontalDivider()

            SwitchRow(
                title = "退出光遇后自动退出 SkyTasker",
                description = if (lowBeta)
                    "离开《光·遇》后，倒计时结束将自动关闭悬浮按钮并退出 SkyTasker（需开启使用情况访问）。"
                else
                    "离开《光·遇》后，倒计时结束将自动关闭悬浮按钮并退出 SkyTasker。",
                checked = autoExit,
                onCheckedChange = { Prefs.setAutoExitAfterGame(ctx, it) }
            )
            if (autoExit) {
                Text(
                    text = "退出倒计时：${delayDraft.toInt()} 秒",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = delayDraft,
                    onValueChange = { delayDraft = it },
                    onValueChangeFinished = { Prefs.setExitDelaySec(ctx, delayDraft.toInt()) },
                    valueRange = 3f..60f
                )
            }
            if (!lowBeta) {
                HorizontalDivider()
                SwitchRow(
                    title = "长按打开历史消息",
                    description = "长按悬浮按钮（发送 C 键）打开历史消息；点一下打开任务面板。目前固定开启。",
                    checked = true,
                    onCheckedChange = {},
                    enabled = false
                )
            }
        }
    }
}

// ---------------------------------------------------------------- 个性化

@Composable
fun PersonalizeSettingsPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val appCtx = ctx.applicationContext
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val size = remember(ver) { Prefs.overlaySize(ctx) }
    val alpha = remember(ver) { Prefs.overlayAlpha(ctx) }
    val edge = remember(ver) { Prefs.isEdgeSnap(ctx) }
    val lowBeta = remember(ver) { Prefs.scheme(ctx) == Prefs.Scheme.LOW_BETA }
    val overlayIconSet = remember(ver) { Prefs.overlayIconPath(ctx).isNotEmpty() }
    val scope = rememberCoroutineScope()

    val overlayPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val ok = IconStore.saveOverlayIcon(appCtx, uri)
                AppLog.i(if (ok) "悬浮按钮图标已更换" else "悬浮按钮图标保存失败")
            }
        }
    }

    SubScaffold("个性化", onBack) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            PrefBlock("悬浮按钮外观", "实时预览，调整后会同步到悬浮按钮")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center
            ) {
                OverlayPreview(sizeDp = size.dp, alpha = alpha)
            }
            Spacer(Modifier.height(8.dp))

            Text(text = "大小", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Prefs.OverlaySize.entries.forEach { s ->
                    FilterChip(
                        selected = size == s,
                        onClick = { Prefs.setOverlaySize(ctx, s) },
                        label = { Text(sizeLabel(s)) }
                    )
                }
            }

            Text(
                text = "不透明度：${(alpha * 100).toInt()}%",
                style = MaterialTheme.typography.bodyMedium
            )
            Slider(
                value = alpha,
                onValueChange = { Prefs.setOverlayAlpha(ctx, it) },
                valueRange = 0.3f..1f
            )

            SwitchRow(
                title = "贴边收纳",
                description = if (lowBeta) "拖到屏幕左右边缘松手会收成窄条，点一下即可展开"
                else "仅悬浮任务面板支持（当前是游戏内面板）",
                checked = edge && lowBeta,
                enabled = lowBeta,
                onCheckedChange = { Prefs.setEdgeSnap(ctx, it) }
            )
            HorizontalDivider()

            PrefBlock(
                "悬浮按钮图标",
                "从相册选择本地图片，自动居中裁成正方形并保存；建议用透明背景，避免挡住任务文字。"
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = {
                    overlayPicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                }) { Text("选择图片") }
                TextButton(onClick = {
                    IconStore.clearOverlayIcon(ctx)
                    AppLog.i("已恢复默认悬浮按钮图标")
                }) { Text("恢复默认") }
            }
            Text(
                text = if (overlayIconSet) "当前：自定义图标" else "当前：默认图标",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

private fun sizeLabel(s: Prefs.OverlaySize): String = when (s) {
    Prefs.OverlaySize.SMALL -> "小"
    Prefs.OverlaySize.MEDIUM -> "中"
    Prefs.OverlaySize.LARGE -> "大"
}

// ---------------------------------------------------------------- 权限与隐私

@Composable
fun PrivacySettingsPage(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ver by Prefs.changed.collectAsStateWithLifecycle()
    val lowBeta = remember(ver) { Prefs.scheme(ctx) == Prefs.Scheme.LOW_BETA }
    SubScaffold("权限与隐私", onBack) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (lowBeta)
                    "悬浮任务面板不需要 Shizuku，任务数据需要联网获取。下面只列出它会用到的权限。"
                else
                    "SkyTasker 只申请下面这些权限，每项用途都写在对应条目里。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 与 OOBE 权限引导页共用同一套清单组件（PermissionChecklist）
            PermissionChecklist(vm = vm, modifier = Modifier.fillMaxWidth())

            Spacer(Modifier.height(8.dp))
            Text(
                text = "SkyTasker 不使用无障碍服务；「退出后自动退出」只会在你打开该开关后生效。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
