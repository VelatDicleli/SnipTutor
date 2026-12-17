package com.kalemleciz.overlay

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalemleciz.tts.TtsLineFilter
import com.kalemleciz.ui.InkColors
import com.kalemleciz.ui.InkMaterialTheme

/** Live in-card state — updated by OverlayController, observed by Compose. */
class AnswerCardState {
    val lines = mutableStateListOf<CardLine>()
    var streaming by mutableStateOf(false)
    var followUpStreaming by mutableStateOf(false)
    var telemetryText by mutableStateOf("")
    var moduleBadge by mutableStateOf("O")
    var errorText by mutableStateOf<String?>(null)
    var imageModeUsed by mutableStateOf("")     // "OCR" | "JPEG" | ""
    var hasImageInRam by mutableStateOf(false)
    var ttsSpeedLabel by mutableStateOf("1.0x")
    var ttsMuted by mutableStateOf(false)
    var ttsPaused by mutableStateOf(false)
    var feedbackText by mutableStateOf<String?>(null)
    var selectedLineId by mutableStateOf(-1L)
    var followUpOpen by mutableStateOf(false)
    var includeImageInFollowUp by mutableStateOf(false)
    var contextHoldActive by mutableStateOf(false)

    fun reset() {
        lines.clear()
        streaming = false
        followUpStreaming = false
        telemetryText = ""
        errorText = null
        feedbackText = null
        ttsPaused = false
        selectedLineId = -1L
        followUpOpen = false
        includeImageInFollowUp = false
    }
}

class CardLine(val id: Long, val isHocaNotu: Boolean) {
    var text by mutableStateOf("")
    var complete by mutableStateOf(false)
    val isVoice: Boolean get() = TtsLineFilter.isVoice(text)
}

/** All actions going from the card to OverlayController. */
interface CardActions {
    fun onCancel()
    fun onClose()
    fun onCopyAll()
    fun onCopySolution()
    fun onCopyHocaNotes()
    fun onCopyLine(line: CardLine)
    fun onLineExpand(line: CardLine)
    fun onDeepSolve()
    fun onReSolveWithModule()
    fun onFollowUpSend(question: String, includeImage: Boolean)
    fun onQuickChip(chip: String)
    fun onTtsPauseResume()
    fun onTtsReplay()
    fun onTtsMuteToggle()
    fun onTtsSpeedCycle()
    fun onClearContext()
    fun onOpenSettings()
    fun onDrag(dx: Float, dy: Float)
}

@Composable
fun AnswerFloatingCardContent(state: AnswerCardState, actions: CardActions) {
    InkMaterialTheme {
        Surface(
            color = InkColors.Surface.copy(alpha = 0.97f),
            shape = RoundedCornerShape(22.dp),
            tonalElevation = 8.dp,
            shadowElevation = 16.dp,
            border = BorderStroke(1.dp, InkColors.Outline.copy(alpha = 0.78f)),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .padding(5.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                DraggableHeader(state, actions)

                if (state.streaming || state.followUpStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
                    ) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(2.dp)),
                            color = InkColors.Highlighter,
                            trackColor = InkColors.SurfaceRaised
                        )
                        Spacer(Modifier.width(10.dp))
                        SmallChip("İptal", accent = true) { actions.onCancel() }
                    }
                }

                state.errorText?.let { err ->
                    Surface(
                        color = InkColors.ErrorSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = err,
                                color = InkColors.Error,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                modifier = Modifier.weight(1f)
                            )
                            if (err.contains("API", ignoreCase = true)) {
                                Spacer(Modifier.width(8.dp))
                                SmallChip("Ayarları aç") { actions.onOpenSettings() }
                            }
                        }
                    }
                }

                state.feedbackText?.let { feedback ->
                    Text(
                        text = feedback,
                        color = InkColors.Success,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(start = 3.dp, top = 2.dp, bottom = 2.dp)
                    )
                }

                if (state.contextHoldActive) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .background(InkColors.SurfaceRaised.copy(alpha = 0.72f), RoundedCornerShape(11.dp))
                            .padding(horizontal = 9.dp, vertical = 5.dp)
                    ) {
                        Text(
                            "Bağlam kayıtlı — sonraki sorulara ekleniyor",
                            color = InkColors.TextSecondary,
                            fontSize = 11.sp,
                            modifier = Modifier.weight(1f)
                        )
                        SmallChip("Bağlamı sil") { actions.onClearContext() }
                    }
                }

                AnswerLines(state, actions)
                ActionDock(state, actions)
                FollowUpSection(state, actions)
            }
        }
    }
}

