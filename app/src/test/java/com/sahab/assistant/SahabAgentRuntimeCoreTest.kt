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

    private class ExecutableAgent(
        override val id: SahabAgentId,
        private val supported: Set<SahabAgentTaskKind>,
        private val delayMillis: Long = 0L,
        private val outcome: SahabAgentOutcome = SahabAgentOutcome.COMPLETED
    ) : SahabAgent {
        override fun supports(kind: SahabAgentTaskKind): Boolean = kind in supported
        override fun describe(task: SahabAgentTask): SahabAgentResult =
            SahabAgentResult(id, SahabAgentOutcome.COMPLETED, "description")
        override fun execute(task: SahabAgentTask, context: SahabAgentExecutionContext): SahabAgentResult {
            context.ensureActive()
            if (delayMillis > 0) Thread.sleep(delayMillis)
            context.ensureActive()
            return SahabAgentResult(id, outcome, "executed: ${task.objective}")
        }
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

    @Test fun executableAgentRunsThroughRuntimeCore() {
        val agent = ExecutableAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(envelope(), nowMillis = System.currentTimeMillis())
            as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val receipt = core.execute(
                prepared.prepared, executor, System.currentTimeMillis(), 2_000L,
                approvalGranted = true, freshContextVerified = true
            )
            assertEquals(SahabAgentTaskState.SUCCEEDED, receipt.state)
            assertEquals(SahabAgentId.RESEARCH, receipt.agentId)
            assertTrue(receipt.result?.summary?.startsWith("executed:") == true)
        } finally {
            executor.shutdownNow()
        }
    }


    @Test fun cancellationWinsOnlyBeforeDispatchBoundary() {
        val cancelled = SahabAgentExecutionContext("cancelled", "corr-cancelled", Long.MAX_VALUE)
        cancelled.cancel()
        assertTrue(cancelled.isCancelled())
        assertFalse(cancelled.markSideEffectDispatched())
        assertFalse(cancelled.hasSideEffectBeenDispatched())
        assertThrows(IllegalStateException::class.java) { cancelled.ensureActive() }

        val dispatched = SahabAgentExecutionContext("dispatched", "corr-dispatched", Long.MAX_VALUE)
        assertTrue(dispatched.markSideEffectDispatched())
        dispatched.cancel()
        assertFalse(dispatched.isCancelled())
        assertTrue(dispatched.hasSideEffectBeenDispatched())
        dispatched.ensureActive()
    }

    @Test fun runtimeWaitsForReceiptWhenTimeoutOccursAfterDispatch() {
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val agent = object : SahabAgent {
            override val id = SahabAgentId.DEVICE
            override fun supports(kind: SahabAgentTaskKind) = kind == SahabAgentTaskKind.DEVICE_TASK
            override fun describe(task: SahabAgentTask) =
                SahabAgentResult(id, SahabAgentOutcome.COMPLETED, "description")
            override fun execute(
                task: SahabAgentTask,
                context: SahabAgentExecutionContext
            ): SahabAgentResult {
                context.ensureActive()
                check(context.markSideEffectDispatched())
                started.countDown()
                check(release.await(3, java.util.concurrent.TimeUnit.SECONDS))
                context.ensureActive()
                return SahabAgentResult(id, SahabAgentOutcome.COMPLETED, "verified after dispatch")
            }
        }
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(
            envelope(SahabAgentTaskKind.DEVICE_TASK), System.currentTimeMillis()
        ) as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val releaser = Thread {
            if (started.await(2, java.util.concurrent.TimeUnit.SECONDS)) {
                Thread.sleep(250)
                release.countDown()
            }
        }.apply { start() }
        try {
            // execute() is what drives the agent, so the dispatch latch cannot be
            // awaited before it is called. Await the receipt instead: it must block
            // until the in-flight result arrives, which the releaser provides.
            val receipt = core.execute(
                prepared.prepared, executor, System.currentTimeMillis(), 100L,
                approvalGranted = true, freshContextVerified = true
            )
            assertEquals(SahabAgentTaskState.SUCCEEDED, receipt.state)
            assertEquals("verified after dispatch", receipt.result?.summary)
        } finally {
            release.countDown()
            releaser.join(2_000)
            executor.shutdownNow()
        }
    }


    @Test fun callerInterruptionAfterDispatchStillCollectsAgentReceipt() {
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        val agent = object : SahabAgent {
            override val id = SahabAgentId.DEVICE
            override fun supports(kind: SahabAgentTaskKind) = kind == SahabAgentTaskKind.DEVICE_TASK
            override fun describe(task: SahabAgentTask) =
                SahabAgentResult(id, SahabAgentOutcome.COMPLETED, "description")
            override fun execute(
                task: SahabAgentTask,
                context: SahabAgentExecutionContext
            ): SahabAgentResult {
                context.ensureActive()
                check(context.markSideEffectDispatched())
                started.countDown()
                check(release.await(3, java.util.concurrent.TimeUnit.SECONDS))
                context.ensureActive()
                return SahabAgentResult(id, SahabAgentOutcome.COMPLETED, "verified after caller interruption")
            }
        }
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(
            envelope(SahabAgentTaskKind.DEVICE_TASK), System.currentTimeMillis()
        ) as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        val receipt = java.util.concurrent.atomic.AtomicReference<SahabAgentRuntimeCore.ExecutionReceipt?>()
        val interruptedAfterReturn = java.util.concurrent.atomic.AtomicBoolean(false)
        val callerDone = java.util.concurrent.CountDownLatch(1)
        val caller = Thread {
            receipt.set(core.execute(
                prepared.prepared, executor, System.currentTimeMillis(), 10_000L,
                approvalGranted = true, freshContextVerified = true
            ))
            interruptedAfterReturn.set(Thread.currentThread().isInterrupted)
            callerDone.countDown()
        }
        try {
            caller.start()
            assertTrue(started.await(2, java.util.concurrent.TimeUnit.SECONDS))
            Thread.sleep(100)
            caller.interrupt()
            Thread.sleep(200)
            release.countDown()
            assertTrue(callerDone.await(3, java.util.concurrent.TimeUnit.SECONDS))
            assertEquals(SahabAgentTaskState.SUCCEEDED, receipt.get()?.state)
            assertEquals("verified after caller interruption", receipt.get()?.result?.summary)
            assertTrue(interruptedAfterReturn.get())
        } finally {
            release.countDown()
            caller.join(2_000)
            executor.shutdownNow()
        }
    }

    @Test fun executionCannotBypassApprovalGate() {
        val agent = ExecutableAgent(SahabAgentId.DEVICE, setOf(SahabAgentTaskKind.DEVICE_TASK))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(
            envelope(SahabAgentTaskKind.DEVICE_TASK), System.currentTimeMillis()
        ) as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val receipt = core.execute(prepared.prepared, executor, System.currentTimeMillis(), 1_000L)
            assertEquals(SahabAgentTaskState.WAITING_FOR_APPROVAL, receipt.state)
            assertEquals("APPROVAL_REQUIRED", receipt.errorCode)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun executionRequiresFreshContextForScreenAndDeviceTasks() {
        val agent = ExecutableAgent(SahabAgentId.VISION, setOf(SahabAgentTaskKind.SCREEN_UNDERSTANDING))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(
            envelope(SahabAgentTaskKind.SCREEN_UNDERSTANDING), System.currentTimeMillis()
        ) as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val receipt = core.execute(
                prepared.prepared, executor, System.currentTimeMillis(), 1_000L,
                approvalGranted = true, freshContextVerified = false
            )
            assertEquals(SahabAgentTaskState.BLOCKED, receipt.state)
            assertEquals("FRESH_CONTEXT_REQUIRED", receipt.errorCode)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun timedOutExecutionIsCancelledAndReported() {
        val agent = ExecutableAgent(
            SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH), delayMillis = 500L
        )
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(envelope(), System.currentTimeMillis())
            as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val receipt = core.execute(
                prepared.prepared, executor, System.currentTimeMillis(), 100L,
                approvalGranted = true, freshContextVerified = true
            )
            assertEquals(SahabAgentTaskState.FAILED, receipt.state)
            assertEquals("EXECUTION_TIMEOUT", receipt.errorCode)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun callerCannotForgePreparedTaskToRemoveApprovalRequirement() {
        val agent = ExecutableAgent(SahabAgentId.DEVICE, setOf(SahabAgentTaskKind.DEVICE_TASK))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(
            envelope(SahabAgentTaskKind.DEVICE_TASK), System.currentTimeMillis()
        ) as SahabAgentRuntimeCore.Preparation.Ready
        val forged = prepared.prepared.copy(requiresUserApproval = false, requiresFreshContext = false)
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val receipt = core.execute(forged, executor, System.currentTimeMillis(), 1_000L)
            assertEquals(SahabAgentTaskState.WAITING_FOR_APPROVAL, receipt.state)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun taskThatExpiresAfterPreparationCannotExecute() {
        val agent = ExecutableAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val expiry = System.currentTimeMillis() + 1_000L
        val expiringEnvelope = envelope().copy(expiresAtMillis = expiry)
        val prepared = core.prepare(expiringEnvelope, System.currentTimeMillis())
            as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val receipt = core.execute(
                prepared.prepared, executor, expiry + 1L, 1_000L,
                approvalGranted = true, freshContextVerified = true
            )
            assertEquals(SahabAgentTaskState.EXPIRED, receipt.state)
            assertEquals("TASK_EXPIRED", receipt.errorCode)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun rssResearchAgentRequestsFeedUrlInsteadOfPretendingToRun() {
        val agent = SahabRssResearchAgent()
        val result = agent.describe(SahabAgentTask(
            SahabAgentTaskKind.WEB_RESEARCH, "ابحث عن الموضوع"
        ))
        assertEquals(SahabAgentOutcome.NEEDS_USER_INPUT, result.outcome)
    }

    @Test fun descriptiveOnlyAgentDoesNotPretendToExecute() {
        val agent = StubAgent(SahabAgentId.RESEARCH, setOf(SahabAgentTaskKind.WEB_RESEARCH))
        val core = SahabAgentRuntimeCore(SahabAgentRegistry(listOf(agent)))
        val prepared = core.prepare(envelope(), System.currentTimeMillis())
            as SahabAgentRuntimeCore.Preparation.Ready
        val executor = java.util.concurrent.Executors.newSingleThreadExecutor()
        try {
            val receipt = core.execute(
                prepared.prepared, executor, System.currentTimeMillis(), 1_000L,
                approvalGranted = true, freshContextVerified = true
            )
            assertEquals(SahabAgentTaskState.REJECTED, receipt.state)
            assertEquals(SahabAgentOutcome.UNSUPPORTED, receipt.result?.outcome)
        } finally {
            executor.shutdownNow()
        }
    }

    @Test fun defaultFactoryRegistersRealResearchAndContentAdapters() {
        val registered = SahabAgentRuntimeFactory.create().let { core ->
            val research = core.prepare(
                envelope(), System.currentTimeMillis()
            )
            assertTrue(research is SahabAgentRuntimeCore.Preparation.Ready)
            core
        }
        assertNotNull(registered)
        val content = SahabAgentRuntimeFactory.create().prepare(
            envelope(SahabAgentTaskKind.CONTENT_PRODUCTION), System.currentTimeMillis()
        )
        assertTrue(content is SahabAgentRuntimeCore.Preparation.Ready)
    }

    @Test fun contentAgentRequiresFeedSourceBeforeExecution() {
        val result = SahabContentDraftAgent().describe(
            SahabAgentTask(SahabAgentTaskKind.CONTENT_PRODUCTION, "موضوع فيديو")
        )
        assertEquals(SahabAgentOutcome.NEEDS_USER_INPUT, result.outcome)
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
