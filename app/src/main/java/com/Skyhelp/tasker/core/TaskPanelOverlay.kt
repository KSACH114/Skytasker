package com.Skyhelp.tasker.core

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.animation.PathInterpolator
import com.Skyhelp.tasker.R
import com.Skyhelp.tasker.core.tasks.DailyTask
import com.Skyhelp.tasker.core.tasks.TaskUiState

/**
 * 低门槛方案 —— 任务面板悬浮窗（L2）。
 *
 * 视觉严格照 design/task-states/REPORT.md：
 *  - 每行胶囊：高 H、全圆角 H/2、遮罩 rgba(0,0,0,0.38)，宽度随文案长度变化
 *  - 左侧圆底座 Ø0.71H、圆心 (0.5H,0.5H)，已完成黄底 #FEF7DA（K 决定全部按已完成显示）
 *  - 图标 #060607，与底座同心；文案 #FFFFFF，0.33H，左起 1.065H，右留白 0.355H
 *
 * 窗口：TYPE_APPLICATION_OVERLAY + FLAG_NOT_FOCUSABLE + FLAG_NOT_TOUCHABLE（点击穿透给游戏）。
 * 位置：固定左侧、偏上（留出左上蜡烛横栏），不可拖动；横竖屏/尺寸变化按 currentWindowMetrics 重算。
 * 动画：入场从左侧渐显渐入（逐行错峰、长缓动）；退场向左淡出；图标预渲染成位图、文字布局预计算保证 60fps 观感。
 */
class TaskPanelOverlay(private val ctx: Context) {

    companion object {
        private const val TAG = "SkyUhid"

        /** 任务条基准高度（dp）—— 装机后按观感可调 */
        private const val ROW_H_DP = 40f
        /** 行间距 ≈ 0.12H */
        private const val ROW_GAP_RATIO = 0.12f
        /** 面板距屏幕左边缘 */
        private const val LEFT_MARGIN_DP = 16f
        /** 面板顶边 = 屏高 × 此比例（留出左上蜡烛横栏） */
        private const val TOP_RATIO = 0.20f

        // 颜色（实测自设计报告）
        private const val MASK_COLOR = 0x61000000 // rgba(0,0,0,0.38) ≈ alpha 97
        private const val BASE_DONE = 0xFFFEF7DA.toInt() // 已完成 · 烛光黄
        private const val TEXT_COLOR = 0xFFFFFFFF.toInt()

        // 入场动画（iOS 感：长一点、远一点、缓出）
        private const val ENTER_MS = 560L
        private const val EXIT_MS = 240L
        private const val ROW_STAGGER = 0.13f
        private const val SLIDE_DP = 56f
    }

    private var wm: WindowManager? = null
    private var view: TaskPanelView? = null
    private var lp: WindowManager.LayoutParams? = null

    /** 逻辑可见标记（退场动画进行中也算不可见） */
    private var visible = false

    private fun density(): Float = ctx.resources.displayMetrics.density
    private fun dp(v: Float): Int = (v * density() + 0.5f).toInt()

    fun isShowing(): Boolean = visible && view != null

    /** 显示面板（若已在显示则只刷新状态；退场途中则接管重新入场） */
    fun show(state: TaskUiState) {
        if (!Settings.canDrawOverlays(ctx)) {
            Log.e(TAG, "[PANEL] canDrawOverlays=false，拒绝 addView")
            AppLog.e("未授予悬浮窗权限：请到 设置 → 权限与隐私 开启")
            return
        }
        val existing = view
        if (existing != null) {
            existing.setState(state)
            visible = true
            existing.playEnter()
            return
        }
        val w = wm ?: (ctx.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.also { wm = it }
        if (w == null) {
            Log.e(TAG, "[PANEL] getSystemService(WINDOW_SERVICE) 为 null")
            return
        }
        val v = TaskPanelView(ctx)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }

        try {
            w.addView(v, params)
            view = v
            lp = params
            visible = true
            v.setState(state)
            position(w, params)
            v.playEnter()
            Log.i(TAG, "[PANEL] addView 成功 x=${params.x} y=${params.y} flags=0x${Integer.toHexString(params.flags)}")
        } catch (t: Throwable) {
            Log.e(TAG, "[PANEL] addView 抛异常", t)
            AppLog.e("任务面板显示失败：$t")
            try { w.removeView(v) } catch (_: Throwable) {}
            view = null
            lp = null
            visible = false
        }
    }

    /** 收起（带向左淡出退场动画；动画结束再 removeView） */
    fun hide() {
        if (!visible) return
        visible = false
        val v = view ?: return
        v.playExit {
            if (!visible && view === v) removeNow()
        }
    }

    /** 立即移除（服务销毁时用，不播退场动画） */
    fun removeNow() {
        val v = view ?: return
        view = null
        lp = null
        visible = false
        try {
            wm?.removeView(v)
            Log.i(TAG, "[PANEL] removeView 成功")
        } catch (t: Throwable) {
            Log.e(TAG, "[PANEL] removeView 抛异常", t)
        }
    }

    fun updateState(state: TaskUiState) {
        view?.setState(state)
    }

