package com.sahab.assistant

/**
 * Pure adaptive-scroll bounds and progress accounting.
 * Immutable plan + stateful monitor, both safe to reuse via [ScrollProgressMonitor.reset].
 */
object AdaptiveScrollPolicy {

    private const val MIN_STEPS = 1
    private const val MAX_STEPS = 10
    private const val MIN_FRACTION = 0.20f
    private const val MAX_FRACTION = 0.85f
    private const val DEFAULT_NO_PROGRESS_LIMIT = 1 // stop after the first accepted attempt that shows no progress

    data class Plan(
        val maxSteps: Int,
        val fraction: Float,
        val noProgressLimit: Int
    )

    /**
     * Sanitizes inputs. Non-finite fraction falls back to a safe middle value.
     */
    fun plan(
        requestedSteps: Int,
        requestedFraction: Float,
        requestedNoProgressLimit: Int = DEFAULT_NO_PROGRESS_LIMIT
    ): Plan {
        val safeFraction = if (requestedFraction.isFinite()) {
            requestedFraction.coerceIn(MIN_FRACTION, MAX_FRACTION)
        } else {
            (MIN_FRACTION + MAX_FRACTION) / 2f
        }
        return Plan(
            maxSteps = requestedSteps.coerceIn(MIN_STEPS, MAX_STEPS),
            fraction = safeFraction,
            noProgressLimit = requestedNoProgressLimit.coerceIn(1, MAX_STEPS)
        )
    }
}

/**
 * Tracks progress across scroll attempts.
 * - [observe] returns true while more attempts are allowed.
 * - [result] returns (acceptedAny, screenChanged).
 * - [reset] allows reuse for a new scroll session.
 */
class ScrollProgressMonitor(private val plan: AdaptiveScrollPolicy.Plan) {

    private var completedSteps = 0
    private var consecutiveNoProgress = 0
    private var acceptedAny = false
    private var screenChanged = false

    fun observe(accepted: Boolean, beforeFingerprint: String, afterFingerprint: String): Boolean {
        if (completedSteps >= plan.maxSteps) return false
        completedSteps++
        acceptedAny = acceptedAny || accepted

        val changed = accepted &&
            beforeFingerprint.isNotBlank() &&
            afterFingerprint.isNotBlank() &&
            beforeFingerprint != afterFingerprint

        if (changed) {
            screenChanged = true
            consecutiveNoProgress = 0
        } else {
            consecutiveNoProgress++
        }

        return completedSteps < plan.maxSteps &&
            consecutiveNoProgress < plan.noProgressLimit
    }

    fun result(): Pair<Boolean, Boolean> = acceptedAny to screenChanged

    fun reset() {
        completedSteps = 0
        consecutiveNoProgress = 0
        acceptedAny = false
        screenChanged = false
    }

    val stepsDone: Int get() = completedSteps
    val noProgressStreak: Int get() = consecutiveNoProgress
}
