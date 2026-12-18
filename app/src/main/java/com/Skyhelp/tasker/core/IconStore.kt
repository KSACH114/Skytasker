package com.Skyhelp.tasker.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * 自定义悬浮按钮图标存储。
 *
 * 选图后按正方形居中裁切，缓存四个规格（大 / 中 / 小 / 贴边收起），
 * 写入应用私有目录 filesDir/icon_cache/，不需要任何额外权限，也不碰外部存储。
 * 缓存文件不存在时调用方回退到默认图标。
 */
object IconStore {

    private const val TAG = "SkyUhid"
    private const val DIR = "icon_cache"

    const val SPEC_L = "l"
    const val SPEC_M = "m"
    const val SPEC_S = "s"
    const val SPEC_EDGE = "edge"

    /** 四个规格的像素边长 */
    private val OVERLAY_PX = listOf(
        SPEC_L to 288,
        SPEC_M to 228,
        SPEC_S to 168,
        SPEC_EDGE to 96
    )

    private const val DECODE_MAX_PX = 1024

    private fun dir(c: Context): File = File(c.filesDir, DIR).apply { mkdirs() }

    private fun overlayFile(c: Context, spec: String): File = File(dir(c), "overlay_$spec.png")

    /** 保存悬浮按钮图标（四个规格一起缓存）。失败返回 false */
    fun saveOverlayIcon(c: Context, uri: Uri): Boolean = try {
        val src = decodeUri(c, uri) ?: return false
        val square = centerSquare(src)
        OVERLAY_PX.forEach { (spec, px) ->
            val scaled = scaleTo(square, px)
            writePng(scaled, overlayFile(c, spec))
        }
        Prefs.setOverlayIconPath(c, dir(c).absolutePath)
        Log.i(TAG, "[ICON] 悬浮按钮图标已保存：4 个规格")
        true
    } catch (t: Throwable) {
        Log.e(TAG, "[ICON] 保存悬浮按钮图标失败", t)
        false
    }

    /** 读某个规格的悬浮按钮图标；没自定义或文件缺失返回 null（调用方用默认图） */
    fun loadOverlay(c: Context, spec: String): Bitmap? = try {
        if (Prefs.overlayIconPath(c).isEmpty()) null
        else overlayFile(c, spec).takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.absolutePath) }
    } catch (t: Throwable) {
        Log.w(TAG, "[ICON] 读取悬浮按钮图标失败: $t")
        null
    }

    fun clearOverlayIcon(c: Context) {
        OVERLAY_PX.forEach { (spec, _) -> overlayFile(c, spec).delete() }
        Prefs.setOverlayIconPath(c, "")
    }

    // ---------------------------------------------------------------- 内部

    private fun decodeUri(c: Context, uri: Uri): Bitmap? {
        // 先读尺寸做采样，避免大图 OOM
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        var sample = 1
        while (opts.outWidth / sample > DECODE_MAX_PX || opts.outHeight / sample > DECODE_MAX_PX) {
            sample *= 2
        }
        val real = BitmapFactory.Options().apply { inSampleSize = sample }
        return c.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, real)
        }
    }

    /** 居中裁成正方形 */
    private fun centerSquare(src: Bitmap): Bitmap {
        val side = minOf(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        return if (x == 0 && y == 0 && src.width == src.height) src
        else Bitmap.createBitmap(src, x, y, side, side)
    }

    private fun scaleTo(src: Bitmap, px: Int): Bitmap =
        if (src.width == px && src.height == px) src
        else Bitmap.createScaledBitmap(src, px, px, true)

    private fun writePng(bmp: Bitmap, file: File) {
        FileOutputStream(file).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }
}
