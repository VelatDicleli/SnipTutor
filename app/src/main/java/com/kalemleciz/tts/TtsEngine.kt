package com.kalemleciz.tts

/**
 * TTS abstraction — PRD Risk table: "cloud TTS adapter can be plugged in".
 * Two implementations: WarmTtsEngine (on-device, instant) and
 * GeminiTtsEngine (cloud, natural voice, ~1.5-3.5s synthesis per line).
 */
interface TtsEngine {
    val muted: Boolean
    val isPaused: Boolean

    fun warmUp()
    fun speakLine(displayLine: String)
    fun pause()
    fun resume()
    fun setMuted(value: Boolean)
    fun cycleSpeed(): Float
    fun stopAll()
    fun shutdown()
}
