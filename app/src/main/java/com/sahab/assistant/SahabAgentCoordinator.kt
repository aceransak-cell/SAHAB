package com.sahab.assistant

import android.content.Context
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Application-facing coordinator joining natural-language classification,
 * deterministic routing, the executable registry and the runtime core.
 *
 * It intentionally keeps request text in memory only. Durable scheduling must
 * use an encrypted payload store before any task text is persisted.
 */
internal class SahabAgentCoordinator(context: Context) {
    data class Plan(
        val envelope: SahabAgentTaskEnvelope,
        val prepared: SahabAgentRuntimeCore.PreparedTask,
        val description: SahabAgentResult
    ) {
        val requiresApproval: Boolean get() = prepared.requiresUserApproval
        val specialist: SahabAgentId get() = prepared.agentId
    }

    sealed class PlanningResult {
        data class Ready(val plan: Plan) : PlanningResult()
        data class Rejected(val reason: String) : PlanningResult()
    }

    private val runtime = SahabAgentRuntimeFactory.create(context.applicationContext)
    private val queue = SahabAgentTaskQueueStore(context.applicationContext)
    private val inFlight = ConcurrentHashMap<String, AtomicBoolean>()

    init {
        SahabAgentExecutionStatusStore.initialize(context.applicationContext)
    }

    fun plan(
        request: String,
        target: String? = null,
        nowMillis: Long = System.currentTimeMillis(),
        upstreamEvidence: List<SahabAgentEvidence> = emptyList()
    ): PlanningResult {
        val cleanRequest = request.trim().take(MAX_REQUEST_CHARS)
        if (cleanRequest.isBlank()) return PlanningResult.Rejected("أدخل وصف المهمة أولاً.")
        val kind = classify(cleanRequest)
        if (kind == SahabAgentTaskKind.WEB_RESEARCH &&
            SahabBrain.interpret(cleanRequest).requiresClarification
        ) {
            return PlanningResult.Rejected("حدد موضوع البحث أو المصادر المطلوبة قبل تشغيل وكيل البحث.")
        }
        if (kind == SahabAgentTaskKind.UNKNOWN) {
            return PlanningResult.Rejected(
                "لم أتعرف على نوع المهمة. وضح هل تريد البحث أو إنتاج محتوى أو استرجاع المعرفة."
            )
        }
        val cleanTarget = target?.trim()?.takeIf { it.isNotBlank() }?.take(MAX_TARGET_CHARS)
        val safeEvidence = upstreamEvidence.asSequence()
            .filter { it.sourceUri?.startsWith("https://", ignoreCase = true) == true }
            .take(30)
            .map { it.copy(description = it.description.take(1_200)) }
            .toList()
        val task = SahabAgentTask(kind, cleanRequest, cleanTarget, nowMillis, safeEvidence)
        val envelope = SahabAgentTaskEnvelope(
            task = task,
            taskId = UUID.randomUUID().toString(),
            correlationId = UUID.randomUUID().toString(),
            idempotencyKey = UUID.randomUUID().toString(),
            createdAtMillis = nowMillis,
            expiresAtMillis = nowMillis + TASK_TTL_MS,
            source = "agent_dashboard"
        )
        return when (val preparation = runtime.prepare(envelope, nowMillis)) {
            is SahabAgentRuntimeCore.Preparation.Rejected ->
                PlanningResult.Rejected("رفض المنسق المهمة: " + preparation.issues.joinToString())
            is SahabAgentRuntimeCore.Preparation.Ready -> {
                val prepared = preparation.prepared
                val description = runtime.describe(prepared)
                    ?: return PlanningResult.Rejected("تعذر الحصول على وصف صالح من الوكيل المختص.")
                if (description.outcome == SahabAgentOutcome.UNSUPPORTED) {
                    return PlanningResult.Rejected("الوكيل المختص لم يربط بمنفذ تنفيذ بعد.")
                }
                PlanningResult.Ready(Plan(envelope, prepared, description))
            }
        }
    }

