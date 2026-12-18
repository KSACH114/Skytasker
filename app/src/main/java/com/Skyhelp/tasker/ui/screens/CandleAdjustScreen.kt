package com.Skyhelp.tasker.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.CandleShotStore
import com.Skyhelp.tasker.core.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 蜡烛守护 —— 遮挡区域调整页（强制全屏 + 横屏）。
 *
 * 只有 2 个按钮：
 * 1. 「导入截图调整」——点按选图并缓存，在截图上直接拖框/缩放；
 *    **长按 = 恢复默认**（清截图 + 草稿与已保存区域重置为默认框，拦截层立刻生效）
 * 2. 「保存」——保存草稿并退出
 * 系统返回 / 预测性返回 = 保存 + 退出；手势取消则留在本页。
 *
 * 没有截图时不显示任何画面，只在中间放文字描述（默认清空 = 软件内空白调整态）。
 * 有缓存截图时进入即显示截图并直接可拖框。
 * 草稿只写 Prefs.candleDraftRect，保存/返回才写 Prefs.candleRect（拦截层只认它）。
 * 完整定稿逻辑见 docs/candle-guard-adjust.md（改前先对照，勿再恢复「在光遇内调整」等旧逻辑）。
 */
@Composable
fun CandleAdjustScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val appCtx = remember(ctx) { ctx.applicationContext }
    val activity = remember(ctx) { ctx.findActivity() }
    val scope = rememberCoroutineScope()

    var draft by remember { mutableStateOf(Prefs.candleDraftRect(ctx) ?: Prefs.candleRect(ctx) ?: DEFAULT_RECT) }
    var shot by remember { mutableStateOf(CandleShotStore.load(ctx)) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    // 强制横屏 + 全屏，离开恢复
    DisposableEffect(Unit) {
        val prevOrientation = activity?.requestedOrientation
            ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = prevOrientation
        }
    }

    // 调整页期间拦截层暂停
    DisposableEffect(Unit) {
        Prefs.setCandleAdjusting(ctx, true)
        onDispose {
            Prefs.setCandleAdjusting(ctx, false)
        }
    }

    // 回到前台时刷新草稿与截图
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                draft = Prefs.candleDraftRect(ctx) ?: Prefs.candleRect(ctx) ?: DEFAULT_RECT
                shot = CandleShotStore.load(ctx)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    /** 保存并退出（「保存」按钮与系统返回共用） */
    fun saveAndExit() {
        Prefs.setCandleRect(ctx, draft)
        AppLog.i("遮挡区域已保存")
        onBack()
    }

    /** 长按恢复默认：清截图 + 草稿/已保存区域重置为默认框（拦截层立即生效） */
    fun restoreDefault() {
        CandleShotStore.clear(appCtx)
        Prefs.clearCandleArea(ctx)
        Prefs.setCandleRect(ctx, DEFAULT_RECT)
        Prefs.setCandleDraftRect(ctx, DEFAULT_RECT)
        draft = DEFAULT_RECT
        shot = null
        AppLog.i("已恢复默认：截图已清空，遮挡区域重置为默认框")
    }

    val shotPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch(Dispatchers.IO) {
                val ok = CandleShotStore.save(appCtx, uri)
                withContext(Dispatchers.Main) {
                    if (ok) {
                        shot = CandleShotStore.load(ctx)
                        AppLog.i("已导入光遇截图并缓存")
                    } else {
                        AppLog.e("导入截图失败")
                    }
                }
            }
        }
    }

    // 系统返回 / 预测性返回：保存 + 退出；取消则留在本页
    PredictiveBackHandler(enabled = true) { progressFlow ->
        try {
            progressFlow.collect { /* 吞进度 */ }
            saveAndExit()
        } catch (_: CancellationException) {
            // 手势取消：什么都不做
        }
    }

    val bmp = shot
    val fit: Rect? = if (bmp != null) fitRect(canvasSize, bmp.width, bmp.height) else null

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { canvasSize = it }
            .then(
                if (bmp != null) Modifier.pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val b = shot ?: return@awaitEachGesture
                        val f = fitRect(canvasSize, b.width, b.height) ?: return@awaitEachGesture
                        val startRect = draft
                        val pr = rectToPx(startRect, f)
                        val tol = 28.dp.toPx()
                        val mode = when {
                            (down.position - Offset(pr.right, pr.bottom)).getDistance() <= tol -> 2
                            pr.contains(down.position) -> 1
                            else -> 0
                        }
                        if (mode == 0) return@awaitEachGesture
                        var working = startRect
                        var moved = false
                        drag(down.id) { change ->
                            change.consume()
                            val dx = (change.position.x - down.position.x) / f.width
                            val dy = (change.position.y - down.position.y) / f.height
                            if (mode == 1) {
                                val dw = startRect.r - startRect.l
                                val dh = startRect.b - startRect.t
                                val l = (startRect.l + dx).coerceIn(0f, 1f - dw)
                                val t = (startRect.t + dy).coerceIn(0f, 1f - dh)
                                working = Prefs.CandleRect(l, t, l + dw, t + dh)
                            } else {
                                val nr = (startRect.r + dx).coerceIn(startRect.l + 0.05f, 1f)
                                val nb = (startRect.b + dy).coerceIn(startRect.t + 0.05f, 1f)
                                working = Prefs.CandleRect(startRect.l, startRect.t, nr, nb)
                            }
                            moved = true
                            draft = working
                        }
                        if (moved) {
                            Prefs.setCandleDraftRect(ctx, working)
                            AppLog.i("草稿区域已更新（点「保存」或返回生效）")
                        }
                    }
                } else Modifier
            )
    ) {
        // 截图背景（Fit）；没有截图时什么都不画
        if (bmp != null) {
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "光遇截图",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        // 画布上的草稿框
        if (bmp != null && fit != null) {
            val primary = MaterialTheme.colorScheme.primary
            val pr = rectToPx(draft, fit)
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    color = primary.copy(alpha = 0.22f),
                    topLeft = Offset(pr.left, pr.top),
                    size = Size(pr.width, pr.height)
                )
                drawRect(
                    color = primary,
                    topLeft = Offset(pr.left, pr.top),
                    size = Size(pr.width, pr.height),
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(color = primary, radius = 9.dp.toPx(), center = Offset(pr.right, pr.bottom))
            }
        }

        // 中间的标题与说明（变淡）
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val faded = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            Text(
                text = "调整保护区域",
                style = MaterialTheme.typography.headlineMedium,
                color = faded,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (bmp == null)
                    "导入您的《光·遇》截图后，在截图上拖动矩形框选蜡烛区域；返回 = 保存并退出；\n 长按[导入截图调整]按钮重置"
                else
                    "拖动矩形框选蜡烛区域，右下角圆点缩放；返回 = 保存并退出 \n 长按[导入截图调整]按钮重置",
                style = MaterialTheme.typography.bodyMedium,
                color = faded,
                textAlign = TextAlign.Center
            )
        }

        // 右下角按钮：导入截图调整（长按恢复默认） / 保存
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AdjustOutlinedAction(
                text = "导入截图调整",
                onClick = {
                    shotPicker.launch(
                        PickVisualMediaRequest(
                            ActivityResultContracts.PickVisualMedia.ImageOnly
                        )
                    )
                },
                onLongClick = { restoreDefault() }
            )

            Button(onClick = { saveAndExit() }) { Text("保存") }
        }
    }
}

