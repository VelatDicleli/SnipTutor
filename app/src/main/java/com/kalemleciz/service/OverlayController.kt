package com.kalemleciz.service

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Choreographer
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.ui.platform.ComposeView
import com.kalemleciz.ai.AiProvider
import com.kalemleciz.ai.AiRequest
import com.kalemleciz.ai.CancelableRequest
import com.kalemleciz.ai.ClaudeProvider
import com.kalemleciz.ai.GeminiProvider
import com.kalemleciz.ai.QuestionPayload
import com.kalemleciz.ai.SubjectModule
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
import com.kalemleciz.settings.AppPreferences
import com.kalemleciz.settings.SecureKeyStore
import com.kalemleciz.settings.SettingsActivity
import com.kalemleciz.tts.EdgeTtsEngine
import com.kalemleciz.tts.GeminiTtsEngine
import com.kalemleciz.tts.TtsEngine
import com.kalemleciz.tts.TtsLineFilter
import com.kalemleciz.tts.WarmTtsEngine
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
    private var hideTarget: View? = null
    private var dimOverlay: DimSelectionOverlay? = null
    private var cardView: ComposeView? = null
    private var cardParams: WindowManager.LayoutParams? = null
    private var cardLifecycleOwner: OverlayLifecycleOwner? = null

    // Live state
    val cardState = AnswerCardState()
    private var answerModule = SubjectModule.OTO
    private var settings = AppPreferences.Snapshot()
    private var userWantsButton = false
    private var foregroundPackageOk = true

    // RAM session data — wiped when the card closes
    private val ramLock = Any()
    private var currentJpeg: ByteArray? = null
    private var currentOcrText: String? = null
    private var contextPassage: String? = null
    private var contextHoldEnabled = false
    private var priorAnswerText: String? = null

    private var activeCall: CancelableRequest? = null
    private val requestCounter = AtomicLong(0)
    @Volatile private var activeRequestId = 0L

    // telemetry
    private var penUpTimeMs = 0L
    private var cropOcrMs = 0L
    private var firstSoundMs = -1L

    private val lineIdCounter = AtomicLong(0)
    private var currentStreamLine: CardLine? = null
    private var streamingHocaNotu = false
    private val feedbackCounter = AtomicLong(0)

    init {
        scope.launch {
            settings = prefs.snapshot()
            ensureTtsEngine()
            tts.setMuted(!settings.ttsAutoRead)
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

    fun showButton() {
        if (!foregroundPackageOk) return
        if (askButton != null) return
        mainHandler.post {
            if (askButton != null) return@post
            val button = FloatingAskButton(
                context = service,
                onTap = { startSelection() },
                onDragStateChanged = { dragging -> setHideTargetVisible(dragging) },
                onDrop = { rawX, rawY ->
                    isOnHideTarget(rawX, rawY).also { hit -> if (hit) hideButtonCompletely() }
                },
                onBadgeTap = { cycleModule() }
            )
            val size = dp(56)
            val params = WindowManager.LayoutParams(
                size, size + dp(18),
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
            wm.addView(button, params)
            askButton = button
            state = State.IDLE_BUTTON

            // warm-up: TTS starts here
            scope.launch {
                settings = prefs.snapshot()
                button.badgeText = settings.module.badge
                ensureTtsEngine()
                tts.setMuted(!settings.ttsAutoRead)
                tts.warmUp()
            }
        }
    }

    fun hideButtonCompletely() {
        userWantsButton = false
        mainHandler.post {
            askButton?.let { runCatching { wm.removeView(it) } }
            askButton = null
            if (state == State.IDLE_BUTTON) state = State.IDLE_HIDDEN
            tts.shutdown()
        }
    }

    /** Shows/hides the button based on the foreground package from accessibility events. */
    fun onForegroundPackageChanged(packageName: String) {
        scope.launch {
            settings = prefs.snapshot()
            val ok = settings.showEverywhere ||
                packageName in settings.filteredPackages ||
                packageName == service.packageName
            if (ok == foregroundPackageOk) return@launch
            foregroundPackageOk = ok
            if (!userWantsButton) return@launch
            if (ok) {
                showButton()
            } else {
                mainHandler.post {
                    askButton?.let { runCatching { wm.removeView(it) } }
                    askButton = null
                }
            }
        }
    }

    private fun cycleModule() {
        scope.launch {
            val ordered = SubjectModule.ordered()
            val next = ordered[(ordered.indexOf(settings.module) + 1) % ordered.size]
            prefs.setModule(next)
            settings = settings.copy(module = next)
            askButton?.badgeText = next.badge
            cardState.moduleBadge = next.badge
        }
    }

    // ------------------------------------------------------------------
    // X target (hide by drag & drop)
    // ------------------------------------------------------------------

    private var hideTargetCenter: Pair<Int, Int>? = null

    private fun setHideTargetVisible(visible: Boolean) {
        if (visible && hideTarget == null) {
            val target = object : View(service) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                    setMeasuredDimension(dp(56), dp(56))
                }

                override fun onDraw(canvas: android.graphics.Canvas) {
                    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
                    paint.color = android.graphics.Color.argb(220, 200, 40, 40)
                    canvas.drawCircle(width / 2f, height / 2f, width / 2f, paint)
                    paint.color = android.graphics.Color.WHITE
                    paint.strokeWidth = dp(3).toFloat()
                    paint.style = android.graphics.Paint.Style.STROKE
                    val m = width / 3.4f
                    canvas.drawLine(m, m, width - m, height - m, paint)
                    canvas.drawLine(width - m, m, m, height - m, paint)
                }
            }
            val params = WindowManager.LayoutParams(
                dp(56), dp(56),
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
                y = dp(40)
            }
            wm.addView(target, params)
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
        cancelActiveWork()

        // wipe the previous card first if open (PRD: a new selection resets memory)
        if (cardView != null) wipeSession()

        mainHandler.post {
            askButton?.visibility = View.GONE
            val overlay = DimSelectionOverlay(
                context = service,
                initialModuleBadge = settings.module.badge,
                initialImageMode = settings.manualImageMode,
                initialContextHold = contextHoldEnabled,
                onSelectionComplete = { l, t, r, b -> onSelectionComplete(l, t, r, b) },
                onCancel = { cancelSelection() },
                onModuleCycle = {
                    val ordered = SubjectModule.ordered()
                    val next = ordered[(ordered.indexOf(settings.module) + 1) % ordered.size]
                    scope.launch { prefs.setModule(next) }
                    settings = settings.copy(module = next)
                    askButton?.badgeText = next.badge
                    next.badge
                },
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
            wm.addView(overlay, params)
            dimOverlay = overlay
            state = State.SELECTING
        }
    }

    fun cancelSelection() {
        mainHandler.post {
            removeDimOverlay()
            askButton?.visibility = View.VISIBLE
            state = if (cardView != null) State.DONE else State.IDLE_BUTTON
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
        service.captureScreen { bitmap, error ->
            mainHandler.post {
                removeDimOverlay()
                askButton?.visibility = View.VISIBLE
                cardView?.apply {
                    alpha = 1f
                    visibility = View.VISIBLE
                }

                when {
                    bitmap != null -> processCapture(bitmap, selRect, viewRef)
                    error == android.accessibilityservice.AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT && retryOnRateLimit -> {
                        state = State.CAPTURING
                        mainHandler.postDelayed({
                            captureScreenshot(selRect, viewRef, retryOnRateLimit = false)
                        }, 350)
                    }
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

    private fun processCapture(fullScreen: Bitmap, selRect: Rect, viewRef: DimSelectionOverlay?) {
        val viewW = viewRef?.width ?: service.resources.displayMetrics.widthPixels
        val viewH = viewRef?.height ?: service.resources.displayMetrics.heightPixels

        val mapped = CoordinateMapper.mapToBitmap(selRect, viewW, viewH, fullScreen.width, fullScreen.height)
        if (mapped == null) {
            fullScreen.recycle()
            state = State.IDLE_BUTTON
            return
        }

        scope.launch(Dispatchers.Default) {
            val cropStart = SystemClock.uptimeMillis()
            val cropResult = RamCapturePipeline.crop(fullScreen, mapped)
            fullScreen.recycle() // full-screen reference freed immediately (PRD FR-05)

            val module = settings.module

            // JPEG is produced in every mode: required for Deep Solve / Re-solve / Include image
            val jpegDeferred = async {
                RamCapturePipeline.toJpeg(
                    cropResult.cropped, module.maxLongEdgePx, module.jpegQuality,
                    grayscale = module.preferGrayscale && !settings.keepColorMarks
                )
            }

            // once ready, the JPEG is kept in RAM (whatever path is taken)
            launch(Dispatchers.Default) {
                val jpeg = jpegDeferred.await()
                synchronized(ramLock) {
                    currentJpeg?.fill(0)
                    currentJpeg = jpeg
                }
                withContext(Dispatchers.Main) {
                    cardState.hasImageInRam = true
                }
            }

            val ocrRequired = contextHoldEnabled || (module.preferOcr && !settings.manualImageMode)

            // the cropped bitmap is recycled only after BOTH JPEG compression and OCR finish;
            // otherwise memory is freed while OCR (ML Kit) is still reading (race).
            try {
                if (ocrRequired) {
                    val ocr = runCatching { ocrEngine.recognize(cropResult.cropped) }.getOrNull()
                    cropOcrMs = SystemClock.uptimeMillis() - cropStart

                    if (contextHoldEnabled) {
                        // Hold Context: the question is not sent, only the OCR context is saved (FR-07)
                        withContext(Dispatchers.Main) {
                            if (ocr != null && ocr.text.isNotBlank()) {
                                contextPassage = ocr.text
                                contextHoldEnabled = false
                                showCard(selRect)
                                appendSystemLine("Bağlam kaydedildi (${ocr.text.length} karakter). Bağlam tutma kapatıldı; sonraki seçim soru olarak gönderilir.")
                                state = State.DONE
                                updateTelemetry("OCR")
                            } else {
                                showCard(selRect)
                                cardState.errorText = "Bağlam okunamadı — yeniden seç."
                                state = State.DONE
                            }
                        }
                        return@launch
                    }

                    val ocrGood = ocr != null && !ocr.qualityBad && ocr.text.isNotBlank()
                    if (ocrGood) {
                        withContext(Dispatchers.Main) {
                            currentOcrText = ocr.text
                            fireRequest(
                                payload = QuestionPayload.TextOnly(ocr.text, contextPassage),
                                selRect = selRect, module = module, deepMode = false, modeLabel = "OCR"
                            )
                        }
                    } else {
                        // fallback: JPEG path
                        val jpeg = jpegDeferred.await()
                        withContext(Dispatchers.Main) {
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
        val requestId = requestCounter.incrementAndGet()
        activeRequestId = requestId

        val provider = providers[settings.provider] ?: providers.getValue(AppPreferences.PROVIDER_GEMINI)
        val apiKey = keyStore.getApiKey(settings.provider).orEmpty()
        if (apiKey.isBlank()) {
            showCard(selRect)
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
            apiKey = apiKey
        )

        val isFollowUp = request.isFollowUp
        state = if (isFollowUp) State.FOLLOW_UP_STREAMING else State.STREAMING
        firstSoundMs = -1L

        if (!isFollowUp) {
            showCard(selRect)
            cardState.reset()
            streamingHocaNotu = false
            answerModule = module
            cardState.moduleBadge = module.badge
            cardState.imageModeUsed = modeLabel
            cardState.streaming = true
            cardState.hasImageInRam = currentJpeg != null
            cardState.ttsMuted = !settings.ttsAutoRead
        } else {
            cardState.followUpStreaming = true
            streamingHocaNotu = true
            appendRawLine("Hoca Notu:", isHocaNotu = true).complete = true
        }

        activeCall = provider.streamExplanation(
            request = request,
            onDelta = { delta ->
                mainHandler.post {
                    if (activeRequestId != requestId) return@post // stale request: no leak (FR-13)
                    appendDelta(delta)
                }
            },
            onFirstToken = { ttft ->
                mainHandler.post {
                    if (activeRequestId != requestId) return@post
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
                    cardState.streaming = false
                    cardState.followUpStreaming = false
                    streamingHocaNotu = false
                    cardState.errorText = friendlyError(err)
                    state = State.DONE
                }
            }
        )
    }

    private fun friendlyError(err: Throwable): String {
        val msg = err.message ?: err.javaClass.simpleName
        return when {
            msg.contains("Unable to resolve host") || msg.contains("timeout", ignoreCase = true) ->
                "Bağlantı yok; yanıt alınamadı."
            msg.contains("401") || msg.contains("403") -> "API anahtarı geçersiz — Ayarlar'dan kontrol et."
            msg.contains("429") -> "Sağlayıcı hız limiti — birkaç saniye bekle."
            else -> "Hata: $msg"
        }
    }

    // ---- line-based streaming + TTS ----

    private fun appendDelta(delta: String) {
        for (ch in delta) {
            if (ch == '\n') {
                completeCurrentLine()
            } else {
                val line = currentStreamLine ?: appendRawLine("", streamingHocaNotu).also {
                    currentStreamLine = it
                }
                line.text += ch.toString()
            }
        }
    }

    private fun completeCurrentLine() {
        val line = currentStreamLine ?: return
        line.complete = true
        currentStreamLine = null
        if (settings.ttsAutoRead && !tts.muted && isSpoken(line, answerModule.voiceChannel)) {
            if (firstSoundMs < 0) firstSoundMs = SystemClock.uptimeMillis() - penUpTimeMs
            tts.speakLine(TtsLineFilter.spokenText(line.text))
        }
    }

    private fun isSpoken(line: CardLine, voiceOnly: Boolean): Boolean =
        TtsLineFilter.isSpoken(line.text, answerModule, line.isHocaNotu, voiceOnly)

    private fun speakAll(voiceOnly: Boolean) = cardState.lines
        .filter { isSpoken(it, voiceOnly) }
        .forEach { tts.speakLine(TtsLineFilter.spokenText(it.text)) }

    private fun appendRawLine(text: String, isHocaNotu: Boolean): CardLine {
        val line = CardLine(lineIdCounter.incrementAndGet(), isHocaNotu)
        line.text = text
        cardState.lines.add(line)
        return line
    }

    private fun appendSystemLine(text: String) {
        appendRawLine(text, isHocaNotu = false).complete = true
    }

    private fun finishStreaming() {
        completeCurrentLine()
        if (cardState.streaming && answerModule.voiceChannel && settings.ttsAutoRead && cardState.lines.none { it.isVoice }) {
            speakAll(voiceOnly = false)
        }
        cardState.streaming = false
        cardState.followUpStreaming = false
        streamingHocaNotu = false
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

    private fun showCard(anchorRect: Rect) {
        cardState.contextHoldActive = contextPassage != null
        if (cardView != null) return
        val owner = OverlayLifecycleOwner()
        owner.onCreate()

        val view = ComposeView(service)
        owner.attachTo(view)
        view.setContent {
            AnswerFloatingCardContent(cardState, this@OverlayController)
        }

        val screenW = service.resources.displayMetrics.widthPixels
        val screenH = service.resources.displayMetrics.heightPixels
        val isTablet = service.resources.configuration.screenWidthDp >= 700
        val cardWidth = if (isTablet) {
            (screenW * 0.44f).toInt().coerceIn(dp(360), dp(520))
        } else {
            (screenW * 0.88f).toInt().coerceAtMost(dp(520))
        }

        // open on the opposite side of the selection (PRD)
        val x = if (anchorRect.centerX() < screenW / 2) screenW - cardWidth - dp(12) else dp(12)
        val y = if (anchorRect.centerY() < screenH / 2) (screenH * 0.4f).toInt() else dp(48)

        val params = WindowManager.LayoutParams(
            cardWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x.coerceAtLeast(0)
            this.y = y.coerceAtLeast(dp(24))
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN
        }

        owner.onResume()
        wm.addView(view, params)
        cardView = view
        cardParams = params
        cardLifecycleOwner = owner
    }

    private fun removeCard() {
        cardView?.let { runCatching { wm.removeView(it) } }
        cardView = null
        cardParams = null
        cardLifecycleOwner?.onDestroy()
        cardLifecycleOwner = null
    }

    // ------------------------------------------------------------------
    // Memory cleanup (DISMISSED)
    // ------------------------------------------------------------------

    private fun wipeSession() {
        state = State.DISMISSED
        cancelActiveWork()
        synchronized(ramLock) {
            currentJpeg?.fill(0)
            currentJpeg = null
        }
        currentOcrText = null
        priorAnswerText = null
        cardState.reset()
        removeCard()
        streamingHocaNotu = false
    }

    private fun cancelActiveWork() {
        activeRequestId = -1L // keep stale tokens from leaking (FR-13)
        activeCall?.cancel()
        activeCall = null
        tts.stopAll()
    }

    // ------------------------------------------------------------------
    // CardActions implementasyonu
    // ------------------------------------------------------------------

    override fun onCancel() {
        cancelActiveWork()
        completeCurrentLine()
        cardState.streaming = false
        cardState.followUpStreaming = false
        streamingHocaNotu = false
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
        copyToClipboard(cardState.lines.filter { !it.isHocaNotu && !it.isVoice }.joinToString("\n") { it.text })
        postFeedback("Çözüm panoya kopyalandı")
    }

    override fun onCopyHocaNotes() {
        copyToClipboard(cardState.lines.filter { it.isHocaNotu }.joinToString("\n") { it.text })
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
            module = settings.module,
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
            module = settings.module,
            deepMode = true,
            modeLabel = "JPEG"
        )
    }

    override fun onReSolveWithModule() {
        if (state != State.DONE) return
        val jpeg = currentJpeg
        if (jpeg == null) {
            cardState.errorText = "RAM'de görsel yok — yeniden seç."
            return
        }
        cycleModule()
        priorAnswerText = null
        penUpTimeMs = SystemClock.uptimeMillis()
        mainHandler.postDelayed({
            val payload = if (settings.module.preferOcr && !currentOcrText.isNullOrBlank()) {
                QuestionPayload.TextOnly(currentOcrText!!, contextPassage)
            } else {
                QuestionPayload.ImageJpeg(jpeg.copyOf(), contextPassage)
            }
            fireRequest(
                payload = payload,
                selRect = Rect(0, 0, 100, 100),
                module = settings.module,
                deepMode = false,
                modeLabel = "JPEG"
            )
        }, 120) // short delay so the module badge update is reflected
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
        if (newMuted) cardState.ttsPaused = false
        postFeedback(if (newMuted) "Ses kapatıldı" else "Ses açıldı")
    }

    override fun onTtsSpeedCycle() {
        val speed = tts.cycleSpeed()
        cardState.ttsSpeedLabel = "${speed}x"
    }

    override fun onClearContext() {
        contextPassage = null
        cardState.contextHoldActive = false
        postFeedback("Bağlam silindi")
    }

    override fun onOpenSettings() {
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
        runCatching { wm.updateViewLayout(view, params) }
    }

    // ------------------------------------------------------------------

    fun destroy() {
        cancelActiveWork()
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
}
