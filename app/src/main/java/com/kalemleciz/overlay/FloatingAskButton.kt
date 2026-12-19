package com.kalemleciz.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.TypedValue
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.abs
import kotlin.math.min

/**
 * Edge-snapping draggable "Ask" button + subject badge.
 * Tap → selection mode; drag → reposition; drag & drop onto X → hide.
 */
@SuppressLint("ViewConstructor")
class FloatingAskButton(
    context: Context,
    private val onTap: () -> Unit,
    private val onDragStateChanged: (dragging: Boolean) -> Unit,
    private val onDrop: (rawX: Float, rawY: Float) -> Boolean, // true = dropped on the X target
    private val onBadgeTap: () -> Unit
) : View(context) {

    var badgeText: String = "G"
        set(value) {
            field = value
            updateContentDescription()
            invalidate()
        }

    var buttonAlphaValue: Float = 0.85f
        set(value) {
            field = value
            alpha = value
        }

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(34, 255, 200, 87)
        style = Paint.Style.FILL
    }
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(23, 27, 38)
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(138, 255, 200, 87)
        style = Paint.Style.STROKE
    }
    private val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 200, 87)
        style = Paint.Style.FILL
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 200, 87)
        style = Paint.Style.FILL
    }
    private val badgeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(16, 19, 26)
        style = Paint.Style.STROKE
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(244, 241, 232)
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(36, 26, 4)
        textAlign = Paint.Align.CENTER
        typeface = android.graphics.Typeface.DEFAULT_BOLD
    }
    private val rect = RectF()

    private var downRawX = 0f
    private var downRawY = 0f
    private var downTime = 0L
    private var dragging = false
    private var pressed = false
    private var downOnBadge = false
    private var startX = 0
    private var startY = 0
    private var dockedRight = false
    private var yFraction = 0.33f
    private var layoutParams: WindowManager.LayoutParams? = null

    init {
        isFocusable = true
        updateContentDescription()
    }

    private fun updateContentDescription() {
        contentDescription = "Sor butonu, çözüm modu $badgeText. Dokununca soru seçimi başlar. Rozete dokununca mod değişir. Sürükleyip alttaki çarpıya bırakınca gizlenir."
    }

    fun attachLayoutParams(params: WindowManager.LayoutParams) {
        layoutParams = params
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dp(56)
        setMeasuredDimension(size, size + dp(18))
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val buttonSize = min(w, dp(56).toFloat())
        val cx = w / 2f
        val cy = buttonSize / 2f
        val radius = buttonSize / 2f - dp(2)
        val scale = if (pressed) 0.94f else 1f

        canvas.save()
        canvas.scale(scale, scale, cx, cy)

        canvas.drawCircle(cx, cy, radius + dp(2), haloPaint)
        canvas.drawCircle(cx, cy, radius, bgPaint)
        ringPaint.strokeWidth = dp(1).toFloat()
        canvas.drawCircle(cx, cy, radius - dp(1), ringPaint)

        textPaint.textSize = buttonSize * 0.25f
        val textY = cy - (textPaint.descent() + textPaint.ascent()) / 2f - dp(1)
        canvas.drawText("Sor", cx, textY, textPaint)

        val underlineW = dp(15).toFloat()
        val underlineY = cy + dp(15)
        rect.set(cx - underlineW / 2f, underlineY, cx + underlineW / 2f, underlineY + dp(3))
        canvas.drawRoundRect(rect, dp(2).toFloat(), dp(2).toFloat(), underlinePaint)

        val badgeR = dp(10).toFloat()
        val bx = badgeCenterX(cx, buttonSize)
        val by = badgeCenterY(cy, buttonSize)
        canvas.drawCircle(bx, by, badgeR, badgePaint)
        badgeRingPaint.strokeWidth = dp(2).toFloat()
        canvas.drawCircle(bx, by, badgeR, badgeRingPaint)
        badgeTextPaint.textSize = badgeR * 1.12f
        val badgeY = by - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
        canvas.drawText(badgeText, bx, badgeY, badgeTextPaint)

        canvas.restore()
    }

    private fun badgeCenterX(cx: Float, buttonSize: Float): Float =
        cx + buttonSize / 2f - dp(12)

    private fun badgeCenterY(cy: Float, buttonSize: Float): Float =
        cy - buttonSize / 2f + dp(12)

    /** Touch-on-badge hit test (before drag). */
    private fun isOnBadge(x: Float, y: Float): Boolean {
        val buttonSize = dp(56).toFloat()
        val cx = width / 2f
        val cy = buttonSize / 2f
        val bx = badgeCenterX(cx, buttonSize)
        val by = badgeCenterY(cy, buttonSize)
        val dx = x - bx
        val dy = y - by
        return dx * dx + dy * dy < dp(19) * dp(19)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                downTime = event.eventTime
                dragging = false
                downOnBadge = isOnBadge(event.x, event.y)
                pressed = true
                invalidate()
                val params = layoutParams
                if (params != null) {
                    startX = params.x
                    startY = params.y
                }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && (abs(dx) > dp(8) || abs(dy) > dp(8))) {
                    dragging = true
                    onDragStateChanged(true)
                }
                if (dragging) {
                    val params = layoutParams ?: return true
                    val dm = resources.displayMetrics
                    val w = width.takeIf { it > 0 } ?: dp(56)
                    val h = height.takeIf { it > 0 } ?: dp(74)
                    params.x = (startX + dx.toInt()).coerceIn(0, (dm.widthPixels - w).coerceAtLeast(0))
                    params.y = (startY + dy.toInt()).coerceIn(dp(28), (dm.heightPixels - h - dp(48)).coerceAtLeast(dp(28)))
                    (context.getSystemService(Context.WINDOW_SERVICE) as WindowManager)
                        .updateViewLayout(this, params)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                pressed = false
                invalidate()
                if (dragging) {
                    onDragStateChanged(false)
                    val droppedOnHide = onDrop(event.rawX, event.rawY)
                    dragging = false
                    if (!droppedOnHide) snapToEdge()
                } else {
                    val dt = event.eventTime - downTime
                    if (dt < 400) {
                        performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                        if (downOnBadge) onBadgeTap() else onTap()
                    }
                }
                downOnBadge = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = false
                if (dragging) onDragStateChanged(false)
                dragging = false
                downOnBadge = false
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    /** Snap to the nearest edge (snap-to-edge). */
    fun snapToEdge(preserveSide: Boolean = false) {
        val params = layoutParams ?: return
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val dm = resources.displayMetrics
        val displayWidth = dm.widthPixels
        val displayHeight = dm.heightPixels
        val w = width.takeIf { it > 0 } ?: dp(56)
        val h = height.takeIf { it > 0 } ?: dp(74)
        val minY = dp(32)
        val maxY = (displayHeight - h - dp(56)).coerceAtLeast(minY)
        if (!preserveSide) {
            val centerX = params.x + w / 2
            dockedRight = centerX >= displayWidth / 2
            params.y = params.y.coerceIn(minY, maxY)
            if (displayHeight > 0) yFraction = (params.y.toFloat() / displayHeight).coerceIn(0.05f, 0.85f)
        } else {
            params.y = (displayHeight * yFraction).toInt().coerceIn(minY, maxY)
        }
        params.x = if (!dockedRight) dp(4) else displayWidth - w - dp(4)
        runCatching { wm.updateViewLayout(this, params) }
    }

    protected fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun dp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value, resources.displayMetrics)
}
