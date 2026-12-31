package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabAgentRuntimeCoreTest {
    private class StubAgent(
        override val id: SahabAgentId,
        private val supported: Set<SahabAgentTaskKind>
    ) : SahabAgent {
        override fun supports(kind: SahabAgentTaskKind): Boolean = kind in supported
        override fun describe(task: SahabAgentTask): SahabAgentResult =
            SahabAgentResult(id, SahabAgentOutcome.COMPLETED, "prepared: ${task.objective}")
    }

    private fun envelope(
        kind: SahabAgentTaskKind = SahabAgentTaskKind.WEB_RESEARCH,
        approval: SahabAgentTaskEnvelope.Approval = SahabAgentTaskEnvelope.Approval.ROUTE_DECIDES,
        expiry: Long? = null
    ) = SahabAgentTaskEnvelope(
        task = SahabAgentTask(kind, "ابحث عن الموضوع"),
        taskId = "task-1", correlationId = "correlation-1", idempotencyKey = "idem-1",
        approval = approval, createdAtMillis = 100L, expiresAtMillis = expiry
    )

    @Test fun preparesRegisteredSpecialistWithoutExecutingSideEffects() {
        val research = StubAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(research)))
        val prepared = core.prepare(envelope(), nowMillis = 101L) as SahabAgentRuntimeCore.Preparation.Ready
        assertEquals(SahabAgentId.RESEARCH, prepared.prepared.agentId)
        assertFalse(prepared.prepared.requiresUserApproval)
        assertEquals("prepared: ابحث عن الموضوع", core.describe(prepared.prepared)?.summary)
    }

    @Test fun routingApprovalCannotBeDowngradedByCaller() {
        val device = StubAgent(SahabAgentId.DEVICE, setOf(SahabAgentTaskKind.DEVICE_TASK))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(device)))
        val prepared = core.prepare(
            envelope(SahabAgentTaskKind.DEVICE_TASK, SahabAgentTaskEnvelope.Approval.NOT_REQUIRED),
            nowMillis = 101L
        ) as SahabAgentRuntimeCore.Preparation.Ready
        assertTrue(prepared.prepared.requiresUserApproval)
        assertTrue(prepared.prepared.requiresFreshContext)
    }

    @Test fun expiredEnvelopeIsRejected() {
        val research = StubAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(research)))
        val result = core.prepare(envelope(expiry = 100L), nowMillis = 100L)
        assertEquals(setOf(SahabAgentRuntimeCore.Rejection.EXPIRED),
            (result as SahabAgentRuntimeCore.Preparation.Rejected).issues)
    }

    @Test fun duplicateAgentIdentityIsRejected() {
        val first = StubAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        val second = StubAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        assertThrows(IllegalArgumentException::class.java) {
            SahabAgentRegistry(listOf(first, second))
        }
    }

    @Test fun unsupportedOrMissingSpecialistIsRejected() {
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(
            StubAgent(SahabAgentId.VISION, setOf(SahabAgentTaskKind.IMAGE_UNDERSTANDING))
        )))
        assertTrue(core.prepare(envelope(), nowMillis = 101L) is SahabAgentRuntimeCore.Preparation.Rejected)
    }

    @Test fun unsupportedSchemaVersionIsRejected() {
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(
            StubAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        )))
        val unsupported = envelope().copy(schemaVersion = SahabAgentTaskEnvelope.SCHEMA_VERSION + 1)
        assertEquals(setOf(SahabAgentRuntimeCore.Rejection.INVALID_ENVELOPE),
            (core.prepare(unsupported, nowMillis = 101L) as SahabAgentRuntimeCore.Preparation.Rejected).issues)
    }

    @Test fun malformedEnvelopeIsRejected() {
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(
            StubAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        )))
        val invalid = envelope().copy(taskId = " ",
            task = SahabAgentTask(SahabAgentTaskKind.WEB_RESEARCH, " "))
        assertEquals(setOf(SahabAgentRuntimeCore.Rejection.INVALID_ENVELOPE),
            (core.prepare(invalid, nowMillis = 101L) as SahabAgentRuntimeCore.Preparation.Rejected).issues)
    }
}
