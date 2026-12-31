package com.sahab.assistant

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Merges parallel OCR engines into one validated screenshot coordinate frame.
 *
 * Text can survive without geometry, but a word is never emitted unless its
 * source dimensions, bounds, and confidence are valid. This object is
 * descriptive-only and cannot authorize an accessibility action.
 */
internal object OcrEngineResultFusion {
    private const val MIN_DUPLICATE_COVERAGE = 0.80f

    private data class Candidate(
        val word: OcrWord,
        val engineOrder: Int
    )

    fun combine(
        multilingual: OcrResult,
        latin: OcrResult,
        imageWidth: Int,
        imageHeight: Int
    ): OcrResult {
        if (imageWidth <= 0 || imageHeight <= 0) {
            return OcrResult(
                text = "",
                words = emptyList(),
                meanConfidence = 0,
                failureMessage = "Invalid OCR image dimensions",
                imageWidth = 0,
                imageHeight = 0
            )
        }

        val engines = listOf(multilingual, latin)
        val successful = engines.filter { it.failureMessage == null }
        val candidates = successful.flatMapIndexed { engineOrder, result ->
            normalizeWords(result, imageWidth, imageHeight).map { word ->
                Candidate(word, engineOrder)
            }
        }

        val confidenceOrdered = candidates.sortedWith(
            compareByDescending<Candidate> { it.word.confidence }
                .thenBy { it.engineOrder }
                .thenBy { it.word.bounds.top }
                .thenBy { it.word.bounds.left }
                .thenBy { it.word.bounds.bottom }
                .thenBy { it.word.bounds.right }
                .thenBy { it.word.text }
        )

        val retained = mutableListOf<OcrWord>()
        val boxesByText = mutableMapOf<String, MutableList<OcrBounds>>()
        confidenceOrdered.forEach { candidate ->
            val key = ArabicTextNormalizer.forMatching(candidate.word.text)
            if (key.isBlank()) return@forEach
            val existing = boxesByText[key]
            val duplicate = existing?.any { bounds ->
                smallerBoxCoverage(candidate.word.bounds, bounds) >= MIN_DUPLICATE_COVERAGE
            } == true
            if (!duplicate) {
                retained.add(candidate.word)
                boxesByText.getOrPut(key) { mutableListOf() }.add(candidate.word.bounds)
            }
        }

        val words = retained
            .sortedWith(
                compareBy<OcrWord> { it.bounds.top }
                    .thenBy { it.bounds.left }
                    .thenBy { it.bounds.bottom }
                    .thenBy { it.bounds.right }
                    .thenBy { it.text }
            )
            .take(OcrResult.MAX_WORDS)

        val text = successful.fold("") { accumulated, result ->
            ScreenTextFusion.merge(accumulated, result.text)
        }
        val meanConfidence = if (words.isNotEmpty()) {
            words.map { it.confidence }.average().toInt().coerceIn(0, 100)
        } else {
            successful.map { it.meanConfidence }
                .filter { it in 1..100 }
                .takeIf { it.isNotEmpty() }
                ?.average()?.toInt()?.coerceIn(0, 100) ?: 0
        }

        val failures = engines.mapNotNull { it.failureMessage?.takeIf(String::isNotBlank) }
        return OcrResult(
            text = text,
            words = words,
            meanConfidence = meanConfidence,
            failureMessage = if (successful.isEmpty()) {
                failures.takeIf { it.isNotEmpty() }?.joinToString("; ")
                    ?: "OCR recognition failed"
            } else null,
            imageWidth = imageWidth,
            imageHeight = imageHeight
        )
    }

    private fun normalizeWords(
        result: OcrResult,
        targetWidth: Int,
        targetHeight: Int
    ): List<OcrWord> {
        val sourceWidth = result.imageWidth
        val sourceHeight = result.imageHeight
        if (sourceWidth <= 0 || sourceHeight <= 0) return emptyList()

        return result.words.mapNotNull { word ->
            val text = word.text.trim()
            if (text.isBlank() || !word.confidence.isFinite() ||
                word.confidence !in 0f..100f
            ) return@mapNotNull null

            val sourceBounds = clipBounds(word.bounds, sourceWidth, sourceHeight)
                ?: return@mapNotNull null
            val mapped = mapBounds(
                sourceBounds,
                sourceWidth,
                sourceHeight,
                targetWidth,
                targetHeight
            ) ?: return@mapNotNull null
            OcrWord(text, mapped, word.confidence)
        }
    }

    private fun clipBounds(
        bounds: OcrBounds,
        width: Int,
        height: Int
    ): OcrBounds? {
        val left = bounds.left.toLong().coerceAtLeast(0L)
        val top = bounds.top.toLong().coerceAtLeast(0L)
        val right = bounds.right.toLong().coerceAtMost(width.toLong())
        val bottom = bounds.bottom.toLong().coerceAtMost(height.toLong())
        if (right <= left || bottom <= top) return null
        return OcrBounds(left.toInt(), top.toInt(), right.toInt(), bottom.toInt())
    }

    private fun mapBounds(
        bounds: OcrBounds,
        sourceWidth: Int,
        sourceHeight: Int,
        targetWidth: Int,
        targetHeight: Int
    ): OcrBounds? {
        val left = floor(bounds.left.toDouble() * targetWidth / sourceWidth)
            .toInt().coerceIn(0, targetWidth)
        val top = floor(bounds.top.toDouble() * targetHeight / sourceHeight)
            .toInt().coerceIn(0, targetHeight)
        val right = ceil(bounds.right.toDouble() * targetWidth / sourceWidth)
            .toInt().coerceIn(0, targetWidth)
        val bottom = ceil(bounds.bottom.toDouble() * targetHeight / sourceHeight)
            .toInt().coerceIn(0, targetHeight)
        if (right <= left || bottom <= top) return null
        return OcrBounds(left, top, right, bottom)
    }

    private fun smallerBoxCoverage(first: OcrBounds, second: OcrBounds): Float {
        val left = max(first.left.toLong(), second.left.toLong())
        val top = max(first.top.toLong(), second.top.toLong())
        val right = min(first.right.toLong(), second.right.toLong())
        val bottom = min(first.bottom.toLong(), second.bottom.toLong())
        val intersectionWidth = (right - left).coerceAtLeast(0L)
        val intersectionHeight = (bottom - top).coerceAtLeast(0L)
        val intersectionArea = intersectionWidth.toDouble() * intersectionHeight.toDouble()
        val firstArea = (first.right.toLong() - first.left.toLong()).toDouble() *
            (first.bottom.toLong() - first.top.toLong()).toDouble()
        val secondArea = (second.right.toLong() - second.left.toLong()).toDouble() *
            (second.bottom.toLong() - second.top.toLong()).toDouble()
        val smallerArea = min(firstArea, secondArea)
        return if (smallerArea > 0.0) {
            (intersectionArea / smallerArea).toFloat().coerceIn(0f, 1f)
        } else 0f
    }
}
