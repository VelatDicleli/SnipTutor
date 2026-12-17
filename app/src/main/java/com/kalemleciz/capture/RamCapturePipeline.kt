package com.kalemleciz.capture

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import java.io.ByteArrayOutputStream

/**
 * RAM-only crop pipeline: nothing is written to disk at any stage.
 * The full-screen source bitmap is recycled as soon as possible.
 */
object RamCapturePipeline {

    data class CaptureResult(
        val cropped: Bitmap,
        val cropMs: Long
    )

    /** Crops the selection from a full-screen software bitmap. The source bitmap is NOT recycled here (caller's responsibility). */
    fun crop(fullScreen: Bitmap, rect: Rect): CaptureResult {
        val start = System.nanoTime()
        val cropped = Bitmap.createBitmap(fullScreen, rect.left, rect.top, rect.width(), rect.height())
        val ms = (System.nanoTime() - start) / 1_000_000
        return CaptureResult(cropped, ms)
    }

    /** Resizes per module rules and produces JPEG bytes. */
    fun toJpeg(
        source: Bitmap,
        maxLongEdgePx: Int,
        quality: Int,
        grayscale: Boolean
    ): ByteArray {
        val scaled = scaleDown(source, maxLongEdgePx)
        val finalBitmap = if (grayscale) toGrayscale(scaled) else scaled

        val out = ByteArrayOutputStream(finalBitmap.width * finalBitmap.height / 8)
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, out)

        if (finalBitmap !== scaled) finalBitmap.recycle()
        if (scaled !== source) scaled.recycle()

        return out.toByteArray()
    }

    private fun scaleDown(source: Bitmap, maxLongEdgePx: Int): Bitmap {
        val longEdge = maxOf(source.width, source.height)
        if (longEdge <= maxLongEdgePx) return source // no upscaling
        val scale = maxLongEdgePx.toFloat() / longEdge
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun toGrayscale(source: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint()
        val matrix = ColorMatrix().apply { setSaturation(0f) }
        paint.colorFilter = ColorMatrixColorFilter(matrix)
        canvas.drawBitmap(source, 0f, 0f, paint)
        return out
    }

    /** Bitmap + byte array wipe (PRD wipe rule). */
    fun wipe(bitmap: Bitmap?, jpegBytes: ByteArray?) {
        jpegBytes?.fill(0)
        bitmap?.let { if (!it.isRecycled) it.recycle() }
    }
}
