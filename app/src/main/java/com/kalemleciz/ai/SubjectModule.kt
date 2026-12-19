package com.kalemleciz.ai

enum class SubjectModule(
    val badge: String,
    val shortName: String,
    val displayName: String,
    val preferOcr: Boolean,
    val preferGrayscale: Boolean,
    val maxLongEdgePx: Int,
    val jpegQuality: Int,
    val voiceChannel: Boolean = false
) {
    // Enum names are persisted in DataStore; keep the original keys across upgrades.
    OTO("G", "Genel", "Genel", preferOcr = false, preferGrayscale = false, maxLongEdgePx = 1024, jpegQuality = 78, voiceChannel = true),
    MAT("S", "Sayısal", "Sayısal · İşlem", preferOcr = false, preferGrayscale = true, maxLongEdgePx = 1024, jpegQuality = 80, voiceChannel = true),
    ING("D", "Dil", "Yabancı Dil", preferOcr = true, preferGrayscale = true, maxLongEdgePx = 1024, jpegQuality = 78),
    FEN("F", "Fen", "Fen · Kavram", preferOcr = false, preferGrayscale = false, maxLongEdgePx = 1024, jpegQuality = 80),
    SOZEL("P", "Paragraf", "Sözel · Paragraf", preferOcr = true, preferGrayscale = true, maxLongEdgePx = 960, jpegQuality = 75),
    GRAFIK("Ş", "Şekil", "Şekil · Grafik", preferOcr = false, preferGrayscale = false, maxLongEdgePx = 1280, jpegQuality = 85);

    fun next() = entries[(ordinal + 1) % entries.size]
}
