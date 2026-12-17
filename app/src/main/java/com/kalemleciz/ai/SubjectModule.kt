package com.kalemleciz.ai

enum class SubjectModule(
    val badge: String,
    val displayName: String,
    val preferOcr: Boolean,
    val preferGrayscale: Boolean,
    val maxLongEdgePx: Int,
    val jpegQuality: Int,
    val voiceChannel: Boolean = false
) {
    MAT("M", "Matematik / Geometri", preferOcr = false, preferGrayscale = true, maxLongEdgePx = 1024, jpegQuality = 80, voiceChannel = true),
    ING("İ", "İngilizce (YDS/YDT)", preferOcr = true, preferGrayscale = true, maxLongEdgePx = 1024, jpegQuality = 78),
    FEN("F", "Fen Bilimleri", preferOcr = false, preferGrayscale = false, maxLongEdgePx = 1024, jpegQuality = 80),
    SOZEL("S", "Sözel / Paragraf", preferOcr = true, preferGrayscale = true, maxLongEdgePx = 960, jpegQuality = 75),
    OTO("O", "Oto", preferOcr = false, preferGrayscale = false, maxLongEdgePx = 1024, jpegQuality = 78, voiceChannel = true);

    companion object {
        fun ordered() = entries.toList()
    }
}
