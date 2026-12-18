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
import androidx.compose.material3.AlertDialog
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
import com.Skyhelp.tasker.core.AppRestart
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
    SCHEME("方案设置"),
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
            title = "方案设置",
            subtitle = "Shizuku 方案 / 低门槛方案（beta）",
            onClick = { onOpen(SettingsRoute.SCHEME) }
        )
        SettingsEntry(
            title = "软件行为设置",
            subtitle = "自动打开悬浮窗、自动跳转光遇、退出后自动退出",
            onClick = { onOpen(SettingsRoute.BEHAVIOR) }
        )
        SettingsEntry(
            title = "个性化",
            subtitle = "外观主题、悬浮按钮大小、透明度、贴边收纳、图标",
            onClick = { onOpen(SettingsRoute.PERSONALIZE) }
        )
        SettingsEntry(
            title = "权限与隐私",
            subtitle = "悬浮窗 / 通知 / Shizuku",
            onClick = { onOpen(SettingsRoute.PRIVACY) }
        )
        SettingsEntry(
            title = "关于",
            subtitle = "版本、开发者与说明",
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
    var pending by remember { mutableStateOf<Prefs.Scheme?>(null) }

    // 运行中切换方案：先弹注意事项，用户同意后切换并重启 App（OOBE 里选方案不重启）
    pending?.let { target ->
        val toLow = target == Prefs.Scheme.LOW_BETA
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(if (toLow) "切换到低门槛方案（beta）" else "切换到 Shizuku 方案") },
            text = {
                Text(
                    if (toLow) {
                        "注意事项：\n" +
                                "1. 低门槛方案为 beta，暂只支持国服任务；\n" +
                                "2. 只需要「悬浮窗」权限，不再需要 Shizuku；点击悬浮按钮不再发送 Shift，改为打开任务面板；\n" +
                                "3. 每日任务数据暂为示例数据，后续接入真实数据；\n" +
                                "4. 同意后 App 将自动重启以应用新方案。"
                    } else {
                        "注意事项：\n" +
                                "1. 需要先安装并启动 Shizuku（或 SUI）并授权本 App；\n" +
                                "2. 点击悬浮按钮恢复为发送 Shift（长按发送 C 键）；\n" +
                                "3. 任务面板与「任务常驻显示」会关闭（偏好保留，切回低门槛仍生效）；\n" +
                                "4. 同意后 App 将自动重启以应用新方案。"
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    Prefs.setScheme(ctx, target)
                    AppLog.i("方案已切换为：${if (toLow) "低门槛方案（beta）" else "Shizuku 方案"}，即将重启")
                    AppRestart.restart(ctx)
                }) { Text("同意并切换") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("取消") }
            }
        )
    }

    SubScaffold("方案设置", onBack) { pad ->
        Column(
            modifier = Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "选择 Skytasker 的工作方案。切换方案后，相关界面与设置项会随之变化。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SchemeCard(
                title = "Shizuku 方案",
                desc = "通过 Shizuku 授权，用 UHID 虚拟键盘发送按键；行为与 PC 版一致。",
                selected = current == Prefs.Scheme.SHIZUKU,
                enabled = true,
                onClick = { if (current != Prefs.Scheme.SHIZUKU) pending = Prefs.Scheme.SHIZUKU }
            )
            SchemeCard(
                title = "低门槛方案（beta）",
                desc = "只需要「悬浮窗」权限，不依赖 Shizuku；点悬浮按钮打开每日任务面板（暂只支持国服）。",
                selected = current == Prefs.Scheme.LOW_BETA,
                enabled = true,
                onClick = { if (current != Prefs.Scheme.LOW_BETA) pending = Prefs.Scheme.LOW_BETA }
            )
            Text(
                text = "切换方案会先弹出注意事项，同意后 App 自动重启；首次引导（OOBE）里选择方案无需重启。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
internal fun SchemeCard(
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
    val taskAlways = remember(ver) { Prefs.isTaskAlwaysVisible(ctx) }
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
                title = "自动打开悬浮窗",
                description = "下次打开 Skytasker 时自动显示悬浮按钮（主页同款开关，两处同步）",
                checked = autoOpen,
                onCheckedChange = { Prefs.setAutoOpenOverlay(ctx, it) }
            )
            HorizontalDivider()

            if (lowBeta) {
                SwitchRow(
                    title = "任务常驻显示",
                    description = "开启后任务条一直显示在屏幕上；关闭时点悬浮按钮才弹出/收起（主页同款开关，两处同步）",
                    checked = taskAlways,
                    onCheckedChange = { Prefs.setTaskAlwaysVisible(ctx, it) }
                )
                HorizontalDivider()
            }

            SwitchRow(
                title = "打开 Skytasker 后自动跳转光遇",
                description = "启动后直接切到所选的《光·遇》版本；每次打开本开关都会弹窗选择版本",
                checked = autoLaunch,
                onCheckedChange = { on ->
                    if (on) showTargetDialog = true
                    else Prefs.setAutoLaunchGame(ctx, false)
                }
            )
            if (autoLaunch) {
                TextButton(onClick = { showTargetDialog = true }) {
                    Text("目标版本：${target.label}（点击修改）")
                }
            }
            HorizontalDivider()

            SwitchRow(
                title = "退出光遇后自动退出 Skytasker",
                description = if (lowBeta)
                    "检测到《光·遇》退出后，倒计时结束自动关闭悬浮窗并退出后台（需「使用情况访问」权限）"
                else
                    "检测到《光·遇》退出后，倒计时结束自动关闭悬浮窗并退出后台（需 Shizuku 授权）",
                checked = autoExit,
                onCheckedChange = { Prefs.setAutoExitAfterGame(ctx, it) }
            )
            if (autoExit) {
                Text(
                    text = "退出延迟：${delayDraft.toInt()} 秒",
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
                    title = "长按悬浮按钮发送 C 键",
                    description = "游戏内 C 键 = 打开历史消息；单击仍是 Shift。此项目前固定开启",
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
    val themeMode = remember(ver) { Prefs.themeMode(ctx) }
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
            PrefBlock("外观", "手动选择亮色 / 暗色 / 纯黑（AMOLED 暗色）")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Prefs.ThemeMode.entries.forEach { m ->
                    FilterChip(
                        selected = themeMode == m,
                        onClick = { Prefs.setThemeMode(ctx, m) },
                        label = { Text(m.label) }
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            PrefBlock("悬浮按钮外观", "下面是软件内预览，实际效果与悬浮窗一致")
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
                description = if (lowBeta) "悬浮按钮拖到屏幕左右边缘松手后收成窄条，点一下呼出"
                else "仅低门槛方案可用（当前 Shizuku 方案不可用）",
                checked = edge && lowBeta,
                enabled = lowBeta,
                onCheckedChange = { Prefs.setEdgeSnap(ctx, it) }
            )
            HorizontalDivider()

            PrefBlock(
                "悬浮按钮图标",
                "只支持本地图片。请先把图片编辑成正方形，App 会居中裁切后保存（重启仍生效），" +
                        "并缓存大 / 中 / 小 / 收起四种规格。图标建议带透明背景，避免遮挡任务文字。"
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
                    "低门槛方案只需要「悬浮窗」权限（通知、使用情况访问为可选），不依赖 Shizuku。"
                else
                    "Skytasker 只申请下面这些权限，全部用于悬浮窗、发键与退出检测。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 与 OOBE 权限引导页共用同一套清单组件（PermissionChecklist）
            PermissionChecklist(vm = vm, modifier = Modifier.fillMaxWidth())

            Spacer(Modifier.height(8.dp))
            Text(
                text = if (lowBeta)
                    "本 App 不使用任何无障碍能力；「退出光遇后自动退出」只在你主动开启后生效，用「使用情况访问」检测光遇是否在前台。"
                else
                    "本 App 不使用任何无障碍能力；退出光遇后的自动行为只在你主动开启对应开关后生效，" +
                            "Shizuku 方案下「退出光遇」用 Shizuku 检测。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
