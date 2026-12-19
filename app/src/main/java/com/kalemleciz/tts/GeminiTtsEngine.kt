package com.kalemleciz.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Base64
import android.util.Log
import com.kalemleciz.ai.AiRequest
import com.kalemleciz.ai.GeminiProvider
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

// One synthesis worker prefetches audio while a separate worker owns the AudioTrack.
class GeminiTtsEngine(
    private val context: Context,
    private val apiKeyProvider: () -> String,
    private val modelId: String = "gemini-3.1-flash-tts-preview",
    private val voiceName: String = "Kore"
) : TtsEngine {

    @Volatile override var muted = false
        private set
    @Volatile override var isPaused = false
        private set
    @Volatile private var speed = 1.0f
    @Volatile override var onPlaybackStart: ((Long) -> Unit)? = null
    private val deviceFallback = WarmTtsEngine(context).also { it.onPlaybackStart = { id -> onPlaybackStart?.invoke(id) } }
    private val sequence = LineSequencer<Clip>()
    private class Clip(val line: SpeechLine, val audio: ByteArray?)
    private val queue = LinkedBlockingQueue<Pair<Int, SpeechLine>>()
    @Volatile private var running = false
    @Volatile private var fallback = false
    private var currentCall: Call? = null

    private val client = GeminiProvider.baseClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    @Synchronized override fun warmUp() {
        if (running) return
        running = true
        Thread({ synthLoop() }, "gemini-synth").apply { isDaemon = true; start() }
        Thread({ playbackLoop() }, "gemini-play").apply { isDaemon = true; start() }
    }

    @Synchronized override fun speakLine(displayLine: String, lineId: Long) {
        if (muted || displayLine.isBlank()) return
        warmUp()
        queue.offer(sequence.allocate() to SpeechLine(displayLine, lineId))
    }

    private fun synthLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        while (running) {
            val (seq, line) = queue.poll(300, TimeUnit.MILLISECONDS) ?: continue
            if (sequence.isStale(seq)) continue
            val audio = if (fallback) null else runCatching {
                synthesize(seq, SymbolNormalizer.forTts(line.text))?.takeIf { it.isNotEmpty() }
            }.getOrNull()
            synchronized(this) {
                if (!sequence.isStale(seq)) {
                    // Keep the remaining lines on one engine until the next request.
                    if (audio == null) fallback = true
                    sequence.offer(seq, Clip(line, audio))
                }
            }
        }
    }

    private fun synthesize(seq: Int, ttsText: String): ByteArray? {
        val apiKey = apiKeyProvider()
        if (apiKey.isBlank() || !AiRequest.isValidModelId(modelId)) return null

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent"
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(
                JSONObject().put("text", "Şunu Türkçe, doğal ve sakin bir öğretmen sesiyle oku (sadece metni oku, yorum ekleme):\n$ttsText")
            ))))
            .put("generationConfig", JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", JSONObject().put("voiceConfig",
                    JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voiceName)))))

        val httpRequest = Request.Builder()
            .url(url)
            .header("x-goog-api-key", apiKey)
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = client.newCall(httpRequest)
        synchronized(this) {
            if (sequence.isStale(seq)) return null
            currentCall = call
        }
        return try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "TTS HTTP ${response.code}")
                    return null
                }
                val source = response.body?.source() ?: return null
                if (!source.request(MAX_RESPONSE_BYTES + 1L) && source.buffer.size > MAX_RESPONSE_BYTES) return null
                if (source.buffer.size > MAX_RESPONSE_BYTES) return null
                val json = JSONObject(source.readUtf8())
                val parts = json.optJSONArray("candidates")
                    ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return null
                val inline = parts.optJSONObject(0)?.optJSONObject("inlineData") ?: return null
                val b64 = inline.optString("data")
                if (b64.isEmpty()) return null
                Base64.decode(b64, Base64.NO_WRAP)
            }
        } finally {
            synchronized(this) { if (currentCall === call) currentCall = null }
        }
    }

    private fun active(epoch: Int) = running && !muted && sequence.epoch == epoch

    private fun playbackLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        while (running) {
            val next = sequence.poll()
            if (next == null) {
                Thread.sleep(40)
                continue
            }
            while (active(next.epoch) && isPaused) Thread.sleep(40)
            if (!active(next.epoch)) continue
            val pcm = next.clip.audio
            if (pcm == null) {
                synchronized(this) {
                    if (active(next.epoch)) deviceFallback.speakLine(next.clip.line.text, next.clip.line.id)
                }
            } else {
                runCatching { playPcm(pcm, next.epoch, next.clip.line.id) }.onFailure { Log.w(TAG, "TTS playback error", it) }
            }
        }
    }

    private fun playPcm(pcm: ByteArray, epoch: Int, lineId: Long) {
        val sampleRate = 24000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT
        )
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setLegacyStreamType(AudioManager.STREAM_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(sampleRate)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(maxOf(minBuf, pcm.size))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        try {
            var offset = 0
            var reported = false
            var lastHead = 0
            var stalled = 0
            while (active(epoch) && track.playbackHeadPosition < pcm.size / 2) {
                if (isPaused) {
                    if (track.playState == AudioTrack.PLAYSTATE_PLAYING) track.pause()
                    Thread.sleep(30)
                    continue
                }
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) {
                    track.play()
                    if (speed != 1f) track.playbackParams = track.playbackParams.setSpeed(speed)
                }
                if (offset < pcm.size) {
                    val written = track.write(pcm, offset, pcm.size - offset, AudioTrack.WRITE_NON_BLOCKING)
                    if (written < 0) break
                    offset += written
                }
                val head = track.playbackHeadPosition
                if (head > 0 && !reported && active(epoch)) {
                    reported = true
                    onPlaybackStart?.invoke(lineId)
                }
                stalled = if (head == lastHead) stalled + 1 else 0
                if (stalled > 250) break
                lastHead = head
                Thread.sleep(20)
            }
        } finally {
            runCatching { track.pause(); track.flush() }
            track.release()
        }
    }

    @Synchronized override fun pause() {
        isPaused = true
        deviceFallback.pause()
    }

    @Synchronized override fun resume() {
        isPaused = false
        deviceFallback.resume()
    }

    override fun setMuted(value: Boolean) {
        muted = value
        if (value) stopAll()
    }

    override fun cycleSpeed(): Float {
        val speeds = floatArrayOf(1.0f, 1.15f, 1.25f, 1.4f)
        val idx = speeds.indexOfFirst { it >= speed - 0.01f }
        speed = speeds[(idx + 1) % speeds.size]
        deviceFallback.cycleSpeed()
        return speed
    }

    @Synchronized override fun stopAll() {
        sequence.reset()
        queue.clear()
        currentCall?.cancel()
        fallback = false
        isPaused = false
        deviceFallback.stopAll()
    }

    @Synchronized override fun shutdown() {
        running = false
        stopAll()
        deviceFallback.shutdown()
    }

    companion object {
        private const val TAG = "KalemleCiz"
        private const val MAX_RESPONSE_BYTES = 16 * 1024 * 1024
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
