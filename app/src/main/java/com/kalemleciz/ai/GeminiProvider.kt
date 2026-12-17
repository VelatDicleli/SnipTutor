package com.kalemleciz.ai

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiProvider : AiProvider {

    override val providerName = "gemini"

    override fun streamExplanation(
        request: AiRequest,
        onDelta: (String) -> Unit,
        onFirstToken: (ttftMs: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (Throwable) -> Unit
    ): CancelableRequest {
        val startNs = System.nanoTime()
        val ttftTimeoutSec = if (request.deepMode) 20L else 6L
        val client = baseClient.newBuilder()
            .connectTimeout(ttftTimeoutSec, TimeUnit.SECONDS)
            .readTimeout(STALL_TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()

        val url = "https://generativelanguage.googleapis.com/v1beta/models/" +
            "${request.modelId}:streamGenerateContent?alt=sse&key=${request.apiKey}"

        val httpRequest = Request.Builder()
            .url(url)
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
                        if (jsonText.isEmpty() || jsonText == "[DONE]") continue
                        try {
                            val chunk = JSONObject(jsonText)
                            val candidates = chunk.optJSONArray("candidates") ?: continue
                            val content = candidates.optJSONObject(0)?.optJSONObject("content") ?: continue
                            val parts = content.optJSONArray("parts") ?: continue
                            for (i in 0 until parts.length()) {
                                val text = parts.optJSONObject(i)?.optString("text") ?: continue
                                if (text.isEmpty()) continue
                                if (!firstTokenSent) {
                                    firstTokenSent = true
                                    onFirstToken(elapsedMs(startNs))
                                }
                                onDelta(text)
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
        val parts = JSONArray()

        if (request.isFollowUp) {
            parts.put(JSONObject().put("text", PromptRegistry.buildFollowUpUserText(request)))
            if (request.includeImageInFollowUp) {
                (request.payload as? QuestionPayload.ImageJpeg)?.let { payload ->
                    parts.put(inlineImage(payload.jpegBytes))
                }
            }
        } else {
            when (val payload = request.payload) {
                is QuestionPayload.TextOnly -> {
                    parts.put(JSONObject().put("text", PromptRegistry.buildInitialUserText(payload.contextPassage, payload.text)))
                }
                is QuestionPayload.ImageJpeg -> {
                    parts.put(JSONObject().put("text", PromptRegistry.buildInitialUserText(payload.contextPassage, null)))
                    parts.put(inlineImage(payload.jpegBytes))
                }
            }
        }

        val content = JSONObject().put("parts", parts)
        val generationConfig = JSONObject()
            .put("temperature", if (request.deepMode) 0.4 else 0.2)
            .put("maxOutputTokens", if (request.isFollowUp) 600 else 1800)

        return JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", PromptRegistry.buildSystemPrompt(request)))))
            .put("contents", JSONArray().put(content))
            .put("generationConfig", generationConfig)
    }

    private fun inlineImage(jpeg: ByteArray): JSONObject =
        JSONObject().put(
            "inline_data",
            JSONObject()
                .put("mime_type", "image/jpeg")
                .put("data", Base64.encodeToString(jpeg, Base64.NO_WRAP))
        )

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
        private const val STALL_TIMEOUT_SEC = 10L

        // Shared connection pool kept warm via HTTP/2 keep-alive
        val baseClient: OkHttpClient = OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(4, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .build()

        private fun elapsedMs(startNs: Long) = (System.nanoTime() - startNs) / 1_000_000
    }
}

class ProviderException(message: String) : Exception(message)
