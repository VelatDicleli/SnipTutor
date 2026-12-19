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
            buildBody(request, model).toString()
        } finally {
            (request.payload as? QuestionPayload.ImageJpeg)?.wipe()
        }

        val httpRequest = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", request.apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("content-type", "application/json")
            .post(bodyString.toRequestBody(JSON_MEDIA))
            .build()

        return streamAnswer(
            client.newCall(httpRequest), StreamFormat.CLAUDE, ttftTimeoutSec, startNs,
            onDelta, onFirstToken, onComplete, onError
        )
    }

    private fun buildBody(request: AiRequest, model: String): JSONObject {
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
            .put("model", model)
            .put("max_tokens", if (request.isFollowUp) 600 else 1800)
            .put("stream", true)
            .put("system", PromptRegistry.buildSystemPrompt(request))
            .put("messages", JSONArray().put(message))
    }

    companion object {
        private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    }
}
