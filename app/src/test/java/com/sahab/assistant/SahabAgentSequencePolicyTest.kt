package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabAgentSequencePolicyTest {
    @Test fun acceptsTwoToFiveExplicitDeviceSteps() {
        val result = SahabAgentSequencePolicy.validate(
            listOf("افتح تطبيق الإعدادات", "ارجع للخلف")
        )
        assertNull(result.errorCode)
        assertEquals(2, result.requests.size)
    }

    @Test fun rejectsSequencesOutsideBoundedStepCount() {
        assertEquals(
            "DEVICE_SEQUENCE_STEP_COUNT_OUT_OF_RANGE",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف")).errorCode
        )
        assertEquals(
            "DEVICE_SEQUENCE_STEP_COUNT_OUT_OF_RANGE",
            SahabAgentSequencePolicy.validate(List(6) { "ارجع للخلف" }).errorCode
        )
    }

    @Test fun rejectsBlankAndOversizedSteps() {
        assertEquals(
            "DEVICE_SEQUENCE_INVALID_STEP_TEXT",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", " ")).errorCode
        )
        assertEquals(
            "DEVICE_SEQUENCE_INVALID_STEP_TEXT",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", "ا".repeat(2_001))).errorCode
        )
    }

    @Test fun rejectsNonDeviceAndModelOnlyRequests() {
        assertEquals(
            "DEVICE_SEQUENCE_CONTAINS_NON_DEVICE_STEP",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", "ابحث عن الطقس")).errorCode
        )
        assertEquals(
            "DEVICE_SEQUENCE_CONTAINS_NON_DEVICE_STEP",
            SahabAgentSequencePolicy.validate(listOf("ارجع للخلف", "افعل الشيء المناسب")).errorCode
        )
    }

    @Test fun trimsEachStepBeforeClassification() {
        val result = SahabAgentSequencePolicy.validate(
            listOf("  ارجع للخلف  ", " افتح تطبيق الإعدادات ")
        )
        assertNull(result.errorCode)
        assertEquals(listOf("ارجع للخلف", "افتح تطبيق الإعدادات"), result.requests)
    }
}


class SahabDeviceSequenceRunnerTest {
    private data class Step(
        val approvalRequired: Boolean = true,
        val freshRequired: Boolean = true
    )
    private data class Receipt(val successful: Boolean, val error: String? = null)

    private val steps = listOf(Step(), Step(), Step())

    private fun run(
        approve: (Int) -> Boolean = { true },
        fresh: (Int) -> Boolean = { true },
        execute: (Int) -> Receipt = { Receipt(true) }
    ) = SahabDeviceSequenceRunner.run(
        steps = steps,
        requiresApproval = { it.approvalRequired },
        requiresFreshContext = { it.freshRequired },
        approve = { index, _, _ -> approve(index) },
        verifyFreshContext = { index, _, _ -> fresh(index) },
        execute = { _, _ ->
            executed += executed.size + 1
            execute(executed.size)
        },
        isSuccessful = { it.successful },
        failureReason = { it.error }
    )

    private val executed = mutableListOf<Int>()

    @Test fun approvalDeclinePreventsCurrentAndLaterDispatch() {
        executed.clear()
        val result = run(approve = { it != 2 })
        assertEquals(listOf(Receipt(true)), result.receipts)
        assertEquals(listOf(1), executed)
        assertEquals(2, result.stoppedAtStep)
        assertEquals("STEP_APPROVAL_DECLINED", result.stopReason)
    }

    @Test fun freshContextFailurePreventsDispatchAndLaterSteps() {
        executed.clear()
        val result = run(fresh = { it != 2 })
        assertEquals(listOf(Receipt(true)), result.receipts)
        assertEquals(listOf(1), executed)
        assertEquals(2, result.stoppedAtStep)
        assertEquals("STEP_FRESH_CONTEXT_NOT_VERIFIED", result.stopReason)
    }

