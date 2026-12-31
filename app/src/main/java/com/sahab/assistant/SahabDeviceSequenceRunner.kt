package com.sahab.assistant

/**
 * Runs already-planned device steps in order. This class owns only sequencing;
 * planning, Android authorization, and the actual device dispatcher remain external.
 */
internal object SahabDeviceSequenceRunner {
    data class Result<R>(
        val receipts: List<R>,
        val stoppedAtStep: Int? = null,
        val stopReason: String? = null
    )

    fun <T, R> run(
        steps: List<T>,
        requiresApproval: (T) -> Boolean,
        requiresFreshContext: (T) -> Boolean,
        approve: (stepIndex: Int, totalSteps: Int, step: T) -> Boolean,
        verifyFreshContext: (stepIndex: Int, totalSteps: Int, step: T) -> Boolean,
        execute: (step: T, freshContextVerified: Boolean) -> R,
        isSuccessful: (R) -> Boolean,
        failureReason: (R) -> String?,
        isCancelled: () -> Boolean = { false }
    ): Result<R> {
        val receipts = mutableListOf<R>()
        fun cancellationRequested(): Boolean = runCatching { isCancelled() }.getOrDefault(true)
        steps.forEachIndexed { index, step ->
            val stepNumber = index + 1
            if (cancellationRequested()) return Result(receipts, stepNumber, "SEQUENCE_CANCELLED")
            if (requiresApproval(step) && !runCatching {
                    approve(stepNumber, steps.size, step)
                }.getOrDefault(false)
            ) {
                return Result(receipts, stepNumber, "STEP_APPROVAL_DECLINED")
            }

            if (cancellationRequested()) return Result(receipts, stepNumber, "SEQUENCE_CANCELLED")
            val fresh = runCatching {
                verifyFreshContext(stepNumber, steps.size, step)
            }.getOrDefault(false)
            if (requiresFreshContext(step) && !fresh) {
                return Result(receipts, stepNumber, "STEP_FRESH_CONTEXT_NOT_VERIFIED")
            }

            if (cancellationRequested()) return Result(receipts, stepNumber, "SEQUENCE_CANCELLED_BEFORE_DISPATCH")
            val receipt = try {
                execute(step, fresh)
            } catch (_: Exception) {
                return Result(receipts, stepNumber, "STEP_EXECUTION_EXCEPTION_OUTCOME_UNKNOWN")
            }
            receipts += receipt
            if (!isSuccessful(receipt)) {
                return Result(
                    receipts,
                    stepNumber,
                    failureReason(receipt) ?: "STEP_DID_NOT_REACH_SUCCEEDED"
                )
            }
            if (cancellationRequested()) {
                return Result(receipts, stepNumber, "SEQUENCE_CANCELLED_AFTER_STEP_DISPATCH_OUTCOME_RECORDED")
            }
        }
        return Result(receipts)
    }
}