/**
 * 与 Material OutlinedButton 同尺寸/同外观的自定义按钮（支持长按，按住 = 重置遮挡区域）。
 *
 * 长按设计（按住「导入截图调整」触发恢复默认）：
 * - 填充：半透明底色从左往右逐渐铺满整个按钮（时长 = 系统长按阈值，LinearEasing）
 * - 变红：边框 / 文字 / 填充随进度由原色（outline / primary）过渡到 error 红，越接近触发越红
 * - 摇晃：按住期间左右抖动 + 轻微倾角，幅度随进度增大（松手立即回正）
 * - 震动：进度过 1/3、2/3 各轻震一次（CLOCK_TICK），走满触发恢复默认时来一下 LongPress
 * 松手 / 取消：填充与抖动回落，不触发重置；短按仍触发 onClick 选图。
 */
@Composable
private fun AdjustOutlinedAction(
    text: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    val shape = CircleShape
    val progress = remember { Animatable(0f) }
    val shake = remember { Animatable(0f) }
    var pressing by remember { mutableStateOf(false) }
    val holdMs = LocalViewConfiguration.current.longPressTimeoutMillis
    val view = LocalView.current
    val haptic = LocalHapticFeedback.current
    val t = progress.value

    // 长按进度：按下开始填，松开 / 取消回落（时长 = 系统长按判定阈值）
    LaunchedEffect(pressing, holdMs) {
        if (pressing) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = holdMs.toInt().coerceAtLeast(1),
                    easing = LinearEasing
                )
            )
        } else {
            progress.animateTo(targetValue = 0f, animationSpec = tween(durationMillis = 120))
        }
    }

    // 进度节点轻震：过 1/3、2/3 各 CLOCK_TICK 一次（走满由 onLongPress 的 LongPress 负责）
    LaunchedEffect(Unit) {
        var stage = 0
        snapshotFlow { progress.value }.collect { v ->
            val now = when {
                v < 0.05f -> 0
                v >= 0.66f -> 2
                v >= 0.33f -> 1
                else -> stage
            }
            if (now > stage) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            stage = now
        }
    }

    // 按住期间摇晃：左右抖动（幅度随进度变大）；松手 / 取消回到 0
    LaunchedEffect(pressing) {
        if (!pressing) {
            shake.animateTo(0f, tween(durationMillis = 90))
            return@LaunchedEffect
        }
        while (true) {
            val amp = 0.8f + 4.2f * progress.value // dp，越接近触发抖得越厉害
            shake.animateTo(amp * 0.55f, tween(durationMillis = 50, easing = LinearEasing))
            shake.animateTo(-amp * 0.55f, tween(durationMillis = 100, easing = LinearEasing))
        }
    }

    val outlineColor = lerp(MaterialTheme.colorScheme.outline, MaterialTheme.colorScheme.error, t)
    val contentColor = lerp(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.error, t)
    val fillColor = lerp(
        MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
        MaterialTheme.colorScheme.error.copy(alpha = 0.30f),
        t
    )

    Box(
        modifier = Modifier
            .graphicsLayer {
                translationX = shake.value.dp.toPx()
                rotationZ = shake.value * 0.5f
            }
            .clip(shape)
            .border(1.dp, outlineColor, shape)
            .pointerInput(onClick, onLongClick) {
                detectTapGestures(
                    onPress = {
                        pressing = true
                        tryAwaitRelease()
                        pressing = false
                    },
                    onTap = { onClick() },
                    onLongPress = {
                        if (onLongClick != null) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onLongClick()
                        }
                    }
                )
            }
            .heightIn(min = 40.dp)
            .drawBehind {
                // 进度逐渐填充整个按钮（从左往右；clip(CircleShape) 负责裁成胶囊）
                if (t > 0f) {
                    drawRect(
                        color = fillColor,
                        topLeft = Offset.Zero,
                        size = Size(size.width * t, size.height)
                    )
                }
            }
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            color = contentColor
        )
    }
}

/** 默认遮挡框（恢复默认用） */
private val DEFAULT_RECT = Prefs.CandleRect(0.35f, 0.35f, 0.65f, 0.65f)

/** 截图按 Fit 居中显示时在容器内的实际矩形 */
private fun fitRect(size: IntSize, bw: Int, bh: Int): Rect? {
    if (size.width <= 0 || size.height <= 0 || bw <= 0 || bh <= 0) return null
    val s = minOf(size.width.toFloat() / bw, size.height.toFloat() / bh)
    val w = bw * s
    val h = bh * s
    val l = (size.width - w) / 2f
    val t = (size.height - h) / 2f
    return Rect(l, t, l + w, t + h)
}

private fun rectToPx(rc: Prefs.CandleRect, fit: Rect): Rect =
    Rect(
        fit.left + rc.l * fit.width,
        fit.top + rc.t * fit.height,
        fit.left + rc.r * fit.width,
        fit.top + rc.b * fit.height
    )

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
