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
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.kalemleciz.ai.SubjectModule

/**
 * Live dimmed rectangle selection layer.
 * - NO frozen bitmap is drawn; the background is always the live app.
 * - S Pen preferred, touch supported; palm rejection.
 * - Ergonomic bottom control dock + 1-tap module picker + Back key support.
 */
@SuppressLint("ViewConstructor")
class DimSelectionOverlay(
    context: Context,
    initialModule: SubjectModule,
    initialImageMode: Boolean,
    initialContextHold: Boolean,
    private val onSelectionComplete: (left: Float, top: Float, right: Float, bottom: Float) -> Unit,
    private val onCancel: () -> Unit,
    private val onModuleSelected: (SubjectModule) -> Unit,
    private val onImageModeToggled: (imageMode: Boolean) -> Unit,
    private val onContextHoldToggled: (holding: Boolean) -> Unit
) : FrameLayout(context) {

    private val selectionView = SelectionView(context)
    private var module = initialModule
    private var imageMode = initialImageMode
    private var contextHold = initialContextHold

    private lateinit var dockContainer: LinearLayout
    private lateinit var pickerScroll: HorizontalScrollView
    private val pickerChips = mutableMapOf<SubjectModule, TextView>()
    private lateinit var moduleButton: TextView
    private lateinit var modeButton: TextView
    private lateinit var contextButton: TextView
    private lateinit var hintView: TextView

    init {
        isFocusable = true
        isFocusableInTouchMode = true
        addView(selectionView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(buildHint())
        addView(buildDock())
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK) {
            if (event.action == KeyEvent.ACTION_UP) {
                if (pickerScroll.visibility == VISIBLE) {
                    pickerScroll.visibility = GONE
                    updateModuleButton()
                } else {
                    onCancel()
                }
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    private fun buildDock(): View {
        dockContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
        }

        val pickerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(6), dp(5), dp(6), dp(5))
            background = rounded(
                fill = Color.argb(236, 16, 19, 26),
                radiusDp = 20,
                strokeColor = Color.argb(85, 255, 200, 87)
            )
        }
        SubjectModule.entries.forEach { item ->
            val chip = stripButton("${item.badge} · ${item.shortName}") {
                module = item
                onModuleSelected(item)
                pickerScroll.visibility = GONE
                updateModuleButton()
                updateModeButton()
                updatePickerSelection()
            }
            pickerChips[item] = chip
            pickerRow.addView(chip)
        }

        pickerScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            visibility = GONE
            addView(pickerRow)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }

        val strip = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(7), dp(6), dp(7), dp(6))
            background = rounded(
                fill = Color.argb(236, 16, 19, 26),
                radiusDp = 24,
                strokeColor = Color.argb(75, 255, 255, 255)
            )
        }

        moduleButton = stripButton("") {
            pickerScroll.visibility = if (pickerScroll.visibility == VISIBLE) GONE else VISIBLE
            updateModuleButton()
            updatePickerSelection()
        }
        modeButton = stripButton("") {
            if (!module.preferOcr) return@stripButton
            imageMode = !imageMode
            updateModeButton()
            onImageModeToggled(imageMode)
        }
        contextButton = stripButton("") {
            contextHold = !contextHold
            updateContextButton()
            updateHintText()
            onContextHoldToggled(contextHold)
        }
        val closeButton = stripButton("✕ Kapat") { onCancel() }
        closeButton.setTextColor(Color.rgb(255, 138, 128))
        closeButton.background = rounded(
            fill = Color.argb(64, 255, 138, 128),
            radiusDp = 16,
            strokeColor = Color.argb(90, 255, 138, 128)
        )

        strip.addView(moduleButton)
        strip.addView(modeButton)
        strip.addView(contextButton)
        strip.addView(closeButton)

        updateModuleButton()
        updateModeButton()
        updateContextButton()
        updatePickerSelection()

        dockContainer.addView(pickerScroll)
        dockContainer.addView(strip)

        val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            bottomMargin = navBarHeight() + dp(18)
            marginStart = dp(12)
            marginEnd = dp(12)
        }
        dockContainer.layoutParams = params
        dockContainer.elevation = dp(10).toFloat()
        return dockContainer
    }

    private fun stripButton(label: String, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(13), 0, dp(13), 0)
            gravity = Gravity.CENTER
            minHeight = dp(38)
            setOnClickListener { onClick() }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(38)
            ).apply { marginStart = dp(3); marginEnd = dp(3) }
        }

    private fun updatePickerSelection() {
        pickerChips.forEach { (item, view) ->
            val selected = item == module
            if (selected) {
                view.setTextColor(Color.rgb(36, 26, 4))
                view.background = rounded(
                    fill = Color.rgb(255, 200, 87),
                    radiusDp = 15,
                    strokeColor = Color.rgb(255, 200, 87)
                )
            } else {
                view.setTextColor(Color.rgb(224, 228, 236))
                view.background = rounded(
                    fill = Color.argb(40, 255, 255, 255),
                    radiusDp = 15,
                    strokeColor = Color.argb(50, 255, 255, 255)
                )
            }
        }
    }

    private fun updateModuleButton() {
        val arrow = if (::pickerScroll.isInitialized && pickerScroll.visibility == VISIBLE) "▴" else "▾"
        moduleButton.text = "${module.badge} · ${module.shortName} $arrow"
        moduleButton.setTextColor(Color.rgb(36, 26, 4))
        moduleButton.background = rounded(
            fill = Color.rgb(255, 200, 87),
            radiusDp = 16,
            strokeColor = Color.rgb(255, 200, 87)
        )
    }

    private fun updateModeButton() {
        if (module.preferOcr) {
            modeButton.isEnabled = true
            modeButton.isClickable = true
            modeButton.text = if (imageMode) "Görsel" else "OCR · Hızlı"
            modeButton.setTextColor(Color.rgb(7, 22, 31))
            modeButton.background = rounded(
                fill = Color.rgb(79, 195, 247),
                radiusDp = 16,
                strokeColor = Color.rgb(79, 195, 247)
            )
        } else {
            modeButton.isEnabled = false
            modeButton.isClickable = false
            modeButton.text = "Görsel hat"
            modeButton.setTextColor(Color.rgb(154, 163, 178))
            modeButton.background = rounded(
                fill = Color.argb(28, 255, 255, 255),
                radiusDp = 16,
                strokeColor = Color.argb(42, 255, 255, 255)
            )
        }
    }

    private fun updateContextButton() {
        contextButton.text = if (contextHold) "Bağlam açık" else "Bağlam Tut"
        if (contextHold) {
            contextButton.setTextColor(Color.rgb(255, 200, 87))
            contextButton.background = rounded(
                fill = Color.argb(56, 255, 200, 87),
                radiusDp = 16,
                strokeColor = Color.argb(170, 255, 200, 87)
            )
        } else {
            contextButton.setTextColor(Color.rgb(214, 220, 232))
            contextButton.background = rounded(
                fill = Color.argb(46, 255, 255, 255),
                radiusDp = 16,
                strokeColor = Color.argb(58, 255, 255, 255)
            )
        }
    }

    private fun buildHint(): View {
        hintView = TextView(context).apply {
            setTextColor(Color.rgb(244, 241, 232))
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(11), dp(20), dp(11))
            background = rounded(
                fill = Color.argb(206, 16, 19, 26),
                radiusDp = 18,
                strokeColor = Color.argb(65, 255, 200, 87)
            )
        }
        updateHintText()
        val params = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER
        }
        hintView.layoutParams = params
        return hintView
    }

    private fun updateHintText() {
        if (!::hintView.isInitialized) return
        hintView.text = if (contextHold) {
            "Önce okuma parçasını çerçevele"
        } else {
            "Soruyu köşeden köşeye çerçevele"
        }
    }

    private fun hideHint() {
        if (hintView.visibility != VISIBLE) return
        hintView.animate()
            .alpha(0f)
            .setDuration(120)
            .withEndAction { hintView.visibility = GONE }
            .start()
    }

    private fun setDockDimmed(dimmed: Boolean) {
        if (!::dockContainer.isInitialized) return
        if (dimmed) pickerScroll.visibility = GONE
        dockContainer.animate()
            .alpha(if (dimmed) 0.16f else 1f)
            .setDuration(100)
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
            color = Color.argb(188, 255, 200, 87)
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
                    setDockDimmed(true)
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
                    } else {
                        setDockDimmed(false)
                    }
                    // below minimum size: accidental touch — silently ignore (FR-04)
                    return true
                }
                MotionEvent.ACTION_CANCEL -> {
                    active = false
                    stylusDown = false
                    setDockDimmed(false)
                    invalidate()
                    return true
                }
            }
            return super.onTouchEvent(event)
        }
    }

    private fun navBarHeight(): Int {
        val id = resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (id > 0) resources.getDimensionPixelSize(id) else dp(48)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
