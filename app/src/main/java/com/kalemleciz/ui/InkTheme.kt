package com.kalemleciz.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object InkColors {
    val Background = Color(0xFF10131A)
    val Surface = Color(0xFF171B26)
    val SurfaceRaised = Color(0xFF202636)
    val SurfaceSoft = Color(0xFF131722)
    val Highlighter = Color(0xFFFFC857)
    val HighlighterSoft = Color(0x33FFC857)
    val HighlighterGlow = Color(0x1AFFC857)
    val Cyan = Color(0xFF4FC3F7)
    val TextPrimary = Color(0xFFF4F1E8)
    val TextSecondary = Color(0xFF9AA3B2)
    val TextMuted = Color(0xFF697386)
    val Success = Color(0xFF9CE6A7)
    val SuccessSurface = Color(0xFF193225)
    val Error = Color(0xFFFF8A80)
    val ErrorSurface = Color(0xFF3A2025)
    val Outline = Color(0xFF303849)
    val OutlineBright = Color(0xFF434E66)
    val InkOnHighlighter = Color(0xFF241A04)
}

object InkShapes {
    val Card = RoundedCornerShape(22.dp)
    val Panel = RoundedCornerShape(14.dp)
    val Tag = RoundedCornerShape(7.dp)
    val Pill = CircleShape
}

enum class InkIconKind {
    PLAY, PAUSE, REPLAY, VOLUME_ON, VOLUME_OFF, MIC, SPARKLE, COPY, FLAG, LAYERS
}

@Composable
fun InkIcon(kind: InkIconKind, tint: Color, size: Dp = 13.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = (w * 0.135f).coerceAtLeast(1.5f)
        val stroke = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (kind) {
            InkIconKind.PLAY -> {
                val p = Path().apply {
                    moveTo(w * 0.28f, h * 0.18f)
                    lineTo(w * 0.80f, h * 0.50f)
                    lineTo(w * 0.28f, h * 0.82f)
                    close()
                }
                drawPath(p, color = tint)
            }
            InkIconKind.PAUSE -> {
                drawLine(tint, Offset(w * 0.33f, h * 0.20f), Offset(w * 0.33f, h * 0.80f), strokeWidth = sw * 1.25f, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.67f, h * 0.20f), Offset(w * 0.67f, h * 0.80f), strokeWidth = sw * 1.25f, cap = StrokeCap.Round)
            }
            InkIconKind.REPLAY -> {
                drawArc(
                    color = tint,
                    startAngle = -55f,
                    sweepAngle = 295f,
                    useCenter = false,
                    topLeft = Offset(w * 0.16f, h * 0.18f),
                    size = Size(w * 0.68f, h * 0.68f),
                    style = stroke
                )
                val arrow = Path().apply {
                    moveTo(w * 0.52f, h * 0.08f)
                    lineTo(w * 0.74f, h * 0.22f)
                    lineTo(w * 0.52f, h * 0.35f)
                }
                drawPath(arrow, color = tint, style = stroke)
            }
            InkIconKind.VOLUME_ON -> {
                val spk = Path().apply {
                    moveTo(w * 0.14f, h * 0.38f)
                    lineTo(w * 0.32f, h * 0.38f)
                    lineTo(w * 0.54f, h * 0.20f)
                    lineTo(w * 0.54f, h * 0.80f)
                    lineTo(w * 0.32f, h * 0.62f)
                    lineTo(w * 0.14f, h * 0.62f)
                    close()
                }
                drawPath(spk, color = tint, style = stroke)
                drawArc(
                    color = tint,
                    startAngle = -45f,
                    sweepAngle = 90f,
                    useCenter = false,
                    topLeft = Offset(w * 0.44f, h * 0.26f),
                    size = Size(w * 0.42f, h * 0.48f),
                    style = stroke
                )
            }
            InkIconKind.VOLUME_OFF -> {
                val spk = Path().apply {
                    moveTo(w * 0.12f, h * 0.38f)
                    lineTo(w * 0.28f, h * 0.38f)
                    lineTo(w * 0.48f, h * 0.20f)
                    lineTo(w * 0.48f, h * 0.80f)
                    lineTo(w * 0.28f, h * 0.62f)
                    lineTo(w * 0.12f, h * 0.62f)
                    close()
                }
                drawPath(spk, color = tint, style = stroke)
                drawLine(tint, Offset(w * 0.64f, h * 0.35f), Offset(w * 0.88f, h * 0.65f), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(tint, Offset(w * 0.88f, h * 0.35f), Offset(w * 0.64f, h * 0.65f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            InkIconKind.MIC -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.34f, h * 0.12f),
                    size = Size(w * 0.32f, h * 0.48f),
                    cornerRadius = CornerRadius(w * 0.16f, w * 0.16f),
                    style = stroke
                )
                drawArc(
                    color = tint,
                    startAngle = 0f,
                    sweepAngle = 180f,
                    useCenter = false,
                    topLeft = Offset(w * 0.20f, h * 0.32f),
                    size = Size(w * 0.60f, h * 0.44f),
                    style = stroke
                )
                drawLine(tint, Offset(w * 0.50f, h * 0.76f), Offset(w * 0.50f, h * 0.90f), strokeWidth = sw, cap = StrokeCap.Round)
            }
            InkIconKind.SPARKLE -> {
                val star = Path().apply {
                    moveTo(w * 0.50f, h * 0.10f)
                    quadraticTo(w * 0.52f, h * 0.48f, w * 0.90f, h * 0.50f)
                    quadraticTo(w * 0.52f, h * 0.52f, w * 0.50f, h * 0.90f)
                    quadraticTo(w * 0.48f, h * 0.52f, w * 0.10f, h * 0.50f)
                    quadraticTo(w * 0.48f, h * 0.48f, w * 0.50f, h * 0.10f)
                    close()
                }
                drawPath(star, color = tint, style = stroke)
            }
            InkIconKind.COPY -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.32f, h * 0.28f),
                    size = Size(w * 0.52f, h * 0.58f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                    style = stroke
                )
                val back = Path().apply {
                    moveTo(w * 0.24f, h * 0.68f)
                    lineTo(w * 0.18f, h * 0.68f)
                    lineTo(w * 0.18f, h * 0.16f)
                    lineTo(w * 0.66f, h * 0.16f)
                    lineTo(w * 0.66f, h * 0.22f)
                }
                drawPath(back, color = tint, style = stroke)
            }
            InkIconKind.FLAG -> {
                drawLine(tint, Offset(w * 0.24f, h * 0.14f), Offset(w * 0.24f, h * 0.88f), strokeWidth = sw, cap = StrokeCap.Round)
                val banner = Path().apply {
                    moveTo(w * 0.24f, h * 0.18f)
                    lineTo(w * 0.80f, h * 0.26f)
                    lineTo(w * 0.66f, h * 0.42f)
                    lineTo(w * 0.80f, h * 0.58f)
                    lineTo(w * 0.24f, h * 0.58f)
                }
                drawPath(banner, color = tint, style = stroke)
            }
            InkIconKind.LAYERS -> {
                val top = Path().apply {
                    moveTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.86f, h * 0.36f)
                    lineTo(w * 0.50f, h * 0.56f)
                    lineTo(w * 0.14f, h * 0.36f)
                    close()
                }
                drawPath(top, color = tint, style = stroke)
                val bot = Path().apply {
                    moveTo(w * 0.16f, h * 0.62f)
                    lineTo(w * 0.50f, h * 0.82f)
                    lineTo(w * 0.84f, h * 0.62f)
                }
                drawPath(bot, color = tint, style = stroke)
            }
        }
    }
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
