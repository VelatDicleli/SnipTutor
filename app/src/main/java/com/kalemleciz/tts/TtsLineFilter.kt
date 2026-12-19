package com.kalemleciz.tts

import com.kalemleciz.ai.PromptRegistry
import com.kalemleciz.ai.SubjectModule

/**
 * Lines that stay on screen but are not read aloud: question repeats,
 * word lists and (in the English module) option-elimination lines without a prefix.
 */
object TtsLineFilter {

    private val optionLine = Regex("^[A-E][)]")

    fun isVoice(text: String): Boolean = text.trimStart().startsWith(PromptRegistry.VOICE_PREFIX)

    fun spokenText(text: String): String =
        if (isVoice(text)) text.trimStart().removePrefix(PromptRegistry.VOICE_PREFIX).trim() else text

    fun isSpoken(text: String, module: SubjectModule, isTeacherNote: Boolean, voiceOnly: Boolean = false): Boolean {
        val t = text.trimStart()
        if (t.isEmpty() || t.startsWith("Soru:", ignoreCase = true)) return false
        if (isTeacherNote || isVoice(t)) return true
        if (voiceOnly) return false
        if (t.startsWith("Kelime:", ignoreCase = true)) return false
        return !(module == SubjectModule.ING && optionLine.containsMatchIn(t))
    }
}
