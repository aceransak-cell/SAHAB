package com.sahab.assistant

/**
 * One privacy-minimized sample collected while waiting for an asynchronous UI
 * postcondition. No labels, text, coordinates, or node objects are retained.
 */
internal data class AccessibilityPostconditionSample(
    val packageName: String?,
    val screenSignature: String?,
    val generation: Long?,
    val conditionMet: Boolean
)

internal data class AccessibilityPostconditionProgress(
    val consecutiveStableSamples: Int,
    val lastSignature: String?
)

/**
 * Pure policy for requiring repeated, same-screen evidence before accepting a
 * postcondition. A single transient accessibility tree observation is not
 * treated as a stable result.
 */
internal object AccessibilityPostconditionWaitPolicy {
    fun advance(
        previous: AccessibilityPostconditionProgress,
        sample: AccessibilityPostconditionSample
    ): AccessibilityPostconditionProgress {
        val signature = sample.screenSignature?.takeIf { it.isNotBlank() }
        if (!sample.conditionMet || signature == null) {
            return AccessibilityPostconditionProgress(0, signature)
        }
        val count = if (signature == previous.lastSignature) {
            previous.consecutiveStableSamples + 1
        } else {
            1
        }
        return AccessibilityPostconditionProgress(count, signature)
    }

    fun isReady(
        progress: AccessibilityPostconditionProgress,
        requiredStableSamples: Int
    ): Boolean = requiredStableSamples.coerceIn(1, 5) <= progress.consecutiveStableSamples
}
