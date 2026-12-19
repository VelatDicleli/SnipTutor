package com.kalemleciz.overlay

import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.kalemleciz.ai.TeachingMark

class TeachingOverlay(private val service: AccessibilityService, private val wm: WindowManager) {
    private var current: View? = null

    fun clear() {
        current?.let { runCatching { wm.removeView(it) } }
        current = null
    }

    fun show(area: Rect, mark: TeachingMark) {
        clear()
        val view = object : View(service) {
            private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = 0xFFE74232.toInt()
                strokeCap = Paint.Cap.ROUND
                strokeWidth = 3f * resources.displayMetrics.density
                style = Paint.Style.STROKE
                if (mark.shape == "@highlight") {
                    color = 0x70FFD528
                    style = Paint.Style.FILL
                }
            }

            override fun onDraw(canvas: Canvas) {
                val origin = IntArray(2)
                getLocationOnScreen(origin)
                canvas.translate((area.left - origin[0]).toFloat(), (area.top - origin[1]).toFloat())
                val x = area.width() / 1000f
                val y = area.height() / 1000f
                with(mark) {
                    when (shape) {
                        "@line" -> canvas.drawLine(x1*x, y1*y, x2*x, y2*y, ink)
                        "@oval" -> canvas.drawOval(x1*x, y1*y, x2*x, y2*y, ink)
                        "@highlight" -> canvas.drawRect(x1*x, y1*y, x2*x, y2*y, ink)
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
        view.postDelayed({ if (current === view) clear() }, 3500)
    }
}