    /** 屏幕尺寸/方向变化：重新计算固定位置 */
    fun refreshLayout() {
        val w = wm ?: return
        val p = lp ?: return
        if (view == null) return
        position(w, p)
    }

    /** 位置：左边缘 + 左侧偏上（按当前窗口尺寸） */
    private fun position(w: WindowManager, p: WindowManager.LayoutParams) {
        val m = try {
            w.currentWindowMetrics
        } catch (t: Throwable) {
            return
        }
        val sw = m.bounds.width()
        val sh = m.bounds.height()
        if (sw <= 0 || sh <= 0) return
        p.x = dp(LEFT_MARGIN_DP)
        p.y = (sh * TOP_RATIO).toInt()
        try {
            view?.let { w.updateViewLayout(it, p) }
        } catch (t: Throwable) {
            Log.w(TAG, "[PANEL] updateViewLayout 失败: $t")
        }
    }

    // ================================================================
    // 自绘任务面板
    // ================================================================

    private data class RowItem(
        val title: String,
        val iconRes: Int? // null = 状态行（加载中/无任务/失败），不画图标底座
    )

    /** 预计算后的绘制行，避免 onDraw 里反复 measure/分配字符串 */
    private data class RenderRow(
        val title: String,
        val iconBmp: Bitmap?,
        val rowW: Float,
        val textX: Float
    )

