package com.Skyhelp.tasker.core

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs

/**
 * 蜡烛守护 —— **调整页的预览层**（已废弃）。
 *
 * ⚠️ 「在光遇内调整」（游戏里拖动浮框摆放）已废除，调用点已清零，仅保留源码备查：
 * 现方案为在 `CandleAdjustScreen` 用「内置示意画面 / 导入截图」在软件内直接拖框。
 * - 读写的是「草稿区域」[Prefs.candleDraftRect]（没有草稿时退回已保存区域 / 编辑手柄）
 * - 窗口只覆盖预览矩形本身，矩形外触摸放行给游戏
 * - 矩形内拖动 = 移动，右下角圆点拖动 = 缩放；松手只保存到草稿，不直接生效
 * - 真正的拦截由服务里的 [CandleInterceptOverlay] 负责，它只认 [Prefs.candleRect]
 */
@Deprecated("在光遇内调整已废除；改用 CandleAdjustScreen 的软件内示意画布 / 导入截图（2026-12-18）")
class CandlePreviewOverlay(private val ctx: Context) {

    companion object {
        private const val TAG = "SkyUhid"
        private const val MIN_DP = 32
        private const val HANDLE_DP = 12
        private const val HANDLE_TOUCH_DP = 28

        /** 还没有任何区域时的编辑手柄起点（不是游戏位置猜测） */
        val EDIT_SEED = Prefs.CandleRect(0.35f, 0.35f, 0.65f, 0.65f)
    }

    private var wm: WindowManager? = null
    private var view: CandlePreviewView? = null
    private var lp: WindowManager.LayoutParams? = null
    private var showing = false

    private fun density(): Float = ctx.resources.displayMetrics.density

    private fun currentRect(): Prefs.CandleRect =
        Prefs.candleDraftRect(ctx) ?: Prefs.candleRect(ctx) ?: EDIT_SEED

