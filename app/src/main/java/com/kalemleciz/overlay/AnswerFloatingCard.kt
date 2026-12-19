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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kalemleciz.ai.StudyTopic
import com.kalemleciz.ai.SubjectModule
import com.kalemleciz.tts.TtsLineFilter
import com.kalemleciz.ui.InkColors
import com.kalemleciz.ui.InkIcon
import com.kalemleciz.ui.InkIconKind
import com.kalemleciz.ui.InkMaterialTheme
import com.kalemleciz.ui.InkShapes

/** Live in-card state — updated by OverlayController, observed by Compose. */
class AnswerCardState {
    var memoryEnabled by mutableStateOf(false)
    private var command: String? = null
    private var leadingSpace = ""
    private var pendingMark: String? = null
    val lines = mutableStateListOf<CardLine>()
    var streaming by mutableStateOf(false)
    var followUpStreaming by mutableStateOf(false)
    var telemetryText by mutableStateOf("")
    var module by mutableStateOf(SubjectModule.OTO)
    var errorText by mutableStateOf<String?>(null)
    var imageModeUsed by mutableStateOf("")     // "OCR" | "JPEG" | ""
    var hasImageInRam by mutableStateOf(false)
    var ttsSpeedLabel by mutableStateOf("1.0x")
    var ttsMuted by mutableStateOf(false)
    var ttsPaused by mutableStateOf(false)
    var activeSpokenLineId by mutableStateOf(-1L)
    var feedbackText by mutableStateOf<String?>(null)
    var selectedLineId by mutableStateOf(-1L)
    var followUpOpen by mutableStateOf(false)
    var includeImageInFollowUp by mutableStateOf(false)
    var contextHoldActive by mutableStateOf(false)
    var contextOnlyMode by mutableStateOf(false)
    var contextCharCount by mutableStateOf(0)
    var minimized by mutableStateOf(false)
    private var nextLineId = 0L

    fun addLine(text: String, note: Boolean, complete: Boolean = true): CardLine {
        val line = CardLine(++nextLineId, note)
        line.text = text
        line.complete = complete
        lines.add(line)
        return line
    }

    private fun unfinished() = lines.lastOrNull()?.takeUnless { it.complete }

    fun appendDelta(delta: String, onComplete: (CardLine) -> Unit) {
        var start = 0
        while (start < delta.length) {
            val end = delta.indexOf('\n', start).let { if (it < 0) delta.length else it }
            if (end > start) {
                val chunk = leadingSpace + delta.substring(start, end)
                leadingSpace = ""
                if (command == null && unfinished() == null && chunk.isBlank()) {
                    leadingSpace = chunk.take(32)
                } else if (command != null || (unfinished() == null && chunk.trimStart().startsWith("@"))) {
                    command = (command.orEmpty() + chunk).take(100)
                } else {
                    val line = unfinished() ?: addLine("", followUpStreaming, complete = false)
                    line.text += chunk
                }
            }
            if (end < delta.length) finishLine(onComplete)
            start = end + 1
        }
    }

    fun finishLine(onComplete: (CardLine) -> Unit = {}) {
        leadingSpace = ""
        command?.let {
            pendingMark = it.trim()
            command = null
            return
        }
        val line = unfinished() ?: return
        line.mark = pendingMark
        pendingMark = null
        line.complete = true
        onComplete(line)
    }

    fun reset() {
        clearCommands()
        lines.clear()
        streaming = false
        followUpStreaming = false
        telemetryText = ""
        hasImageInRam = false
        imageModeUsed = ""
        errorText = null
        feedbackText = null
        ttsPaused = false
        activeSpokenLineId = -1L
        selectedLineId = -1L
        followUpOpen = false
        includeImageInFollowUp = false
        contextOnlyMode = false
        contextCharCount = 0
        minimized = false
    }

    fun clearCommands() {
        leadingSpace = ""
        command = null
        pendingMark = null
    }
}

class CardLine(val id: Long, val isTeacherNote: Boolean) {
    var mark: String? = null
    var text by mutableStateOf("")
    var complete by mutableStateOf(false)
    val isVoice: Boolean get() = TtsLineFilter.isVoice(text)
}

