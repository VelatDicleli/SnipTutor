package com.kalemleciz.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue

/**
 * Pre-warmed on-device Android TTS.
 *
 * - Line-based queue: every completed \n line is normalized and queued.
 * - Pause/resume: since TTS has no native pause, pausing = cutting current
 *   speech and saving the queue position; resume = re-queueing remaining lines.
 * - Abstraction: a cloud TTS adapter can be plugged in later (PRD Risk table).
 */
class WarmTtsEngine(private val context: Context) : TtsEngine {

    private var tts: TextToSpeech? = null
    private var ready = false
    private val queue = ConcurrentLinkedQueue<String>()

    @Volatile var speechRate = 1.0f
        private set
    @Volatile override var muted = false
        private set

    private var pausedLines: List<String>? = null
    private var speaking = false

    private val pendingInit = ConcurrentLinkedQueue<String>()

    /** Warms the engine — called as soon as the button becomes visible. */
    override fun warmUp() {
        if (tts != null) return
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val result = tts?.setLanguage(Locale("tr", "TR"))
                if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                    Log.w(TAG, "Turkish TTS language missing")
                }
                tts?.setSpeechRate(speechRate)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        speaking = false
                        drain()
                    }
                    @Deprecated("deprecated")
                    override fun onError(utteranceId: String?) {
                        speaking = false
                        drain()
                    }
                })
                ready = true
                // drain lines accumulated during warm-up
                while (true) {
                    val line = pendingInit.poll() ?: break
                    enqueue(line)
                }
                drain()
            }
        }
    }

    /** Adds a new line (screen text — normalization happens here). */
    override fun speakLine(displayLine: String) {
        if (muted) return
        val ttsText = SymbolNormalizer.forTts(displayLine)
        if (ttsText.isBlank()) return
        if (!ready) {
            pendingInit.add(ttsText)
            warmUp()
            return
        }
        enqueue(ttsText)
        drain()
    }

    private fun enqueue(ttsText: String) {
        // lines over 180 chars are split only at ", " or "; " (PRD)
        if (ttsText.length <= 180) {
            queue.add(ttsText)
        } else {
            var rest = ttsText
            while (rest.length > 180) {
                var cut = rest.lastIndexOf("; ", 180)
                if (cut < 60) cut = rest.lastIndexOf(", ", 180)
                if (cut < 60) cut = 180
                queue.add(rest.substring(0, cut + 1).trim())
                rest = rest.substring(cut + 1).trim()
            }
            if (rest.isNotEmpty()) queue.add(rest)
        }
    }

    @Synchronized
    private fun drain() {
        if (!ready || speaking || muted) return
        val engine = tts ?: return
        val next = queue.poll() ?: return
        speaking = true
        engine.setSpeechRate(speechRate)
        engine.speak(next, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    override fun pause() {
        if (!speaking && queue.isEmpty()) return
        val remaining = mutableListOf<String>()
        while (true) {
            remaining.add(queue.poll() ?: break)
        }
        pausedLines = remaining
        tts?.stop()
        speaking = false
    }

    override fun resume() {
        val lines = pausedLines ?: return
        pausedLines = null
        if (muted) return
        lines.forEach { queue.add(it) }
        drain()
    }

    override val isPaused: Boolean get() = pausedLines != null

    override fun setMuted(value: Boolean) {
        muted = value
        if (value) stopAll()
    }

    override fun cycleSpeed(): Float {
        val speeds = floatArrayOf(1.0f, 1.15f, 1.25f, 1.4f)
        val idx = speeds.indexOfFirst { it >= speechRate - 0.01f }
        speechRate = speeds[(idx + 1) % speeds.size]
        tts?.setSpeechRate(speechRate)
        return speechRate
    }

    /** Instantly cuts the whole queue and speech (Cancel / new question). */
    override fun stopAll() {
        while (queue.poll() != null) { /* drain */ }
        while (pendingInit.poll() != null) { /* drain */ }
        pausedLines = null
        tts?.stop()
        speaking = false
    }

    override fun shutdown() {
        stopAll()
        tts?.shutdown()
        tts = null
        ready = false
    }

    companion object {
        private const val TAG = "KalemleCiz"
    }
}
