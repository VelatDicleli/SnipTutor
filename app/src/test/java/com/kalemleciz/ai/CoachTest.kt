package com.kalemleciz.ai

import com.kalemleciz.overlay.AnswerCardState
import com.kalemleciz.tts.EdgeTtsEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachTest {
    private val request = AiRequest(1, SubjectModule.MAT, QuestionPayload.TextOnly("example"),
        fastModelId = "fast", deepModelId = "deep", apiKey = "")

    @Test fun splitCommandsNeverBecomeSpeechOrCopiedText() {
        val card = AnswerCardState()
        val spoken = mutableListOf<String>()
        val input = "Soru: test\n  @line 900 30 0 500\r\nSes: Bak.\nSon."
        input.forEach { c -> card.appendDelta(c.toString()) { spoken.add(it.text) } }
        card.finishLine { spoken.add(it.text) }
        assertEquals(listOf("Soru: test", "Ses: Bak.", "Son."), spoken)
        assertEquals(spoken, card.lines.map { it.text })
        assertEquals(listOf(null, "@line 900 30 0 500", null), card.lines.map { it.mark })
    }

    @Test fun pendingCommandsDoNotCrossRequests() {
        val card = AnswerCardState()
        card.appendDelta("@word test\n") {}
        card.clearCommands()
        card.appendDelta("Next\n") {}
        assertNull(card.lines.single().mark)
    }

    @Test fun validatesGeometryAndKnownWords() {
        val box = TeachingMark("@highlight", 1, 2, 3, 4)
        val words = mapOf("although" to box)
        assertEquals(box, TeachingMark.parse("@word although", words))
        assertEquals(box, TeachingMark.parse("@highlight 1 2 3 4", words))
        assertEquals(900, TeachingMark.parse("@line 900 0 0 1000", words)?.x1)
        listOf("@word unknown", "@line 1 -1 4 8", "@oval 0 0 4 1001", "@oval 5 2 4 8",
            "@line 3 4 3 4", "@line 0 1 x y", "@other 1 2 3 4").forEach {
            assertNull(TeachingMark.parse(it, words))
        }
    }

    @Test fun promptsUseOnlyApplicableMarkProtocolAndRankedLabels() {
        val plain = PromptRegistry.buildSystemPrompt(request)
        assertFalse(plain.contains("@word"))
        assertFalse(plain.contains(StudyTopic.FRACTIONS.label))
        val personal = request.copy(teachingMarks = true,
            studyTopics = mapOf(StudyTopic.FRACTIONS to 17, StudyTopic.GEOMETRY to 38))
        val ocr = PromptRegistry.buildSystemPrompt(personal)
        assertTrue(ocr.contains("@word"))
        assertFalse(ocr.contains("@line"))
        val image = PromptRegistry.buildSystemPrompt(personal.copy(
            followUpQuestion = "why", payload = QuestionPayload.ImageJpeg(byteArrayOf())))
        assertTrue(image.contains("@line"))
        assertFalse(image.contains("@word"))
        for (prompt in listOf(ocr, image)) {
            assertTrue(prompt.contains("Geometri, Kesirler"))
            assertFalse(prompt.contains("38"))
        }
    }

    @Test fun requestRedactsApiKeyAndValidatesModelId() {
        val withSecret = request.copy(apiKey = "sk-secret-token-123456")
        assertFalse(withSecret.toString().contains("sk-secret-token-123456"))
        assertEquals("gemini-3.1-flash-lite", AiRequest.requireValidModelId(" gemini-3.1-flash-lite "))
        assertEquals("claude-sonnet-4-5", AiRequest.requireValidModelId("claude-sonnet-4-5"))
        for (bad in listOf("", "../v1beta/other", "gemini?key=leak", "model#frag", "bad space", "a/b")) {
            assertFalse(AiRequest.isValidModelId(bad))
            assertThrows(ProviderException::class.java) { AiRequest.requireValidModelId(bad) }
        }
    }

    @Test fun ssmlEscapeHandlesEntitiesQuotesAndControlChars() {
        val raw = "a & b <tag attr='1' \"2\">\u0000\u0007\nok"
        assertEquals("a &amp; b &lt;tag attr=&apos;1&apos; &quot;2&quot;&gt;\nok", EdgeTtsEngine.escapeXml(raw))
    }
}
