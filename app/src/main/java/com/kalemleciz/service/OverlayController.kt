package com.kalemleciz.service

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Choreographer
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.compose.ui.platform.ComposeView
import com.kalemleciz.ai.AiProvider
import com.kalemleciz.ai.AiRequest
import com.kalemleciz.ai.CancelableRequest
import com.kalemleciz.ai.ClaudeProvider
import com.kalemleciz.ai.GeminiProvider
import com.kalemleciz.ai.QuestionPayload
import com.kalemleciz.ai.SubjectModule
import com.kalemleciz.ai.StudyTopic
import com.kalemleciz.ai.TeachingMark
import com.kalemleciz.capture.CoordinateMapper
import com.kalemleciz.capture.OnDeviceOcrEngine
import com.kalemleciz.capture.RamCapturePipeline
import com.kalemleciz.overlay.AnswerCardState
import com.kalemleciz.overlay.AnswerFloatingCardContent
import com.kalemleciz.overlay.CardActions
import com.kalemleciz.overlay.CardLine
import com.kalemleciz.overlay.DimSelectionOverlay
import com.kalemleciz.overlay.FloatingAskButton
import com.kalemleciz.overlay.OverlayLifecycleOwner
import com.kalemleciz.overlay.TeachingOverlay
import com.kalemleciz.settings.AppPreferences
import com.kalemleciz.settings.SecureKeyStore
import com.kalemleciz.settings.SettingsActivity
import com.kalemleciz.tts.EdgeTtsEngine
import com.kalemleciz.tts.GeminiTtsEngine
import com.kalemleciz.tts.TtsEngine
import com.kalemleciz.tts.TtsLineFilter
import com.kalemleciz.tts.WarmTtsEngine
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Orchestrates all overlay components and the request pipeline.
 * Bound to the StudyAccessibilityService lifecycle.
 */
