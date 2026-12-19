package com.kalemleciz.ai

import okhttp3.Call
import org.json.JSONObject
import java.net.SocketTimeoutException
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal enum class StreamFormat { GEMINI, CLAUDE }

internal class AnswerStream(private val format: StreamFormat) {
    var complete = false
        private set
    private var hasText = false

    fun accept(data: String, emit: (String) -> Unit) {
        if (data == "[DONE]" || data.isBlank()) return
        val chunk = JSONObject(data)
        chunk.optJSONObject("error")?.let { throw ProviderException(it.optString("message", "API hatası")) }
        fun append(text: String) {
            if (text.isNotBlank()) hasText = true
            if (text.isNotEmpty()) emit(text)
        }
        when (format) {
            StreamFormat.GEMINI -> {
                val block = chunk.optJSONObject("promptFeedback")?.optString("blockReason")
                if (!block.isNullOrBlank()) throw ProviderException("İstek engellendi: $block")
                val candidate = chunk.optJSONArray("candidates")?.optJSONObject(0) ?: return
                val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
                if (parts != null) for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    if (!part.optBoolean("thought")) append(part.optString("text"))
                }
                when (val reason = candidate.optString("finishReason")) {
                    "" -> Unit
                    "STOP" -> complete = true
                    else -> throw ProviderException("Yanıt tamamlanamadı: $reason")
                }
            }
            StreamFormat.CLAUDE -> when (chunk.optString("type")) {
                "content_block_delta" -> append(chunk.getJSONObject("delta").optString("text"))
                "message_delta" -> when (val reason = chunk.getJSONObject("delta").optString("stop_reason")) {
                    "", "end_turn", "stop_sequence" -> Unit
                    else -> throw ProviderException("Yanıt tamamlanamadı: $reason")
                }
                "message_stop" -> complete = true
                "error" -> throw ProviderException("Yanıt alınamadı.")
            }
        }
    }

    fun checkComplete() {
        if (!hasText) throw ProviderException("Boş yanıt alındı.")
        if (!complete) throw ProviderException("Yanıt akışı yarıda kesildi.")
    }
}

private val deadlines = ScheduledThreadPoolExecutor(1) { task ->
    Thread(task, "answer-timeout").apply { isDaemon = true }
}.apply { removeOnCancelPolicy = true }

// Heartbeats and response headers do not count as model tokens.
private class TokenDeadline(private val call: Call) {
    private var timer: ScheduledFuture<*>? = null
    private var version = 0L
    @Volatile var expired = false
        private set

    @Synchronized fun arm(seconds: Long) {
        clear()
        val expected = version
        timer = deadlines.schedule({
            synchronized(this) {
                if (expected == version) {
                    expired = true
                    call.cancel()
                }
            }
        }, seconds, TimeUnit.SECONDS)
    }

    @Synchronized fun clear() {
        version++
        timer?.cancel(false)
    }
}

internal fun streamAnswer(
    call: Call, format: StreamFormat, firstSeconds: Long, startNs: Long,
    onDelta: (String) -> Unit, onFirstToken: (Long) -> Unit,
    onComplete: () -> Unit, onError: (Throwable) -> Unit
): CancelableRequest {
    val deadline = TokenDeadline(call)
    deadline.arm(firstSeconds)
    Thread {
        val stream = AnswerStream(format)
        var first = true
        val result = runCatching {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val snippet = runCatching { response.peekBody(1024).string().take(300) }.getOrDefault("")
                    throw ProviderException("HTTP ${response.code}: $snippet")
                }
                val source = response.body?.source() ?: throw ProviderException("Boş yanıt alındı.")
                while (!stream.complete && !call.isCanceled()) {
                    val line = source.readUtf8Line() ?: break
                    if (!line.startsWith("data:")) continue
                    stream.accept(line.removePrefix("data:").trim()) { text ->
                        deadline.arm(10)
                        if (first) {
                            first = false
                            onFirstToken((System.nanoTime() - startNs) / 1_000_000)
                        }
                        onDelta(text)
                    }
                }
                stream.checkComplete()
            }
        }
        deadline.clear()
        when {
            deadline.expired -> onError(SocketTimeoutException("Token timeout"))
            !call.isCanceled() -> result.fold({ onComplete() }, onError)
        }
    }.start()
    return LambdaCancelable { deadline.clear(); call.cancel() }
}