    private inner class TaskPanelView(context: Context) : View(context) {

        private val density = resources.displayMetrics.density
        private val rowH = ROW_H_DP * density
        private val gap = ROW_H_DP * ROW_GAP_RATIO * density
        private val corner = rowH / 2f
        private val baseRadius = rowH * 0.355f
        private val iconSize = (rowH * 0.71f).toInt().coerceAtLeast(1)

        private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MASK_COLOR
            style = Paint.Style.FILL
        }
        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BASE_DONE
            style = Paint.Style.FILL
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_COLOR
            textSize = rowH * 0.33f
            typeface = Typeface.SANS_SERIF
        }
        private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val rect = RectF()
        private val fontMetrics = textPaint.fontMetrics

        // 图标预渲染成位图（比每帧 draw VectorDrawable 轻）
        private val bmpCompass: Bitmap? = renderIcon(context.getDrawable(R.drawable.ic_task_compass))
        private val bmpSparkle: Bitmap? = renderIcon(context.getDrawable(R.drawable.ic_task_sparkle))
        private val bmpInteract: Bitmap? = renderIcon(context.getDrawable(R.drawable.ic_task_interact))

        private var rows: List<RowItem> = emptyList()
        private var renderRows: List<RenderRow> = emptyList()
        private var lastViewW = -1f

        /** 入场进度：0 = 全部隐藏，1 = 全部到位（退场时反向） */
        private var appear = 1f
        private var anim: ValueAnimator? = null

        private fun renderIcon(d: Drawable?): Bitmap? {
            if (d == null) return null
            return try {
                val bmp = Bitmap.createBitmap(iconSize, iconSize, Bitmap.Config.ARGB_8888)
                val c = Canvas(bmp)
                d.setBounds(0, 0, iconSize, iconSize)
                d.draw(c)
                bmp
            } catch (t: Throwable) {
                null
            }
        }

        init {
            isClickable = false
            isFocusable = false
        }

        fun setState(state: TaskUiState) {
            val newRows: List<RowItem> = when (state) {
                is TaskUiState.Loading -> listOf(RowItem("加载中…", null))
                is TaskUiState.Empty -> listOf(RowItem("今日任务暂未更新", null))
                is TaskUiState.Error -> listOf(RowItem(state.message, null))
                is TaskUiState.Ready -> state.day.tasks.map { t -> RowItem(t.title, iconResOf(t)) }
            }
            if (newRows != rows) {
                rows = newRows
                requestLayout()
                invalidate()
            }
        }

        private fun iconResOf(t: DailyTask): Int = when (t.iconKey) {
            DailyTask.ICON_SPARKLE -> R.drawable.ic_task_sparkle
            DailyTask.ICON_INTERACT -> R.drawable.ic_task_interact
            else -> R.drawable.ic_task_compass
        }

        private fun bitmapOf(res: Int?): Bitmap? = when (res) {
            null -> null
            R.drawable.ic_task_sparkle -> bmpSparkle
            R.drawable.ic_task_interact -> bmpInteract
            else -> bmpCompass
        }

        /** 入场：从左侧渐显渐入，逐行错峰，长缓出 */
        fun playEnter() {
            anim?.cancel()
            if (rows.isEmpty()) {
                appear = 1f
                invalidate()
                return
            }
            appear = 0f
            invalidate()
            anim = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = ENTER_MS
                // iOS 风缓出：起步快、尾巴长
                interpolator = PathInterpolator(0.22f, 1f, 0.36f, 1f)
                addUpdateListener {
                    appear = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        /** 退场：向左淡出（与入场同一套逐行错峰，连贯收拢） */
        fun playExit(onEnd: () -> Unit) {
            anim?.cancel()
            if (appear <= 0.001f) {
                onEnd()
                return
            }
            anim = ValueAnimator.ofFloat(appear, 0f).apply {
                duration = EXIT_MS
                interpolator = PathInterpolator(0.4f, 0f, 1f, 1f)
                addUpdateListener {
                    appear = it.animatedValue as Float
                    invalidate()
                }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        onEnd()
                    }
                })
                start()
            }
        }

        private fun naturalRowWidth(row: RowItem): Float {
            val textW = textPaint.measureText(row.title)
            return if (row.iconRes != null) {
                rowH * 1.065f + textW + rowH * 0.355f
            } else {
                rowH * 0.5f + textW + rowH * 0.5f
            }
        }

        private fun screenWidthPx(): Int = try {
            wm?.currentWindowMetrics?.bounds?.width() ?: resources.displayMetrics.widthPixels
        } catch (t: Throwable) {
            resources.displayMetrics.widthPixels
        }

        /** 窗口最大可用宽度：屏宽 - 左右边距（不再压到 62%，长任务也完整显示） */
        private fun maxWindowWidth(): Float =
            (screenWidthPx() - LEFT_MARGIN_DP * 2f * density).coerceAtLeast(rowH * 4f)

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val desiredW = if (rows.isEmpty()) 1 else {
                var max = 0f
                rows.forEach { max = maxOf(max, naturalRowWidth(it)) }
                minOf(max, maxWindowWidth()).toInt().coerceAtLeast(1)
            }
            val desiredH = if (rows.isEmpty()) 1 else {
                (rows.size * rowH + (rows.size - 1) * gap + 0.5f).toInt().coerceAtLeast(1)
            }
            val w = resolveSize(desiredW, widthMeasureSpec)
            val h = resolveSize(desiredH, heightMeasureSpec)
            setMeasuredDimension(w, h)
            rebuildRenderRows(w.toFloat())
        }

        /** 按实际 View 宽度预计算每行宽度/文案/图标引用 */
        private fun rebuildRenderRows(viewW: Float) {
            if (rows.isEmpty()) {
                renderRows = emptyList()
                lastViewW = viewW
                return
            }
            lastViewW = viewW
            val out = ArrayList<RenderRow>(rows.size)
            rows.forEach { row ->
                val natural = naturalRowWidth(row)
                val w = minOf(natural, viewW)
                val textX = if (row.iconRes != null) rowH * 1.065f else rowH * 0.5f
                val rightPad = if (row.iconRes != null) rowH * 0.355f else rowH * 0.5f
                val maxTextW = (w - textX - rightPad).coerceAtLeast(1f)
                val title = ellipsize(row.title, maxTextW)
                out.add(RenderRow(title, bitmapOf(row.iconRes), w, textX))
            }
            renderRows = out
        }

        private fun ellipsize(text: String, maxWidth: Float): String {
            if (textPaint.measureText(text) <= maxWidth) return text
            val ellipsis = "…"
            var end = text.length
            while (end > 0 && textPaint.measureText(text.substring(0, end) + ellipsis) > maxWidth) {
                end--
            }
            return if (end <= 0) ellipsis else text.substring(0, end) + ellipsis
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
            super.onSizeChanged(w, h, oldw, oldh)
            if (w.toFloat() != lastViewW) rebuildRenderRows(w.toFloat())
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val n = renderRows.size
            if (n == 0) return

            val span = 1f + ROW_STAGGER * (n - 1)
            val slidePx = SLIDE_DP * density

            for (i in 0 until n) {
                val row = renderRows[i]
                val localT = ((appear * span) - i * ROW_STAGGER).coerceIn(0f, 1f)
                if (localT <= 0f) continue

                val translateX = -(1f - localT) * slidePx
                val top = i * (rowH + gap)

                val save = canvas.save()
                canvas.translate(translateX, 0f)

                // ① 遮罩层：全圆角胶囊（宽度跟随文字长度）
                rect.set(0f, top, row.rowW, top + rowH)
                maskPaint.alpha = (0x61 * localT).toInt().coerceIn(0, 255)
                canvas.drawRoundRect(rect, corner, corner, maskPaint)

                // ② 图标底座 + ③ 图标层（仅任务行）
                val bmp = row.iconBmp
                if (bmp != null) {
                    basePaint.alpha = (255 * localT).toInt().coerceIn(0, 255)
                    canvas.drawCircle(rowH * 0.5f, top + rowH * 0.5f, baseRadius, basePaint)

                    bitmapPaint.alpha = (255 * localT).toInt().coerceIn(0, 255)
                    val left = ((rowH * 0.5f) - iconSize / 2f).toInt()
                    val itTop = (top + rowH * 0.5f - iconSize / 2f).toInt()
                    canvas.drawBitmap(bmp, left.toFloat(), itTop.toFloat(), bitmapPaint)
                }

                // 文案（白色，垂直居中）
                textPaint.alpha = (255 * localT).toInt().coerceIn(0, 255)
                val baseline = top + rowH / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f
                canvas.drawText(row.title, row.textX, baseline, textPaint)

                canvas.restoreToCount(save)
            }
        }
    }
}
