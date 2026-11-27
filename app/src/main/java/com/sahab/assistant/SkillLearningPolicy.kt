package com.sahab.assistant

/**
 * Pure policy for evaluating historical skill outcomes.
 *
 * This class deliberately has no Android or persistence dependencies so its
 * thresholds, freshness rules and retry limits can be tested independently.
 */
object SkillLearningPolicy {
    data class Counters(val successes: Int, val failures: Int)

    const val MIN_OBSERVATIONS_FOR_RELIABILITY = 5
    const val MIN_RELIABILITY_CONFIDENCE = 0.70f
    const val MIN_RETRY_BUDGET = 1
    const val MAX_RETRY_BUDGET = 3

    private const val MAX_EVIDENCE_AGE_MILLIS =
        90L * 24L * 60L * 60L * 1000L

    fun isEvidenceFresh(updatedAt: Long, nowMillis: Long): Boolean =
        updatedAt > 0L &&
            nowMillis >= updatedAt &&
            nowMillis - updatedAt <= MAX_EVIDENCE_AGE_MILLIS

    fun nextCounters(
        successes: Long,
        failures: Long,
        updatedAt: Long,
        nowMillis: Long,
        succeeded: Boolean
    ): Counters {
        val fresh = isEvidenceFresh(updatedAt, nowMillis)
        val safeSuccesses =
            if (fresh) successes.coerceIn(0L, Int.MAX_VALUE.toLong()) else 0L
        val safeFailures =
            if (fresh) failures.coerceIn(0L, Int.MAX_VALUE.toLong()) else 0L

        return Counters(
            successes = (safeSuccesses + if (succeeded) 1L else 0L)
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            failures = (safeFailures + if (succeeded) 0L else 1L)
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        )
    }

    /** Laplace-smoothed success estimate; avoids treating tiny samples as certainty. */
    fun confidence(successes: Int, failures: Int): Float {
        val safeSuccesses = successes.coerceAtLeast(0).toDouble()
        val safeFailures = failures.coerceAtLeast(0).toDouble()
        return ((safeSuccesses + 1.0) /
            (safeSuccesses + safeFailures + 2.0)).toFloat()
    }

    fun isReliable(
        successes: Int,
        failures: Int,
        updatedAt: Long,
        nowMillis: Long
    ): Boolean =
        isEvidenceFresh(updatedAt, nowMillis) &&
            isReliable(successes, failures)

    fun isReliable(successes: Int, failures: Int): Boolean {
        if (successes < 0 || failures < 0) return false
        val observations = successes.toLong() + failures.toLong()
        return observations >= MIN_OBSERVATIONS_FOR_RELIABILITY &&
            confidence(successes, failures) >= MIN_RELIABILITY_CONFIDENCE
    }

    /**
     * Retry budget is conservative until enough fresh evidence exists.
     * The caller must still verify every retry against current screen state.
     */
    fun retryBudget(successes: Int, failures: Int): Int {
        val safeSuccesses = successes.coerceAtLeast(0)
        val safeFailures = failures.coerceAtLeast(0)
        val observations = safeSuccesses.toLong() + safeFailures.toLong()

        if (observations < 3L) return 2

        return when {
            confidence(safeSuccesses, safeFailures) >= 0.80f -> MAX_RETRY_BUDGET
            confidence(safeSuccesses, safeFailures) <= 0.35f -> MIN_RETRY_BUDGET
            else -> 2
        }.coerceIn(MIN_RETRY_BUDGET, MAX_RETRY_BUDGET)
    }
}

/**
 * Prevents aggregate skill history from one app being reused for another app's
 * starting screen. App-scoped evidence wins; missing app evidence stays neutral.
 */
internal object TaskRetryBudgetPolicy {
    fun select(
        hasAppScreenContext: Boolean,
        appScopedRetryBudget: Int?,
        aggregateRetryBudget: Int
    ): Int = if (hasAppScreenContext) {
        appScopedRetryBudget ?: 2
    } else {
        aggregateRetryBudget
    }
}
