package com.kalemleciz.tts

/**
 * Unicode is preserved on screen; only the TTS copy is converted to natural Turkish.
 */
object SymbolNormalizer {

    private val replacements: List<Pair<Regex, String>> = listOf(
        Regex("%") to " yüzde ",
        Regex("−") to " eksi ",
        Regex("(?<=\\d)\\s*/\\s*(?=\\d)") to " bölü ",
        Regex("×") to " çarpı ",
        Regex("÷") to " bölü ",
        Regex("²") to " kare ",
        Regex("³") to " küp ",
        Regex("√") to " karekök ",
        Regex("→") to ", yani ",
        Regex("≠") to " eşit değildir ",
        Regex("≤") to " küçük eşittir ",
        Regex("≥") to " büyük eşittir ",
        Regex("°") to " derece ",
        Regex("π") to " pi ",
        Regex("=") to " eşittir ",
        Regex("(?<=^|\\s)([A-E])\\)") to "$1 şıkkı, "
    )

    fun forTts(line: String): String {
        var out = line
        for ((regex, replacement) in replacements) {
            out = regex.replace(out, replacement)
        }
        // collapse multiple spaces
        return out.replace(Regex(" {2,}"), " ").trim()
    }
}
