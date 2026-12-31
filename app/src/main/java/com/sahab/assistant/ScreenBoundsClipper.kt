package com.sahab.assistant

/**
 * Clips accessibility geometry to the physical display, its owning window,
 * and every scrollable ancestor viewport. A null result is fully clipped.
 */
internal object ScreenBoundsClipper {

    fun clip(
        bounds: ScreenElementBounds,
        screenWidth: Int,
        screenHeight: Int,
        windowBounds: ScreenElementBounds? = null,
        scrollableAncestorBounds: List<ScreenElementBounds> = emptyList()
    ): ScreenElementBounds? {
        if (screenWidth <= 0 || screenHeight <= 0 || !bounds.isValid) return null

        var clipped = intersect(
            bounds,
            ScreenElementBounds(0, 0, screenWidth, screenHeight)
        ) ?: return null

        if (windowBounds != null) {
            clipped = intersect(clipped, windowBounds) ?: return null
        }

        for (ancestor in scrollableAncestorBounds) {
            clipped = intersect(clipped, ancestor) ?: return null
        }
        return clipped
    }

    private fun intersect(
        first: ScreenElementBounds,
        second: ScreenElementBounds
    ): ScreenElementBounds? {
        val result = ScreenElementBounds(
            left = maxOf(first.left, second.left),
            top = maxOf(first.top, second.top),
            right = minOf(first.right, second.right),
            bottom = minOf(first.bottom, second.bottom)
        )
        return result.takeIf { it.isValid }
    }
}
