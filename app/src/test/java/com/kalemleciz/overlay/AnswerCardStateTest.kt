package com.kalemleciz.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnswerCardStateTest {
    @Test fun closeMidLineDoesNotSwallowFirstLineOfNextAnswer() {
        val card = AnswerCardState()
        val spoken = mutableListOf<String>()
        card.appendDelta("previous") { spoken.add(it.text) }
        card.reset()
        card.appendDelta("new\nsecond") { spoken.add(it.text) }
        card.finishLine { spoken.add(it.text) }
        assertEquals(listOf("new", "second"), spoken)
        assertEquals(spoken, card.lines.map { it.text })
    }

    @Test fun cancelledLineStaysVisibleWithoutPlaybackAndFollowUpStartsFresh() {
        val card = AnswerCardState()
        val spoken = mutableListOf<String>()
        card.appendDelta("first\npar") { spoken.add(it.text) }
        card.appendDelta("tial") { spoken.add(it.text) }
        card.finishLine()
        card.followUpStreaming = true
        card.appendDelta("note\n") { spoken.add(it.text) }
        assertEquals(listOf("first", "note"), spoken)
        assertEquals("partial", card.lines[1].text)
        assertTrue(card.lines.all { it.complete })
        assertTrue(card.lines.last().isTeacherNote)
    }
}
