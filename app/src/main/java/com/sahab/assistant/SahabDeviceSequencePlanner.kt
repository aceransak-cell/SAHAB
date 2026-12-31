package com.sahab.assistant

/**
 * Prepares every step before dispatch is allowed. Cancellation or any planning
 * rejection returns no partial plan, so callers cannot accidentally execute it.
 */
internal object SahabDeviceSequencePlanner {
    sealed interface StepPlan<out T> {
        data class Ready<T>(val value: T) : StepPlan<T>
        data class Rejected(val reason: String) : StepPlan<Nothing>
    }

    data class Result<T>(
        val plans: List<T>,
        val stoppedAtStep: Int? = null,
        val stopReason: String? = null
    ) {
        val ready: Boolean
            get() = stoppedAtStep == null && stopReason == null
    }

    fun <I, O> prepareAll(
        inputs: List<I>,
        isCancelled: () -> Boolean = { false },
        prepare: (input: I, stepIndex: Int, totalSteps: Int) -> StepPlan<O>
    ): Result<O> {
        val plans = mutableListOf<O>()
        fun cancellationRequested(): Boolean =
            runCatching { isCancelled() }.getOrDefault(true)

        inputs.forEachIndexed { index, input ->
            val stepNumber = index + 1
            if (cancellationRequested()) {
                return Result(emptyList(), stepNumber, "SEQUENCE_CANCELLED_DURING_PLANNING")
            }
            val planned = try {
                prepare(input, stepNumber, inputs.size)
            } catch (_: Exception) {
                return Result(emptyList(), stepNumber, "STEP_PLAN_EXCEPTION")
            }
            if (cancellationRequested()) {
                return Result(emptyList(), stepNumber, "SEQUENCE_CANCELLED_DURING_PLANNING")
            }
            when (planned) {
                is StepPlan.Ready -> plans += planned.value
                is StepPlan.Rejected -> return Result(
                    emptyList(),
                    stepNumber,
                    "STEP_${stepNumber}_PLAN_REJECTED: ${planned.reason}"
                )
            }
        }
        return Result(plans)
    }
}
