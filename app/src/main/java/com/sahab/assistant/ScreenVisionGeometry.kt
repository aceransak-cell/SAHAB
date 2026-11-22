package com.sahab.assistant

import kotlin.math.max
import kotlin.math.min

/**
 * Coordinate-safe primitives shared by screenshot perception, OCR and accessibility.
 * Coordinates stay in normalized screenshot space until explicitly transformed.
 */
data class NormalizedScreenRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val area: Float get() = width * height
    val isValid: Boolean
        get() = left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite() &&
            left >= 0f && top >= 0f && right <= 1f && bottom <= 1f &&
            right > left && bottom > top

    fun intersectionOverUnion(other: NormalizedScreenRect): Float {
        if (!isValid || !other.isValid) return 0f
        val intersectionWidth = (min(right, other.right) - max(left, other.left)).coerceAtLeast(0f)
        val intersectionHeight = (min(bottom, other.bottom) - max(top, other.top)).coerceAtLeast(0f)
        val intersection = intersectionWidth * intersectionHeight
        val union = area + other.area - intersection
        return if (union > 0f) (intersection / union).coerceIn(0f, 1f) else 0f
    }

    fun clamp(): NormalizedScreenRect? {
        if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
            return null
        }
        val result = NormalizedScreenRect(
            left.coerceIn(0f, 1f),
            top.coerceIn(0f, 1f),
            right.coerceIn(0f, 1f),
            bottom.coerceIn(0f, 1f)
        )
        return result.takeIf { it.isValid }
    }
}

/**
 * Explicit transform between screenshot pixels and Android display coordinates.
 * Offsets are display pixels, never density-independent pixels.
 */
internal data class ScreenImageGeometry(
    val imageWidth: Int,
    val imageHeight: Int,
    val displayWidth: Int,
    val displayHeight: Int,
    val displayOffsetX: Int = 0,
    val displayOffsetY: Int = 0
) {
    val isValid: Boolean
        get() = imageWidth > 0 && imageHeight > 0 && displayWidth > 0 && displayHeight > 0

    fun toDisplay(rect: NormalizedScreenRect): ScreenElementBounds? {
        if (!isValid || !rect.isValid) return null
        val scaleX = displayWidth.toFloat() / imageWidth
        val scaleY = displayHeight.toFloat() / imageHeight
        val mapped = ScreenElementBounds(
            left = (rect.left * imageWidth * scaleX).toInt() + displayOffsetX,
            top = (rect.top * imageHeight * scaleY).toInt() + displayOffsetY,
            right = (rect.right * imageWidth * scaleX).toInt() + displayOffsetX,
            bottom = (rect.bottom * imageHeight * scaleY).toInt() + displayOffsetY
        )
        return mapped.takeIf { it.isValid }
    }

    fun toNormalized(bounds: ScreenElementBounds): NormalizedScreenRect? {
        if (!isValid || !bounds.isValid) return null
        val rect = NormalizedScreenRect(
            left = (bounds.left - displayOffsetX).toFloat() / displayWidth,
            top = (bounds.top - displayOffsetY).toFloat() / displayHeight,
            right = (bounds.right - displayOffsetX).toFloat() / displayWidth,
            bottom = (bounds.bottom - displayOffsetY).toFloat() / displayHeight
        )
        return rect.clamp()
    }
}

/** Evidence provenance is retained so a visual guess is never mistaken for a verified control. */
enum class ScreenPerceptionSource {
    ACCESSIBILITY,
    OCR,
    VISUAL_MODEL,
    GEOMETRIC_HEURISTIC
}

enum class ScreenVisualRole {
    UNKNOWN,
    BUTTON,
    ICON,
    TEXT,
    INPUT,
    CHECKBOX,
    SWITCH,
    RADIO,
    TAB,
    TOOLBAR,
    NAVIGATION,
    IMAGE,
    LIST_ITEM,
    CARD,
    SCROLL_REGION,
    DIALOG,
    MENU
}

/**
 * Model/heuristic output in normalized screenshot coordinates.
 * A candidate is evidence only; it is not permission to execute a gesture.
 */
data class ScreenVisualCandidate(
    val id: String,
    val bounds: NormalizedScreenRect,
    val role: ScreenVisualRole = ScreenVisualRole.UNKNOWN,
    val caption: String = "",
    val confidence: Float,
    val source: ScreenPerceptionSource,
    val modelLabel: String = "",
    val interpretation: ScreenVisualInterpretation? = null
) {
    val isUsable: Boolean
        get() = id.isNotBlank() && bounds.isValid && confidence.isFinite() &&
            confidence in 0f..1f && source != ScreenPerceptionSource.ACCESSIBILITY
}

/** Fused region with auditable evidence and optional accessibility grounding. */
data class ScreenPerceptionRegion(
    val bounds: NormalizedScreenRect,
    val role: ScreenVisualRole,
    val caption: String,
    val confidence: Float,
    val evidence: Set<ScreenPerceptionSource>,
    val accessibilityElementId: String? = null,
    val accessibilityActionable: Boolean = false
) {
    /** Visual/OCR evidence alone can never authorize a tap. */
    val safeForAccessibilityAction: Boolean
        get() = accessibilityActionable && !accessibilityElementId.isNullOrBlank() &&
            ScreenPerceptionSource.ACCESSIBILITY in evidence &&
            bounds.isValid && confidence >= MIN_ACTION_CONFIDENCE

    companion object {
        const val MIN_ACTION_CONFIDENCE = 0.82f
    }
}
