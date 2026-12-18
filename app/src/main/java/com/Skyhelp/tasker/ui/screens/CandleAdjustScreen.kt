package com.Skyhelp.tasker.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import androidx.activity.compose.PredictiveBackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.Skyhelp.tasker.core.AppLog
import com.Skyhelp.tasker.core.CandlePreviewOverlay
import com.Skyhelp.tasker.core.CandleShotStore
import com.Skyhelp.tasker.core.Prefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 蜡烛守护 —— 遮挡区域调整页（强制全屏 + 横屏）。
 *
 * 预览层（本页）与拦截层（服务里的 CandleInterceptOverlay）解耦：
 * - 本页所有改动只写「草稿区域」Prefs.candleDraftRect，点「保存」才提交到 Prefs.candleRect
 * - 拦截层只认 Prefs.candleRect；且本页打开期间拦截层暂停（Prefs.candleAdjusting）
 *
 * 两种定位方式：
 * 1. 导入《光·遇》截图（缓存到应用私有目录）→ 以截图为画布直接拖动/缩放矩形
 * 2. 点「开始摆放」在游戏里用可拖动浮框摆（松手写草稿）
 */
@Composable
fun CandleAdjustScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ctx = LocalContext.current
    val appCtx = remember(ctx) { ctx.applicationContext }
    val activity = remember(ctx) { ctx.findActivity() }
    val previewOverlay = remember { CandlePreviewOverlay(appCtx) }
    val scope = rememberCoroutineScope()

    var placing by remember { mutableStateOf(false) }
    // 草稿：进入时取 草稿 > 已保存；拖动时只改本地，松手写草稿
    var draft by remember { mutableStateOf(Prefs.candleDraftRect(ctx) ?: Prefs.candleRect(ctx)) }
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

    // 离开页面：结束摆放 + 移除预览浮框
    DisposableEffect(Unit) {
        onDispose { previewOverlay.hide() }
    }

    // 从游戏回来时刷新草稿与截图
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                draft = Prefs.candleDraftRect(ctx) ?: Prefs.candleRect(ctx)
                shot = CandleShotStore.load(ctx)
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    // 游戏内浮框显隐
    LaunchedEffect(placing) {
        if (placing) previewOverlay.show() else previewOverlay.hide()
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

    fun stopPlacing() {
        if (placing) {
            placing = false
            previewOverlay.hide()
            AppLog.i("遮挡区域摆放结束")
        }
    }

    // 调整页内层返回：优先级高于外层导航栈（最后组合的 enabled handler 生效）
    PredictiveBackHandler(enabled = true) { progressFlow ->
        try {
            progressFlow.collect { /* 吞掉进度，本页不做位移预览 */ }
            // 手势完成：先结束摆放再返回
            stopPlacing()
            onBack()
        } catch (_: CancellationException) {
            // 手势取消：留在本页，摆放状态保持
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
                        val startRect = draft ?: CandlePreviewOverlay.EDIT_SEED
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
                            AppLog.i("草稿区域已更新（记得点「保存」生效）")
                        }
                    }
                } else Modifier
            )
    ) {
        // 背景截图（Fit）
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
            val rc = draft ?: CandlePreviewOverlay.EDIT_SEED
            val primary = MaterialTheme.colorScheme.primary
            val pr = rectToPx(rc, fit)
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
                text = "调整遮挡区域",
                style = MaterialTheme.typography.headlineMedium,
                color = faded,
                textAlign = TextAlign.Center
            )
            Text(
                text = when {
                    placing -> "摆放中：切到游戏拖动浮框，松手存草稿，回来点「结束摆放」"
                    bmp != null -> "在截图上拖动矩形框选蜡烛区域，点「保存」生效"
                    else -> "导入光遇截图框选，或点「开始摆放」进游戏定位"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = faded,
                textAlign = TextAlign.Center
            )
        }

        // 底部一行按钮（横屏高度有限，不再竖着叠 5 个）
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(onClick = {
                shotPicker.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            }) { Text("导入截图") }

            Button(
                onClick = {
                    if (placing) {
                        stopPlacing()
                    } else {
                        draft?.let { Prefs.setCandleDraftRect(ctx, it) }
                        placing = true
                        AppLog.i("进入摆放：把浮框拖到游戏里的蜡烛图标上")
                    }
                }
            ) { Text(if (placing) "结束摆放" else "开始摆放") }

            OutlinedButton(
                onClick = {
                    val rc = draft
                    if (rc == null) {
                        AppLog.e("还没有可保存的区域：先拖动截图上的矩形或用浮框摆放")
                    } else {
                        Prefs.setCandleRect(ctx, rc)
                        AppLog.i("遮挡区域已保存")
                    }
                },
                enabled = draft != null
            ) { Text("保存") }

            TextButton(onClick = {
                stopPlacing()
                CandleShotStore.clear(appCtx)
                Prefs.clearCandleArea(ctx)
                draft = null
                shot = null
                AppLog.i("已恢复默认：截图缓存与遮挡区域已清除")
            }) { Text("恢复默认") }

            TextButton(onClick = {
                stopPlacing()
                onBack()
            }) { Text("返回") }
        }
    }
}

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
