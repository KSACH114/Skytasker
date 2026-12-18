package com.Skyhelp.tasker.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import kotlin.math.min

/**
 * 悬浮按钮视图：透明插画图标 + 贴合图案轮廓的柔和投影。
 *
 * 为什么不用 ImageView + elevation：图标是带透明通道的水彩插画、没有背景，
 * 系统 elevation 阴影需要不透明轮廓（background / outlineProvider），拿不到图案轮廓。
 * 这里改为先把图标缩小成 alpha 蒙版 → 多次盒式模糊 → 生成一张纯黑阴影位图，
 * 绘制时按图标同样的外扩比例垫在下面（加上轻微下移），阴影只出现在非透明像素周围。
 *
 * 图标按包围盒等比居中绘制；窗口四周按 [ICON_INSET_FRAC] 内缩，给阴影留出显示空间（阴影不会被窗口裁掉）。
 */
class OverlayIconView(ctx: Context) : View(ctx) {

    private companion object {
        /** 阴影蒙版采样宽度（越小越糊、越大越精细） */
        const val SHADOW_SAMPLES = 64
        /** 阴影四周额外留白占采样宽度的比例（给模糊溢出留空间） */
        const val SHADOW_PAD_FRAC = 0.10f
        /** 图标相对按钮窗口的内缩比例（给阴影留出可见空间） */
        const val ICON_INSET_FRAC = 0.075f
        /** 阴影下移（dp） */
        const val SHADOW_DY_DP = 1.5f
        /** 阴影不透明度 */
        const val SHADOW_ALPHA = 0.5f
        /** 盒式模糊半径（采样像素）与遍数 */
        const val SHADOW_BLUR_R = 3
        const val SHADOW_BLUR_PASSES = 3
    }

    private var icon: Bitmap? = null
    private var shadow: Bitmap? = null
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shadowPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dstIcon = RectF()
    private val dstShadow = RectF()

    /** 设置图标（透明插画）；同时生成对应的阴影蒙版 */
    fun setIcon(bmp: Bitmap?) {
        icon = bmp
        shadow = bmp?.let { runCatching { buildShadow(it) }.getOrNull() }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bmp = icon ?: return
        if (width <= 0 || height <= 0 || bmp.width <= 0 || bmp.height <= 0) return
        val inset = min(width, height) * ICON_INSET_FRAC
        val scale = min(
            (width - inset * 2) / bmp.width,
            (height - inset * 2) / bmp.height
        )
        val dw = bmp.width * scale
        val dh = bmp.height * scale
        val l = (width - dw) / 2f
        val t = (height - dh) / 2f
        dstIcon.set(l, t, l + dw, t + dh)

        shadow?.let { s ->
            val pad = dw * SHADOW_PAD_FRAC
            val dy = SHADOW_DY_DP * resources.displayMetrics.density
            dstShadow.set(l - pad, t - pad + dy, l + dw + pad, t + dh + pad + dy)
            canvas.drawBitmap(s, null, dstShadow, shadowPaint)
        }
        canvas.drawBitmap(bmp, null, dstIcon, iconPaint)
    }

    /** 把图标 alpha 蒙版缩小 → 三遍盒式模糊 → 黑色阴影位图（带留白） */
    private fun buildShadow(src: Bitmap): Bitmap? {
        val sw = SHADOW_SAMPLES
        val sh = (sw * src.height / src.width).coerceAtLeast(1)
        val pad = (sw * SHADOW_PAD_FRAC).toInt().coerceAtLeast(1)
        val w = sw + pad * 2
        val h = sh + pad * 2

        val scaled = Bitmap.createScaledBitmap(src, sw, sh, true)
        val work = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(work).drawBitmap(
            scaled,
            null,
            RectF(pad.toFloat(), pad.toFloat(), (pad + sw).toFloat(), (pad + sh).toFloat()),
            Paint(Paint.FILTER_BITMAP_FLAG)
        )
        val pixels = IntArray(w * h)
        work.getPixels(pixels, 0, w, 0, 0, w, h)
        var buf = FloatArray(w * h) { (pixels[it] ushr 24) / 255f }
        repeat(SHADOW_BLUR_PASSES) { buf = boxBlur(buf, w, h, SHADOW_BLUR_R) }

        val out = IntArray(w * h) { i ->
            val a = (buf[i] * SHADOW_ALPHA * 255f).toInt().coerceIn(0, 255)
            a shl 24 // 纯黑（RGB=0），alpha 为模糊后的蒙版
        }
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(out, 0, w, 0, 0, w, h)
        if (scaled !== src) scaled.recycle()
        work.recycle()
        return bitmap
    }

    /** 可分离盒式模糊（先横后纵，边缘取最近值） */
    private fun boxBlur(src: FloatArray, w: Int, h: Int, r: Int): FloatArray {
        val tmp = FloatArray(w * h)
        val dst = FloatArray(w * h)
        val win = (2 * r + 1).toFloat()
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (i in -r..r) sum += src[row + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                tmp[row + x] = sum / win
                sum += src[row + (x + r + 1).coerceIn(0, w - 1)] -
                        src[row + (x - r).coerceIn(0, w - 1)]
            }
        }
        for (x in 0 until w) {
            var sum = 0f
            for (i in -r..r) sum += tmp[i.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                dst[y * w + x] = sum / win
                sum += tmp[(y + r + 1).coerceIn(0, h - 1) * w + x] -
                        tmp[(y - r).coerceIn(0, h - 1) * w + x]
            }
        }
        return dst
    }
}