    @Test fun nonSuccessfulReceiptStopsSequence() {
        executed.clear()
        val result = run(execute = {
            if (it == 2) Receipt(false, "AMBIGUOUS_POSTCONDITION") else Receipt(true)
        })
        assertEquals(2, result.receipts.size)
        assertEquals(listOf(1, 2), executed)
        assertEquals(2, result.stoppedAtStep)
        assertEquals("AMBIGUOUS_POSTCONDITION", result.stopReason)
    }

    @Test fun callbackExceptionsFailClosed() {
        executed.clear()
        val result = SahabDeviceSequenceRunner.run(
            steps = steps,
            requiresApproval = { it.approvalRequired },
            requiresFreshContext = { it.freshRequired },
            approve = { _, _, _ -> throw IllegalStateException("approval callback failed") },
            verifyFreshContext = { _, _, _ -> true },
            execute = { _, _ -> executed += 1; Receipt(true) },
            isSuccessful = { it.successful },
            failureReason = { it.error }
        )
        assertTrue(result.receipts.isEmpty())
        assertTrue(executed.isEmpty())
        assertEquals(1, result.stoppedAtStep)
        assertEquals("STEP_APPROVAL_DECLINED", result.stopReason)
    }

    @Test fun freshContextCallbackExceptionFailsClosed() {
        executed.clear()
        val result = SahabDeviceSequenceRunner.run(
            steps = steps,
            requiresApproval = { it.approvalRequired },
            requiresFreshContext = { it.freshRequired },
            approve = { _, _, _ -> true },
            verifyFreshContext = { _, _, _ -> throw IllegalStateException("context unavailable") },
            execute = { _, _ -> executed += 1; Receipt(true) },
            isSuccessful = { it.successful },
            failureReason = { it.error }
        )
        assertTrue(result.receipts.isEmpty())
        assertTrue(executed.isEmpty())
        assertEquals(1, result.stoppedAtStep)
        assertEquals("STEP_FRESH_CONTEXT_NOT_VERIFIED", result.stopReason)
    }


    @Test fun cancellationBeforeSequencePreventsApprovalAndDispatch() {
        executed.clear()
        var approvals = 0
        val result = SahabDeviceSequenceRunner.run(
            steps = steps,
            requiresApproval = { true },
            requiresFreshContext = { true },
            approve = { _, _, _ -> approvals++; true },
            verifyFreshContext = { _, _, _ -> true },
            execute = { _, _ -> executed += 1; Receipt(true) },
            isSuccessful = { it.successful },
            failureReason = { it.error },
            isCancelled = { true }
        )
        assertEquals(0, approvals)
        assertTrue(executed.isEmpty())
        assertTrue(result.receipts.isEmpty())
        assertEquals(1, result.stoppedAtStep)
        assertEquals("SEQUENCE_CANCELLED", result.stopReason)
    }

    @Test fun cancellationDuringDispatchRetainsReceiptAndDoesNotStartNextStep() {
        executed.clear()
        var cancelled = false
        val result = SahabDeviceSequenceRunner.run(
            steps = steps,
            requiresApproval = { true },
            requiresFreshContext = { true },
            approve = { _, _, _ -> true },
            verifyFreshContext = { _, _, _ -> true },
            execute = { _, _ ->
                executed += executed.size + 1
                cancelled = true
                Receipt(true)
            },
            isSuccessful = { it.successful },
            failureReason = { it.error },
            isCancelled = { cancelled }
        )
        assertEquals(listOf(1), executed)
        assertEquals(listOf(Receipt(true)), result.receipts)
        assertEquals(1, result.stoppedAtStep)
        assertEquals(
            "SEQUENCE_CANCELLED_AFTER_STEP_DISPATCH_OUTCOME_RECORDED",
            result.stopReason
        )
    }

