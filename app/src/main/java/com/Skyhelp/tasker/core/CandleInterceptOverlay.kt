package com.Skyhelp.tasker.core

import android.content.Context
import android.content.res.Configuration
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

/**
 * 蜡烛守护 —— **真正的拦截层**（由 UhidService 持有）。
 *
 * 与调整页的预览层完全解耦：
 * - 只读「已保存」的区域 [Prefs.candleRect]（草稿/调整页改动不会影响这里，直到点保存）
 * - 只在 开关开启 + 已保存区域 + 横屏 + 不在调整页 时生效
 * - 由两个窗口组成：
 *   1) hit 窗口：只覆盖矩形本身，透明、吃掉矩形内触摸（拦截）
 *   2) frame 窗口（可选）：比矩形外扩一圈（NOT_TOUCHABLE），画红色边框 + 外阴影，
 *      方便肉眼判断拦截区域；**默认关闭**，由蜡烛守护页的「显示遮挡区域边框」开关控制
 *      （[Prefs.isCandleShowFrame]），切换后由 refresh() 增删 frame 窗口
 *
 * ⚠️ 窗口层级：同为 TYPE_APPLICATION_OVERLAY 的窗口按 add 先后排层，本层窗口（hit）会吃掉矩形内触摸。
 * 本层每次（重）建后 [windowGeneration] 自增，UhidService 凭它把悬浮按钮重新 add 回 WindowManager
 * 提到栈顶，保证悬浮按钮在遮挡层上方、可被点击/拖动。
 */
class CandleInterceptOverlay(private val ctx: Context) {

    companion object {
        private const val TAG = "SkyUhid"

        /** frame 窗口比矩形外扩的留白（dp），给外阴影留空间 */
        private const val PAD_DP = 28f
        /** 外阴影半径（20） */
        private const val SHADOW_RADIUS = 20f
        private const val BORDER_DP = 2f
    }

    private var wm: WindowManager? = null
    private var hitView: View? = null
    private var frameView: FrameView? = null
    private var lpHit: WindowManager.LayoutParams? = null
    private var lpFrame: WindowManager.LayoutParams? = null

    /**
     * 每成功创建一轮拦截层窗口自增。
     * 同类型（TYPE_APPLICATION_OVERLAY）窗口的层级只由 add 顺序决定，后加的在上层；
     * 拦截层窗口后建会盖住悬浮按钮并吃掉触摸 → UhidService 据此把悬浮按钮重新提到栈顶。
     */
    var windowGeneration: Int = 0
        private set

    private fun density(): Float = ctx.resources.displayMetrics.density

    /** 按当前偏好/方向/调整页状态同步拦截层 */
    fun refresh() {
        val saved = Prefs.candleRect(ctx)
        val landscape = ctx.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val want = Prefs.isCandleGuard(ctx) && saved != null && landscape &&
                !Prefs.isCandleAdjusting(ctx)
        if (!want || saved == null) {
            remove()
            return
        }
        if (!Settings.canDrawOverlays(ctx)) {
            AppLog.e("未授予悬浮窗权限：请到 设置 → 权限与隐私 开启，蜡烛守护才能生效")
            return
        }
        val w = wm ?: (ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.also { wm = it }
        ?: return
        val m = w.currentWindowMetrics
        val sw = m.bounds.width()
        val sh = m.bounds.height()
        val d = density()
        val pad = (PAD_DP * d).toInt()
        val x = (saved.l * sw).toInt().coerceIn(0, (sw - 1).coerceAtLeast(0))
        val y = (saved.t * sh).toInt().coerceIn(0, (sh - 1).coerceAtLeast(0))
        val rw = ((saved.r - saved.l) * sw).toInt().coerceIn(1, (sw - x).coerceAtLeast(1))
        val rh = ((saved.b - saved.t) * sh).toInt().coerceIn(1, (sh - y).coerceAtLeast(1))

        val showFrame = Prefs.isCandleShowFrame(ctx)
        // 首次创建，或「显示边框」开关变化 → 重建窗口（frame 窗口按需创建/移除）
        if (hitView == null || (frameView != null) != showFrame) {
            remove()
            addWindows(w, pad, d, showFrame)
        }

        lpHit?.apply {
            width = rw
            height = rh
            this.x = x
            this.y = y
            update(w, hitView)
        }
        lpFrame?.apply {
            width = rw + pad * 2
            height = rh + pad * 2
            this.x = x - pad
            this.y = y - pad
            update(w, frameView)
        }
    }

    private fun update(w: WindowManager, v: View?) {
        if (v == null) return
        try {
            w.updateViewLayout(v, if (v === hitView) lpHit else lpFrame)
        } catch (t: Throwable) {
            Log.w(TAG, "[CANDLE] updateViewLayout 异常: $t")
        }
    }

    private fun addWindows(w: WindowManager, pad: Int, d: Float, showFrame: Boolean) {
        // hit：只覆盖矩形本身，透明消费触摸
        val hit = object : View(ctx) {
            override fun onTouchEvent(event: MotionEvent): Boolean = true
        }
        val hLp = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        // frame：外扩留白、不接收触摸，只画红框 + 阴影
        val frameLp = WindowManager.LayoutParams(
            1, 1,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        try {
            w.addView(hit, hLp)
            var frame: FrameView? = null
            if (showFrame) {
                frame = FrameView(ctx, pad, d)
                w.addView(frame, frameLp)
            }
            hitView = hit
            lpHit = hLp
            frameView = frame
            lpFrame = frameLp
            windowGeneration++
            Log.i(TAG, "[CANDLE] 拦截层窗口已创建 frame=$showFrame gen=$windowGeneration")
        } catch (t: Throwable) {
            Log.e(TAG, "[CANDLE] 添加拦截层失败", t)
            AppLog.e("蜡烛守护拦截层创建失败：$t")
            remove()
        }
    }

    fun remove() {
        val w = wm ?: return
        hitView?.let { runCatching { w.removeView(it) } }
        frameView?.let { runCatching { w.removeView(it) } }
        if (hitView != null || frameView != null) Log.i(TAG, "[CANDLE] 拦截层已移除")
        hitView = null
        frameView = null
        lpHit = null
        lpFrame = null
    }

    /** 外阴影 + 红框（画在窗口留白里，不被裁剪） */
    private class FrameView(
        ctx: Context,
        private val padPx: Int,
        density: Float
    ) : View(ctx) {

        private val border = BORDER_DP * density
        private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E53935")
            style = Paint.Style.STROKE
            strokeWidth = border
            setShadowLayer(SHADOW_RADIUS * density, 0f, 0f, Color.argb(0xCC, 0, 0, 0))
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E53935")
            style = Paint.Style.STROKE
            strokeWidth = border
        }

        init {
            // setShadowLayer 需要软件渲染层
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val l = padPx + border / 2f
            val t = padPx + border / 2f
            val r = width - padPx - border / 2f
            val b = height - padPx - border / 2f
            if (r <= l || b <= t) return
            canvas.drawRect(l, t, r, b, shadowPaint)
            canvas.drawRect(l, t, r, b, borderPaint)
        }
    }
}