    /** 显示预览浮框（进入游戏摆放时调用） */
    fun show() {
        if (showing) return
        if (!Settings.canDrawOverlays(ctx)) {
            AppLog.e("未授予悬浮窗权限：请到 设置 → 权限与隐私 开启，再回来摆放浮框")
            return
        }
        val w = ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager ?: return
        val params = WindowManager.LayoutParams(
            1,
            1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        val v = CandlePreviewView(ctx).apply {
            onDrag = { dx, dy -> dragBy(dx, dy) }
            onResize = { dw, dh -> resizeBy(dw, dh) }
            onCommit = { commitCurrent() }
        }
        try {
            w.addView(v, params)
            wm = w
            view = v
            lp = params
            showing = true
            applyRect(currentRect())
            Log.i(TAG, "[CANDLE] 预览浮框已显示 rect=${currentRect()}")
        } catch (t: Throwable) {
            Log.e(TAG, "[CANDLE] 添加预览浮框失败", t)
            AppLog.e("预览浮框创建失败：$t")
            wm = null
            view = null
            lp = null
            showing = false
        }
    }

    /** 移除预览浮框（结束摆放/离开调整页） */
    fun hide() {
        if (!showing) return
        showing = false
        val w = wm
        val v = view
        try {
            if (w != null && v != null) w.removeView(v)
            Log.i(TAG, "[CANDLE] 预览浮框已移除")
        } catch (t: Throwable) {
            Log.w(TAG, "[CANDLE] remove 预览浮框异常: $t")
        }
        view = null
        lp = null
    }

    private fun screenSize(): Pair<Int, Int> {
        val m = wm?.currentWindowMetrics ?: return 1080 to 2400
        return m.bounds.width() to m.bounds.height()
    }

    private fun applyRect(rect: Prefs.CandleRect) {
        val p = lp ?: return
        val w = wm ?: return
        val (sw, sh) = screenSize()
        val minPx = (MIN_DP * density()).toInt().coerceAtLeast(1)
        p.x = (rect.l * sw).toInt().coerceIn(0, (sw - minPx).coerceAtLeast(0))
        p.y = (rect.t * sh).toInt().coerceIn(0, (sh - minPx).coerceAtLeast(0))
        p.width = ((rect.r - rect.l) * sw).toInt().coerceIn(minPx, (sw - p.x).coerceAtLeast(minPx))
        p.height = ((rect.b - rect.t) * sh).toInt().coerceIn(minPx, (sh - p.y).coerceAtLeast(minPx))
        try {
            w.updateViewLayout(view, p)
        } catch (t: Throwable) {
            Log.w(TAG, "[CANDLE] 预览 updateViewLayout 异常: $t")
        }
    }

    private fun dragBy(dx: Int, dy: Int) {
        val p = lp ?: return
        val w = wm ?: return
        val (sw, sh) = screenSize()
        p.x = (p.x + dx).coerceIn(0, (sw - p.width).coerceAtLeast(0))
        p.y = (p.y + dy).coerceIn(0, (sh - p.height).coerceAtLeast(0))
        try {
            w.updateViewLayout(view, p)
        } catch (_: Throwable) {
        }
    }

    private fun resizeBy(dw: Int, dh: Int) {
        val p = lp ?: return
        val w = wm ?: return
        val (sw, sh) = screenSize()
        val minPx = (MIN_DP * density()).toInt().coerceAtLeast(1)
        p.width = (p.width + dw).coerceIn(minPx, (sw - p.x).coerceAtLeast(minPx))
        p.height = (p.height + dh).coerceIn(minPx, (sh - p.y).coerceAtLeast(minPx))
        try {
            w.updateViewLayout(view, p)
        } catch (_: Throwable) {
        }
    }

    /** 松手：把窗口位置/大小换算成比例，写入草稿（不写入拦截层） */
    private fun commitCurrent() {
        val p = lp ?: return
        val (sw, sh) = screenSize()
        if (sw <= 0 || sh <= 0) return
        val rc = Prefs.CandleRect(
            l = (p.x.toFloat() / sw).coerceIn(0f, 1f),
            t = (p.y.toFloat() / sh).coerceIn(0f, 1f),
            r = ((p.x + p.width).toFloat() / sw).coerceIn(0f, 1f),
            b = ((p.y + p.height).toFloat() / sh).coerceIn(0f, 1f)
        )
        Prefs.setCandleDraftRect(ctx, rc)
        Log.i(TAG, "[CANDLE] 草稿已更新 l=${rc.l} t=${rc.t} r=${rc.r} b=${rc.b}")
    }

    /** 预览浮框的视图：窗口 == 矩形；半透明 + 边框 + 右下角圆点 */
    private class CandlePreviewView(ctx: Context) : View(ctx) {

        var onDrag: ((Int, Int) -> Unit)? = null
        var onResize: ((Int, Int) -> Unit)? = null
        var onCommit: (() -> Unit)? = null

        private val density = resources.displayMetrics.density
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(0x55, 0x1D, 0x6F, 0xA8)
            style = Paint.Style.FILL
        }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D6FA8")
            style = Paint.Style.STROKE
            strokeWidth = 2f * density
        }
        private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D6FA8")
            style = Paint.Style.FILL
        }
        private val handleR = HANDLE_DP * density
        private val handleTouchR = HANDLE_TOUCH_DP * density

        private var resizing = false
        private var moved = false
        private var lastX = 0f
        private var lastY = 0f

        private fun handleCx(): Float = width - handleTouchR * 0.6f
        private fun handleCy(): Float = height - handleTouchR * 0.6f

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
            canvas.drawRect(
                strokePaint.strokeWidth / 2f, strokePaint.strokeWidth / 2f,
                width - strokePaint.strokeWidth / 2f, height - strokePaint.strokeWidth / 2f,
                strokePaint
            )
            canvas.drawCircle(handleCx(), handleCy(), handleR, handlePaint)
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    lastX = e.rawX
                    lastY = e.rawY
                    moved = false
                    resizing = abs(e.x - handleCx()) <= handleTouchR &&
                            abs(e.y - handleCy()) <= handleTouchR
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - lastX).toInt()
                    val dy = (e.rawY - lastY).toInt()
                    if (dx == 0 && dy == 0) return true
                    lastX = e.rawX
                    lastY = e.rawY
                    moved = true
                    if (resizing) onResize?.invoke(dx, dy) else onDrag?.invoke(dx, dy)
                    return true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (moved && e.actionMasked == MotionEvent.ACTION_UP) onCommit?.invoke()
                    resizing = false
                    moved = false
                    return true
                }
            }
            return true
        }
    }
}
