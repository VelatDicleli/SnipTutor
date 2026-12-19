package com.kalemleciz.tts

import com.kalemleciz.ai.SubjectModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TtsLineFilterTest {

    private fun spoken(text: String, module: SubjectModule = SubjectModule.ING, teacherNote: Boolean = false) =
        TtsLineFilter.isSpoken(text, module, teacherNote)

    @Test
    fun `teacher lines are spoken in a YDS solution`() {
        assertTrue(spoken("Cevap: C) \"saves\" — pahalı olmasına rağmen bir kazanç bekliyoruz."))
        assertTrue(spoken("İşaretin: E işaretlemişsin; \"wastes\" zıtlığı bozuyor."))
        assertTrue(spoken("İpucu: \"Although\" zıtlık bağlacı."))
        assertTrue(spoken("Anlam: Yeni yöntem maliyetli olsa da zaman kazandırır."))
        assertTrue(spoken("Çeldirici: D) \"requires\" — zıtlık kurmuyor."))
    }

    @Test
    fun `question, option elimination and word lines stay silent`() {
        assertFalse(spoken("Soru: Although the new method is costly, it _____ time."))
        assertFalse(spoken("A) delays — geciktirir; zıtlık kurmaz."))
        assertFalse(spoken("  E) wastes — boşa harcar."))
        assertFalse(spoken("Kelime: significant — önemli, kayda değer"))
        assertFalse(spoken("   "))
    }

    @Test
    fun `option elimination keeps being read in other modules`() {
        assertTrue(spoken("A) yanlış çünkü birim hatalı.", SubjectModule.FEN))
        assertTrue(spoken("B) düşer, paragrafta geçmiyor.", SubjectModule.SOZEL))
        assertTrue(spoken("C) yanlış çünkü...", SubjectModule.OTO))
        assertFalse(spoken("Soru: 2x + 6 = 14 ise x kaçtır?", SubjectModule.MAT))
    }

    @Test
    fun `in teacher notes only the question line stays silent`() {
        assertTrue(spoken("A) delays burada olumsuz anlam taşıyor.", teacherNote = true))
        assertTrue(spoken("Kelime: costly — maliyetli", teacherNote = true))
        assertFalse(spoken("Soru: tekrar", teacherNote = true))
    }

    @Test
    fun `in voice channel only voice lines are read`() {
        val mat = SubjectModule.MAT
        assertTrue(TtsLineFilter.isSpoken("Ses: Bu klasik bir işçi problemi.", mat, false, voiceOnly = true))
        assertFalse(TtsLineFilter.isSpoken("1. 12 ÷ 6 = 2 birim/gün", mat, false, voiceOnly = true))
        assertFalse(TtsLineFilter.isSpoken("Cevap: B) 4", mat, false, voiceOnly = true))
        assertTrue(TtsLineFilter.isSpoken("Cevap: B) 4", mat, false, voiceOnly = false))
        assertTrue(TtsLineFilter.isSpoken("Daha sade anlatayım.", mat, true, voiceOnly = true))
        assertEquals("Cevap B, dört gün.", TtsLineFilter.spokenText("  Ses:  Cevap B, dört gün."))
    }
}
