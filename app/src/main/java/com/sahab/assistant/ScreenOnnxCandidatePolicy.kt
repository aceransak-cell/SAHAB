package com.sahab.assistant

import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure candidate gate for the optional NAV_001 crop classifier.
 *
 * The classifier must never score an incomplete screen snapshot or a node
 * that cannot safely be re-resolved as a visible, enabled control. This
 * policy only selects crops; it does not infer a target or authorize actions.
 */
internal object ScreenOnnxCandidatePolicy {
    const val MAX_CANDIDATES = 8

    private const val MIN_CONTROL_DP = 12f
    private const val MAX_CONTROL_DP = 128f
    private const val MAX_TOP_BAR_FRACTION = 0.35f
    private const val MIN_SUPPORTED_DENSITY = 0.5f
    private const val MAX_SUPPORTED_DENSITY = 10f

    fun select(snapshot: ScreenSemanticSnapshot): List<ScreenElementSnapshot> {
        val width = snapshot.screenWidth
        val height = snapshot.screenHeight
        val density = snapshot.density
        if (snapshot.truncated ||
            width <= 0 ||
            height <= 0 ||
            !density.isFinite() ||
            density !in MIN_SUPPORTED_DENSITY..MAX_SUPPORTED_DENSITY
        ) return emptyList()

        val minimum = (MIN_CONTROL_DP * density).roundToInt().coerceAtLeast(12)
        val maximum = (MAX_CONTROL_DP * density).roundToInt().coerceAtLeast(minimum)

        return snapshot.elements.asSequence()
            .filter { element ->
                element.visible &&
                    element.enabled &&
                    element.actionable &&
                    !element.password &&
                    !element.editable &&
                    !element.scrollable
            }
            .filter { element ->
                val bounds = element.bounds
                bounds.isValid &&
                    bounds.left >= 0 &&
                    bounds.top >= 0 &&
                    bounds.right <= width &&
                    bounds.bottom <= height
            }
            .filter { element ->
                element.bounds.top <= height * MAX_TOP_BAR_FRACTION
            }
            .filter { element ->
                element.bounds.width in minimum..maximum &&
                    element.bounds.height in minimum..maximum
            }
            .sortedWith(
                compareBy<ScreenElementSnapshot> { it.bounds.top }
                    .thenBy { min(it.bounds.left, width - it.bounds.right) }
                    .thenBy { it.bounds.left }
            )
            .take(MAX_CANDIDATES)
            .toList()
    }
}
