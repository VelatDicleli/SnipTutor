package com.kalemleciz.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Process
import android.util.Base64
import android.util.Log
import com.kalemleciz.ai.GeminiProvider
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Gemini cloud TTS — natural voice.
 *
 * Design: as lines stream in, synthesis requests fire in PARALLEL
 * (max 3 concurrent); PCM results are played sequentially by sequence
 * number on a single playback thread. So while line N plays, N+1 is
 * already synthesized, giving uninterrupted speech.
 *
 * Note: first audio is slower than on-device TTS (~1.5-3.5s synthesis latency).
 */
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
    /** True if the daily/session quota is dead: all speech is handed to device TTS. */
    @Volatile private var quotaDead = false
    private val deviceFallback: WarmTtsEngine by lazy { WarmTtsEngine(context) }

    private val seqCounter = AtomicInteger(0)
    private val playbackSeq = AtomicInteger(1)

    // sequence number -> synthesis result (null = not ready yet/error)
    private val audioResults = ConcurrentHashMap<Int, ByteArray>()
    private val synthQueue = ArrayBlockingQueue<Pair<Int, String>>(64)
    private val resultSignal = ArrayBlockingQueue<Unit>(64)

    @Volatile private var running = true
    @Volatile private var pausedByUser = false

    private var synthThreads = mutableListOf<Thread>()
    private var playbackThread: Thread? = null
    private var currentTrack: AudioTrack? = null

    private val client = GeminiProvider.baseClient.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    override fun warmUp() {
        if (playbackThread != null) return
        running = true
        // serial synthesis worker: the free TTS quota rate-limits parallel requests with 429
        repeat(1) {
            val t = Thread { synthLoop() }
            t.isDaemon = true
            t.start()
            synthThreads.add(t)
        }
        val pb = Thread { playbackLoop() }
        pb.isDaemon = true
        pb.start()
        playbackThread = pb
    }

    override fun speakLine(displayLine: String) {
        if (muted || !running) return
        if (quotaDead) {
            deviceFallback.setMuted(false)
            deviceFallback.warmUp()
            deviceFallback.speakLine(displayLine)
            return
        }
        val ttsText = SymbolNormalizer.forTts(displayLine)
        if (ttsText.isBlank()) return
        val seq = seqCounter.incrementAndGet()
        synthQueue.offer(seq to ttsText)
        warmUp()
    }

    // -------------------- synthesis worker --------------------

    private fun synthLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        while (running) {
            val item = try {
                synthQueue.poll(400, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) { null } ?: continue

            val (seq, text) = item
            var pcm: ByteArray? = null
            // exponential backoff retry against 429 quota pressure (2s, 6s, 14s)
            for (attempt in 0 until 4) {
                if (!running) break
                pcm = synthesize(text)
                if (pcm != null) break
                if (attempt < 3) {
                    val backoff = (2000L shl attempt * 2 - attempt) + (0..800).random() // ~2s, ~6s, ~14s with jitter
                    try { Thread.sleep(backoff) } catch (_: InterruptedException) { break }
                }
            }
            if (pcm == null && !quotaDead) {
                quotaDead = true
                Log.w(TAG, "Gemini TTS quota exhausted: session handed to device voice")
            }
            // ConcurrentHashMap rejects null: empty-array sentinel on error, playback skips it
            audioResults[seq] = pcm ?: EMPTY_AUDIO
            resultSignal.offer(Unit)
        }
    }

    private fun synthesize(ttsText: String): ByteArray? {
        val apiKey = apiKeyProvider()
        if (apiKey.isBlank()) return null

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=$apiKey"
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
            .post(body.toString().toRequestBody(JSON_MEDIA))
            .build()

        return try {
            client.newCall(httpRequest).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "TTS HTTP ${response.code}")
                    return null
                }
                val json = JSONObject(response.body?.string() ?: return null)
                val parts = json.optJSONArray("candidates")
                    ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return null
                val inline = parts.optJSONObject(0)?.optJSONObject("inlineData") ?: return null
                val b64 = inline.optString("data")
                if (b64.isEmpty()) return null
                Base64.decode(b64, Base64.NO_WRAP)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TTS synthesis error: ${t.message}")
            null
        }
    }

    // -------------------- playback thread --------------------

    private fun playbackLoop() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        while (running) {
            // wait for the result of the next seq
            val seq = playbackSeq.get()
            if (seq > seqCounter.get()) {
                // queue empty: wait for new work
                try { Thread.sleep(80) } catch (_: InterruptedException) {}
                continue
            }
            // wait for the result (max ~12s; prevents getting stuck)
            var waited = 0L
            while (!audioResults.containsKey(seq) && running && waited < 12_000) {
                try { Thread.sleep(50) } catch (_: InterruptedException) {}
                waited += 50
            }
            val pcm = audioResults.remove(seq)
            playbackSeq.incrementAndGet()
            if (!running) return
            if (pcm == null || pcm.isEmpty() || muted) continue

            playPcm(pcm)
        }
    }

    private fun playPcm(pcm: ByteArray) {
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

        currentTrack = track
        try {
            if (speed != 1.0f) {
                track.playbackParams = track.playbackParams.setSpeed(speed)
            }
            track.play()

            var offset = 0
            while (offset < pcm.size && running) {
                // pause: waits here while the user has paused
                while (pausedByUser && running) {
                    track.pause()
                    try { Thread.sleep(60) } catch (_: InterruptedException) {}
                }
                if (!running) break
                if (track.playState != AudioTrack.PLAYSTATE_PLAYING) track.play()
                val written = track.write(pcm, offset, minOf(8192, pcm.size - offset))
                if (written <= 0) break
                offset += written
                if (muted) break
            }

            if (running && !muted) {
                // wait for the hardware buffer to drain (so it isn't cut off)
                val totalFrames = pcm.size / 2
                var guard = 0
                while (track.playbackHeadPosition < totalFrames && running && guard < 600) {
                    try { Thread.sleep(30) } catch (_: InterruptedException) {}
                    guard++
                    if (pausedByUser) {
                        while (pausedByUser && running) {
                            track.pause()
                            try { Thread.sleep(60) } catch (_: InterruptedException) {}
                        }
                        if (running) track.play()
                    }
                    if (muted) break
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "TTS playback error: ${t.message}")
        } finally {
            runCatching {
                track.stop()
                track.release()
            }
            currentTrack = null
        }
    }

    // -------------------- controls --------------------

    override fun pause() {
        pausedByUser = true
        isPaused = true
        currentTrack?.pause()
    }

    override fun resume() {
        pausedByUser = false
        isPaused = false
    }

    override fun setMuted(value: Boolean) {
        muted = value
        if (value) stopAll()
    }

    override fun cycleSpeed(): Float {
        val speeds = floatArrayOf(1.0f, 1.15f, 1.25f, 1.4f)
        val idx = speeds.indexOfFirst { it >= speed - 0.01f }
        speed = speeds[(idx + 1) % speeds.size]
        return speed
    }

    override fun stopAll() {
        synthQueue.clear()
        audioResults.clear()
        // advance the sequence: queued items get their playback skipped
        playbackSeq.set(seqCounter.get() + 1)
        pausedByUser = false
        isPaused = false
        runCatching { currentTrack?.pause() }
        runCatching { currentTrack?.stop() }
    }

    override fun shutdown() {
        stopAll()
        running = false
        synthThreads.clear()
        playbackThread = null
    }

    companion object {
        private const val TAG = "KalemleCiz"
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private val EMPTY_AUDIO = byteArrayOf()
    }
}
