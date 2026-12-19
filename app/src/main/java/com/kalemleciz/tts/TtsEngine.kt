package com.kalemleciz.tts

/**
 * TTS abstraction — PRD Risk table: "cloud TTS adapter can be plugged in".
 * Two implementations: WarmTtsEngine (on-device, instant) and
 * GeminiTtsEngine (cloud, natural voice, ~1.5-3.5s synthesis per line).
 */
interface TtsEngine {
    var onPlaybackStart: ((Long) -> Unit)?
    val muted: Boolean
    val isPaused: Boolean

    fun warmUp()
    fun speakLine(displayLine: String, lineId: Long)
    fun pause()
    fun resume()
    fun setMuted(value: Boolean)
    fun cycleSpeed(): Float
    fun stopAll()
    fun shutdown()
}

internal data class SpeechLine(val text: String, val id: Long)
