package com.kalemleciz.tts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineSequencerTest {

    @Test
    fun `lines play in order regardless of arrival order`() {
        val s = LineSequencer<String>()
        val a = s.allocate()
        val b = s.allocate()
        s.offer(b, "b")
        assertNull(s.poll())
        assertEquals(a, s.waitingSeq())
        s.offer(a, "a")
        assertEquals("a", s.poll()?.clip)
        assertEquals("b", s.poll()?.clip)
        assertNull(s.waitingSeq())
    }

    /**
     * Old bug: when a new question was selected while the teacher was speaking,
     * stopAll cleared the queue but did not advance the playback sequence;
     * the player waited forever for a line that would never arrive and stayed silent.
     */
    @Test
    fun `new lines after reset during speech play without getting stuck`() {
        val s = LineSequencer<String>()
        val first = s.allocate()
        s.allocate()
        val inFlight = s.allocate()
        s.allocate()
        s.offer(first, "1")
        assertEquals("1", s.poll()?.clip)

        s.reset()
        s.offer(inFlight, "old answer")
        assertNull(s.waitingSeq())

        val next = s.allocate()
        s.offer(next, "new answer")
        val taken = s.poll()
        assertEquals("new answer", taken?.clip)
        assertEquals(s.epoch, taken?.epoch)
        assertNull(s.poll())
    }

    @Test
    fun `line taken before reset carries the old epoch`() {
        val s = LineSequencer<String>()
        s.offer(s.allocate(), "x")
        val taken = s.poll()!!
        s.reset()
        assertNotEquals(s.epoch, taken.epoch)
    }

    @Test
    fun `missing line can be skipped`() {
        val s = LineSequencer<String>()
        val a = s.allocate()
        val b = s.allocate()
        s.offer(b, "b")
        assertTrue(s.skip(a))
        assertFalse(s.skip(a))
        assertEquals("b", s.poll()?.clip)
    }
}
