package com.kalemleciz.capture

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.kalemleciz.ai.TeachingMark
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
        val badReasons: List<String>,
        val words: Map<String, TeachingMark>
    )

    suspend fun recognize(bitmap: Bitmap): OcrResult {
        val start = System.nanoTime()
        val visionText = runOcr(bitmap)
        val ms = (System.nanoTime() - start) / 1_000_000

        val text = visionText?.text?.trim().orEmpty()
        val reasons = evaluateQuality(text, bitmap)

        val words = visionText?.textBlocks.orEmpty().flatMap { it.lines }.flatMap { it.elements }
            .groupBy { it.text }.mapNotNull { (word, matches) ->
                val box = matches.singleOrNull()?.boundingBox ?: return@mapNotNull null
                if (box.isEmpty || box.left < 0 || box.top < 0 ||
                    box.right > bitmap.width || box.bottom > bitmap.height) return@mapNotNull null
                word to TeachingMark("@highlight", box.left * 1000 / bitmap.width,
                    box.top * 1000 / bitmap.height, box.right * 1000 / bitmap.width,
                    box.bottom * 1000 / bitmap.height)
            }.toMap()
        return OcrResult(
            text = text,
            ocrMs = ms,
            qualityBad = reasons.size >= 2,
            badReasons = reasons,
            words = words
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