    fun execute(
        plan: Plan,
        executor: ExecutorService,
        approvalGranted: Boolean = false,
        freshContextVerified: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): SahabAgentRuntimeCore.ExecutionReceipt {
        val gate = AtomicBoolean(false)
        val existing = inFlight.putIfAbsent(plan.envelope.taskId, gate)
        if (existing != null || !gate.compareAndSet(false, true)) {
            return SahabAgentRuntimeCore.ExecutionReceipt(
                plan.envelope.taskId,
                plan.envelope.correlationId,
                plan.specialist,
                SahabAgentTaskState.REJECTED,
                errorCode = "DUPLICATE_IN_FLIGHT_EXECUTION",
                startedAtMillis = nowMillis,
                finishedAtMillis = nowMillis
            )
        }
        return try {
            SahabAgentExecutionStartGate.runAfterMarker(
                recordStarted = {
                    SahabAgentExecutionStatusStore.recordStarted(
                        executionId = plan.envelope.taskId,
                        kind = "TASK",
                        startedAtMillis = nowMillis.coerceAtLeast(0L),
                        sideEffectRisk = plan.specialist == SahabAgentId.DEVICE ||
                            plan.envelope.task.kind == SahabAgentTaskKind.DEVICE_TASK
                    )
                },
                onRejected = {
                    SahabAgentRuntimeCore.ExecutionReceipt(
                        plan.envelope.taskId,
                        plan.envelope.correlationId,
                        plan.specialist,
                        SahabAgentTaskState.REJECTED,
                        errorCode = "EXECUTION_STATUS_PERSIST_FAILED",
                        startedAtMillis = nowMillis,
                        finishedAtMillis = System.currentTimeMillis()
                    ).also { SahabAgentExecutionStatusStore.record(it) }
                },
                execute = {
                    val receipt = try {
                        runtime.execute(
                            prepared = plan.prepared,
                            executor = executor,
                            nowMillis = nowMillis,
                            timeoutMillis = EXECUTION_TIMEOUT_MS,
                            approvalGranted = approvalGranted,
                            freshContextVerified = freshContextVerified
                        )
                    } catch (error: Exception) {
                        if (error is InterruptedException) Thread.currentThread().interrupt()
                        val errorCode = if (plan.specialist == SahabAgentId.DEVICE) {
                            "DEVICE_ACTION_OUTCOME_UNKNOWN"
                        } else {
                            "AGENT_EXECUTION_INTERRUPTED"
                        }
                        SahabAgentExecutionStatusStore.recordUnexpectedTaskFailure(
                            plan.envelope.taskId, errorCode
                        )
                        return@runAfterMarker SahabAgentRuntimeCore.ExecutionReceipt(
                            plan.envelope.taskId,
                            plan.envelope.correlationId,
                            plan.specialist,
                            SahabAgentTaskState.FAILED,
                            errorCode = errorCode,
                            startedAtMillis = nowMillis,
                            finishedAtMillis = System.currentTimeMillis()
                        )
                    }
                    SahabAgentExecutionStatusStore.record(receipt)
                    receipt
                }
            )
        } finally {
            inFlight.remove(plan.envelope.taskId, gate)
        }
    }


    data class SequenceReceipt(
        val totalSteps: Int,
        val receipts: List<SahabAgentRuntimeCore.ExecutionReceipt>,
        val stoppedAtStep: Int? = null,
        val stopReason: String? = null,
        val executionId: String = UUID.randomUUID().toString()
    ) {
        val completed: Boolean
            get() = totalSteps in SahabAgentSequencePolicy.MIN_STEPS..SahabAgentSequencePolicy.MAX_STEPS &&
                stoppedAtStep == null && receipts.size == totalSteps &&
                receipts.all { it.state == SahabAgentTaskState.SUCCEEDED }
    }

