package com.kalemleciz.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerStreamTest {
    @Test fun geminiFinalChunkIncludesTextButNotThoughts() {
        val stream = AnswerStream(StreamFormat.GEMINI)
        val lines = mutableListOf<String>()
        stream.accept("""{"candidates":[{"content":{"parts":[{"thought":true,"text":"hidden"},{"text":"42"}]},"finishReason":"STOP"}]}""") {
            lines.add(it)
        }
        stream.checkComplete()
        assertEquals(listOf("42"), lines)
    }

    @Test fun blockedOrTruncatedGeminiIsNotSuccess() {
        for (data in listOf(
            """{"promptFeedback":{"blockReason":"SAFETY"}}""",
            """{"candidates":[{"finishReason":"MAX_TOKENS"}]}""",
            """{"candidates":[{"finishReason":"STOP"}]}"""
        )) {
            val stream = AnswerStream(StreamFormat.GEMINI)
            assertThrows(ProviderException::class.java) {
                stream.accept(data) {}
                stream.checkComplete()
            }
        }
    }

    @Test fun claudeRequiresMessageStopEvenAfterText() {
        val stream = AnswerStream(StreamFormat.CLAUDE)
        stream.accept("""{"type":"content_block_delta","delta":{"text":"answer"}}""") {}
        stream.accept("""{"type":"ping"}""") {}
        assertThrows(ProviderException::class.java) { stream.checkComplete() }
        stream.accept("""{"type":"message_stop"}""") {}
        stream.checkComplete()
    }

    @Test fun claudeTokenLimitAndErrorsAreReported() {
        for (data in listOf(
            """{"type":"message_delta","delta":{"stop_reason":"max_tokens"}}""",
            """{"type":"error","error":{"message":"overloaded"}}"""
        )) {
            assertThrows(ProviderException::class.java) { AnswerStream(StreamFormat.CLAUDE).accept(data) {} }
        }
    }

    @Test fun followUpIncludesOriginalPassageOcrAndEarlierTurns() {
        val request = AiRequest(
            1, SubjectModule.ING, QuestionPayload.TextOnly("original", "passage"),
            priorAnswerText = "Soru: why?\nHoca Notu:\nbecause", followUpQuestion = "again?",
            fastModelId = "", deepModelId = "", apiKey = ""
        )
        val prompt = PromptRegistry.buildFollowUpUserText(request)
        for (part in listOf("original", "passage", "why?", "because", "again?")) assertTrue(part in prompt)
        val image = request.copy(payload = QuestionPayload.ImageJpeg(byteArrayOf(), "passage"))
        assertTrue("passage" in PromptRegistry.buildFollowUpUserText(image))
    }
}