    @Test fun executionExceptionReportsUnknownDispatchOutcomeAndStops() {
        executed.clear()
        // Explicit type keeps the receipt contract visible even though this
        // dispatch always fails before producing one.
        val failingDispatch: (Step, Boolean) -> Receipt = { _, _ ->
            executed += 1
            throw IllegalStateException("dispatch outcome unknown")
        }
        val result = SahabDeviceSequenceRunner.run(
            steps = steps,
            requiresApproval = { true },
            requiresFreshContext = { true },
            approve = { _, _, _ -> true },
            verifyFreshContext = { _, _, _ -> true },
            execute = failingDispatch,
            isSuccessful = { it.successful },
            failureReason = { it.error }
        )
        assertEquals(listOf(1), executed)
        assertTrue(result.receipts.isEmpty())
        assertEquals(1, result.stoppedAtStep)
        assertEquals("STEP_EXECUTION_EXCEPTION_OUTCOME_UNKNOWN", result.stopReason)
    }

    @Test fun successfulSequenceExecutesEveryStepInOrder() {
        executed.clear()
        val result = run()
        assertEquals(3, result.receipts.size)
        assertEquals(listOf(1, 2, 3), executed)
        assertNull(result.stoppedAtStep)
        assertNull(result.stopReason)
    }
}


class SahabDeviceSequencePlannerTest {
    @Test fun cancellationBeforePlanningReturnsNoPlans() {
        var prepared = 0
        val result = SahabDeviceSequencePlanner.prepareAll(
            inputs = listOf("one", "two"),
            isCancelled = { true }
        ) { input, _, _ ->
            prepared++
            SahabDeviceSequencePlanner.StepPlan.Ready(input)
        }
        assertTrue(result.plans.isEmpty())
        assertEquals(0, prepared)
        assertEquals(1, result.stoppedAtStep)
        assertEquals("SEQUENCE_CANCELLED_DURING_PLANNING", result.stopReason)
    }

    @Test fun cancellationDuringPlanningDiscardsPartialPlansAndStops() {
        var cancelled = false
        val prepared = mutableListOf<String>()
        val result = SahabDeviceSequencePlanner.prepareAll(
            inputs = listOf("one", "two", "three"),
            isCancelled = { cancelled }
        ) { input, _, _ ->
            prepared += input
            if (input == "two") cancelled = true
            SahabDeviceSequencePlanner.StepPlan.Ready(input)
        }
        assertEquals(listOf("one", "two"), prepared)
        assertTrue(result.plans.isEmpty())
        assertEquals(2, result.stoppedAtStep)
        assertEquals("SEQUENCE_CANCELLED_DURING_PLANNING", result.stopReason)
    }

    @Test fun planningRejectionDiscardsEarlierPlans() {
        val result = SahabDeviceSequencePlanner.prepareAll(
            inputs = listOf("one", "bad", "three")
        ) { input, _, _ ->
            if (input == "bad") SahabDeviceSequencePlanner.StepPlan.Rejected("invalid")
            else SahabDeviceSequencePlanner.StepPlan.Ready(input)
        }
        assertTrue(result.plans.isEmpty())
        assertEquals(2, result.stoppedAtStep)
        assertEquals("STEP_2_PLAN_REJECTED: invalid", result.stopReason)
    }

    @Test fun planningExceptionFailsClosedWithoutPartialPlans() {
        val result = SahabDeviceSequencePlanner.prepareAll(
            inputs = listOf("one", "two")
        ) { input, _, _ ->
            if (input == "two") throw IllegalStateException("planner failed")
            SahabDeviceSequencePlanner.StepPlan.Ready(input)
        }
        assertTrue(result.plans.isEmpty())
        assertEquals(2, result.stoppedAtStep)
        assertEquals("STEP_PLAN_EXCEPTION", result.stopReason)
    }

    @Test fun cancellationProbeExceptionFailsClosed() {
        var prepared = 0
        val result = SahabDeviceSequencePlanner.prepareAll(
            inputs = listOf("one"),
            isCancelled = { throw IllegalStateException("lifecycle unavailable") }
        ) { input, _, _ ->
            prepared++
            SahabDeviceSequencePlanner.StepPlan.Ready(input)
        }
        assertEquals(0, prepared)
        assertTrue(result.plans.isEmpty())
        assertEquals("SEQUENCE_CANCELLED_DURING_PLANNING", result.stopReason)
    }
}
