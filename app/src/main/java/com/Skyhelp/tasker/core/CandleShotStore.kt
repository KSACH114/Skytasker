package com.Skyhelp.tasker.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * 《光·遇》截图缓存（调整遮挡区域用）。
 *
 * 用户从相册导入一张游戏截图 → 存到私有目录 filesDir/candle_cache/screenshot.png，
 * 调整页把截图当画布，直接在图上拖框定位蜡烛区域。
 */
object CandleShotStore {

    private const val TAG = "SkyUhid"
    private const val DIR = "candle_cache"
    private const val NAME = "screenshot.png"
    private const val MAX_PX = 2160

    private fun file(c: Context): File = File(File(c.filesDir, DIR).apply { mkdirs() }, NAME)

    fun hasShot(c: Context): Boolean = file(c).exists()

    /** 保存截图（失败返回 false） */
    fun save(c: Context, uri: Uri): Boolean = try {
        val bmp = decode(c, uri) ?: return false
        FileOutputStream(file(c)).use { out ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        Log.i(TAG, "[SHOT] 截图已缓存 ${bmp.width}x${bmp.height}")
        true
    } catch (t: Throwable) {
        Log.e(TAG, "[SHOT] 保存截图失败", t)
        false
    }

    fun load(c: Context): Bitmap? = try {
        val f = file(c)
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath) else null
    } catch (t: Throwable) {
        Log.w(TAG, "[SHOT] 读取截图失败: $t")
        null
    }

    fun clear(c: Context) {
        file(c).delete()
    }

    private fun decode(c: Context, uri: Uri): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        c.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null
        var sample = 1
        while (opts.outWidth / sample > MAX_PX || opts.outHeight / sample > MAX_PX) sample *= 2
        val real = BitmapFactory.Options().apply { inSampleSize = sample }
        return c.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, real)
        }
    }
}
