package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class SahabAgentExecutionStartGateTest {
    @Test
    fun failedStatusMarkerDoesNotInvokeAgent() {
        var agentInvocations = 0
        var rejectedResults = 0

        val result = SahabAgentExecutionStartGate.runAfterMarker(
            recordStarted = { false },
            onRejected = {
                rejectedResults += 1
                "REJECTED"
            },
            execute = {
                agentInvocations += 1
                "EXECUTED"
            }
        )

        assertEquals("REJECTED", result)
        assertEquals(0, agentInvocations)
        assertEquals(1, rejectedResults)
    }

    @Test
    fun markerPersistenceExceptionFailsClosedWithoutInvokingAgent() {
        var agentInvocations = 0

        val result = SahabAgentExecutionStartGate.runAfterMarker(
            recordStarted = { throw IllegalStateException("storage unavailable") },
            onRejected = { "REJECTED" },
            execute = {
                agentInvocations += 1
                "EXECUTED"
            }
        )

        assertEquals("REJECTED", result)
        assertEquals(0, agentInvocations)
    }

    @Test
    fun committedStatusMarkerAllowsExactlyOneExecution() {
        var agentInvocations = 0

        val result = SahabAgentExecutionStartGate.runAfterMarker(
            recordStarted = { true },
            onRejected = { "REJECTED" },
            execute = {
                agentInvocations += 1
                "EXECUTED"
            }
        )

        assertEquals("EXECUTED", result)
        assertEquals(1, agentInvocations)
    }
}
