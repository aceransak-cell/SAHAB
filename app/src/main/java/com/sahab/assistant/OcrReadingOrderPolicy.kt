package com.sahab.assistant

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Deterministic, bounded OCR word grouping for mixed-direction Android screens.
 *
 * This policy consumes geometry only as descriptive evidence. It does not create
 * accessibility identities or authorize any interaction.
 */
internal object OcrReadingOrderPolicy {
    private const val MIN_VERTICAL_OVERLAP = 0.45f
    private const val MIN_DUPLICATE_OVERLAP = 0.80f
    private const val MAX_HORIZONTAL_GAP_HEIGHTS = 4f
    private const val TALL_WORD_HEIGHT_MULTIPLIER = 1.8f
    private const val AMBIGUOUS_ROW_SCORE_MARGIN = 0.06f
    private const val MIN_PIXEL_GAP = 12f
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun group(words: List<OcrWord>): List<OcrLine> {
        if (words.isEmpty()) return emptyList()

        val bounded = words.asSequence()
            .filter(::isUsable)
            .map { it.copy(text = it.text.trim()) }
            .sortedWith(wordGeometryComparator)
            .take(OcrResult.MAX_WORDS)
            .toList()
        if (bounded.isEmpty()) return emptyList()

        val unique = removeOverlappingDuplicates(bounded)
        if (unique.isEmpty()) return emptyList()

        val medianHeight = median(unique.map { height(it.bounds).toFloat() })
        val rows = mutableListOf<Row>()
        val isolatedWords = mutableListOf<OcrWord>()
        unique.forEach { word ->
            val wordHeight = height(word.bounds).toFloat()
            if (medianHeight > 0f && wordHeight > medianHeight * TALL_WORD_HEIGHT_MULTIPLIER) {
                isolatedWords.add(word)
                return@forEach
            }

            val ranked = rows.mapNotNull { row ->
                rowScore(word, row)?.let { score -> row to score }
            }.sortedByDescending { it.second }

            val best = ranked.firstOrNull()
            val second = ranked.getOrNull(1)
            if (best == null ||
                (second != null && best.second - second.second <= AMBIGUOUS_ROW_SCORE_MARGIN)
            ) {
                rows.add(Row(word))
            } else {
                best.first.add(word)
            }
        }

        isolatedWords.forEach { rows.add(Row(it)) }
        val pageRtl = isRightToLeft(unique.joinToString(" ") { it.text })
        return rows.map { toLine(it.words) }
            .sortedWith { first, second ->
                val vertical = first.bounds.top.compareTo(second.bounds.top)
                if (vertical != 0) vertical
                else if (pageRtl) second.bounds.right.compareTo(first.bounds.right)
                else first.bounds.left.compareTo(second.bounds.left)
            }
    }

    private class Row(first: OcrWord) {
        val words = mutableListOf(first)
        private var centerYTotal = centerY(first.bounds)
        private var heightTotal = height(first.bounds).toFloat()
        var left: Int = first.bounds.left
            private set
        var right: Int = first.bounds.right
            private set
        val centerY: Float get() = centerYTotal / words.size
        val height: Float get() = heightTotal / words.size

        fun add(word: OcrWord) {
            words.add(word)
            centerYTotal += centerY(word.bounds)
            heightTotal += height(word.bounds).toFloat()
            left = min(left, word.bounds.left)
            right = max(right, word.bounds.right)
        }
    }

    private fun isUsable(word: OcrWord): Boolean =
        word.text.isNotBlank() &&
            hasPositiveGeometry(word.bounds) &&
            word.confidence.isFinite() &&
            word.confidence in 0f..100f

    private fun hasPositiveGeometry(bounds: OcrBounds): Boolean {
        val width = bounds.right.toLong() - bounds.left.toLong()
        val height = bounds.bottom.toLong() - bounds.top.toLong()
        return width in 1..Int.MAX_VALUE.toLong() &&
            height in 1..Int.MAX_VALUE.toLong()
    }

    private fun removeOverlappingDuplicates(words: List<OcrWord>): List<OcrWord> {
        val confidenceFirst = words.sortedWith(
            compareByDescending<OcrWord> { it.confidence }.then(wordGeometryComparator)
        )
        val kept = mutableListOf<OcrWord>()
        val boxesByNormalizedText = mutableMapOf<String, MutableList<OcrBounds>>()
        confidenceFirst.forEach { candidate ->
            val normalized = normalizeForDuplicateCheck(candidate.text)
            val matchingBoxes = boxesByNormalizedText[normalized]
            val duplicate = matchingBoxes?.any { bounds ->
                smallerBoxCoverage(candidate.bounds, bounds) >= MIN_DUPLICATE_OVERLAP
            } == true
            if (!duplicate) {
                kept.add(candidate)
                boxesByNormalizedText.getOrPut(normalized) { mutableListOf() }.add(candidate.bounds)
            }
        }
        return kept.sortedWith(wordGeometryComparator)
    }

