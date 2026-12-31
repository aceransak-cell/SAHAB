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

internal data class OcrScreenPoint(val x: Int, val y: Int)

internal object OcrClickableTargetPolicy {
    private const val MAX_CANDIDATES = 400

    fun isValidDisplay(widthPixels: Int, heightPixels: Int, density: Float): Boolean =
        widthPixels > 0 && heightPixels > 0 &&
            density.isFinite() && density in 0.5f..10f

    fun mapCenter(
        bounds: OcrBounds,
        imageWidth: Int,
        imageHeight: Int,
        displayWidth: Int,
        displayHeight: Int
    ): OcrScreenPoint? {
        if (imageWidth <= 0 || imageHeight <= 0 ||
            displayWidth <= 0 || displayHeight <= 0
        ) return null

        val left = bounds.left.toLong()
        val top = bounds.top.toLong()
        val right = bounds.right.toLong()
        val bottom = bounds.bottom.toLong()
        if (left < 0L || top < 0L ||
            right > imageWidth.toLong() || bottom > imageHeight.toLong() ||
            right <= left || bottom <= top
        ) return null

        val scaleX = displayWidth.toDouble() / imageWidth.toDouble()
        val scaleY = displayHeight.toDouble() / imageHeight.toDouble()
        val mappedX = ((left + right).toDouble() / 2.0) * scaleX
        val mappedY = ((top + bottom).toDouble() / 2.0) * scaleY
        if (!mappedX.isFinite() || !mappedY.isFinite() ||
            mappedX < 0.0 || mappedY < 0.0 ||
            mappedX >= displayWidth.toDouble() || mappedY >= displayHeight.toDouble()
        ) return null
        return OcrScreenPoint(mappedX.toInt(), mappedY.toInt())
    }

    fun selectContainingCenter(
        candidates: List<OcrClickableTargetCandidate>,
        x: Int,
        y: Int
    ): String? {
        if (candidates.isEmpty() || candidates.size > MAX_CANDIDATES) return null

        val identities = HashSet<String>(candidates.size)
        var selectedIdentity: String? = null
        var smallestArea = Double.POSITIVE_INFINITY
        var ambiguous = false

        for (candidate in candidates) {
            if (candidate.identity.isBlank()) continue
            if (!identities.add(candidate.identity)) return null
            if (!candidate.visible || !candidate.enabled || candidate.password ||
                !hasPositiveBounds(candidate.bounds) ||
                !contains(candidate.bounds, x, y)
            ) continue

            val candidateArea = area(candidate.bounds)
            when {
                candidateArea < smallestArea -> {
                    smallestArea = candidateArea
                    selectedIdentity = candidate.identity
                    ambiguous = false
                }
                candidateArea == smallestArea -> ambiguous = true
            }
        }

        return selectedIdentity.takeUnless { ambiguous }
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
