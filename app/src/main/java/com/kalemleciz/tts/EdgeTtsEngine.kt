package com.kalemleciz.tts

import android.content.Context
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Process
import android.os.SystemClock
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Microsoft Edge "read aloud" neural TTS endpoint — keyless, natural Turkish voice.
 * Unofficial but stable protocol: WebSocket + SSML, mp3 chunks stream in.
 * Lines are synthesized sequentially from a queue; mp3 is played from RAM
 * via MediaDataSource (never written to disk).
 */
class EdgeTtsEngine(
    private val context: Context,
    private val voiceName: String = "en-US-EmmaMultilingualNeural"
) : TtsEngine {

    @Volatile override var muted = false
        private set
    @Volatile override var isPaused = false
        private set
    @Volatile private var speed = 1.0f
    @Volatile private var running = false
    /** Each warmUp starts a new generation; old threads exit when the generation changes. */
    @Volatile private var generation = 0
    /** If Edge is unreachable, device voice is used until this time, then Edge is retried. */
    @Volatile private var fallbackUntil = 0L
    @Volatile override var onPlaybackStart: ((Long) -> Unit)? = null
    private val deviceFallback = lazy { WarmTtsEngine(context).also { it.onPlaybackStart = { id -> onPlaybackStart?.invoke(id) } } }

    private val queue = LinkedBlockingQueue<Pair<Int, SpeechLine>>()
    @Volatile private var playingId = -1L
    private val sequencer = LineSequencer<Clip>()
    private val resultSignal = LinkedBlockingQueue<Unit>()
    @Volatile private var currentPlayer: MediaPlayer? = null
    @Volatile private var playbackDone: CountDownLatch? = null

    private sealed interface Clip {
        class Mp3(val bytes: ByteArray, val id: Long) : Clip
        class Device(val line: SpeechLine) : Clip
        object Silent : Clip
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    override fun warmUp() {
        synchronized(this) {
            if (running) return
            running = true
            val gen = ++generation
            startDaemon("edge-tts-synth") { synthLoop(gen) }
            startDaemon("edge-tts-play") { playbackLoop(gen) }
        }
    }

    private fun startDaemon(name: String, body: () -> Unit) =
        Thread(body, name).apply { isDaemon = true; start() }

    private fun alive(gen: Int) = running && generation == gen

    override fun speakLine(displayLine: String, lineId: Long) {
        if (muted) return
        val ttsText = SymbolNormalizer.forTts(displayLine)
        if (ttsText.isBlank()) return
        warmUp()
        queue.offer(sequencer.allocate() to SpeechLine(ttsText, lineId))
    }

    private fun synthLoop(gen: Int) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        while (alive(gen)) {
            val (seq, line) = try { queue.poll(500, TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { null } ?: continue
            if (sequencer.isStale(seq)) continue
            val clip = when {
                muted -> Clip.Silent
                SystemClock.uptimeMillis() < fallbackUntil -> Clip.Device(line)
                else -> synthesize(line.text)?.let { Clip.Mp3(it, line.id) } ?: run {
                    fallbackUntil = SystemClock.uptimeMillis() + FALLBACK_COOLDOWN_MS
                    Log.w(TAG, "Edge TTS unreachable: device voice for ${FALLBACK_COOLDOWN_MS / 1000}s")
                    Clip.Device(line)
                }
            }
            sequencer.offer(seq, clip)
            resultSignal.offer(Unit)
        }
    }

    private fun playbackLoop(gen: Int) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        var stuckSeq: Int? = null
        var stuckSince = 0L
        while (alive(gen)) {
            val taken = sequencer.poll()
            if (taken == null) {
                // skip instead of waiting forever if the next line never arrives
                val waiting = sequencer.waitingSeq()
                val now = SystemClock.uptimeMillis()
                if (waiting != stuckSeq) {
                    stuckSeq = waiting
                    stuckSince = now
                } else if (waiting != null && now - stuckSince > MAX_WAIT_MS && sequencer.skip(waiting)) {
                    Log.w(TAG, "Edge TTS: line did not arrive within ${MAX_WAIT_MS / 1000}s, skipped")
                }
                try { resultSignal.poll(300, TimeUnit.MILLISECONDS) } catch (_: InterruptedException) {}
                continue
            }
            while (isPaused && alive(gen) && sequencer.epoch == taken.epoch) {
                try { Thread.sleep(60) } catch (_: InterruptedException) {}
            }
            if (muted || !alive(gen) || sequencer.epoch != taken.epoch) continue
            when (val clip = taken.clip) {
                is Clip.Mp3 -> playBlocking(clip.bytes, taken.epoch, gen, clip.id)
                is Clip.Device -> synchronized(this) {
                    if (alive(gen) && sequencer.epoch == taken.epoch && !muted) deviceFallback.value.speakLine(clip.line.text, clip.line.id)
                }
                Clip.Silent -> Unit
            }
        }
    }

    // -------------------- synthesis --------------------

    private fun synthesize(text: String): ByteArray? {
        val connId = UUID.randomUUID().toString().replace("-", "")
        val url = "wss://speech.platform.bing.com/consumer/speech/synthesize/readaloud/edge/v1" +
            "?TrustedClientToken=$TRUSTED_CLIENT_TOKEN" +
            "&ConnectionId=$connId" +
            "&Sec-MS-GEC=${EdgeDrm.generate()}" +
            "&Sec-MS-GEC-Version=2-143.0.3650.75"

        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Safari/537.36 Edg/143.0.0.0")
            .header("Origin", "chrome-extension://jdiccldimpdaibmpdkjnbmckianbfold")
            .header("Pragma", "no-cache")
            .header("Cache-Control", "no-cache")
            .header("Accept-Encoding", "gzip, deflate, br")
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val audio = java.io.ByteArrayOutputStream()
        val doneLatch = CountDownLatch(1)
        val failed = java.util.concurrent.atomic.AtomicBoolean(false)

        val ws = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                // binary frame: first 2 bytes = header length (big endian), then header text, then body
                val data = bytes.toByteArray()
                if (data.size < 2) return
                val headerLen = ((data[0].toInt() and 0xFF) shl 8) or (data[1].toInt() and 0xFF)
                if (data.size < 2 + headerLen) return
                val header = String(data, 2, headerLen, Charsets.UTF_8)
                if (header.contains("Path:audio")) {
                    val payloadLen = data.size - 2 - headerLen
                    if (audio.size() + payloadLen > MAX_AUDIO_BYTES) {
                        failed.set(true)
                        webSocket.close(1009, null)
                        doneLatch.countDown()
                        return
                    }
                    audio.write(data, 2 + headerLen, payloadLen)
                }
                if (header.contains("Path:turn.end")) {
                    webSocket.close(1000, null)
                    doneLatch.countDown()
                }
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (text.contains("Path:turn.end")) {
                    webSocket.close(1000, null)
                    doneLatch.countDown()
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w(TAG, "Edge TTS ws error: ${t.message}")
                failed.set(true)
                doneLatch.countDown()
            }
        })

        val timestamp = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US)
            .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date())

        val configMsg = "X-Timestamp:$timestamp\r\nContent-Type:application/json; charset=utf-8\r\n" +
            "Path:speech.config\r\n\r\n" +
            "{\"context\":{\"synthesis\":{\"audio\":{\"metadataoptions\":{\"sentenceBoundaryEnabled\":\"false\",\"wordBoundaryEnabled\":\"false\"},\"outputFormat\":\"audio-24khz-48kbitrate-mono-mp3\"}}}}"

        val ratePct = ((speed - 1.0f) * 100).toInt()
        val rateStr = if (ratePct >= 0) "+$ratePct%" else "$ratePct%"
        val escaped = escapeXml(text)
        val safeVoice = escapeXml(voiceName)
        val ssml = "<speak version='1.0' xmlns='http://www.w3.org/2001/10/synthesis' xml:lang='tr-TR'>" +
            "<voice name='$safeVoice'><prosody pitch='+0Hz' rate='$rateStr' volume='+0%'>$escaped</prosody></voice></speak>"
        val reqId = UUID.randomUUID().toString().replace("-", "")
        val ssmlMsg = "X-RequestId:$reqId\r\nContent-Type:application/ssml+xml\r\nX-Timestamp:$timestamp\r\nPath:ssml\r\n\r\n$ssml"

        ws.send(configMsg)
        ws.send(ssmlMsg)

        val finished = try { doneLatch.await(15, TimeUnit.SECONDS) } catch (_: InterruptedException) { false }
        if (!finished) { try { ws.close(1000, null) } catch (_: Throwable) {} }
        if (failed.get()) return null
        val bytes = audio.toByteArray()
        return if (bytes.isEmpty()) null else bytes
    }

    // -------------------- playback --------------------

    /**
     * MediaPlayer is created and released only on this thread. stopAll does not release
     * the player from another thread; the epoch changes, the latch opens, and the player
     * is stopped here.
     */
    private fun playBlocking(mp3: ByteArray, epoch: Int, gen: Int, lineId: Long) {
        val done = CountDownLatch(1)
        playbackDone = done
        var player: MediaPlayer? = null
        try {
            if (sequencer.epoch != epoch) return
            player = MediaPlayer()
            player.setDataSource(object : MediaDataSource() {
                override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                    if (position >= mp3.size) return -1
                    val len = minOf(size.toLong(), mp3.size - position).toInt()
                    System.arraycopy(mp3, position.toInt(), buffer, offset, len)
                    return len
                }
                override fun getSize(): Long = mp3.size.toLong()
                override fun close() {}
            })
            player.setOnCompletionListener { done.countDown() }
            player.setOnErrorListener { _, what, extra ->
                Log.w(TAG, "Edge TTS player error: $what/$extra")
                done.countDown()
                true
            }
            player.prepare()
            if (!alive(gen) || sequencer.epoch != epoch || muted) return
            playingId = lineId
            currentPlayer = player
            if (!isPaused) {
                player.start()
                onPlaybackStart?.invoke(lineId)
            }
            // wait for duration + margin; paused time does not count
            val durationMs = player.duration
            val limitMs = (if (durationMs > 0) durationMs.toLong() else 60_000L) + 3_000L
            var playedMs = 0L
            while (!done.await(200, TimeUnit.MILLISECONDS)) {
                if (muted || !alive(gen) || sequencer.epoch != epoch) break
                if (!isPaused) {
                    playedMs += 200
                    if (playedMs > limitMs) break
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "Edge TTS playback error: ${t.javaClass.simpleName} ${t.message.orEmpty()}")
        } finally {
            currentPlayer = null
            playbackDone = null
            player?.let { p ->
                runCatching { p.stop() }
                runCatching { p.release() }
            }
        }
    }

    // -------------------- controls --------------------

    override fun pause() {
        isPaused = true
        runCatching { currentPlayer?.takeIf { it.isPlaying }?.pause() }
        if (deviceFallback.isInitialized()) deviceFallback.value.pause()
    }

    override fun resume() {
        isPaused = false
        runCatching { currentPlayer?.let { it.start(); onPlaybackStart?.invoke(playingId) } }
        if (deviceFallback.isInitialized()) deviceFallback.value.resume()
    }

    override fun setMuted(value: Boolean) {
        muted = value
        if (value) stopAll()
    }

    override fun cycleSpeed(): Float {
        speed = when {
            speed < 1.1f -> 1.2f
            speed < 1.3f -> 1.4f
            else -> 1.0f
        }
        return speed
    }

    @Synchronized override fun stopAll() {
        // advance the sequence first: late results from old lines are never played
        sequencer.reset()
        queue.clear()
        isPaused = false
        playbackDone?.countDown()
        if (deviceFallback.isInitialized()) deviceFallback.value.stopAll()
    }

    override fun shutdown() {
        synchronized(this) {
            running = false
            generation++
        }
        stopAll()
        if (deviceFallback.isInitialized()) deviceFallback.value.shutdown()
    }

    companion object {
        private const val TAG = "KalemleCiz"
        private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"
        private const val FALLBACK_COOLDOWN_MS = 60_000L
        /** longer than connect 8s + synthesis 15s upper bound */
        private const val MAX_WAIT_MS = 30_000L
        private const val MAX_AUDIO_BYTES = 10 * 1024 * 1024

        internal fun escapeXml(input: String): String = buildString(input.length + 16) {
            for (ch in input) {
                when {
                    ch == '&' -> append("&amp;")
                    ch == '<' -> append("&lt;")
                    ch == '>' -> append("&gt;")
                    ch == '"' -> append("&quot;")
                    ch == '\'' -> append("&apos;")
                    ch.code < 0x20 && ch != '\t' && ch != '\n' && ch != '\r' -> Unit
                    else -> append(ch)
                }
            }
        }
    }
}