    /**
     * Executes a bounded sequence of separately classified DEVICE tasks.
     * Every step is planned before the first side effect, then receives its
     * own approval and fresh-context decision. A non-success receipt stops
     * the sequence; no later step is dispatched automatically.
     */
    fun executeDeviceSequence(
        requests: List<String>,
        target: String? = null,
        executor: ExecutorService,
        approveStep: (stepIndex: Int, totalSteps: Int, plan: Plan) -> Boolean,
        verifyFreshContext: (stepIndex: Int, totalSteps: Int, plan: Plan) -> Boolean,
        isCancelled: () -> Boolean = { false },
        nowMillis: Long = System.currentTimeMillis()
    ): SequenceReceipt {
        val sequenceId = UUID.randomUUID().toString()
        val validation = SahabAgentSequencePolicy.validate(requests)
        if (validation.errorCode != null) {
            return SequenceReceipt(
                totalSteps = requests.size,
                receipts = emptyList(),
                stoppedAtStep = 1,
                stopReason = validation.errorCode,
                executionId = sequenceId
            ).also { SahabAgentExecutionStatusStore.record(it) }
        }

        val planning = SahabDeviceSequencePlanner.prepareAll(
            inputs = validation.requests,
            isCancelled = isCancelled
        ) { request, _, _ ->
            when (val result = plan(request, target, nowMillis)) {
                is PlanningResult.Rejected ->
                    SahabDeviceSequencePlanner.StepPlan.Rejected(result.reason)
                is PlanningResult.Ready -> {
                    if (result.plan.envelope.task.kind != SahabAgentTaskKind.DEVICE_TASK) {
                        SahabDeviceSequencePlanner.StepPlan.Rejected("NON_DEVICE_STEP_REJECTED")
                    } else {
                        SahabDeviceSequencePlanner.StepPlan.Ready(result.plan)
                    }
                }
            }
        }
        if (!planning.ready) {
            return SequenceReceipt(
                totalSteps = validation.requests.size,
                receipts = emptyList(),
                stoppedAtStep = planning.stoppedAtStep,
                stopReason = planning.stopReason,
                executionId = sequenceId
            ).also { SahabAgentExecutionStatusStore.record(it) }
        }
        val plans = planning.plans
        if (!SahabAgentExecutionStatusStore.recordStarted(
                executionId = sequenceId,
                kind = "DEVICE_SEQUENCE",
                startedAtMillis = nowMillis.coerceAtLeast(0L),
                sideEffectRisk = false
            )
        ) {
            return SequenceReceipt(
                totalSteps = plans.size,
                receipts = emptyList(),
                stoppedAtStep = 1,
                stopReason = "EXECUTION_STATUS_PERSIST_FAILED",
                executionId = sequenceId
            ).also { SahabAgentExecutionStatusStore.record(it) }
        }

        val sequence = try {
            SahabDeviceSequenceRunner.run(
                steps = plans,
                requiresApproval = Plan::requiresApproval,
                requiresFreshContext = { it.prepared.requiresFreshContext },
                approve = approveStep,
                verifyFreshContext = verifyFreshContext,
                execute = { stepPlan, fresh ->
                    if (!SahabAgentExecutionStatusStore.markSideEffectRisk(sequenceId)) {
                        SahabAgentRuntimeCore.ExecutionReceipt(
                            stepPlan.envelope.taskId,
                            stepPlan.envelope.correlationId,
                            stepPlan.specialist,
                            SahabAgentTaskState.REJECTED,
                            errorCode = "EXECUTION_STATUS_PERSIST_FAILED",
                            startedAtMillis = nowMillis,
                            finishedAtMillis = System.currentTimeMillis()
                        )
                    } else {
                        execute(
                            plan = stepPlan,
                            executor = executor,
                            approvalGranted = stepPlan.requiresApproval,
                            freshContextVerified = fresh
                        )
                    }
                },
                isSuccessful = { it.state == SahabAgentTaskState.SUCCEEDED },
                failureReason = { it.errorCode },
                isCancelled = isCancelled
            )
        } catch (error: Exception) {
            if (error is InterruptedException) Thread.currentThread().interrupt()
            return SequenceReceipt(
                totalSteps = plans.size,
                receipts = emptyList(),
                stoppedAtStep = 1,
                stopReason = if (SahabAgentExecutionStatusStore.hasSideEffectRisk(sequenceId)) {
                    "DEVICE_SEQUENCE_OUTCOME_UNKNOWN"
                } else {
                    "DEVICE_SEQUENCE_INTERRUPTED"
                },
                executionId = sequenceId
            ).also { SahabAgentExecutionStatusStore.record(it) }
        }
        return SequenceReceipt(
            totalSteps = plans.size,
            receipts = sequence.receipts,
            stoppedAtStep = sequence.stoppedAtStep,
            stopReason = sequence.stopReason,
            executionId = sequenceId
        ).also { SahabAgentExecutionStatusStore.record(it) }
    }

