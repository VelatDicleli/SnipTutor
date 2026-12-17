package com.kalemleciz.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object InkColors {
    val Background = Color(0xFF10131A)
    val Surface = Color(0xFF171B26)
    val SurfaceRaised = Color(0xFF202636)
    val SurfaceSoft = Color(0xFF141925)
    val Highlighter = Color(0xFFFFC857)
    val HighlighterSoft = Color(0x33FFC857)
    val Cyan = Color(0xFF4FC3F7)
    val TextPrimary = Color(0xFFF4F1E8)
    val TextSecondary = Color(0xFF9AA3B2)
    val TextMuted = Color(0xFF697386)
    val Success = Color(0xFF9CE6A7)
    val SuccessSurface = Color(0xFF193225)
    val Error = Color(0xFFFF8A80)
    val ErrorSurface = Color(0xFF3A2025)
    val Outline = Color(0xFF303849)
    val InkOnHighlighter = Color(0xFF241A04)
}

private val InkColorScheme = darkColorScheme(
    primary = InkColors.Highlighter,
    onPrimary = InkColors.InkOnHighlighter,
    secondary = InkColors.Cyan,
    onSecondary = InkColors.InkOnHighlighter,
    background = InkColors.Background,
    onBackground = InkColors.TextPrimary,
    surface = InkColors.Surface,
    onSurface = InkColors.TextPrimary,
    surfaceVariant = InkColors.SurfaceRaised,
    onSurfaceVariant = InkColors.TextSecondary,
    outline = InkColors.Outline,
    error = InkColors.Error,
    onError = InkColors.InkOnHighlighter
)

@Composable
fun InkMaterialTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = InkColorScheme,
        content = content
    )
}