@Composable
private fun DraggableHeader(state: AnswerCardState, actions: CardActions) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    actions.onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .width(38.dp)
                .height(4.dp)
                .background(InkColors.Outline, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .background(InkColors.Highlighter, RoundedCornerShape(9.dp))
                    .padding(horizontal = 9.dp, vertical = 4.dp)
            ) {
                Text(
                    state.moduleBadge,
                    color = InkColors.InkOnHighlighter,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.width(9.dp))
            Column {
                Text(
                    moduleNameForBadge(state.moduleBadge),
                    color = InkColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                if (state.imageModeUsed.isNotEmpty()) {
                    Text(
                        "${state.imageModeUsed} hattı",
                        color = InkColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            if (state.telemetryText.isNotEmpty()) {
                Text(
                    compactTelemetry(state.telemetryText),
                    color = InkColors.TextMuted,
                    fontSize = 10.sp,
                    modifier = Modifier.padding(end = 7.dp)
                )
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .semantics { contentDescription = "Cevap kartını kapat" }
                    .background(InkColors.SurfaceRaised, CircleShape)
                    .clickable { actions.onClose() }
            ) {
                Text("✕", color = InkColors.TextSecondary, fontSize = 15.sp)
            }
        }
    }
}

private fun moduleNameForBadge(badge: String): String = when (badge) {
    "M" -> "Matematik"
    "İ" -> "İngilizce"
    "F" -> "Fen"
    "S" -> "Sözel"
    else -> "Oto mod"
}

private fun compactTelemetry(text: String): String {
    val tokenPart = text.split("|").map { it.trim() }.firstOrNull { it.startsWith("İlk Token") }
    return tokenPart ?: text.split("|").firstOrNull()?.trim().orEmpty()
}

@Composable
private fun AnswerLines(state: AnswerCardState, actions: CardActions) {
    val configuration = LocalConfiguration.current
    val scroll = rememberScrollState()
    val maxContentHeight = (configuration.screenHeightDp * 0.46f).dp

    LaunchedEffect(state.lines.size, state.streaming) {
        if (state.streaming && state.lines.isNotEmpty()) {
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxContentHeight)
            .verticalScroll(scroll)
            .padding(vertical = 7.dp)
    ) {
        if (state.lines.isEmpty() && state.streaming) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 12.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = InkColors.Highlighter,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(9.dp))
                Column {
                    Text(
                        "Hoca soruyu okuyor…",
                        color = InkColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "İlk satır geldiğinde ses de başlar",
                        color = InkColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        if (state.lines.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 5.dp, start = 2.dp)
            ) {
                Text(
                    "Çözüm akışı",
                    color = InkColors.Highlighter,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "dokun: seç • uzun bas: kopyala",
                    color = InkColors.TextMuted,
                    fontSize = 10.sp
                )
            }
        }

        for (line in state.lines) {
            when {
                !line.isVoice -> LineBlock(line, state, actions)
                state.ttsMuted -> Text(
                    text = TtsLineFilter.spokenText(line.text),
                    color = InkColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    fontStyle = FontStyle.Italic,
                    modifier = Modifier.padding(start = 18.dp, end = 8.dp, bottom = 3.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LineBlock(line: CardLine, state: AnswerCardState, actions: CardActions) {
    val selected = state.selectedLineId == line.id
    val isAnswer = !line.isHocaNotu && line.text.startsWith("Cevap:")
    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        selected -> InkColors.HighlighterSoft
        line.isHocaNotu -> InkColors.SuccessSurface.copy(alpha = 0.82f)
        else -> Color.Transparent
    }

    Column(modifier = Modifier.padding(vertical = 1.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bg)
                .combinedClickable(
                    enabled = line.complete && !line.isHocaNotu,
                    onClick = {
                        state.selectedLineId = if (selected) -1L else line.id
                    },
                    onLongClick = {
                        actions.onCopyLine(line)
                    }
                )
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            if (!line.isHocaNotu) {
                Box(
                    modifier = Modifier
                        .padding(top = 5.dp, end = 7.dp)
                        .width(3.dp)
                        .height(14.dp)
                        .background(
                            if (selected) InkColors.Highlighter else InkColors.Outline,
                            RoundedCornerShape(2.dp)
                        )
                )
            }
            Text(
                text = line.text,
                color = when {
                    line.isHocaNotu -> InkColors.Success
                    isAnswer -> InkColors.Highlighter
                    else -> InkColors.TextPrimary
                },
                fontSize = 14.sp,
                lineHeight = 21.sp,
                fontWeight = when {
                    isAnswer -> FontWeight.Bold
                    line.isHocaNotu -> FontWeight.Medium
                    else -> FontWeight.Normal
                },
                modifier = Modifier.weight(1f)
            )
        }
        if (selected) {
            Row(modifier = Modifier.padding(start = 9.dp, top = 4.dp, bottom = 2.dp)) {
                SmallChip("Bu adımı aç", accent = true) {
                    state.selectedLineId = -1L
                    actions.onLineExpand(line)
                }
                Spacer(Modifier.width(6.dp))
                SmallChip("Satırı kopyala") {
                    state.selectedLineId = -1L
                    actions.onCopyLine(line)
                }
            }
        }
    }
}

@Composable
private fun ActionDock(state: AnswerCardState, actions: CardActions) {
    if (state.lines.isEmpty() && !state.streaming && !state.followUpStreaming) return

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(top = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state.lines.isNotEmpty()) {
            TransportButton(if (state.ttsPaused) "Sürdür" else "Duraklat") { actions.onTtsPauseResume() }
            TransportButton("Baştan") { actions.onTtsReplay() }
            TransportButton(if (state.ttsMuted) "Ses aç" else "Sessiz") { actions.onTtsMuteToggle() }
            TransportButton(state.ttsSpeedLabel) { actions.onTtsSpeedCycle() }
        }
        Spacer(Modifier.width(8.dp))
        if (state.lines.isNotEmpty()) {
            CopyMenu(state, actions)
            MoreActionsMenu(state, actions)
        }
    }
}

@Composable
private fun CopyMenu(state: AnswerCardState, actions: CardActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        SmallChip("Kopyala", accent = true) { open = true }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(InkColors.SurfaceRaised)
        ) {
            DropdownMenuItem(
                text = { Text("Tümünü kopyala", color = InkColors.TextPrimary) },
                onClick = {
                    open = false
                    actions.onCopyAll()
                }
            )
            DropdownMenuItem(
                text = { Text("Sadece çözüm", color = InkColors.TextPrimary) },
                onClick = {
                    open = false
                    actions.onCopySolution()
                }
            )
            if (state.lines.any { it.isHocaNotu }) {
                DropdownMenuItem(
                    text = { Text("Sadece hoca notu", color = InkColors.TextPrimary) },
                    onClick = {
                        open = false
                        actions.onCopyHocaNotes()
                    }
                )
            }
        }
    }
}

@Composable
private fun MoreActionsMenu(state: AnswerCardState, actions: CardActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        SmallChip("⋮") { open = true }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.background(InkColors.SurfaceRaised)
        ) {
            DropdownMenuItem(
                text = { Text("Derin çöz", color = InkColors.TextPrimary) },
                onClick = {
                    open = false
                    actions.onDeepSolve()
                }
            )
            DropdownMenuItem(
                text = { Text("Başka dersle çöz", color = InkColors.TextPrimary) },
                onClick = {
                    open = false
                    actions.onReSolveWithModule()
                }
            )
        }
    }
}

