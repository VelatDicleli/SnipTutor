package com.kalemleciz.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Live dimmed rectangle selection layer.
 * - NO frozen bitmap is drawn; the background is always the live app.
 * - S Pen preferred, touch supported; palm rejection.
 * - Compact control strip on top: [Active Subject] [OCR/Image] [Hold Context] [Close]
 */
@SuppressLint("ViewConstructor")
class DimSelectionOverlay(
    context: Context,
    initialModuleBadge: String,
    initialImageMode: Boolean,
    initialContextHold: Boolean,
    private val onSelectionComplete: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    private val onCancel: () -> Unit,
    private val onModuleCycle: () -> String,        // returns the new badge
    private val onImageModeToggled: (imageMode: Boolean) -> Unit,
    private val onContextHoldToggled: (holding: Boolean) -> Unit
) : FrameLayout(context) {

    private val selectionView = SelectionView(context)
    private var moduleBadge = initialModuleBadge
    private var imageMode = initialImageMode
    private var contextHold = initialContextHold

    private lateinit var moduleButton: TextView
    private lateinit var modeButton: TextView
    private lateinit var contextButton: TextView
    private lateinit var hintView: TextView

    init {
        addView(selectionView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(buildHint())
        addView(buildStrip())
    }

    private fun buildStrip(): View {
        val strip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = rounded(
                fill = Color.argb(226, 16, 19, 26),
                radiusDp = 22,
                strokeColor = Color.argb(70, 255, 255, 255)
            )
        }

        moduleButton = stripButton("") {
            moduleBadge = onModuleCycle()
            updateModuleButton()
        }
        modeButton = stripButton("") {
            imageMode = !imageMode
            updateModeButton()
            onImageModeToggled(imageMode)
        }
        contextButton = stripButton("") {
            contextHold = !contextHold
            updateContextButton()
            onContextHoldToggled(contextHold)
        }
        val closeButton = stripButton("Kapat") { onCancel() }
        closeButton.setTextColor(Color.rgb(255, 138, 128))
        closeButton.background = rounded(
            fill = Color.argb(72, 255, 138, 128),
            radiusDp = 15,
            strokeColor = Color.argb(82, 255, 138, 128)
        )

        strip.addView(moduleButton)
        strip.addView(modeButton)
        strip.addView(contextButton)
        strip.addView(closeButton)
        updateModuleButton()
        updateModeButton()
        updateContextButton()

        val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            topMargin = statusBarHeight() + dp(8)
        }
        strip.layoutParams = params
        strip.elevation = dp(8).toFloat()
        return strip
    }

    private fun stripButton(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 12.5f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(12), 0, dp(12), 0)
            gravity = Gravity.CENTER
            minHeight = dp(34)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(34)
            ).apply { marginStart = dp(3); marginEnd = dp(3) }
        }

    private fun updateModuleButton() {
        moduleButton.text = "Ders: $moduleBadge"
        moduleButton.setTextColor(Color.rgb(36, 26, 4))
        moduleButton.background = rounded(
            fill = Color.rgb(255, 200, 87),
            radiusDp = 15,
            strokeColor = Color.rgb(255, 200, 87)
        )
    }

    private fun updateModeButton() {
        modeButton.text = if (imageMode) "Görsel" else "OCR"
        modeButton.setTextColor(Color.rgb(7, 22, 31))
        modeButton.background = rounded(
            fill = Color.rgb(79, 195, 247),
            radiusDp = 15,
            strokeColor = Color.rgb(79, 195, 247)
        )
    }

    private fun updateContextButton() {
        contextButton.text = if (contextHold) "Bağlam tutuluyor" else "Bağlam Tut"
        if (contextHold) {
            contextButton.setTextColor(Color.rgb(255, 200, 87))
            contextButton.background = rounded(
                fill = Color.argb(46, 255, 200, 87),
                radiusDp = 15,
                strokeColor = Color.argb(150, 255, 200, 87)
            )
        } else {
            contextButton.setTextColor(Color.rgb(214, 220, 232))
            contextButton.background = rounded(
                fill = Color.argb(54, 255, 255, 255),
                radiusDp = 15,
                strokeColor = Color.argb(62, 255, 255, 255)
            )
        }
    }

    private fun buildHint(): View {
        hintView = TextView(context).apply {
            text = "Soruyu kalemle çerçevele"
            setTextColor(Color.rgb(244, 241, 232))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(11), dp(18), dp(11))
            background = rounded(
                fill = Color.argb(196, 16, 19, 26),
                radiusDp = 18,
                strokeColor = Color.argb(60, 255, 255, 255)
            )
        }
        val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        }
        hintView.layoutParams = params
        return hintView
    }

    private fun hideHint() {
        if (hintView.visibility != VISIBLE) return
        hintView.animate()
            .alpha(0f)
            .setDuration(120)
            .withEndAction { hintView.visibility = GONE }
            .start()
    }

    private fun rounded(fill: Int, radiusDp: Int, strokeColor: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fill)
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), strokeColor)
        }

    fun selectionInProgress(): Boolean = selectionView.hasActiveSelection()

    inner class SelectionView(context: Context) : View(context) {

        private val dimPaint = Paint().apply { color = Color.argb(92, 0, 0, 0) }
        private val clearPaint = Paint().apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(176, 255, 200, 87)
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 200, 87)
            style = Paint.Style.STROKE
            strokeWidth = dp(4).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private val fillPaint = Paint().apply { color = Color.argb(24, 255, 200, 87) }

        private var startX = 0f
        private var startY = 0f
        private var curX = 0f
        private var curY = 0f
        private var active = false
        private var stylusDown = false

        fun hasActiveSelection() = active

        override fun onDraw(canvas: Canvas) {
            val layer = canvas.saveLayer(0f, 0f, width.toFloat(), height.toFloat(), null)
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), dimPaint)
            if (active) {
                canvas.drawRect(normalizedRect(), clearPaint)
            }
            canvas.restoreToCount(layer)

            if (active) {
                val rect = normalizedRect()
                canvas.drawRect(rect, fillPaint)
                canvas.drawRect(rect, borderPaint)
                drawCornerTicks(canvas, rect)
            }
        }

        private fun drawCornerTicks(canvas: Canvas, rect: RectF) {
            val len = dp(18).toFloat()
            val left = rect.left
            val top = rect.top
            val right = rect.right
            val bottom = rect.bottom

            canvas.drawLine(left, top + len, left, top, cornerPaint)
            canvas.drawLine(left, top, left + len, top, cornerPaint)
            canvas.drawLine(right - len, top, right, top, cornerPaint)
            canvas.drawLine(right, top, right, top + len, cornerPaint)
            canvas.drawLine(left, bottom - len, left, bottom, cornerPaint)
            canvas.drawLine(left, bottom, left + len, bottom, cornerPaint)
            canvas.drawLine(right - len, bottom, right, bottom, cornerPaint)
            canvas.drawLine(right, bottom, right, bottom - len, cornerPaint)
        }

        private fun normalizedRect(): RectF = RectF(
            minOf(startX, curX), minOf(startY, curY),
            maxOf(startX, curX), maxOf(startY, curY)
        )

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            val tool = event.getToolType(0)

            // S Pen priority: finger input is ignored while the stylus is active
            if (stylusDown && tool == MotionEvent.TOOL_TYPE_FINGER) return true
            // palm rejection: large contact area
            if (event.touchMajor > dp(30)) return true

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    hideHint()
                    stylusDown = tool == MotionEvent.TOOL_TYPE_STYLUS
                    startX = event.x
                    startY = event.y
                    curX = event.x
                    curY = event.y
                    active = true
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (!active) return false
                    curX = event.x
                    curY = event.y
                    invalidate()
                    return true
                }
                MotionEvent.ACTION_UP -> {
                    if (!active) return false
                    active = false
                    stylusDown = false
                    val rect = normalizedRect()
                    invalidate()

                    val minSize = dp(48).toFloat()
                    if (rect.width() >= minSize && rect.height() >= minSize) {
                        onSelectionComplete(rect.left, rect.top, rect.right, rect.bottom)
                    }
                    // below minimum size: accidental touch — silently ignore (FR-04)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    active = false
                    stylusDown = false
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private fun statusBarHeight(): Int {
        val id = resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(24)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