/** All actions going from the card to OverlayController. */
interface CardActions {
    fun onRememberDifficulty(topic: StudyTopic)
    fun onVoiceQuestion()
    fun onCancel()
    fun onClose()
    fun onCopyAll()
    fun onCopySolution()
    fun onCopyTeacherNotes()
    fun onCopyLine(line: CardLine)
    fun onLineExpand(line: CardLine)
    fun onDeepSolve()
    fun onReSolveWithModule(module: SubjectModule)
    fun onFollowUpSend(question: String, includeImage: Boolean)
    fun onQuickChip(chip: String)
    fun onTtsPauseResume()
    fun onTtsReplay()
    fun onTtsMuteToggle()
    fun onTtsSpeedCycle()
    fun onClearContext()
    fun onSelectQuestionNow()
    fun onOpenSettings()
    fun onFollowUpFocusChanged(focused: Boolean)
    fun onMinimizedChanged(minimized: Boolean)
    fun onDrag(dx: Float, dy: Float)
}

@Composable
fun AnswerFloatingCardContent(state: AnswerCardState, actions: CardActions) {
    LaunchedEffect(state.followUpOpen, state.minimized) {
        actions.onFollowUpFocusChanged(state.followUpOpen && !state.minimized)
    }

    InkMaterialTheme {
        if (state.minimized) {
            MinimizedCardPill(state, actions)
            return@InkMaterialTheme
        }

        Surface(
            color = InkColors.Surface,
            shape = InkShapes.Card,
            tonalElevation = 8.dp,
            shadowElevation = 20.dp,
            border = BorderStroke(
                1.2.dp,
                Brush.verticalGradient(listOf(InkColors.OutlineBright, InkColors.Outline))
            ),
            modifier = Modifier
                .widthIn(max = 530.dp)
                .padding(10.dp)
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
                        shape = InkShapes.Panel,
                        border = BorderStroke(1.dp, InkColors.Error.copy(alpha = 0.35f)),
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

                if (state.contextOnlyMode) {
                    ContextSavedView(state, actions)
                } else {
                    if (state.contextHoldActive) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .background(InkColors.SurfaceRaised.copy(alpha = 0.72f), InkShapes.Panel)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Text(
                                "Bağlam aktif · bu soruya eklendi",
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
}

@Composable
private fun MinimizedCardPill(state: AnswerCardState, actions: CardActions) {
    val statusLabel = when {
        state.streaming || state.followUpStreaming -> "Çözüyor…"
        state.activeSpokenLineId > 0 && !state.ttsMuted && !state.ttsPaused -> "Anlatıyor…"
        else -> "Çözüm hazır"
    }
    Surface(
        color = InkColors.Surface,
        shape = RoundedCornerShape(999.dp),
        tonalElevation = 8.dp,
        shadowElevation = 14.dp,
        border = BorderStroke(1.dp, InkColors.Highlighter.copy(alpha = 0.55f)),
        modifier = Modifier
            .padding(4.dp)
            .pointerInput(Unit) {
                detectDragGestures { change, dragAmount ->
                    change.consume()
                    actions.onDrag(dragAmount.x, dragAmount.y)
                }
            }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 8.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)
        ) {
            Box(
                modifier = Modifier
                    .background(InkColors.Highlighter, CircleShape)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    state.module.badge,
                    color = InkColors.InkOnHighlighter,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 12.sp
                )
            }
            Spacer(Modifier.width(8.dp))
            Text(
                statusLabel,
                color = InkColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clickable {
                    state.minimized = false
                    actions.onMinimizedChanged(false)
                }
            )
            Spacer(Modifier.width(8.dp))
            if (state.lines.isNotEmpty() && !state.ttsMuted) {
                TransportButton(
                    label = if (state.ttsPaused) "Sürdür" else "Duraklat",
                    icon = if (state.ttsPaused) InkIconKind.PLAY else InkIconKind.PAUSE
                ) {
                    actions.onTtsPauseResume()
                }
                Spacer(Modifier.width(5.dp))
            }
            SmallChip("Aç", accent = true) {
                state.minimized = false
                actions.onMinimizedChanged(false)
            }
            Spacer(Modifier.width(5.dp))
            HeaderCircleButton("✕", "Cevap kartını kapat") { actions.onClose() }
        }
    }
}

@Composable
private fun ContextSavedView(state: AnswerCardState, actions: CardActions) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp)
            .background(InkColors.SuccessSurface.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
            .padding(12.dp)
    ) {
        Text(
            "Okuma parçası kaydedildi (${state.contextCharCount} karakter)",
            color = InkColors.Success,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(3.dp))
        Text(
            "Bağlam hafızada tutuluyor. Şimdi bu parçaya ait soruyu çerçeveleyerek çözümü başlat.",
            color = InkColors.TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            SmallChip("Bağlamı sil") {
                actions.onClearContext()
                actions.onClose()
            }
            Spacer(Modifier.weight(1f))
            SmallChip("Şimdi soruyu seç →", accent = true) {
                actions.onSelectQuestionNow()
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
                    state.module.badge,
                    color = InkColors.InkOnHighlighter,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 13.sp
                )
            }
            Spacer(Modifier.width(9.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    state.module.displayName,
                    color = InkColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp
                )
                val metaParts = buildList {
                    if (state.imageModeUsed.isNotEmpty()) add("${state.imageModeUsed} hattı")
                    if (state.telemetryText.isNotEmpty()) add(compactTelemetry(state.telemetryText))
                }
                if (metaParts.isNotEmpty()) {
                    Text(
                        metaParts.joinToString(" · "),
                        color = InkColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
            if (!state.contextOnlyMode && (state.lines.isNotEmpty() || state.streaming)) {
                HeaderCircleButton("—", "Kartı küçült") {
                    state.followUpOpen = false
                    state.minimized = true
                    actions.onMinimizedChanged(true)
                }
                Spacer(Modifier.width(6.dp))
            }
            HeaderCircleButton("✕", "Cevap kartını kapat") { actions.onClose() }
        }
    }
}

@Composable
private fun HeaderCircleButton(symbol: String, description: String, onClick: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .semantics { contentDescription = description }
            .background(InkColors.SurfaceRaised, CircleShape)
            .clickable { onClick() }
    ) {
        Text(symbol, color = InkColors.TextSecondary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

private fun compactTelemetry(text: String): String {
    val tokenPart = text.split("|").map { it.trim() }.firstOrNull { it.startsWith("İlk Token") }
    return tokenPart ?: text.split("|").firstOrNull()?.trim().orEmpty()
}

@Composable
private fun AnswerLines(state: AnswerCardState, actions: CardActions) {
    val configuration = LocalConfiguration.current
    val scroll = rememberScrollState()
    val maxHeightRatio = if (state.followUpOpen) 0.25f else 0.38f
    val maxContentHeight = (configuration.screenHeightDp * maxHeightRatio).dp

    LaunchedEffect(scroll.maxValue, state.streaming, state.followUpStreaming) {
        if ((state.streaming || state.followUpStreaming) && state.lines.isNotEmpty()) {
            scroll.animateScrollTo(scroll.maxValue)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = maxContentHeight)
            .verticalScroll(scroll)
            .padding(vertical = 6.dp)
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
                        "Hoca soruyu inceliyor…",
                        color = InkColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "İlk adım geldiğinde sesli anlatım başlar",
                        color = InkColors.TextMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        if (state.lines.isNotEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 4.dp, start = 2.dp)
            ) {
                Text(
                    "Çözüm adımları",
                    color = InkColors.Highlighter,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "satıra dokun: aç · basılı tut: kopyala",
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

private data class ParsedPrefix(
    val tag: String,
    val body: String,
    val tagBg: Color,
    val tagColor: Color,
    val boldBody: Boolean = false
)

private fun parseDisplayPrefix(raw: String, isNote: Boolean): ParsedPrefix? {
    if (isNote) return null
    val colonIdx = raw.indexOf(':')
    if (colonIdx <= 0 || colonIdx > 14) return null
    val head = raw.substring(0, colonIdx).trim()
    val rest = raw.substring(colonIdx + 1).trimStart()
    if (rest.isEmpty()) return null
    return when (head) {
        "Cevap" -> ParsedPrefix(head, rest, InkColors.HighlighterSoft, InkColors.Highlighter, boldBody = true)
        "İpucu", "Kilit", "Kısa yol", "Kavram", "Kanıt", "Okuma" ->
            ParsedPrefix(head, rest, InkColors.Cyan.copy(alpha = 0.16f), InkColors.Cyan)
        "Tuzak", "Çeldirici", "Eleme" ->
            ParsedPrefix(head, rest, InkColors.ErrorSurface, InkColors.Error)
        "İşaretin", "Anlam" ->
            ParsedPrefix(head, rest, InkColors.SuccessSurface, InkColors.Success)
        "Soru", "Konu", "Çözüm", "Uygulama", "Çıkarım", "İlişki", "Kelime" ->
            ParsedPrefix(head, rest, InkColors.SurfaceRaised, InkColors.TextSecondary)
        else -> null
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LineBlock(line: CardLine, state: AnswerCardState, actions: CardActions) {
    val selected = state.selectedLineId == line.id
    val speaking = state.activeSpokenLineId == line.id && !state.ttsMuted
    val parsed = parseDisplayPrefix(line.text, line.isTeacherNote)
    val isAnswer = !line.isTeacherNote && line.text.startsWith("Cevap:")
    val shape = RoundedCornerShape(10.dp)
    val bg = when {
        selected -> InkColors.HighlighterSoft
        speaking -> InkColors.Cyan.copy(alpha = 0.12f)
        line.isTeacherNote -> InkColors.SuccessSurface.copy(alpha = 0.82f)
        isAnswer -> InkColors.HighlighterSoft.copy(alpha = 0.14f)
        else -> Color.Transparent
    }

    Column(modifier = Modifier.padding(vertical = 1.5.dp)) {
        Row(
            verticalAlignment = Alignment.Top,
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(bg)
                .combinedClickable(
                    enabled = line.complete && !line.isTeacherNote,
                    onClick = {
                        state.selectedLineId = if (selected) -1L else line.id
                    },
                    onLongClick = {
                        actions.onCopyLine(line)
                    }
                )
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            if (!line.isTeacherNote) {
                Box(
                    modifier = Modifier
                        .padding(top = 5.dp, end = 7.dp)
                        .width(if (speaking || selected) 4.dp else 3.dp)
                        .height(14.dp)
                        .background(
                            when {
                                selected -> InkColors.Highlighter
                                speaking -> InkColors.Cyan
                                isAnswer -> InkColors.Highlighter.copy(alpha = 0.8f)
                                else -> InkColors.Outline
                            },
                            RoundedCornerShape(2.dp)
                        )
                )
            }
            if (parsed != null) {
                Box(
                    modifier = Modifier
                        .padding(top = 2.dp, end = 7.dp)
                        .background(parsed.tagBg, InkShapes.Tag)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = parsed.tag,
                        color = parsed.tagColor,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = parsed.body,
                    color = if (isAnswer) InkColors.Highlighter else InkColors.TextPrimary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    fontWeight = if (parsed.boldBody) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Text(
                    text = line.text,
                    color = when {
                        line.isTeacherNote -> InkColors.Success
                        isAnswer -> InkColors.Highlighter
                        else -> InkColors.TextPrimary
                    },
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    fontWeight = when {
                        isAnswer -> FontWeight.Bold
                        line.isTeacherNote -> FontWeight.Medium
                        else -> FontWeight.Normal
                    },
                    modifier = Modifier.weight(1f)
                )
            }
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
    if (state.lines.isEmpty()) return

    var openDrawer by remember { mutableStateOf<String?>(null) }
    val busy = state.streaming || state.followUpStreaming

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            modifier = Modifier
                .fillMaxWidth()
                .background(InkColors.SurfaceSoft, InkShapes.Panel)
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            val speakingNow = state.activeSpokenLineId > 0 && !state.ttsMuted && !state.ttsPaused
            Box(
                modifier = Modifier
                    .padding(start = 2.dp, end = 2.dp)
                    .size(7.dp)
                    .background(
                        when {
                            state.ttsMuted -> InkColors.Outline
                            state.ttsPaused -> InkColors.Highlighter
                            speakingNow -> InkColors.Cyan
                            else -> InkColors.TextMuted.copy(alpha = 0.6f)
                        },
                        CircleShape
                    )
            )
            Spacer(Modifier.weight(1f))
            TransportButton(
                label = if (state.ttsPaused) "Sürdür" else "Duraklat",
                icon = if (state.ttsPaused) InkIconKind.PLAY else InkIconKind.PAUSE
            ) { actions.onTtsPauseResume() }
            TransportButton("Baştan", icon = InkIconKind.REPLAY) { actions.onTtsReplay() }
            TransportButton(
                label = if (state.ttsMuted) "Ses aç" else "Sessiz",
                icon = if (state.ttsMuted) InkIconKind.VOLUME_ON else InkIconKind.VOLUME_OFF
            ) { actions.onTtsMuteToggle() }
            TransportButton(state.ttsSpeedLabel) { actions.onTtsSpeedCycle() }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SmallChip("Sesli sor", accent = true, icon = InkIconKind.MIC) {
                openDrawer = null
                actions.onVoiceQuestion()
            }
            if (!busy && state.hasImageInRam) {
                SmallChip("Derin çöz", icon = InkIconKind.SPARKLE) {
                    openDrawer = null
                    actions.onDeepSolve()
                }
            }
            if (state.memoryEnabled) {
                SmallChip(
                    label = "Zorlandım",
                    selected = openDrawer == "topic",
                    icon = InkIconKind.FLAG
                ) {
                    openDrawer = if (openDrawer == "topic") null else "topic"
                }
            }
            SmallChip(
                label = "Kopyala",
                selected = openDrawer == "copy",
                icon = InkIconKind.COPY
            ) {
                openDrawer = if (openDrawer == "copy") null else "copy"
            }
            if (!busy && state.hasImageInRam) {
                SmallChip(
                    label = "Mod ▾",
                    selected = openDrawer == "mode",
                    icon = InkIconKind.LAYERS
                ) {
                    openDrawer = if (openDrawer == "mode") null else "mode"
                }
            }
        }

        when (openDrawer) {
            "copy" -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(InkColors.SurfaceSoft, InkShapes.Panel)
                        .padding(6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SmallChip("Tümünü kopyala", accent = true) {
                        openDrawer = null
                        actions.onCopyAll()
                    }
                    SmallChip("Sadece çözüm") {
                        openDrawer = null
                        actions.onCopySolution()
                    }
                    if (state.lines.any { it.isTeacherNote }) {
                        SmallChip("Sadece hoca notu") {
                            openDrawer = null
                            actions.onCopyTeacherNotes()
                        }
                    }
                }
            }
            "mode" -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(InkColors.SurfaceSoft, InkShapes.Panel)
                        .padding(6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    SubjectModule.entries.filterNot { it == state.module }.forEach { module ->
                        SmallChip("${module.badge} · ${module.shortName}") {
                            openDrawer = null
                            actions.onReSolveWithModule(module)
                        }
                    }
                }
            }
            "topic" -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(InkColors.SurfaceSoft, InkShapes.Panel)
                        .padding(6.dp)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    StudyTopic.entries.forEach { topic ->
                        SmallChip(topic.label) {
                            openDrawer = null
                            actions.onRememberDifficulty(topic)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransportButton(label: String, icon: InkIconKind? = null, onClick: () -> Unit) {
    Surface(
        color = InkColors.SurfaceRaised,
        shape = InkShapes.Pill,
        border = BorderStroke(1.dp, InkColors.Outline.copy(alpha = 0.7f)),
        modifier = Modifier
            .defaultMinSize(minHeight = 32.dp)
            .clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        ) {
            if (icon != null) {
                InkIcon(icon, tint = InkColors.TextSecondary, size = 12.dp)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = InkColors.TextSecondary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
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
                .padding(top = 6.dp)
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
                .padding(top = 6.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(InkColors.SurfaceRaised)
                .clickable { state.followUpOpen = true }
                .padding(horizontal = 11.dp, vertical = 8.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(24.dp)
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
                "Yaz / Hızlı sor",
                color = InkColors.Highlighter,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
        return
    }

    val fieldState = remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val submitFollowUp = {
        val q = fieldState.value.trim()
        if (q.isNotEmpty()) {
            fieldState.value = ""
            state.followUpOpen = false
            actions.onFollowUpSend(q, state.includeImageInFollowUp)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .background(InkColors.SurfaceSoft, RoundedCornerShape(15.dp))
            .padding(9.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp)
        ) {
            Text(
                "Takip sorusu",
                color = InkColors.Highlighter,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            if (state.hasImageInRam) {
                SmallChip(
                    if (state.includeImageInFollowUp) "Görsel eklendi ✓" else "+ Görseli ekle",
                    selected = state.includeImageInFollowUp
                ) {
                    state.includeImageInFollowUp = !state.includeImageInFollowUp
                }
                Spacer(Modifier.width(5.dp))
            }
            SmallChip("Kapat") { state.followUpOpen = false }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            SmallChip("Daha basit anlat") {
                state.followUpOpen = false
                actions.onQuickChip("Daha basit anlat")
            }
            if (state.module == SubjectModule.ING) {
                SmallChip("Cümleyi çevir") {
                    state.followUpOpen = false
                    actions.onQuickChip("Soru cümlesini anlam parçalarına böl ve her parçanın Türkçe karşılığını ayrı satırda ver.")
                }
                SmallChip("Kalıbı açıkla") {
                    state.followUpOpen = false
                    actions.onQuickChip("İpucundaki dilbilgisi kalıbını veya bağlacı kısaca açıkla ve sorunun dilinde kısa bir örnek cümleyi Türkçesiyle ver.")
                }
            } else {
                SmallChip("Başka yolla çöz") {
                    state.followUpOpen = false
                    actions.onQuickChip("Başka yolla çöz")
                }
            }
            SmallChip("Neden bu şık değil?") {
                state.followUpOpen = false
                actions.onQuickChip("Neden bu şık değil?")
            }
            SmallChip("Benzer 1 örnek ver") {
                state.followUpOpen = false
                actions.onQuickChip("Benzer 1 örnek ver")
            }
        }

        OutlinedTextField(
            value = fieldState.value,
            onValueChange = { fieldState.value = it },
            placeholder = { Text("Takıldığın yeri yaz…", fontSize = 13.sp) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { submitFollowUp() }),
            trailingIcon = {
                val canSend = fieldState.value.isNotBlank()
                Surface(
                    color = if (canSend) InkColors.Highlighter else InkColors.SurfaceRaised,
                    shape = InkShapes.Pill,
                    modifier = Modifier
                        .padding(end = 6.dp)
                        .clickable(enabled = canSend) { submitFollowUp() }
                ) {
                    Text(
                        "Gönder",
                        color = if (canSend) InkColors.InkOnHighlighter else InkColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                    )
                }
            },
            textStyle = TextStyle(fontSize = 13.sp, color = InkColors.TextPrimary),
            shape = InkShapes.Panel,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 7.dp)
                .focusRequester(focusRequester)
        )
    }
}

@Composable
private fun SmallChip(
    label: String,
    accent: Boolean = false,
    selected: Boolean = false,
    icon: InkIconKind? = null,
    onClick: () -> Unit
) {
    val bg = when {
        accent -> InkColors.Highlighter
        selected -> InkColors.HighlighterSoft
        else -> InkColors.SurfaceRaised
    }
    val border = when {
        accent -> InkColors.Highlighter
        selected -> InkColors.Highlighter.copy(alpha = 0.75f)
        else -> InkColors.Outline.copy(alpha = 0.72f)
    }
    val fg = when {
        accent -> InkColors.InkOnHighlighter
        selected -> InkColors.Highlighter
        else -> InkColors.TextSecondary
    }
    Surface(
        color = bg,
        shape = InkShapes.Pill,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .defaultMinSize(minWidth = 40.dp, minHeight = 35.dp)
            .clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
        ) {
            if (icon != null) {
                InkIcon(icon, tint = fg, size = 12.dp)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = label,
                color = fg,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                fontWeight = if (accent || selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