@Composable
private fun TransportButton(label: String, onClick: () -> Unit) {
    Surface(
        color = InkColors.SurfaceRaised,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, InkColors.Outline.copy(alpha = 0.65f)),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = InkColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun FollowUpSection(state: AnswerCardState, actions: CardActions) {
    if (state.streaming || state.lines.isEmpty()) return

    if (state.followUpStreaming) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 7.dp)
                .background(InkColors.SuccessSurface.copy(alpha = 0.55f), RoundedCornerShape(13.dp))
                .padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(15.dp),
                color = InkColors.Success,
                strokeWidth = 2.dp
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "Hoca notu yazıyor…",
                color = InkColors.Success,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }
        return
    }

    if (!state.followUpOpen) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 7.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(InkColors.SurfaceRaised)
                .clickable { state.followUpOpen = true }
                .padding(horizontal = 11.dp, vertical = 9.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(25.dp)
                    .background(InkColors.HighlighterSoft, CircleShape)
            ) {
                Text("?", color = InkColors.Highlighter, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Anlamadığın yeri sor",
                color = InkColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            Text(
                "Aç",
                color = InkColors.Highlighter,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 7.dp)
            .background(InkColors.SurfaceSoft, RoundedCornerShape(15.dp))
            .padding(9.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            SmallChip("Daha basit anlat") { actions.onQuickChip("Daha basit anlat") }
            if (state.moduleBadge == "İ") {
                SmallChip("Cümleyi çevir") {
                    actions.onQuickChip("Soru cümlesini anlam parçalarına böl ve her parçanın Türkçe karşılığını ayrı satırda ver.")
                }
                SmallChip("Kalıbı açıkla") {
                    actions.onQuickChip("İpucundaki dilbilgisi kalıbını veya bağlacı kısaca açıkla ve 1 kısa İngilizce örnek cümleyi Türkçesiyle ver.")
                }
            } else {
                SmallChip("Başka yolla çöz") { actions.onQuickChip("Başka yolla çöz") }
            }
            SmallChip("Neden bu şık değil?") { actions.onQuickChip("Neden bu şık değil?") }
            SmallChip("Benzer 1 örnek ver") { actions.onQuickChip("Benzer 1 örnek ver") }
        }

        val fieldState = remember { mutableStateOf("") }
        OutlinedTextField(
            value = fieldState.value,
            onValueChange = { fieldState.value = it },
            placeholder = { Text("Takıldığın yeri yaz…", fontSize = 13.sp) },
            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = InkColors.TextPrimary),
            shape = RoundedCornerShape(13.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 7.dp)
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            if (state.hasImageInRam) {
                SmallChip(
                    if (state.includeImageInFollowUp) "Görsel eklenecek" else "Görseli de ekle",
                    accent = state.includeImageInFollowUp
                ) {
                    state.includeImageInFollowUp = !state.includeImageInFollowUp
                }
                Spacer(Modifier.width(6.dp))
            }
            Spacer(Modifier.weight(1f))
            SmallChip("Vazgeç") { state.followUpOpen = false }
            Spacer(Modifier.width(6.dp))
            SmallChip("Gönder", accent = true) {
                val q = fieldState.value.trim()
                if (q.isNotEmpty()) {
                    fieldState.value = ""
                    state.followUpOpen = false
                    actions.onFollowUpSend(q, state.includeImageInFollowUp)
                }
            }
        }
    }
}

@Composable
private fun SmallChip(label: String, accent: Boolean = false, onClick: () -> Unit) {
    Surface(
        color = if (accent) InkColors.Highlighter else InkColors.SurfaceRaised,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(
            1.dp,
            if (accent) InkColors.Highlighter else InkColors.Outline.copy(alpha = 0.7f)
        ),
        modifier = Modifier
            .defaultMinSize(minHeight = 36.dp)
            .clickable { onClick() }
    ) {
        Text(
            text = label,
            color = if (accent) InkColors.InkOnHighlighter else InkColors.TextSecondary,
            fontSize = 11.sp,
            fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
        )
    }
}
