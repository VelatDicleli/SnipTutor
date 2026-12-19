package com.kalemleciz.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Log
import java.util.Locale
import java.util.UUID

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
    private val queue = ArrayDeque<SpeechLine>()
    @Volatile override var onPlaybackStart: ((Long) -> Unit)? = null

    @Volatile var speechRate = 1.0f
        private set
    @Volatile override var muted = false
        private set

    @Volatile override var isPaused = false
        private set
    private var currentId: String? = null
    private var generation = 0

    /** Warms the engine — called as soon as the button becomes visible. */
    @Synchronized override fun warmUp() {
        if (tts != null) return
        val gen = ++generation
        tts = TextToSpeech(context.applicationContext) { status -> onReady(gen, status) }
    }

    @Synchronized private fun onReady(gen: Int, status: Int) {
        if (gen != generation) return
        if (status == TextToSpeech.SUCCESS) {
            val result = tts?.setLanguage(Locale("tr", "TR"))
            if (result == TextToSpeech.LANG_MISSING_DATA || result == TextToSpeech.LANG_NOT_SUPPORTED) {
                Log.w(TAG, "Turkish TTS language missing")
            }
            tts?.setSpeechRate(speechRate)
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    synchronized(this@WarmTtsEngine) {
                        if (utteranceId == currentId) queue.firstOrNull()?.let { onPlaybackStart?.invoke(it.id) }
                    }
                }
                override fun onDone(utteranceId: String?) {
                    finish(utteranceId)
                }
                @Deprecated("deprecated")
                override fun onError(utteranceId: String?) {
                    finish(utteranceId)
                }
            })
            ready = true
            drain()
        } else {
            tts?.shutdown()
            tts = null
        }
    }

    /** Adds a new line (screen text — normalization happens here). */
    @Synchronized override fun speakLine(displayLine: String, lineId: Long) {
        if (muted) return
        val ttsText = SymbolNormalizer.forTts(displayLine)
        if (ttsText.isBlank()) return
        if (!ready) warmUp()
        enqueue(ttsText, lineId)
        drain()
    }

    private fun enqueue(ttsText: String, lineId: Long) {
        // lines over 180 chars are split only at ", " or "; " (PRD)
        if (ttsText.length <= 180) {
            queue.add(SpeechLine(ttsText, lineId))
        } else {
            var rest = ttsText
            while (rest.length > 180) {
                var cut = rest.lastIndexOf("; ", 180)
                if (cut < 60) cut = rest.lastIndexOf(", ", 180)
                if (cut < 60) cut = 180
                queue.add(SpeechLine(rest.substring(0, cut + 1).trim(), lineId))
                rest = rest.substring(cut + 1).trim()
            }
            if (rest.isNotEmpty()) queue.add(SpeechLine(rest, lineId))
        }
    }

    @Synchronized private fun finish(id: String?) {
        if (id == null || id != currentId) return
        currentId = null
        queue.removeFirstOrNull()
        drain()
    }

    private fun drain() {
        if (!ready || currentId != null || muted || isPaused) return
        val engine = tts ?: return
        engine.setSpeechRate(speechRate)
        while (queue.isNotEmpty()) {
            currentId = UUID.randomUUID().toString()
            if (engine.speak(queue.first().text, TextToSpeech.QUEUE_FLUSH, null, currentId) == TextToSpeech.SUCCESS) return
            currentId = null
            queue.removeFirst()
        }
    }

    @Synchronized override fun pause() {
        isPaused = true
        currentId = null
        tts?.stop()
    }

    @Synchronized override fun resume() {
        isPaused = false
        drain()
    }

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
    @Synchronized override fun stopAll() {
        queue.clear()
        isPaused = false
        currentId = null
        tts?.stop()
    }

    @Synchronized override fun shutdown() {
        generation++
        stopAll()
        tts?.shutdown()
        tts = null
        ready = false
    }

    companion object {
        private const val TAG = "KalemleCiz"
    }
}
