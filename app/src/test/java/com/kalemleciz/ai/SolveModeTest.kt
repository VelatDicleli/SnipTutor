package com.kalemleciz.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SolveModeTest {
    @Test
    fun `badge reaches every mode once before returning to general`() {
        val modes = SubjectModule.entries
        val cycle = generateSequence(SubjectModule.OTO) { it.next() }.take(modes.size + 1).toList()
        assertEquals(modes.toSet(), cycle.dropLast(1).toSet())
        assertEquals(SubjectModule.OTO, cycle.last())
        assertEquals(modes.size, modes.map { it.badge }.distinct().size)
    }

    @Test
    fun `changing input or depth keeps the chosen template and voice policy`() {
        for (mode in SubjectModule.entries) {
            val request = AiRequest(
                1, mode, QuestionPayload.TextOnly("Test"),
                fastModelId = "fast", deepModelId = "deep", apiKey = ""
            )
            val normal = PromptRegistry.buildSystemPrompt(request)
            val deep = PromptRegistry.buildSystemPrompt(
                request.copy(payload = QuestionPayload.ImageJpeg(byteArrayOf()), deepMode = true)
            )
            assertTrue(normal.contains(PromptRegistry.modulePrompt(mode).trim()))
            assertEquals(normal + "\n\n" + PromptRegistry.DEEP_MODE.trim(), deep)
            assertEquals(mode.voiceChannel, normal.contains(PromptRegistry.VOICE_CHANNEL.trim()))
        }
    }

    @Test
    fun `graph mode preserves color and bypasses text recognition`() {
        assertFalse(SubjectModule.GRAFIK.preferGrayscale)
        assertFalse(SubjectModule.GRAFIK.preferOcr)
    }
}
