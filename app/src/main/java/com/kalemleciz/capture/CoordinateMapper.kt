package com.kalemleciz.capture

import android.graphics.Rect

/**
 * Maps raw on-screen coordinates (px) on the overlay into screenshot
 * bitmap coordinates and clamps them to the bitmap bounds.
 *
 * takeScreenshot() returns full-screen (display) resolution, so rawX/rawY
 * can be used directly; scale differences and overflows are still guarded.
 */
object CoordinateMapper {

    fun mapToBitmap(
        selection: Rect,
        viewWidth: Int,
        viewHeight: Int,
        bitmapWidth: Int,
        bitmapHeight: Int
    ): Rect? {
        if (viewWidth <= 0 || viewHeight <= 0) return null

        val scaleX = bitmapWidth.toFloat() / viewWidth
        val scaleY = bitmapHeight.toFloat() / viewHeight

        val left = (selection.left * scaleX).toInt().coerceIn(0, bitmapWidth - 1)
        val top = (selection.top * scaleY).toInt().coerceIn(0, bitmapHeight - 1)
        val right = (selection.right * scaleX).toInt().coerceIn(left + 1, bitmapWidth)
        val bottom = (selection.bottom * scaleY).toInt().coerceIn(top + 1, bitmapHeight)

        if (right - left < 2 || bottom - top < 2) return null
        return Rect(left, top, right, bottom)
    }
}
