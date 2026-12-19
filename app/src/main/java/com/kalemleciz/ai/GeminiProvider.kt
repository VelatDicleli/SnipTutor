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
            .readTimeout(0, TimeUnit.SECONDS) // streamAnswer enforces token deadlines
            .build()

        val model = try {
            AiRequest.requireValidModelId(request.modelId)
        } catch (e: ProviderException) {
            (request.payload as? QuestionPayload.ImageJpeg)?.wipe()
            onError(e)
            return LambdaCancelable {}
        }

        val bodyString = try {
            buildBody(request).toString()
        } finally {
            (request.payload as? QuestionPayload.ImageJpeg)?.wipe()
        }

        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:streamGenerateContent?alt=sse"

        val httpRequest = Request.Builder()
            .url(url)
            .header("x-goog-api-key", request.apiKey)
            .post(bodyString.toRequestBody(JSON_MEDIA))
            .build()

        return streamAnswer(
            client.newCall(httpRequest), StreamFormat.GEMINI, ttftTimeoutSec, startNs,
            onDelta, onFirstToken, onComplete, onError
        )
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

        // Shared connection pool kept warm via HTTP/2 keep-alive
        val baseClient: OkHttpClient = OkHttpClient.Builder()
            .connectionPool(okhttp3.ConnectionPool(4, 5, TimeUnit.MINUTES))
            .retryOnConnectionFailure(true)
            .build()

    }
}

class ProviderException(message: String) : Exception(message)
