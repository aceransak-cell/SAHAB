package com.sahab.assistant

/**
 * Selects a unique live clickable container for an OCR line center.
 *
 * Geometry and semantics are evidence only. A null result means the mapper
 * must not resolve or dispatch an OCR-derived target.
 */
internal data class OcrClickableTargetCandidate(
    val identity: String,
    val bounds: OcrBounds,
    val visible: Boolean,
    val enabled: Boolean,
    val password: Boolean
)

internal object OcrClickableTargetPolicy {
    private const val MAX_CANDIDATES = 400

    fun selectContainingCenter(
        candidates: List<OcrClickableTargetCandidate>,
        x: Int,
        y: Int
    ): String? {
        if (candidates.isEmpty() || candidates.size > MAX_CANDIDATES) return null

        val identityGroups = candidates.groupBy { it.identity }
        if (identityGroups.values.any { group -> group.distinct().size > 1 }) return null

        val eligible = identityGroups.values.asSequence()
            .map { it.first() }
            .filter { candidate ->
                candidate.identity.isNotBlank() &&
                    candidate.visible &&
                    candidate.enabled &&
                    !candidate.password &&
                    hasPositiveBounds(candidate.bounds) &&
                    contains(candidate.bounds, x, y)
            }
            .toList()
        if (eligible.isEmpty()) return null

        val smallestArea = eligible.minOf { area(it.bounds) }
        val smallest = eligible.filter { area(it.bounds) == smallestArea }
        return smallest.singleOrNull()?.identity
    }

    private fun hasPositiveBounds(bounds: OcrBounds): Boolean {
        val width = bounds.right.toLong() - bounds.left.toLong()
        val height = bounds.bottom.toLong() - bounds.top.toLong()
        return width > 0L && height > 0L
    }

    private fun contains(bounds: OcrBounds, x: Int, y: Int): Boolean =
        x.toLong() >= bounds.left.toLong() &&
            x.toLong() < bounds.right.toLong() &&
            y.toLong() >= bounds.top.toLong() &&
            y.toLong() < bounds.bottom.toLong()

    private fun area(bounds: OcrBounds): Double {
        val width = bounds.right.toLong() - bounds.left.toLong()
        val height = bounds.bottom.toLong() - bounds.top.toLong()
        return width.toDouble() * height.toDouble()
    }
}