    /** Persists only an encrypted task record; execution remains an explicit caller action. */
    fun enqueue(plan: Plan): Boolean {
        val envelope = plan.envelope
        if (envelope.task.upstreamEvidence.isNotEmpty()) return false
        // Screen/device tasks require fresh live context and cannot be safely resumed from a stale queue record.
        if (SahabAgentOrchestrator.route(envelope.task)?.requiresFreshContext == true) return false
        return queue.enqueue(
            SahabAgentTaskQueueStore.Record(
                taskId = envelope.taskId,
                correlationId = envelope.correlationId,
                idempotencyKey = envelope.idempotencyKey ?: envelope.taskId,
                task = envelope.task,
                state = SahabAgentTaskState.QUEUED,
                createdAtMillis = envelope.createdAtMillis,
                expiresAtMillis = maxOf(
                    envelope.expiresAtMillis ?: return false,
                    System.currentTimeMillis() + QUEUED_TASK_TTL_MS
                ),
                attempts = 0
            )
        )
    }

    /** Claims and executes the next non-approval task from the encrypted queue. */
    fun executeNextQueued(executor: ExecutorService): SahabAgentRuntimeCore.ExecutionReceipt? {
        val record = queue.claimNext() ?: return null
        return executeQueuedRecord(record, executor, approvalGranted = false)
    }

    fun queuedTasks(): List<SahabAgentTaskQueueStore.Record> =
        queue.listRecords().filter { it.state == SahabAgentTaskState.QUEUED }

    /** Runs one selected queued task; approval-required tasks need an explicit positive decision. */
    fun executeQueuedTask(
        taskId: String,
        executor: ExecutorService,
        approvalGranted: Boolean = false
    ): SahabAgentRuntimeCore.ExecutionReceipt? {
        val record = queue.get(taskId) ?: return null
        if (record.state != SahabAgentTaskState.QUEUED) return null
        if (record.attempts >= MAX_QUEUE_ATTEMPTS) {
            queue.update(record.copy(state = SahabAgentTaskState.FAILED))
            return null
        }
        if (System.currentTimeMillis() >= record.expiresAtMillis) {
            queue.update(record.copy(state = SahabAgentTaskState.EXPIRED))
            return null
        }
        val requiresApproval = SahabAgentOrchestrator.route(record.task)?.requiresUserApproval == true
        if (requiresApproval && !approvalGranted) return null
        if (!requiresApproval && approvalGranted) return null
        val running = record.copy(state = SahabAgentTaskState.RUNNING, attempts = record.attempts + 1)
        if (!queue.update(running)) return null
        return executeQueuedRecord(running, executor, approvalGranted)
    }

    fun approveAndExecuteQueued(
        taskId: String,
        executor: ExecutorService,
        approvalGranted: Boolean
    ): SahabAgentRuntimeCore.ExecutionReceipt? =
        if (approvalGranted) executeQueuedTask(taskId, executor, approvalGranted = true) else null

    fun recoverInterruptedQueueTasks(): Int {
        val interrupted = queue.listRecords().filter { it.state == SahabAgentTaskState.RUNNING }
        val recovered = queue.recoverInterrupted()
        val finishedAt = System.currentTimeMillis()
        interrupted.forEach { record ->
            SahabAgentExecutionStatusStore.recordRecoveredQueueTask(
                taskId = record.taskId,
                state = if (finishedAt >= record.expiresAtMillis) "EXPIRED" else "FAILED",
                startedAtMillis = record.createdAtMillis,
                finishedAtMillis = finishedAt,
                sideEffectRisk = record.task.kind == SahabAgentTaskKind.DEVICE_TASK ||
                    SahabAgentOrchestrator.route(record.task)?.specialist == SahabAgentId.DEVICE
            )
        }
        return recovered
    }

