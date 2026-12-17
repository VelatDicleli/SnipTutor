package com.kalemleciz.capture

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * Wrapper around bundled ML Kit OCR.
 *
 * IMPORTANT: ML Kit does not return a confidence score. Quality is
 * evaluated with heuristic criteria instead (PRD Section 6).
 */
class OnDeviceOcrEngine {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    data class OcrResult(
        val text: String,
        val ocrMs: Long,
        val qualityBad: Boolean,
        val badReasons: List<String>
    )

    suspend fun recognize(bitmap: Bitmap): OcrResult {
        val start = System.nanoTime()
        val visionText = runOcr(bitmap)
        val ms = (System.nanoTime() - start) / 1_000_000

        val text = visionText?.text?.trim().orEmpty()
        val reasons = evaluateQuality(text, bitmap)

        return OcrResult(
            text = text,
            ocrMs = ms,
            qualityBad = reasons.size >= 2,
            badReasons = reasons
        )
    }

    private suspend fun runOcr(bitmap: Bitmap): com.google.mlkit.vision.text.Text? =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { result -> cont.resume(result) }
                .addOnFailureListener { e -> cont.resumeWithException(e) }
        }

    /**
     * Heuristic quality criteria — fallback triggers when two or more hold:
     *  a) empty / only a few characters of output
     *  b) low character density relative to the selection area
     *  c) non-alphanumeric ratio > 30%
     *  d) fragmented structure (single-character line storm)
     */
    private fun evaluateQuality(text: String, bitmap: Bitmap): List<String> {
        val reasons = mutableListOf<String>()

        if (text.length < 8) reasons.add("empty_output")

        // expected characters: rough estimate — ~0.6 chars per 100 px² (12-14sp text)
        val area = bitmap.width.toLong() * bitmap.height.toLong()
        val density = if (area > 0) text.length.toDouble() / (area / 10_000.0) else 0.0
        if (text.isNotEmpty() && density < 0.15) reasons.add("low_density")

        if (text.isNotEmpty()) {
            val nonAlnum = text.count { c ->
                !c.isLetterOrDigit() && c !in " \n.,;:!?()[]{}'\"-—–+=×÷√²³≠≤≥π°→<>/%&*_çğıöşüÇĞİÖŞÜ"
            }
            val ratio = nonAlnum.toDouble() / text.length
            if (ratio > 0.30) reasons.add("meaningless_symbols")
        }

        if (text.isNotEmpty()) {
            val lines = text.lines().filter { it.isNotBlank() }
            val singleCharLines = lines.count { it.trim().length <= 2 }
            if (lines.size >= 4 && singleCharLines > lines.size / 2) reasons.add("fragmented")
        }

        return reasons
    }

    fun close() {
        recognizer.close()
    }
}
