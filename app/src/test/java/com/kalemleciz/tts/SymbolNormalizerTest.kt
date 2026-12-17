package com.kalemleciz.tts

import org.junit.Assert.assertEquals
import org.junit.Test

class SymbolNormalizerTest {

    @Test
    fun `percent, minus and fractions are spoken`() {
        assertEquals("yüzde 20 indirim", SymbolNormalizer.forTts("%20 indirim"))
        assertEquals("x eşittir eksi 5", SymbolNormalizer.forTts("x = −5"))
        assertEquals("3 bölü 4 + 1 bölü 4", SymbolNormalizer.forTts("3/4 + 1/4"))
        assertEquals("birim/gün", SymbolNormalizer.forTts("birim/gün"))
    }
}