    private fun executeQueuedRecord(
        record: SahabAgentTaskQueueStore.Record,
        executor: ExecutorService,
        approvalGranted: Boolean
    ): SahabAgentRuntimeCore.ExecutionReceipt {
        val envelope = SahabAgentTaskEnvelope(
            task = record.task,
            taskId = record.taskId,
            correlationId = record.correlationId,
            idempotencyKey = record.idempotencyKey,
            createdAtMillis = record.createdAtMillis,
            expiresAtMillis = record.expiresAtMillis,
            source = "encrypted_durable_queue"
        )
        val prepared = when (val result = runtime.prepare(envelope, System.currentTimeMillis())) {
            is SahabAgentRuntimeCore.Preparation.Ready -> result.prepared
            is SahabAgentRuntimeCore.Preparation.Rejected -> {
                val state = if (SahabAgentTaskEnvelope.ValidationIssue.EXPIRED in envelope.validate(System.currentTimeMillis())) {
                    SahabAgentTaskState.EXPIRED
                } else SahabAgentTaskState.FAILED
                queue.update(record.copy(state = state))
                return SahabAgentRuntimeCore.ExecutionReceipt(
                    record.taskId, record.correlationId,
                    SahabAgentOrchestrator.route(record.task)?.specialist ?: SahabAgentId.COORDINATOR,
                    state, errorCode = result.issues.joinToString(),
                    startedAtMillis = record.createdAtMillis, finishedAtMillis = System.currentTimeMillis()
                ).also { SahabAgentExecutionStatusStore.record(it) }
            }
        }
        val startedAt = System.currentTimeMillis()
        return SahabAgentExecutionStartGate.runAfterMarker(
            recordStarted = {
                SahabAgentExecutionStatusStore.recordStarted(
                    executionId = record.taskId,
                    kind = "TASK",
                    startedAtMillis = startedAt,
                    sideEffectRisk = prepared.agentId == SahabAgentId.DEVICE ||
                        record.task.kind == SahabAgentTaskKind.DEVICE_TASK
                )
            },
            onRejected = {
                queue.update(record.copy(state = SahabAgentTaskState.FAILED))
                SahabAgentRuntimeCore.ExecutionReceipt(
                    record.taskId,
                    record.correlationId,
                    prepared.agentId,
                    SahabAgentTaskState.REJECTED,
                    errorCode = "EXECUTION_STATUS_PERSIST_FAILED",
                    startedAtMillis = startedAt,
                    finishedAtMillis = System.currentTimeMillis()
                ).also { SahabAgentExecutionStatusStore.record(it) }
            },
            execute = {
                val receipt = try {
                    runtime.execute(
                        prepared = prepared,
                        executor = executor,
                        nowMillis = startedAt,
                        timeoutMillis = EXECUTION_TIMEOUT_MS,
                        approvalGranted = approvalGranted
                    )
                } catch (error: Exception) {
                    if (error is InterruptedException) Thread.currentThread().interrupt()
                    val errorCode = if (prepared.agentId == SahabAgentId.DEVICE) {
                        "DEVICE_ACTION_OUTCOME_UNKNOWN"
                    } else {
                        "AGENT_EXECUTION_INTERRUPTED"
                    }
                    SahabAgentExecutionStatusStore.recordUnexpectedTaskFailure(record.taskId, errorCode)
                    queue.update(record.copy(state = SahabAgentTaskState.FAILED))
                    return@runAfterMarker SahabAgentRuntimeCore.ExecutionReceipt(
                        record.taskId,
                        record.correlationId,
                        prepared.agentId,
                        SahabAgentTaskState.FAILED,
                        errorCode = errorCode,
                        startedAtMillis = startedAt,
                        finishedAtMillis = System.currentTimeMillis()
                    )
                }
                SahabAgentExecutionStatusStore.record(receipt)
                queue.update(record.copy(state = receipt.state, attempts = record.attempts.coerceAtLeast(1)))
                receipt
            }
        )
    }

    private fun classify(request: String): SahabAgentTaskKind {
        val routed = SahabAgentOrchestrator.classify(request)
        if (routed != SahabAgentTaskKind.UNKNOWN) return routed
        return when (SahabBrain.interpret(request).domain) {
            SahabIntentDomain.WEB_SEARCH, SahabIntentDomain.ACADEMIC_QUERY ->
                SahabAgentTaskKind.WEB_RESEARCH
            SahabIntentDomain.CAMERA_OR_OCR -> SahabAgentTaskKind.IMAGE_UNDERSTANDING
            SahabIntentDomain.SCREEN_REFERENCE -> SahabAgentTaskKind.SCREEN_UNDERSTANDING
            SahabIntentDomain.CHAT_ASSISTANT -> SahabAgentTaskKind.UNKNOWN
            else -> SahabAgentTaskKind.UNKNOWN
        }
    }

    companion object {
        private const val MAX_REQUEST_CHARS = 2_000
        private const val MAX_TARGET_CHARS = 2_000
        private const val TASK_TTL_MS = 120_000L
        private const val EXECUTION_TIMEOUT_MS = 90_000L
        private const val QUEUED_TASK_TTL_MS = 24 * 60 * 60 * 1_000L
        private const val MAX_QUEUE_ATTEMPTS = 5
    }
}
