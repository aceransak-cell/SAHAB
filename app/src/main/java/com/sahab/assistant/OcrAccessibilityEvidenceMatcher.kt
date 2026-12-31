package com.sahab.assistant

/**
 * Matches OCR text to Accessibility evidence only when text, geometry and
 * owning application-window identity agree. A match is descriptive evidence,
 * never an authorization to execute an action.
 */
internal object OcrAccessibilityEvidenceMatcher {
    private const val MIN_OCR_CONFIDENCE = 65f
    private const val MIN_TEXT_SIMILARITY = 0.78f
    private const val MIN_GEOMETRY_COVERAGE = 0.55f
    private const val CROSS_WINDOW_AMBIGUITY_MARGIN = 0.12f
    private const val SAME_WINDOW_AMBIGUITY_MARGIN = 0.025f
    private const val MAX_ELEMENTS = 2_500
    private const val MAX_TEXT_LENGTH = 128

    internal data class Match(
        val elementId: String,
        val windowId: Int,
        val score: Float,
        val textSimilarity: Float,
        val geometryCoverage: Float
    )

    private data class Candidate(
        val element: ScreenElementSnapshot,
        val score: Float,
        val textSimilarity: Float,
        val geometryCoverage: Float,
        val area: Long
    )

    fun match(
        line: OcrLine,
        lineBounds: NormalizedScreenRect,
        snapshot: ScreenSemanticSnapshot,
        geometry: ScreenImageGeometry
    ): Match? {
        if (!geometry.isValid || !lineBounds.isValid ||
            !line.confidence.isFinite() || line.confidence < MIN_OCR_CONFIDENCE ||
            line.text.isBlank() || snapshot.packageName.isBlank()
        ) return null

        val trustedWindowIds = snapshot.windows.asSequence()
            .filter {
                it.id >= 0 && it.packageName == snapshot.packageName &&
                    (it.active || it.focused)
            }
            .map { it.id }
            .toSet()
        if (trustedWindowIds.isEmpty()) return null

        val candidates = snapshot.elements.asSequence()
            .take(MAX_ELEMENTS)
            .filter {
                it.windowId in trustedWindowIds && it.visible && !it.password &&
                    it.bounds.isValid
            }
            .mapNotNull { element ->
                val elementBounds = geometry.toNormalized(element.bounds) ?: return@mapNotNull null
                val coverage = overlapCoverage(lineBounds, elementBounds)
                if (coverage < MIN_GEOMETRY_COVERAGE) return@mapNotNull null

                val similarity = listOf(element.label, element.hint, element.stateDescription)
                    .asSequence()
                    .filter { it.isNotBlank() }
                    .map { textSimilarity(line.text, it) }
                    .maxOrNull() ?: return@mapNotNull null
                if (similarity < MIN_TEXT_SIMILARITY) return@mapNotNull null

                Candidate(
                    element = element,
                    score = similarity * 0.65f + coverage * 0.35f,
                    textSimilarity = similarity,
                    geometryCoverage = coverage,
                    area = element.bounds.area
                )
            }
            .sortedWith(compareByDescending<Candidate> { it.score }.thenBy { it.area })
            .toList()

        val best = candidates.firstOrNull() ?: return null
        val sameWindowAlternative = candidates.drop(1).firstOrNull {
            it.element.windowId == best.element.windowId
        }
        if (sameWindowAlternative != null &&
            best.score - sameWindowAlternative.score < SAME_WINDOW_AMBIGUITY_MARGIN &&
            similarArea(best.area, sameWindowAlternative.area)
        ) return null

        val otherWindowAlternative = candidates.firstOrNull {
            it.element.windowId != best.element.windowId
        }
        if (otherWindowAlternative != null &&
            best.score - otherWindowAlternative.score < CROSS_WINDOW_AMBIGUITY_MARGIN
        ) return null

        return best.toMatch()
    }

    private fun Candidate.toMatch() = Match(
        elementId = element.id,
        windowId = element.windowId,
        score = score.coerceIn(0f, 1f),
        textSimilarity = textSimilarity,
        geometryCoverage = geometryCoverage
    )

    private fun similarArea(first: Long, second: Long): Boolean {
        if (first <= 0L || second <= 0L) return false
        val smaller = minOf(first, second).toDouble()
        val larger = maxOf(first, second).toDouble()
        return smaller / larger >= 0.85
    }

    private fun overlapCoverage(
        first: NormalizedScreenRect,
        second: NormalizedScreenRect
    ): Float {
        if (!first.isValid || !second.isValid) return 0f
        val width = (minOf(first.right, second.right) - maxOf(first.left, second.left))
            .coerceAtLeast(0f)
        val height = (minOf(first.bottom, second.bottom) - maxOf(first.top, second.top))
            .coerceAtLeast(0f)
        val smallerArea = minOf(first.area, second.area)
        return if (smallerArea > 0f) {
            (width * height / smallerArea).coerceIn(0f, 1f)
        } else 0f
    }

    private fun textSimilarity(first: String, second: String): Float {
        if (first.length > MAX_TEXT_LENGTH || second.length > MAX_TEXT_LENGTH) return 0f
        val left = normalize(first)
        val right = normalize(second)
        if (left.isBlank() || right.isBlank()) return 0f
        if (left == right) return 1f

        val leftTokens = left.split(' ').filter { it.length >= 2 }.toSet()
        val rightTokens = right.split(' ').filter { it.length >= 2 }.toSet()
        if (leftTokens.isNotEmpty() && rightTokens.isNotEmpty()) {
            val common = (leftTokens intersect rightTokens).size
            val minimum = minOf(leftTokens.size, rightTokens.size)
            if (common > 0 && common.toFloat() / minimum >= 0.8f) {
                val coverage = common.toFloat() / maxOf(leftTokens.size, rightTokens.size)
                return (0.82f + coverage * 0.18f).coerceIn(0f, 1f)
            }
        }

        if (left.length >= 5 && right.length >= 5) {
            val shorter = minOf(left.length, right.length)
            val longer = maxOf(left.length, right.length)
            if (shorter.toFloat() / longer >= 0.72f &&
                (left.contains(right) || right.contains(left))
            ) return 0.82f + (shorter.toFloat() / longer) * 0.18f
        }

        val distance = editDistance(left, right)
        return (1f - distance.toFloat() / maxOf(left.length, right.length)).coerceIn(0f, 1f)
    }

    private fun normalize(value: String): String =
        ArabicTextNormalizer.forMatching(value)
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun editDistance(first: String, second: String): Int {
        var previous = IntArray(second.length + 1) { it }
        var current = IntArray(second.length + 1)
        for (row in first.indices) {
            current[0] = row + 1
            for (column in second.indices) {
                val substitution = previous[column] +
                    if (first[row] == second[column]) 0 else 1
                current[column + 1] = minOf(
                    current[column] + 1,
                    previous[column + 1] + 1,
                    substitution
                )
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[second.length]
    }
}
