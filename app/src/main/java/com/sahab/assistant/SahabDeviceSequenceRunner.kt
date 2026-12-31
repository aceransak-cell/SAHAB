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
        failureReason: (R) -> String?
    ): Result<R> {
        val receipts = mutableListOf<R>()
        steps.forEachIndexed { index, step ->
            val stepNumber = index + 1
            if (requiresApproval(step) && !runCatching {
                    approve(stepNumber, steps.size, step)
                }.getOrDefault(false)
            ) {
                return Result(receipts, stepNumber, "STEP_APPROVAL_DECLINED")
            }

            val fresh = runCatching {
                verifyFreshContext(stepNumber, steps.size, step)
            }.getOrDefault(false)
            if (requiresFreshContext(step) && !fresh) {
                return Result(receipts, stepNumber, "STEP_FRESH_CONTEXT_NOT_VERIFIED")
            }

            val receipt = execute(step, fresh)
            receipts += receipt
            if (!isSuccessful(receipt)) {
                return Result(
                    receipts,
                    stepNumber,
                    failureReason(receipt) ?: "STEP_DID_NOT_REACH_SUCCEEDED"
                )
            }
        }
        return Result(receipts)
    }
}
