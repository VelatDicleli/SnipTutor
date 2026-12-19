package com.kalemleciz.ai

sealed class QuestionPayload {
    data class TextOnly(
        val text: String,
        val contextPassage: String? = null
    ) : QuestionPayload()

    data class ImageJpeg(
        val jpegBytes: ByteArray,
        val contextPassage: String? = null
    ) : QuestionPayload() {
        fun wipe() = jpegBytes.fill(0)
    }
}

data class AiRequest(
    val requestId: Long,
    val module: SubjectModule,
    val payload: QuestionPayload,
    val deepMode: Boolean = false,
    val followUpQuestion: String? = null,
    val selectedLineText: String? = null,
    val includeImageInFollowUp: Boolean = false,
    val priorAnswerText: String? = null,
    val fastModelId: String,
    val deepModelId: String,
    val apiKey: String,
    val teachingMarks: Boolean = false,
    val studyTopics: Map<StudyTopic, Int> = emptyMap()
) {
    val isFollowUp: Boolean get() = followUpQuestion != null || selectedLineText != null
    val modelId: String get() = if (deepMode) deepModelId else fastModelId

    override fun toString(): String =
        "AiRequest(requestId=$requestId, module=$module, deepMode=$deepMode, isFollowUp=$isFollowUp, modelId=$modelId, apiKey=***)"

    companion object {
        private val MODEL_ID_REGEX = Regex("^[A-Za-z0-9._-]{1,128}$")

        fun isValidModelId(modelId: String): Boolean = MODEL_ID_REGEX.matches(modelId)

        fun requireValidModelId(modelId: String): String {
            val trimmed = modelId.trim()
            if (!isValidModelId(trimmed)) throw ProviderException("Geçersiz model adı.")
            return trimmed
        }
    }
}

interface CancelableRequest {
    fun cancel()
}

internal class LambdaCancelable(private val fn: () -> Unit) : CancelableRequest {
    override fun cancel() = fn()
}

interface AiProvider {
    val providerName: String

    fun streamExplanation(
        request: AiRequest,
        onDelta: (String) -> Unit,
        onFirstToken: (ttftMs: Long) -> Unit,
        onComplete: () -> Unit,
        onError: (Throwable) -> Unit
    ): CancelableRequest
}