    private fun normalizeForDuplicateCheck(value: String): String =
        Normalizer.normalize(value, Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .trim()
            .replace(WHITESPACE_REGEX, " ")

    private fun rowScore(word: OcrWord, row: Row): Float? {
        val rowCenter = row.centerY
        val rowHeight = row.height
        val wordCenter = centerY(word.bounds)
        val wordHeight = height(word.bounds).toFloat()
        val allowedCenterDelta = max(2f, max(rowHeight, wordHeight) * 0.55f)
        val centerDelta = abs(rowCenter - wordCenter)
        if (centerDelta > allowedCenterDelta) return null

        val overlap = verticalOverlapCoverage(
            rowCenter - rowHeight / 2f,
            rowCenter + rowHeight / 2f,
            word.bounds.top.toFloat(),
            word.bounds.bottom.toFloat()
        )
        if (overlap < MIN_VERTICAL_OVERLAP) return null

        val rowLeft = row.left
        val rowRight = row.right
        val horizontalGap = max(
            0f,
            max(
                rowLeft.toFloat() - word.bounds.right,
                word.bounds.left.toFloat() - rowRight
            )
        )
        val maxGap = max(MIN_PIXEL_GAP, max(rowHeight, wordHeight) * MAX_HORIZONTAL_GAP_HEIGHTS)
        if (horizontalGap > maxGap) return null

        return overlap - (centerDelta / allowedCenterDelta) * 0.1f
    }

    private fun verticalOverlapCoverage(
        firstTop: Float,
        firstBottom: Float,
        secondTop: Float,
        secondBottom: Float
    ): Float {
        val intersection = (min(firstBottom, secondBottom) - max(firstTop, secondTop))
            .coerceAtLeast(0f)
        val smallerHeight = min(firstBottom - firstTop, secondBottom - secondTop)
        return if (smallerHeight > 0f) intersection / smallerHeight else 0f
    }

    private fun smallerBoxCoverage(first: OcrBounds, second: OcrBounds): Float {
        val left = max(first.left.toLong(), second.left.toLong())
        val top = max(first.top.toLong(), second.top.toLong())
        val right = min(first.right.toLong(), second.right.toLong())
        val bottom = min(first.bottom.toLong(), second.bottom.toLong())
        val intersectionWidth = (right - left).coerceAtLeast(0L)
        val intersectionHeight = (bottom - top).coerceAtLeast(0L)
        val intersection = intersectionWidth.toDouble() * intersectionHeight.toDouble()
        val firstArea = width(first).toDouble() * height(first).toDouble()
        val secondArea = width(second).toDouble() * height(second).toDouble()
        val smallerArea = min(firstArea, secondArea)
        return if (smallerArea > 0.0) (intersection / smallerArea).toFloat() else 0f
    }

    private fun toLine(words: List<OcrWord>): OcrLine {
        val rtl = isRightToLeft(words.joinToString(" ") { it.text })
        val ordered = if (rtl) {
            words.sortedWith(compareByDescending<OcrWord> { centerX(it.bounds) }
                .thenBy { it.bounds.top }.thenBy { it.text })
        } else {
            words.sortedWith(compareBy<OcrWord> { centerX(it.bounds) }
                .thenBy { it.bounds.top }.thenBy { it.text })
        }
        return OcrLine(
            text = ordered.joinToString(" ") { it.text }.trim(),
            bounds = OcrBounds(
                left = words.minOf { it.bounds.left },
                top = words.minOf { it.bounds.top },
                right = words.maxOf { it.bounds.right },
                bottom = words.maxOf { it.bounds.bottom }
            ),
            confidence = words.map { it.confidence }.average().toFloat().coerceIn(0f, 100f)
        )
    }

    private fun isRightToLeft(text: String): Boolean {
        var arabicLetters = 0
        var otherLetters = 0
        var firstStrongDirection = 0
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            if (Character.isLetter(codePoint)) {
                if (isArabicCodePoint(codePoint)) {
                    arabicLetters++
                    if (firstStrongDirection == 0) firstStrongDirection = 1
                } else {
                    otherLetters++
                    if (firstStrongDirection == 0) firstStrongDirection = -1
                }
            }
            index += Character.charCount(codePoint)
        }
        return when {
            arabicLetters > otherLetters -> true
            otherLetters > arabicLetters -> false
            else -> firstStrongDirection > 0
        }
    }

    private fun isArabicCodePoint(codePoint: Int): Boolean {
        val block = Character.UnicodeBlock.of(codePoint)
        return block == Character.UnicodeBlock.ARABIC ||
            block == Character.UnicodeBlock.ARABIC_SUPPLEMENT ||
            block == Character.UnicodeBlock.ARABIC_EXTENDED_A ||
            block == Character.UnicodeBlock.ARABIC_EXTENDED_B ||
            block == Character.UnicodeBlock.ARABIC_PRESENTATION_FORMS_A ||
            block == Character.UnicodeBlock.ARABIC_PRESENTATION_FORMS_B
    }

    private fun median(values: List<Float>): Float {
        if (values.isEmpty()) return 0f
        val sorted = values.sorted()
        val middle = sorted.size / 2
        return if (sorted.size % 2 == 0) {
            (sorted[middle - 1] + sorted[middle]) / 2f
        } else sorted[middle]
    }

    private fun centerX(bounds: OcrBounds): Float =
        (bounds.left.toDouble() + bounds.right.toDouble()).div(2.0).toFloat()

    private fun centerY(bounds: OcrBounds): Float =
        (bounds.top.toDouble() + bounds.bottom.toDouble()).div(2.0).toFloat()

    private fun width(bounds: OcrBounds): Long =
        bounds.right.toLong() - bounds.left.toLong()

    private fun height(bounds: OcrBounds): Long =
        bounds.bottom.toLong() - bounds.top.toLong()

    private val wordGeometryComparator =
        compareBy<OcrWord> { centerY(it.bounds) }
            .thenBy { centerX(it.bounds) }
            .thenBy { it.bounds.top }
            .thenBy { it.bounds.left }
            .thenBy { it.text }
            .thenByDescending { it.confidence }
}
