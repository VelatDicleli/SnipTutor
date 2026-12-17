package com.kalemleciz.ai

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class ClaudeProvider : AiProvider {

    override val providerName = "claude"

    override fun streamExplanation(
        request: AiRequest,
        onDelta: (String) -> Unit,
        onFirstToken: (ttftMs: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (Throwable) -> Unit
    ): CancelableRequest {
        val startNs = System.nanoTime()
        val ttftTimeoutSec = if (request.deepMode) 20L else 6L
        val client = GeminiProvider.baseClient.newBuilder()
            .connectTimeout(ttftTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(STALL_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()

        val httpRequest = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", request.apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("content-type", "application/json")
            .post(buildBody(request).toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = client.newCall(httpRequest)
        val cancelable = LambdaCancelable { call.cancel() }

        Thread {
            var firstTokenSent = false
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) {
                        val errBody = response.body?.string()?.take(300) ?: ""
                        onError(ProviderException("HTTP ${response.code}: $errBody"))
                        return@use
                    }
                    val source = response.body?.source() ?: run {
                        onError(ProviderException("Empty response body")); return@use
                    }
                    while (!source.exhausted()) {
                        val line = source.readUtf8Line() ?: continue
                        if (!line.startsWith("data:")) continue
                        val jsonText = line.removePrefix("data:").trim()
                        if (jsonText.isEmpty()) continue
                        try {
                            val chunk = JSONObject(jsonText)
                            if (chunk.optString("type") == "content_block_delta") {
                                val delta = chunk.optJSONObject("delta") ?: continue
                                val text = delta.optString("text")
                                if (text.isEmpty()) continue
                                if (!firstTokenSent) {
                                    firstTokenSent = true
                                    onFirstToken((System.nanoTime() - startNs) / 1_000_000)
                                }
                                onDelta(text)
                            } else if (chunk.optString("type") == "error") {
                                val err = chunk.optJSONObject("error")?.optString("message") ?: "unknown error"
                                onError(ProviderException(err))
                                return@use
                            }
                        } catch (_: Exception) {
                            // malformed SSE line: skip
                        }
                    }
                    onComplete()
                }
            } catch (t: Throwable) {
                if (!call.isCanceled()) onError(t)
            }
        }.start()

        return cancelable
    }

    private fun buildBody(request: AiRequest): JSONObject {
        val contentParts = JSONArray()

        fun putImage(jpeg: ByteArray) {
            contentParts.put(
                JSONObject().put("type", "image").put(
                    "source",
                    JSONObject()
                        .put("type", "base64")
                        .put("media_type", "image/jpeg")
                        .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
                )
            )
        }

        fun putText(text: String) {
            contentParts.put(JSONObject().put("type", "text").put("text", text))
        }

        if (request.isFollowUp) {
            if (request.includeImageInFollowUp) {
                (request.payload as? QuestionPayload.ImageJpeg)?.let { putImage(it.jpegBytes) }
            }
            putText(PromptRegistry.buildFollowUpUserText(request))
        } else {
            when (val payload = request.payload) {
                is QuestionPayload.TextOnly ->
                    putText(PromptRegistry.buildInitialUserText(payload.contextPassage, payload.text))
                is QuestionPayload.ImageJpeg -> {
                    putImage(payload.jpegBytes)
                    putText(PromptRegistry.buildInitialUserText(payload.contextPassage, null))
                }
            }
        }

        val message = JSONObject()
            .put("role", "user")
            .put("content", contentParts)

        return JSONObject()
            .put("model", request.modelId)
            .put("max_tokens", if (request.isFollowUp) 600 else 1800)
            .put("stream", true)
            .put("system", PromptRegistry.buildSystemPrompt(request))
            .put("messages", JSONArray().put(message))
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val STALL_TIMEOUT_SEC = 10L
    }
}