@SuppressLint("StaticFieldLeak")
class OverlayController(
    private val service: StudyAccessibilityService
) : CardActions {

    enum class State {
        IDLE_HIDDEN, IDLE_BUTTON, SELECTING, CAPTURING, STREAMING, DONE, FOLLOW_UP_STREAMING, DISMISSED
    }

    @Volatile var state = State.IDLE_HIDDEN
        private set

    private val wm = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val teachingOverlay = TeachingOverlay(service, wm)
    private var selection: Rect? = null
    private var selectionBounds: Rect? = null
    private var studyPackage: String? = null
    private var selectionPackage: String? = null
    private var wordMarks = emptyMap<String, TeachingMark>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private val prefs = AppPreferences(service)
    private val keyStore = SecureKeyStore(service)
    private var tts: TtsEngine = WarmTtsEngine(service)
    private var ttsEngineKind = AppPreferences.TTS_DEVICE

    /** Switches the TTS engine if the setting changed. */
    private fun ensureTtsEngine() {
        val wanted = settings.ttsEngine
        if (wanted == ttsEngineKind) return
        tts.shutdown()
        tts = when (wanted) {
            AppPreferences.TTS_GEMINI -> GeminiTtsEngine(
                context = service,
                apiKeyProvider = { keyStore.getApiKey(AppPreferences.PROVIDER_GEMINI).orEmpty() }
            )
            AppPreferences.TTS_EDGE -> EdgeTtsEngine(service)
            else -> WarmTtsEngine(service)
        }
        ttsEngineKind = wanted
        tts.setMuted(!settings.ttsAutoRead)
        if (userWantsButton) tts.warmUp()
    }
    private val ocrEngine = OnDeviceOcrEngine()

    private val providers: Map<String, AiProvider> = mapOf(
        AppPreferences.PROVIDER_GEMINI to GeminiProvider(),
        AppPreferences.PROVIDER_CLAUDE to ClaudeProvider()
    )

    // Overlay views
    private var askButton: FloatingAskButton? = null
    private var askButtonParams: WindowManager.LayoutParams? = null
    private var badgePickerView: View? = null
    private var hideTarget: View? = null
    private var dimOverlay: DimSelectionOverlay? = null
    private var cardView: View? = null
    private var cardParams: WindowManager.LayoutParams? = null
    private var cardLifecycleOwner: OverlayLifecycleOwner? = null
    private var cardAnchoredRight = true
    private var savedPreFollowUpY: Int? = null

    // Live state
    val cardState = AnswerCardState()
    private var answerModule = SubjectModule.OTO
    private var settings = AppPreferences.Snapshot()
    var userWantsButton = false
        private set
    private var destroyed = false
    private var foregroundPackage: String? = null
    private var foregroundPackageOk = true

    // RAM session data — wiped when the card closes
    private var currentJpeg: ByteArray? = null
    private var captureSession = 0L
    private var currentOcrText: String? = null
    private var contextPassage: String? = null
    private var contextHoldEnabled = false
    private var priorAnswerText: String? = null
    private var voiceTurn: String? = null
    private var resumeAfterVoice = false

    private var activeCall: CancelableRequest? = null
    private val requestCounter = AtomicLong(0)
    @Volatile private var activeRequestId = 0L

    // telemetry
    private var penUpTimeMs = 0L
    private var cropOcrMs = 0L
    private var firstSoundMs = -1L
    private var lastTokenMs: Long? = null

    private val feedbackCounter = AtomicLong(0)

    init {
        scope.launch {
            var initial = true
            prefs.snapshots.collect { next ->
                val resetMute = initial || settings.ttsAutoRead != next.ttsAutoRead || next.ttsEngine != ttsEngineKind
                initial = false
                settings = next
                cardState.memoryEnabled = next.memoryEnabled
                if (!next.teachingMarks) teachingOverlay.clear()
                ensureTtsEngine()
                if (resetMute) {
                    tts.setMuted(!next.ttsAutoRead)
                    cardState.ttsMuted = tts.muted
                    cardState.ttsPaused = tts.isPaused
                }
                askButton?.badgeText = next.module.badge
                askButton?.buttonAlphaValue = next.buttonAlpha
                foregroundPackage?.let(::onForegroundPackageChanged)
            }
        }
    }

    // ------------------------------------------------------------------
    // Button lifecycle
    // ------------------------------------------------------------------

    fun toggleButton() {
        if (userWantsButton) hideButtonCompletely() else {
            userWantsButton = true
            showButton()
        }
    }

    private fun attach(view: View, params: WindowManager.LayoutParams): Boolean {
        if (destroyed) return false
        if (Settings.canDrawOverlays(service)) {
            try {
                wm.addView(view, params)
                return true
            } catch (_: WindowManager.BadTokenException) {
                // Permission may have changed between the check and addView.
            } catch (_: SecurityException) {
            }
        }
        Toast.makeText(service, "Diğer uygulamaların üzerinde gösterme iznini kontrol et.", Toast.LENGTH_SHORT).show()
        return false
    }

    private fun showButton() {
        if (!foregroundPackageOk) return
        if (askButton != null) return
        mainHandler.post {
            if (destroyed || !userWantsButton || !foregroundPackageOk || askButton != null) return@post
            val button = FloatingAskButton(
                context = service,
                onTap = {
                    dismissBadgePicker()
                    startSelection()
                },
                onDragStateChanged = { dragging ->
                    if (dragging) dismissBadgePicker()
                    setHideTargetVisible(dragging)
                },
                onDrop = { rawX, rawY ->
                    isOnHideTarget(rawX, rawY).also { hit -> if (hit) hideButtonCompletely() }
                },
                onBadgeTap = { toggleBadgePicker() }
            )
            val size = dp(60)
            val params = WindowManager.LayoutParams(
                size, size + dp(14),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = dp(4)
                y = service.resources.displayMetrics.heightPixels / 3
            }
            button.attachLayoutParams(params)
            button.badgeText = settings.module.badge
            button.buttonAlphaValue = settings.buttonAlpha
            if (state == State.CAPTURING || state == State.SELECTING) button.visibility = View.INVISIBLE
            if (!attach(button, params)) {
                userWantsButton = false
                return@post
            }
            askButton = button
            askButtonParams = params
            if (state == State.IDLE_HIDDEN) state = State.IDLE_BUTTON

            // warm-up: TTS starts here
            tts.warmUp()
        }
    }

    fun hideButtonCompletely() {
        userWantsButton = false
        mainHandler.post {
            dismissBadgePicker()
            askButton?.let { runCatching { wm.removeView(it) } }
            askButton = null
            askButtonParams = null
            if (state == State.IDLE_BUTTON) state = State.IDLE_HIDDEN
            if (!userWantsButton && cardView == null) tts.stopAll()
        }
    }

    /** Shows/hides the button based on the foreground package from accessibility events. */
    fun onForegroundPackageChanged(packageName: String) {
        // Our floating windows also generate window-state events.
        if (packageName != service.packageName) {
            studyPackage = packageName
            if (selection != null && selectionPackage != studyPackage) teachingOverlay.clear()
        }
        foregroundPackage = packageName
        val ok = settings.showEverywhere ||
            packageName in settings.filteredPackages ||
            packageName == service.packageName
        if (ok == foregroundPackageOk) return
        foregroundPackageOk = ok
        if (!userWantsButton) return
        if (ok) {
            showButton()
        } else {
            mainHandler.post {
                if (foregroundPackageOk) return@post
                dismissBadgePicker()
                askButton?.let { runCatching { wm.removeView(it) } }
                askButton = null
                askButtonParams = null
                if (state == State.IDLE_BUTTON) state = State.IDLE_HIDDEN
            }
        }
    }

    private fun selectModule(next: SubjectModule): SubjectModule {
        settings = settings.copy(module = next)
        askButton?.badgeText = next.badge
        scope.launch { prefs.setModule(next) }
        return next
    }

    private fun dismissBadgePicker() {
        badgePickerView?.let { runCatching { wm.removeView(it) } }
        badgePickerView = null
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun toggleBadgePicker() {
        if (badgePickerView != null) {
            dismissBadgePicker()
            return
        }
        val btnParams = askButtonParams ?: return
        val dm = service.resources.displayMetrics
        val container = object : LinearLayout(service) {
            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    dismissBadgePicker()
                    return true
                }
                return super.onTouchEvent(event)
            }
        }.apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(8), dp(7), dp(8), dp(7))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(Color.argb(244, 23, 27, 38))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.argb(110, 255, 200, 87))
            }
            elevation = dp(12).toFloat()
        }

        SubjectModule.entries.forEach { item ->
            val selected = item == settings.module
            val row = TextView(service).apply {
                text = "${item.badge} · ${item.displayName}"
                textSize = 12.5f
                typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                setTextColor(if (selected) Color.rgb(36, 26, 4) else Color.rgb(244, 241, 232))
                setPadding(dp(12), dp(7), dp(14), dp(7))
                background = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    setColor(if (selected) Color.rgb(255, 200, 87) else Color.TRANSPARENT)
                    cornerRadius = dp(11).toFloat()
                }
                setOnClickListener {
                    selectModule(item)
                    dismissBadgePicker()
                }
            }
            container.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(2); bottomMargin = dp(2) }
            )
        }

        val popupWidth = dp(178)
        val openRight = btnParams.x < dm.widthPixels / 2
        val popupX = if (openRight) btnParams.x + dp(62) else (btnParams.x - popupWidth - dp(6)).coerceAtLeast(dp(8))
        val popupY = (btnParams.y - dp(24)).coerceIn(dp(32), (dm.heightPixels - dp(260)).coerceAtLeast(dp(32)))

        val params = WindowManager.LayoutParams(
            popupWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = popupX
            y = popupY
        }
        if (attach(container, params)) {
            badgePickerView = container
        }
    }

    // ------------------------------------------------------------------
    // X target (hide by drag & drop)
    // ------------------------------------------------------------------

    private var hideTargetCenter: Pair<Int, Int>? = null

    private fun setHideTargetVisible(visible: Boolean) {
        if (visible && hideTarget == null) {
            val target = object : View(service) {
                private val haloPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(46, 255, 138, 128)
                    style = android.graphics.Paint.Style.FILL
                }
                private val fillPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(238, 58, 32, 37)
                    style = android.graphics.Paint.Style.FILL
                }
                private val strokePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(185, 255, 138, 128)
                    strokeWidth = dp(2).toFloat()
                    style = android.graphics.Paint.Style.STROKE
                }
                private val iconPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 138, 128)
                    strokeWidth = dp(2.5f).toFloat()
                    strokeCap = android.graphics.Paint.Cap.ROUND
                    style = android.graphics.Paint.Style.STROKE
                }

                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    setMeasuredDimension(dp(64), dp(64))
                }

                override fun onDraw(canvas: android.graphics.Canvas) {
                    val cx = width / 2f
                    val cy = height / 2f
                    val r = dp(25).toFloat()
                    canvas.drawCircle(cx, cy, r + dp(5), haloPaint)
                    canvas.drawCircle(cx, cy, r, fillPaint)
                    canvas.drawCircle(cx, cy, r, strokePaint)
                    val m = dp(7).toFloat()
                    canvas.drawLine(cx - m, cy - m, cx + m, cy + m, iconPaint)
                    canvas.drawLine(cx + m, cy - m, cx - m, cy + m, iconPaint)
                }
            }
            val params = WindowManager.LayoutParams(
                dp(64), dp(64),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = dp(48)
            }
            if (!attach(target, params)) return
            target.alpha = 0f
            target.scaleX = 0.82f
            target.scaleY = 0.82f
            target.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(140).start()
            hideTarget = target
            target.post {
                val loc = IntArray(2)
                target.getLocationOnScreen(loc)
                hideTargetCenter = (loc[0] + target.width / 2) to (loc[1] + target.height / 2)
            }
        } else if (!visible) {
            hideTarget?.let { runCatching { wm.removeView(it) } }
            hideTarget = null
        }
    }

    private fun isOnHideTarget(rawX: Float, rawY: Float): Boolean {
        val center = hideTargetCenter ?: return false
        val dx = rawX - center.first
        val dy = rawY - center.second
        val radius = dp(48).toFloat()
        return dx * dx + dy * dy < radius * radius
    }

    // ------------------------------------------------------------------
    // Selection
    // ------------------------------------------------------------------

    fun startSelection() {
        if (state != State.IDLE_BUTTON && state != State.DONE) return
        dismissBadgePicker()
        wipeSession()
        selectionPackage = studyPackage
        state = State.SELECTING

        mainHandler.post {
            if (destroyed || state != State.SELECTING) return@post
            askButton?.visibility = View.GONE
            val overlay = DimSelectionOverlay(
                context = service,
                initialModule = settings.module,
                initialImageMode = settings.manualImageMode,
                initialContextHold = contextHoldEnabled,
                onSelectionComplete = { l, t, r, b -> onSelectionComplete(l, t, r, b) },
                onCancel = { cancelSelection() },
                onModuleSelected = { selectModule(it) },
                onImageModeToggled = { mode ->
                    settings = settings.copy(manualImageMode = mode)
                    scope.launch { prefs.setManualImageMode(mode) }
                },
                onContextHoldToggled = { holding -> contextHoldEnabled = holding }
            )
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
            }
            if (!attach(overlay, params)) {
                cancelSelection()
                return@post
            }
            dimOverlay = overlay
            state = State.SELECTING
        }
    }

    fun cancelSelection() {
        mainHandler.post {
            removeDimOverlay()
            askButton?.visibility = View.VISIBLE
            state = if (askButton != null) State.IDLE_BUTTON else State.IDLE_HIDDEN
        }
    }

    private fun removeDimOverlay() {
        dimOverlay?.let { runCatching { wm.removeView(it) } }
        dimOverlay = null
    }

    // ------------------------------------------------------------------
    // Capture
    // ------------------------------------------------------------------

    private fun onSelectionComplete(left: Float, top: Float, right: Float, bottom: Float) {
        state = State.CAPTURING
        penUpTimeMs = SystemClock.uptimeMillis()
        firstSoundMs = -1L

        // all app overlays are hidden so they don't leak into the frame (PRD)
        dimOverlay?.apply {
            alpha = 0f
            visibility = View.INVISIBLE
        }
        askButton?.visibility = View.INVISIBLE
        cardView?.apply {
            alpha = 0f
            visibility = View.INVISIBLE
        }

        val selRect = Rect(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
        val viewRef = dimOverlay
        val origin = IntArray(2)
        viewRef?.getLocationOnScreen(origin)
        selRect.offset(origin[0], origin[1])
        selectionBounds = wm.maximumWindowMetrics.bounds

        // wait 2 frames until the dim layer is off screen
        waitFrames(2) {
            captureScreenshot(selRect, viewRef, retryOnRateLimit = true)
        }
    }

    private fun waitFrames(count: Int, then: () -> Unit) {
        if (count <= 0) {
            mainHandler.post { then() }
            return
        }
        Choreographer.getInstance().postFrameCallback {
            waitFrames(count - 1, then)
        }
    }

    private fun captureScreenshot(selRect: Rect, viewRef: DimSelectionOverlay?, retryOnRateLimit: Boolean) {
        if (destroyed || state != State.CAPTURING || viewRef !== dimOverlay) return
        service.captureScreen { bitmap, error ->
            mainHandler.post {
                if (destroyed || state != State.CAPTURING || viewRef !== dimOverlay) {
                    bitmap?.recycle()
                    return@post
                }
                if (error == android.accessibilityservice.AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retryOnRateLimit) {
                    mainHandler.postDelayed({ captureScreenshot(selRect, viewRef, false) }, 350)
                    return@post
                }
                removeDimOverlay()
                askButton?.visibility = View.VISIBLE
                cardView?.apply {
                    alpha = 1f
                    visibility = View.VISIBLE
                }

                when {
                    bitmap != null -> processCapture(bitmap, selRect)
                    else -> {
                        state = State.IDLE_BUTTON
                        showCard(selRect)
                        cardState.errorText = "Ekran yakalanamadı, tekrar dene."
                        cardState.streaming = false
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // Crop + OCR/JPEG + request
    // ------------------------------------------------------------------

    private fun processCapture(fullScreen: Bitmap, selRect: Rect) {
        val bounds = wm.maximumWindowMetrics.bounds
        val viewW = bounds.width()
        val viewH = bounds.height()

        val mapped = CoordinateMapper.mapToBitmap(selRect, viewW, viewH, fullScreen.width, fullScreen.height)
        if (mapped == null || bounds != selectionBounds) {
            fullScreen.recycle()
            state = State.IDLE_BUTTON
            return
        }

        selection = selRect
        val session = captureSession
        val module = settings.module
        val grayscale = module.preferGrayscale && !settings.keepColorMarks
        val hold = contextHoldEnabled
        val ocrRequired = hold || (module.preferOcr && !settings.manualImageMode)
        scope.launch(Dispatchers.Default) {
            val cropStart = SystemClock.uptimeMillis()
            val cropResult = RamCapturePipeline.crop(fullScreen, mapped)
            if (cropResult.cropped !== fullScreen) fullScreen.recycle()

            // JPEG is produced in every mode: required for Deep Solve / Re-solve / Include image
            val jpegDeferred = async {
                RamCapturePipeline.toJpeg(
                    cropResult.cropped, module.maxLongEdgePx, module.jpegQuality,
                    grayscale = grayscale
                )
            }

            // once ready, the JPEG is kept in RAM (whatever path is taken)
            launch(Dispatchers.Main) publish@{
                val jpeg = jpegDeferred.await()
                if (session != captureSession || hold) {
                    jpeg.fill(0)
                    return@publish
                }
                currentJpeg?.let { if (it !== jpeg) it.fill(0) }
                currentJpeg = jpeg
                cardState.hasImageInRam = true
            }

            // the cropped bitmap is recycled only after BOTH JPEG compression and OCR finish;
            // otherwise memory is freed while OCR (ML Kit) is still reading (race).
            try {
                if (ocrRequired) {
                    val ocr = runCatching { ocrEngine.recognize(cropResult.cropped) }.getOrNull()
                    cropOcrMs = SystemClock.uptimeMillis() - cropStart

                    if (hold) {
                        // Hold Context: the question is not sent, only the OCR context is saved (FR-07)
                        withContext(Dispatchers.Main) {
                            if (session != captureSession || !showCard(selRect)) return@withContext
                            cardState.reset()
                            cardState.module = module
                            if (ocr != null && ocr.text.isNotBlank()) {
                                contextPassage = ocr.text
                                contextHoldEnabled = false
                                cardState.contextHoldActive = true
                                cardState.contextOnlyMode = true
                                cardState.contextCharCount = ocr.text.length
                                state = State.DONE
                                updateTelemetry("OCR")
                            } else {
                                cardState.errorText = "Bağlam okunamadı — yeniden seç."
                                state = State.DONE
                            }
                        }
                        return@launch
                    }

                    val ocrGood = ocr != null && !ocr.qualityBad && ocr.text.isNotBlank()
                    if (ocrGood) {
                        withContext(Dispatchers.Main) {
                            if (session != captureSession) return@withContext
                            currentOcrText = ocr.text
                            wordMarks = ocr.words
                            fireRequest(
                                payload = QuestionPayload.TextOnly(ocr.text, contextPassage),
                                selRect = selRect, module = module, deepMode = false, modeLabel = "OCR"
                            )
                        }
                    } else {
                        // fallback: JPEG path
                        val jpeg = jpegDeferred.await()
                        withContext(Dispatchers.Main) {
                            if (session != captureSession) return@withContext
                            fireRequest(
                                payload = QuestionPayload.ImageJpeg(jpeg.copyOf(), contextPassage),
                                selRect = selRect, module = module, deepMode = false, modeLabel = "JPEG"
                            )
                        }
                    }
                } else {
                    val jpeg = jpegDeferred.await()
                    cropOcrMs = SystemClock.uptimeMillis() - cropStart
                    withContext(Dispatchers.Main) {
                        if (session != captureSession) return@withContext
                        fireRequest(
                            payload = QuestionPayload.ImageJpeg(jpeg.copyOf(), contextPassage),
                            selRect = selRect, module = module, deepMode = false, modeLabel = "JPEG"
                        )
                    }
                }
            } finally {
                runCatching { jpegDeferred.await() }
                if (!cropResult.cropped.isRecycled) cropResult.cropped.recycle()
            }
        }
    }

    // ------------------------------------------------------------------
    // Request and streaming
    // ------------------------------------------------------------------

    private fun fireRequest(
        payload: QuestionPayload,
        selRect: Rect,
        module: SubjectModule,
        deepMode: Boolean,
        modeLabel: String,
        followUpQuestion: String? = null,
        selectedLineText: String? = null,
        includeImageInFollowUp: Boolean = false
    ) {
        cancelActiveWork()
        cardState.ttsPaused = false
        cardState.errorText = null
        val requestId = requestCounter.incrementAndGet()
        activeRequestId = requestId

        val provider = providers[settings.provider] ?: providers.getValue(AppPreferences.PROVIDER_GEMINI)
        val apiKey = keyStore.getApiKey(settings.provider).orEmpty()
        if (apiKey.isBlank()) {
            if (!showCard(selRect)) return
            cardState.errorText = "API anahtarı yok — Ayarlar'dan ${settings.provider} anahtarını gir."
            cardState.streaming = false
            state = State.DONE
            return
        }

        val request = AiRequest(
            requestId = requestId,
            module = module,
            payload = payload,
            deepMode = deepMode,
            followUpQuestion = followUpQuestion,
            selectedLineText = selectedLineText,
            includeImageInFollowUp = includeImageInFollowUp,
            priorAnswerText = priorAnswerText,
            fastModelId = settings.fastModelId,
            deepModelId = settings.deepModelId,
            apiKey = apiKey,
            teachingMarks = settings.teachingMarks && (payload is QuestionPayload.ImageJpeg || wordMarks.isNotEmpty()),
            studyTopics = if (settings.memoryEnabled) settings.topics else emptyMap()
        )

        val isFollowUp = request.isFollowUp
        state = if (isFollowUp) State.FOLLOW_UP_STREAMING else State.STREAMING
        firstSoundMs = -1L
        lastTokenMs = null
        tts.onPlaybackStart = { lineId ->
            val startedAt = SystemClock.uptimeMillis()
            mainHandler.post {
                if (activeRequestId == requestId && !tts.muted && voiceTurn == null) {
                    cardState.activeSpokenLineId = lineId
                    cardState.lines.firstOrNull { it.id == lineId }?.let(::showMark)
                }
                if (activeRequestId == requestId && firstSoundMs < 0) {
                    firstSoundMs = startedAt - penUpTimeMs
                    updateTelemetry(modeLabel, lastTokenMs)
                }
            }
        }
        if (isFollowUp) penUpTimeMs = SystemClock.uptimeMillis()

        if (!isFollowUp) {
            if (!showCard(selRect)) return
            cardState.reset()
            answerModule = module
            cardState.module = module
            cardState.imageModeUsed = modeLabel
            cardState.streaming = true
            cardState.hasImageInRam = currentJpeg != null
            cardState.ttsMuted = tts.muted
        } else {
            cardState.followUpStreaming = true
            val question = followUpQuestion ?: "Bu adımı aç: $selectedLineText"
            cardState.addLine("Soru: $question", note = true)
            cardState.addLine("Hoca Notu:", note = true)
        }

        activeCall = provider.streamExplanation(
            request = request,
            onDelta = { delta ->
                mainHandler.post {
                    if (activeRequestId != requestId) return@post // stale request: no leak (FR-13)
                    cardState.appendDelta(delta, ::speakCompletedLine)
                }
            },
            onFirstToken = { ttft ->
                mainHandler.post {
                    if (activeRequestId != requestId) return@post
                    lastTokenMs = ttft
                    updateTelemetry(modeLabel, ttftMs = ttft)
                }
            },
            onComplete = {
                mainHandler.post {
                    if (activeRequestId != requestId) return@post
                    finishStreaming()
                }
            },
            onError = { err ->
                mainHandler.post {
                    if (activeRequestId != requestId) return@post
                    finishPartialAnswer()
                    cardState.streaming = false
                    cardState.followUpStreaming = false
                    cardState.errorText = friendlyError(err)
                    state = State.DONE
                }
            }
        )
    }

    private fun friendlyError(err: Throwable): String {
        val raw = err.message ?: err.javaClass.simpleName
        val sanitized = raw.replace(Regex("https?://\\S+"), "[url]").take(160)
        return when {
            raw.contains("Unable to resolve host") || raw.contains("timeout", ignoreCase = true) ->
                "Bağlantı yok; yanıt alınamadı."
            raw.contains("401") || raw.contains("403") -> "API anahtarı geçersiz — Ayarlar'dan kontrol et."
            raw.contains("429") -> "Sağlayıcı hız limiti — birkaç saniye bekle."
            else -> "Hata: $sanitized"
        }
    }

    // ---- line-based streaming + TTS ----

    private fun showMark(line: CardLine) {
        val area = selection ?: return
        if (!settings.teachingMarks || selectionPackage != studyPackage ||
            selectionBounds != wm.maximumWindowMetrics.bounds) return
        val command = line.mark ?: return
        TeachingMark.parse(command, wordMarks)?.let { teachingOverlay.show(area, it) }
    }

    private fun speakCompletedLine(line: CardLine) {
        if (settings.ttsAutoRead && !tts.muted && isSpoken(line, answerModule.voiceChannel)) {
            tts.speakLine(TtsLineFilter.spokenText(line.text), line.id)
        } else if (voiceTurn == null) {
            showMark(line)
        }
    }

    private fun isSpoken(line: CardLine, voiceOnly: Boolean): Boolean =
        TtsLineFilter.isSpoken(line.text, answerModule, line.isTeacherNote, voiceOnly)

    private fun speakAll(voiceOnly: Boolean) = cardState.lines
        .filter { isSpoken(it, voiceOnly) }
        .forEach { tts.speakLine(TtsLineFilter.spokenText(it.text), it.id) }

    private fun finishStreaming() {
        cardState.finishLine(::speakCompletedLine)
        if (cardState.streaming && answerModule.voiceChannel && settings.ttsAutoRead && cardState.lines.none { it.isVoice }) {
            speakAll(voiceOnly = false)
        }
        cardState.streaming = false
        cardState.followUpStreaming = false
        state = State.DONE
        priorAnswerText = cardState.lines.joinToString("\n") { it.text }
    }

    private fun updateTelemetry(modeLabel: String, ttftMs: Long? = null) {
        if (!settings.telemetryEnabled) return
        val parts = mutableListOf<String>()
        parts.add("Kırpma/OCR: $cropOcrMs ms")
        if (ttftMs != null) parts.add("İlk Token: $ttftMs ms")
        if (firstSoundMs >= 0) parts.add("İlk Ses: $firstSoundMs ms")
        parts.add("Hat: $modeLabel")
        cardState.telemetryText = parts.joinToString(" | ")
    }

    // ------------------------------------------------------------------
    // Card window
    // ------------------------------------------------------------------

    private fun computeCardWidth(): Int {
        val screenW = service.resources.displayMetrics.widthPixels
        val isTablet = service.resources.configuration.screenWidthDp >= 700
        return if (isTablet) {
            (screenW * 0.47f).toInt().coerceIn(dp(400), dp(530))
        } else {
            (screenW * 0.90f).toInt().coerceAtMost(dp(530))
        }
    }

    private fun clampCardParams(params: WindowManager.LayoutParams, view: View?) {
        val dm = service.resources.displayMetrics
        val screenW = dm.widthPixels
        val screenH = dm.heightPixels
        val effectiveW = when {
            params.width > 0 -> params.width
            view != null && view.width > 0 -> view.width
            else -> dp(220)
        }
        val effectiveH = view?.height?.takeIf { it > 0 } ?: dp(220)
        val maxX = (screenW - effectiveW - dp(6)).coerceAtLeast(dp(6))
        val maxY = (screenH - effectiveH - dp(68)).coerceAtLeast(dp(28))
        params.x = params.x.coerceIn(dp(6), maxX)
        params.y = params.y.coerceIn(dp(28), maxY)
    }

    private fun showCard(anchorRect: Rect): Boolean {
        cardState.contextHoldActive = contextPassage != null
        if (cardView != null) return true
        val owner = OverlayLifecycleOwner()
        owner.onCreate()

        val compose = ComposeView(service)
        val wrapper = object : FrameLayout(service) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && cardState.followUpOpen) {
                    if (event.action == KeyEvent.ACTION_UP) {
                        cardState.followUpOpen = false
                    }
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            addView(
                compose,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }
        wrapper.addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
            val newH = bottom - top
            val oldH = oldBottom - oldTop
            val p = cardParams
            if (newH > 0 && newH != oldH && p != null && cardView === v) {
                val prevX = p.x
                val prevY = p.y
                clampCardParams(p, v)
                if (p.x != prevX || p.y != prevY) {
                    v.post { if (cardView === v) runCatching { wm.updateViewLayout(v, p) } }
                }
            }
        }
        owner.attachTo(wrapper)
        compose.setContent {
            AnswerFloatingCardContent(cardState, this@OverlayController)
        }

        val screenW = service.resources.displayMetrics.widthPixels
        val screenH = service.resources.displayMetrics.heightPixels
        val cardWidth = computeCardWidth()

        // open on the opposite side of the selection (PRD)
        cardAnchoredRight = anchorRect.centerX() < screenW / 2
        val x = if (cardAnchoredRight) screenW - cardWidth - dp(12) else dp(12)
        val y = if (anchorRect.centerY() < screenH / 2) (screenH * 0.36f).toInt() else dp(44)

        val params = WindowManager.LayoutParams(
            cardWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x.coerceAtLeast(dp(6))
            this.y = y.coerceAtLeast(dp(28))
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }
        clampCardParams(params, null)

        owner.onResume()
        if (!attach(wrapper, params)) {
            owner.onDestroy()
            onClose()
            return false
        }
        cardView = wrapper
        cardParams = params
        cardLifecycleOwner = owner
        savedPreFollowUpY = null
        return true
    }

    private fun removeCard() {
        cardView?.let { view ->
            hideKeyboard(view)
            runCatching { wm.removeView(view) }
        }
        cardView = null
        cardParams = null
        savedPreFollowUpY = null
        cardLifecycleOwner?.onDestroy()
        cardLifecycleOwner = null
    }

    private fun hideKeyboard(view: View) {
        val imm = service.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    // ------------------------------------------------------------------
    // Memory cleanup (DISMISSED)
    // ------------------------------------------------------------------

    private fun wipeSession() {
        state = State.DISMISSED
        cancelActiveWork()
        captureSession++
        currentJpeg?.fill(0)
        currentJpeg = null
        currentOcrText = null
        selection = null
        selectionBounds = null
        selectionPackage = null
        wordMarks = emptyMap()
        priorAnswerText = null
        cardState.reset()
        removeCard()
    }

    private fun cancelActiveWork() {
        teachingOverlay.clear()
        cardState.clearCommands()
        cardState.activeSpokenLineId = -1L
        voiceTurn = null
        cardView?.visibility = View.VISIBLE
        activeRequestId = -1L // keep stale tokens from leaking (FR-13)
        tts.onPlaybackStart = null
        activeCall?.cancel()
        activeCall = null
        tts.stopAll()
    }

    // ------------------------------------------------------------------
    // CardActions implementation
    // ------------------------------------------------------------------

    private fun finishPartialAnswer() {
        cardState.finishLine()
        priorAnswerText = cardState.lines.joinToString("\n") { it.text }.ifBlank { null }
    }

    override fun onCancel() {
        finishPartialAnswer()
        cancelActiveWork()
        cardState.streaming = false
        cardState.followUpStreaming = false
        state = State.DONE
    }

    override fun onClose() {
        wipeSession()
        askButton?.visibility = View.VISIBLE
        state = if (userWantsButton && foregroundPackageOk) State.IDLE_BUTTON else State.IDLE_HIDDEN
    }

    private fun copyToClipboard(text: String) {
        val cm = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("kalemleciz", text))
    }

    private fun postFeedback(text: String) {
        val id = feedbackCounter.incrementAndGet()
        cardState.feedbackText = text
        mainHandler.postDelayed({
            if (feedbackCounter.get() == id) cardState.feedbackText = null
        }, 1800)
    }

    override fun onCopyAll() {
        copyToClipboard(cardState.lines.joinToString("\n") { it.text })
        postFeedback("Tüm çözüm panoya kopyalandı")
    }

    override fun onCopySolution() {
        copyToClipboard(cardState.lines.filter { !it.isTeacherNote && !it.isVoice }.joinToString("\n") { it.text })
        postFeedback("Çözüm panoya kopyalandı")
    }

    override fun onCopyTeacherNotes() {
        copyToClipboard(cardState.lines.filter { it.isTeacherNote }.joinToString("\n") { it.text })
        postFeedback("Hoca notları panoya kopyalandı")
    }

    override fun onCopyLine(line: CardLine) {
        copyToClipboard(line.text)
        postFeedback("Satır panoya kopyalandı")
    }

    override fun onLineExpand(line: CardLine) {
        sendFollowUp(question = null, selectedLine = line.text, includeImage = false)
    }

    override fun onQuickChip(chip: String) {
        sendFollowUp(chip, selectedLine = null, includeImage = cardState.includeImageInFollowUp)
    }

    override fun onRememberDifficulty(topic: StudyTopic) {
        if (!settings.memoryEnabled) return
        val session = captureSession
        scope.launch {
            val saved = runCatching { prefs.rememberDifficulty(topic) }.isSuccess
            if (session == captureSession && settings.memoryEnabled) {
                postFeedback(if (saved) "${topic.label} hafızaya eklendi" else "Konu kaydedilemedi")
            }
        }
    }

    override fun onVoiceQuestion() {
        if (voiceTurn != null || cardView == null) return
        val turn = UUID.randomUUID().toString()
        voiceTurn = turn
        teachingOverlay.clear()
        resumeAfterVoice = !tts.isPaused && !tts.muted
        if (resumeAfterVoice) tts.pause()
        cardView?.visibility = View.INVISIBLE
        mainHandler.postDelayed({ onVoiceResult(turn, null, false) }, 60_000)
        runCatching {
            service.startActivity(Intent(service, VoiceQuestionActivity::class.java)
                .putExtra("turn", turn).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { onVoiceResult(turn, null, true) }
    }

    fun onVoiceResult(turn: String, text: String?, unavailable: Boolean) {
        if (turn != voiceTurn) return
        voiceTurn = null
        cardView?.visibility = View.VISIBLE
        if (text.isNullOrBlank()) {
            if (resumeAfterVoice) tts.resume()
            if (unavailable) postFeedback("Ses tanıma bulunamadı. Sorunu yazarak sorabilirsin.")
            return
        }
        if (cardState.streaming || cardState.followUpStreaming) onCancel()
        sendFollowUp(text, selectedLine = null, includeImage = cardState.includeImageInFollowUp)
    }

    override fun onFollowUpSend(question: String, includeImage: Boolean) {
        sendFollowUp(question, selectedLine = null, includeImage = includeImage)
    }

    private fun sendFollowUp(question: String?, selectedLine: String?, includeImage: Boolean) {
        if (state != State.DONE) return
        val jpeg = currentJpeg
        val payload = if (includeImage && jpeg != null) {
            QuestionPayload.ImageJpeg(jpeg.copyOf(), contextPassage)
        } else {
            QuestionPayload.TextOnly(currentOcrText ?: "", contextPassage)
        }
        fireRequest(
            payload = payload,
            selRect = Rect(0, 0, 100, 100),
            module = answerModule,
            deepMode = false,
            modeLabel = "Takip",
            followUpQuestion = question,
            selectedLineText = selectedLine,
            includeImageInFollowUp = includeImage
        )
    }

    override fun onDeepSolve() {
        if (state != State.DONE) return
        val jpeg = currentJpeg ?: return
        priorAnswerText = null // deep solve is generated from scratch
        penUpTimeMs = SystemClock.uptimeMillis()
        fireRequest(
            payload = QuestionPayload.ImageJpeg(jpeg.copyOf(), contextPassage),
            selRect = Rect(0, 0, 100, 100),
            module = answerModule,
            deepMode = true,
            modeLabel = "JPEG"
        )
    }

    override fun onReSolveWithModule(module: SubjectModule) {
        if (state != State.DONE) return
        val jpeg = currentJpeg
        if (jpeg == null) {
            cardState.errorText = "RAM'de görsel yok — yeniden seç."
            return
        }
        val next = selectModule(module)
        priorAnswerText = null
        penUpTimeMs = SystemClock.uptimeMillis()
        val text = currentOcrText?.takeIf { next.preferOcr && !settings.manualImageMode && it.isNotBlank() }
        fireRequest(
            payload = if (text != null) QuestionPayload.TextOnly(text, contextPassage)
                else QuestionPayload.ImageJpeg(jpeg.copyOf(), contextPassage),
            selRect = Rect(0, 0, 100, 100),
            module = next,
            deepMode = false,
            modeLabel = if (text != null) "OCR" else "JPEG"
        )
    }

    override fun onTtsPauseResume() {
        if (tts.isPaused) tts.resume() else tts.pause()
        cardState.ttsPaused = tts.isPaused
    }

    override fun onTtsReplay() {
        tts.stopAll()
        cardState.ttsPaused = false
        speakAll(voiceOnly = cardState.lines.any { it.isVoice })
    }

    override fun onTtsMuteToggle() {
        val newMuted = !tts.muted
        tts.setMuted(newMuted)
        cardState.ttsMuted = newMuted
        if (newMuted) {
            cardState.ttsPaused = false
            cardState.activeSpokenLineId = -1L
        }
        postFeedback(if (newMuted) "Ses kapatıldı" else "Ses açıldı")
    }

    override fun onTtsSpeedCycle() {
        val speed = tts.cycleSpeed()
        cardState.ttsSpeedLabel = "${speed}x"
    }

    override fun onClearContext() {
        contextPassage = null
        cardState.contextHoldActive = false
        cardState.contextOnlyMode = false
        cardState.contextCharCount = 0
        postFeedback("Bağlam silindi")
    }

    override fun onSelectQuestionNow() {
        startSelection()
    }

    override fun onFollowUpFocusChanged(focused: Boolean) {
        val params = cardParams ?: return
        val view = cardView ?: return
        if (focused) {
            params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
            if (savedPreFollowUpY == null) savedPreFollowUpY = params.y
            params.y = minOf(params.y, dp(36))
            clampCardParams(params, view)
            runCatching { wm.updateViewLayout(view, params) }
        } else {
            hideKeyboard(view)
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            savedPreFollowUpY?.let { prevY ->
                params.y = prevY
                savedPreFollowUpY = null
            }
            clampCardParams(params, view)
            runCatching { wm.updateViewLayout(view, params) }
        }
    }

    override fun onMinimizedChanged(minimized: Boolean) {
        val params = cardParams ?: return
        val view = cardView ?: return
        val screenW = service.resources.displayMetrics.widthPixels
        if (minimized) {
            hideKeyboard(view)
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            params.x = if (cardAnchoredRight) (screenW - dp(270)).coerceAtLeast(dp(8)) else dp(8)
        } else {
            val fullWidth = computeCardWidth()
            params.width = fullWidth
            params.x = if (cardAnchoredRight) (screenW - fullWidth - dp(12)).coerceAtLeast(dp(8)) else dp(12)
        }
        clampCardParams(params, view)
        runCatching { wm.updateViewLayout(view, params) }
    }

    override fun onOpenSettings() {
        teachingOverlay.clear()
        selection = null
        service.startActivity(
            Intent(service, SettingsActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    override fun onDrag(dx: Float, dy: Float) {
        val params = cardParams ?: return
        val view = cardView ?: return
        params.x += dx.toInt()
        params.y += dy.toInt()
        if (savedPreFollowUpY != null) savedPreFollowUpY = params.y
        clampCardParams(params, view)
        val screenW = service.resources.displayMetrics.widthPixels
        val w = view.width.takeIf { it > 0 } ?: computeCardWidth()
        cardAnchoredRight = (params.x + w / 2) >= screenW / 2
        runCatching { wm.updateViewLayout(view, params) }
    }

    fun onConfigurationChanged() {
        mainHandler.post {
            if (destroyed) return@post
            dismissBadgePicker()
            teachingOverlay.clear()
            askButton?.snapToEdge(preserveSide = true)
            val params = cardParams
            val view = cardView
            if (params != null && view != null) {
                val screenW = service.resources.displayMetrics.widthPixels
                if (!cardState.minimized) {
                    val newW = computeCardWidth()
                    params.width = newW
                    params.x = if (cardAnchoredRight) screenW - newW - dp(12) else dp(12)
                } else {
                    params.x = if (cardAnchoredRight) (screenW - dp(270)).coerceAtLeast(dp(8)) else dp(8)
                }
                clampCardParams(params, view)
                runCatching { wm.updateViewLayout(view, params) }
            }
        }
    }

    // ------------------------------------------------------------------

    fun destroy() {
        destroyed = true
        dismissBadgePicker()
        removeDimOverlay()
        wipeSession()
        contextPassage = null
        contextHoldEnabled = false
        cardState.contextHoldActive = false
        hideButtonCompletely()
        setHideTargetVisible(false)
        ocrEngine.close()
        tts.shutdown()
        scope.cancel()
    }

    private fun dp(value: Int): Int =
        (value * service.resources.displayMetrics.density).toInt()

    private fun dp(value: Float): Float =
        value * service.resources.displayMetrics.density
}
