package com.kalemleciz.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.kalemleciz.ai.TeachingMark

class TeachingOverlay(private val service: AccessibilityService, private val wm: WindowManager) {
    private var current: View? = null

    fun clear() {
        current?.let { view ->
            view.animate().cancel()
            runCatching { wm.removeView(view) }
        }
        current = null
    }

    fun show(area: Rect, mark: TeachingMark) {
        clear()
        val density = service.resources.displayMetrics.density
        val view = object : View(service) {
            private val bounds = RectF()
            private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x36FF6E63
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = 7f * density
                style = Paint.Style.STROKE
            }
            private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xF0FF5A4E.toInt()
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                strokeWidth = 2.8f * density
                style = Paint.Style.STROKE
            }
            private val highlightFill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x52FFC857
                style = Paint.Style.FILL
            }
            private val highlightEdge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0x96FFC857.toInt()
                strokeWidth = 1.4f * density
                style = Paint.Style.STROKE
            }

            override fun onDraw(canvas: Canvas) {
                val origin = IntArray(2)
                getLocationOnScreen(origin)
                canvas.translate((area.left - origin[0]).toFloat(), (area.top - origin[1]).toFloat())
                val sx = area.width() / 1000f
                val sy = area.height() / 1000f
                with(mark) {
                    when (shape) {
                        "@line" -> {
                            canvas.drawLine(x1 * sx, y1 * sy, x2 * sx, y2 * sy, glowPaint)
                            canvas.drawLine(x1 * sx, y1 * sy, x2 * sx, y2 * sy, inkPaint)
                        }
                        "@oval" -> {
                            val pad = 3f * density
                            bounds.set(x1 * sx - pad, y1 * sy - pad, x2 * sx + pad, y2 * sy + pad)
                            canvas.drawOval(bounds, glowPaint)
                            canvas.drawOval(bounds, inkPaint)
                        }
                        "@highlight" -> {
                            val padX = 3f * density
                            val padY = 2f * density
                            bounds.set(x1 * sx - padX, y1 * sy - padY, x2 * sx + padX, y2 * sy + padY)
                            val r = (bounds.height() * 0.32f).coerceIn(4f * density, 10f * density)
                            canvas.drawRoundRect(bounds, r, r, highlightFill)
                            canvas.drawRoundRect(bounds, r, r, highlightEdge)
                        }
                    }
                }
            }
        }
        // A trusted, non-interactive window leaves pen input with the study app.
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.START }
        if (runCatching { wm.addView(view, params) }.isFailure) return
        current = view
        view.alpha = 0f
        view.animate().alpha(1f).setDuration(150).start()
        view.postDelayed({
            if (current === view) {
                view.animate().alpha(0f).setDuration(240).withEndAction {
                    if (current === view) clear()
                }.start()
            }
        }, 3300)
    }
}
