package com.sahab.assistant

/** Pure adaptive-scroll bounds and progress accounting. */
object AdaptiveScrollPolicy {
    data class Plan(
        val maxSteps: Int,
        val fraction: Float,
        val noProgressLimit: Int
    )

    fun plan(requestedSteps: Int, requestedFraction: Float): Plan = Plan(
        maxSteps = requestedSteps.coerceIn(1, 10),
        fraction = requestedFraction.coerceIn(0.20f, 0.85f),
        noProgressLimit = 1
    )
}

class ScrollProgressMonitor(private val plan: AdaptiveScrollPolicy.Plan) {
    private var completedSteps = 0
    private var consecutiveNoProgress = 0
    private var acceptedAny = false
    private var screenChanged = false

    fun observe(accepted: Boolean, beforeFingerprint: String, afterFingerprint: String): Boolean {
        completedSteps++
        acceptedAny = acceptedAny || accepted
        val changed = accepted && beforeFingerprint.isNotBlank() &&
            afterFingerprint.isNotBlank() && beforeFingerprint != afterFingerprint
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
}
