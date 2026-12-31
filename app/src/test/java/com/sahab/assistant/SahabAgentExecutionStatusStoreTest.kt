package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabAgentExecutionStatusStoreTest {
    @Test fun singleReceiptStoresOnlyLifecycleMetadata() {
        SahabAgentExecutionStatusStore.clearForTests()
        val receipt = SahabAgentRuntimeCore.ExecutionReceipt(
            taskId = "task-123",
            correlationId = "correlation-123",
            agentId = SahabAgentId.DEVICE,
            state = SahabAgentTaskState.SUCCEEDED,
            result = SahabAgentResult(
                SahabAgentId.DEVICE,
                SahabAgentOutcome.COMPLETED,
                "PRIVATE_SCREEN_TEXT",
                evidence = listOf(SahabAgentEvidence(
                    "private", "https://example.com/private", 10L, "PRIVATE_EVIDENCE"
                ))
            ),
            startedAtMillis = 100L,
            finishedAtMillis = 200L
        )

        SahabAgentExecutionStatusStore.record(receipt)
        val saved = SahabAgentExecutionStatusStore.snapshot().single()

        assertEquals("task-123", saved.executionId)
        assertEquals("TASK", saved.kind)
        assertEquals("SUCCEEDED", saved.state)
        assertEquals(100L, saved.startedAtMillis)
        assertEquals(200L, saved.finishedAtMillis)
        assertFalse(saved.toString().contains("PRIVATE_SCREEN_TEXT"))
        assertFalse(saved.toString().contains("PRIVATE_EVIDENCE"))
        assertFalse(saved.toString().contains("example.com"))
    }

    @Test fun statusHistoryIsNewestFirstAndBounded() {
        SahabAgentExecutionStatusStore.clearForTests()
        repeat(20) { index ->
            SahabAgentExecutionStatusStore.record(
                SahabAgentRuntimeCore.ExecutionReceipt(
                    taskId = "task-$index",
                    correlationId = "correlation-$index",
                    agentId = SahabAgentId.DEVICE,
                    state = SahabAgentTaskState.FAILED,
                    errorCode = "ERROR_$index",
                    startedAtMillis = index.toLong(),
                    finishedAtMillis = index.toLong() + 1L
                )
            )
        }

        val saved = SahabAgentExecutionStatusStore.snapshot()
        assertEquals(12, saved.size)
        assertEquals("task-19", saved.first().executionId)
        assertEquals("task-8", saved.last().executionId)
    }


    @Test fun activeObserversReceiveLateReceiptsAndCanUnsubscribe() {
        SahabAgentExecutionStatusStore.clearForTests()
        val observedSizes = mutableListOf<Int>()
        val listener: (List<SahabAgentExecutionStatusStore.Entry>) -> Unit = {
            observedSizes += it.size
        }
        SahabAgentExecutionStatusStore.addListener(listener)
        SahabAgentExecutionStatusStore.record(
            SahabAgentRuntimeCore.ExecutionReceipt(
                taskId = "late-task",
                correlationId = "late-correlation",
                agentId = SahabAgentId.DEVICE,
                state = SahabAgentTaskState.SUCCEEDED,
                startedAtMillis = 1L,
                finishedAtMillis = 2L
            )
        )
        SahabAgentExecutionStatusStore.removeListener(listener)
        SahabAgentExecutionStatusStore.record(
            SahabAgentRuntimeCore.ExecutionReceipt(
                taskId = "unobserved-task",
                correlationId = "unobserved-correlation",
                agentId = SahabAgentId.DEVICE,
                state = SahabAgentTaskState.FAILED,
                startedAtMillis = 3L,
                finishedAtMillis = 4L
            )
        )

        assertEquals(listOf(0, 1), observedSizes)
    }


    @Test fun queueRecoveryDoesNotOverwriteAnAlreadyPersistedFinalReceipt() {
        SahabAgentExecutionStatusStore.clearForTests()
        val taskId = "9f5f4b52-2f4d-4c0a-a4a1-84e6e3d8d1c4"
        SahabAgentExecutionStatusStore.record(
            SahabAgentRuntimeCore.ExecutionReceipt(
                taskId = taskId,
                correlationId = "corr-final",
                agentId = SahabAgentId.RESEARCH,
                state = SahabAgentTaskState.SUCCEEDED,
                startedAtMillis = 100L,
                finishedAtMillis = 200L
            )
        )

        SahabAgentExecutionStatusStore.recordRecoveredQueueTask(
            taskId = taskId,
            state = "FAILED",
            startedAtMillis = 50L,
            finishedAtMillis = 300L
        )

        assertEquals("SUCCEEDED", SahabAgentExecutionStatusStore.snapshot().single().state)
    }

    @Test fun sequenceStatusRetainsStepOutcomesWithoutPayloads() {
        SahabAgentExecutionStatusStore.clearForTests()
        val first = SahabAgentRuntimeCore.ExecutionReceipt(
            "step-1", "corr-1", SahabAgentId.DEVICE, SahabAgentTaskState.SUCCEEDED,
            startedAtMillis = 10L, finishedAtMillis = 20L
        )
        val second = SahabAgentRuntimeCore.ExecutionReceipt(
            "step-2", "corr-2", SahabAgentId.DEVICE, SahabAgentTaskState.FAILED,
            errorCode = "POSTCONDITION_AMBIGUOUS",
            result = SahabAgentResult(SahabAgentId.DEVICE, SahabAgentOutcome.FAILED, "PRIVATE_TEXT"),
            startedAtMillis = 30L, finishedAtMillis = 40L
        )
        SahabAgentExecutionStatusStore.record(
            SahabAgentCoordinator.SequenceReceipt(
                totalSteps = 2,
                receipts = listOf(first, second),
                stoppedAtStep = 2,
                stopReason = "POSTCONDITION_AMBIGUOUS",
                executionId = "9f5f4b52-2f4d-4c0a-a4a1-84e6e3d8d1c3"
            )
        )

        val saved = SahabAgentExecutionStatusStore.snapshot().single()
        assertEquals("9f5f4b52-2f4d-4c0a-a4a1-84e6e3d8d1c3", saved.executionId)
        assertEquals("DEVICE_SEQUENCE", saved.kind)
        assertEquals("STOPPED", saved.state)
        assertEquals(listOf("SUCCEEDED", "FAILED:POSTCONDITION_AMBIGUOUS"), saved.stepStates)
        assertFalse(saved.toString().contains("PRIVATE_TEXT"))
    }
}
