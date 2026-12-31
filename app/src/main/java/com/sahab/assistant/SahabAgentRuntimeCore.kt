package com.sahab.assistant

import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

/**
 * Versioned request envelope shared by the coordinator and specialist agents.
 * The envelope is transport-neutral so a future durable queue or remote runtime
 * can persist it without changing agent task semantics.
 */
internal data class SahabAgentTaskEnvelope(
    val task: SahabAgentTask,
    val schemaVersion: Int = SCHEMA_VERSION,
    val taskId: String,
    val correlationId: String,
    val idempotencyKey: String? = null,
    val priority: Priority = Priority.NORMAL,
    val approval: Approval = Approval.ROUTE_DECIDES,
    val createdAtMillis: Long = task.requestedAtMillis,
    val expiresAtMillis: Long? = null,
    val source: String = "android"
) {
    enum class Priority { LOW, NORMAL, HIGH, CRITICAL }
    enum class Approval { ROUTE_DECIDES, REQUIRED, NOT_REQUIRED }

    fun validate(nowMillis: Long): Set<ValidationIssue> {
        val issues = linkedSetOf<ValidationIssue>()
        if (schemaVersion != SCHEMA_VERSION) issues += ValidationIssue.UNSUPPORTED_SCHEMA_VERSION
        if (taskId.isBlank() || taskId.length > MAX_ID_LENGTH) issues += ValidationIssue.INVALID_TASK_ID
        if (correlationId.isBlank() || correlationId.length > MAX_ID_LENGTH) {
            issues += ValidationIssue.INVALID_CORRELATION_ID
        }
        if (idempotencyKey != null && (idempotencyKey.isBlank() || idempotencyKey.length > MAX_ID_LENGTH)) {
            issues += ValidationIssue.INVALID_IDEMPOTENCY_KEY
        }
        if (task.objective.isBlank() || task.objective.length > MAX_OBJECTIVE_LENGTH) {
            issues += ValidationIssue.INVALID_OBJECTIVE
        }
        if (createdAtMillis < 0L) issues += ValidationIssue.INVALID_CREATED_AT
        if (expiresAtMillis != null && expiresAtMillis <= createdAtMillis) {
            issues += ValidationIssue.INVALID_EXPIRY
        }
        if (expiresAtMillis != null && nowMillis >= expiresAtMillis) {
            issues += ValidationIssue.EXPIRED
        }
        if (source.isBlank() || source.length > MAX_SOURCE_LENGTH) issues += ValidationIssue.INVALID_SOURCE
        return issues
    }

    enum class ValidationIssue {
        UNSUPPORTED_SCHEMA_VERSION,
        INVALID_TASK_ID,
        INVALID_CORRELATION_ID,
        INVALID_IDEMPOTENCY_KEY,
        INVALID_OBJECTIVE,
        INVALID_CREATED_AT,
        INVALID_EXPIRY,
        EXPIRED,
        INVALID_SOURCE
    }

    companion object {
        const val SCHEMA_VERSION = 1
        private const val MAX_ID_LENGTH = 128
        private const val MAX_OBJECTIVE_LENGTH = 2_000
        private const val MAX_SOURCE_LENGTH = 64
    }
}

/** Registry rejects duplicate identities instead of silently replacing an agent. */
internal class SahabAgentRegistry(agents: Collection<SahabAgent>) {
    private val byId: Map<SahabAgentId, SahabAgent>

    init {
        val duplicates = agents.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) {
            "Duplicate agent identities: " + duplicates.joinToString { it.name }
        }
        byId = agents.associateBy { it.id }
    }

    fun get(id: SahabAgentId): SahabAgent? = byId[id]

    fun supports(id: SahabAgentId, kind: SahabAgentTaskKind): Boolean =
        byId[id]?.supports(kind) == true

    fun registeredIds(): Set<SahabAgentId> = byId.keys.toSet()

    fun supporting(kind: SahabAgentTaskKind): List<SahabAgentId> =
        byId.values.asSequence()
            .filter { it.supports(kind) }
            .map { it.id }
            .sortedBy { it.name }
            .toList()
}

/** Planning is side-effect free. It never grants Android, network or publishing authority. */
internal class SahabAgentRuntimeCore(
    private val registry: SahabAgentRegistry
) {
    data class PreparedTask(
        val envelope: SahabAgentTaskEnvelope,
        val agentId: SahabAgentId,
        val requiresFreshContext: Boolean,
        val requiresUserApproval: Boolean
    )

    sealed class Preparation {
        data class Ready(val prepared: PreparedTask) : Preparation()
        data class Rejected(val issues: Set<Rejection>) : Preparation()
    }

    enum class Rejection {
        INVALID_ENVELOPE,
        EXPIRED,
        NO_ROUTE,
        AGENT_NOT_REGISTERED,
        AGENT_DOES_NOT_SUPPORT_TASK
    }

    fun prepare(envelope: SahabAgentTaskEnvelope, nowMillis: Long): Preparation {
        val validation = envelope.validate(nowMillis)
        if (validation.isNotEmpty()) {
            val rejection = if (SahabAgentTaskEnvelope.ValidationIssue.EXPIRED in validation) {
                Rejection.EXPIRED
            } else {
                Rejection.INVALID_ENVELOPE
            }
            return Preparation.Rejected(setOf(rejection))
        }

        val route = SahabAgentOrchestrator.route(envelope.task)
            ?: return Preparation.Rejected(setOf(Rejection.NO_ROUTE))
        val agent = registry.get(route.specialist)
            ?: return Preparation.Rejected(setOf(Rejection.AGENT_NOT_REGISTERED))
        if (!agent.supports(envelope.task.kind)) {
            return Preparation.Rejected(setOf(Rejection.AGENT_DOES_NOT_SUPPORT_TASK))
        }

        return Preparation.Ready(
            PreparedTask(
                envelope = envelope,
                agentId = route.specialist,
                requiresFreshContext = route.requiresFreshContext,
                // A caller cannot downgrade an approval requirement imposed by routing.
                requiresUserApproval = route.requiresUserApproval ||
                    envelope.approval == SahabAgentTaskEnvelope.Approval.REQUIRED
            )
        )
    }

    data class ExecutionReceipt(
        val taskId: String,
        val correlationId: String,
        val agentId: SahabAgentId,
        val state: SahabAgentTaskState,
        val result: SahabAgentResult? = null,
        val errorCode: String? = null,
        val startedAtMillis: Long,
        val finishedAtMillis: Long
    ) {
        val durationMillis: Long get() = (finishedAtMillis - startedAtMillis).coerceAtLeast(0L)
    }

    /**
     * Executes a registered agent on a caller-owned worker pool.
     * Approval and fresh-context gates are checked before the agent is invoked.
     * The caller owns ExecutorService lifecycle; timed-out work is interrupted
     * and receives a cooperative cancellation signal.
     */
    fun execute(
        prepared: PreparedTask,
        executor: ExecutorService,
        nowMillis: Long,
        timeoutMillis: Long,
        approvalGranted: Boolean = false,
        freshContextVerified: Boolean = false
    ): ExecutionReceipt {
        val envelope = prepared.envelope
        val agentId = prepared.agentId
        val startedAt = nowMillis
        val validation = envelope.validate(nowMillis)
        if (validation.isNotEmpty()) {
            val expired = SahabAgentTaskEnvelope.ValidationIssue.EXPIRED in validation
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId,
                if (expired) SahabAgentTaskState.EXPIRED else SahabAgentTaskState.REJECTED,
                errorCode = if (expired) "TASK_EXPIRED" else "INVALID_TASK_ENVELOPE",
                startedAtMillis = startedAt, finishedAtMillis = nowMillis
            )
        }
        val route = SahabAgentOrchestrator.route(envelope.task)
            ?: return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.REJECTED,
                errorCode = "NO_ROUTE", startedAtMillis = startedAt, finishedAtMillis = nowMillis
            )
        if (route.specialist != agentId) return ExecutionReceipt(
            envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.REJECTED,
            errorCode = "ROUTE_IDENTITY_MISMATCH", startedAtMillis = startedAt,
            finishedAtMillis = nowMillis
        )
        val requiresApproval = route.requiresUserApproval ||
            envelope.approval == SahabAgentTaskEnvelope.Approval.REQUIRED ||
            prepared.requiresUserApproval
        val requiresFreshContext = route.requiresFreshContext || prepared.requiresFreshContext
        val initialState = when {
            timeoutMillis !in MIN_EXECUTION_TIMEOUT_MS..MAX_EXECUTION_TIMEOUT_MS ->
                SahabAgentTaskState.REJECTED
            requiresApproval && !approvalGranted ->
                SahabAgentTaskState.WAITING_FOR_APPROVAL
            requiresFreshContext && !freshContextVerified ->
                SahabAgentTaskState.BLOCKED
            else -> SahabAgentTaskState.PLANNED
        }
        if (initialState != SahabAgentTaskState.PLANNED) {
            val error = when (initialState) {
                SahabAgentTaskState.WAITING_FOR_APPROVAL -> "APPROVAL_REQUIRED"
                SahabAgentTaskState.BLOCKED -> "FRESH_CONTEXT_REQUIRED"
                else -> "INVALID_EXECUTION_TIMEOUT"
            }
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, initialState,
                errorCode = error, startedAtMillis = startedAt, finishedAtMillis = nowMillis
            )
        }

        val agent = registry.get(agentId) ?: return ExecutionReceipt(
            envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.REJECTED,
            errorCode = "AGENT_NOT_REGISTERED", startedAtMillis = startedAt,
            finishedAtMillis = nowMillis
        )
        if (!agent.supports(envelope.task.kind)) return ExecutionReceipt(
            envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.REJECTED,
            errorCode = "AGENT_DOES_NOT_SUPPORT_TASK", startedAtMillis = startedAt,
            finishedAtMillis = nowMillis
        )

        val deadline = if (Long.MAX_VALUE - nowMillis < timeoutMillis) Long.MAX_VALUE
            else nowMillis + timeoutMillis
        val context = SahabAgentExecutionContext(envelope.taskId, envelope.correlationId, deadline)
        val future = try {
            executor.submit(Callable {
                context.ensureActive()
                agent.execute(envelope.task, context)
            })
        } catch (_: Exception) {
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                errorCode = "EXECUTOR_REJECTED", startedAtMillis = startedAt,
                finishedAtMillis = System.currentTimeMillis()
            )
        }

        return try {
            val result = future.get(timeoutMillis, TimeUnit.MILLISECONDS)
            val finishedAt = System.currentTimeMillis()
            resultReceipt(result, envelope, agentId, startedAt)
        } catch (_: TimeoutException) {
            if (context.hasSideEffectBeenDispatched()) {
                awaitDispatchedResult(
                    future, envelope, agentId, startedAt,
                    "DEVICE_ACTION_OUTCOME_UNKNOWN_TIMEOUT"
                )
            } else {
                context.cancel()
                future.cancel(true)
                ExecutionReceipt(
                    envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                    errorCode = "EXECUTION_TIMEOUT", startedAtMillis = startedAt,
                    finishedAtMillis = System.currentTimeMillis()
                )
            }
        } catch (_: InterruptedException) {
            if (context.hasSideEffectBeenDispatched()) {
                awaitDispatchedResult(
                    future, envelope, agentId, startedAt,
                    "DEVICE_ACTION_OUTCOME_UNKNOWN_CALLER_INTERRUPTED"
                ).also { Thread.currentThread().interrupt() }
            } else {
                context.cancel()
                future.cancel(true)
                Thread.currentThread().interrupt()
                ExecutionReceipt(
                    envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.CANCELLED,
                    errorCode = "CALLER_INTERRUPTED_BEFORE_DISPATCH", startedAtMillis = startedAt,
                    finishedAtMillis = System.currentTimeMillis()
                )
            }
        } catch (error: ExecutionException) {
            val dispatched = context.hasSideEffectBeenDispatched()
            if (!dispatched) context.cancel()
            val cancelledBeforeDispatch = !dispatched && error.cause?.message in setOf(
                "AGENT_EXECUTION_CANCELLED",
                "AGENT_EXECUTION_INTERRUPTED"
            )
            val code = when {
                dispatched -> "DEVICE_ACTION_OUTCOME_UNKNOWN_AGENT_FAILURE"
                cancelledBeforeDispatch -> "AGENT_CANCELLED_BEFORE_DISPATCH"
                error.cause?.message == "AGENT_EXECUTION_DEADLINE_EXCEEDED" -> "EXECUTION_DEADLINE_EXCEEDED"
                else -> "AGENT_EXECUTION_FAILED"
            }
            ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId,
                if (cancelledBeforeDispatch) SahabAgentTaskState.CANCELLED else SahabAgentTaskState.FAILED,
                errorCode = code, startedAtMillis = startedAt,
                finishedAtMillis = System.currentTimeMillis()
            )
        } catch (_: Exception) {
            if (context.hasSideEffectBeenDispatched()) {
                ExecutionReceipt(
                    envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                    errorCode = "DEVICE_ACTION_OUTCOME_UNKNOWN_EXECUTION_ERROR",
                    startedAtMillis = startedAt, finishedAtMillis = System.currentTimeMillis()
                )
            } else {
                context.cancel()
                future.cancel(true)
                ExecutionReceipt(
                    envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                    errorCode = "EXECUTION_FAILED", startedAtMillis = startedAt,
                    finishedAtMillis = System.currentTimeMillis()
                )
            }
        }
    }

    private fun resultReceipt(
        result: SahabAgentResult,
        envelope: SahabAgentTaskEnvelope,
        agentId: SahabAgentId,
        startedAt: Long
    ): ExecutionReceipt {
        val finishedAt = System.currentTimeMillis()
        if (result.agentId != agentId || result.summary.isBlank()) {
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                errorCode = "INVALID_AGENT_RESULT", startedAtMillis = startedAt,
                finishedAtMillis = finishedAt
            )
        }
        val state = when (result.outcome) {
            SahabAgentOutcome.COMPLETED -> SahabAgentTaskState.SUCCEEDED
            SahabAgentOutcome.NEEDS_USER_INPUT -> SahabAgentTaskState.NEEDS_USER_INPUT
            SahabAgentOutcome.BLOCKED -> SahabAgentTaskState.BLOCKED
            SahabAgentOutcome.FAILED -> SahabAgentTaskState.FAILED
            SahabAgentOutcome.UNSUPPORTED -> SahabAgentTaskState.REJECTED
        }
        return ExecutionReceipt(
            envelope.taskId, envelope.correlationId, agentId, state,
            result = result, startedAtMillis = startedAt, finishedAtMillis = finishedAt
        )
    }

    private fun awaitDispatchedResult(
        future: java.util.concurrent.Future<SahabAgentResult>,
        envelope: SahabAgentTaskEnvelope,
        agentId: SahabAgentId,
        startedAt: Long,
        unknownCode: String
    ): ExecutionReceipt {
        var interrupted = false
        val deadline = System.currentTimeMillis() + POST_DISPATCH_SETTLE_TIMEOUT_MS
        try {
            while (true) {
                val remaining = deadline - System.currentTimeMillis()
                if (remaining <= 0L) break
                try {
                    return resultReceipt(
                        future.get(remaining, TimeUnit.MILLISECONDS),
                        envelope, agentId, startedAt
                    )
                } catch (_: InterruptedException) {
                    interrupted = true
                }
            }
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                errorCode = unknownCode, startedAtMillis = startedAt,
                finishedAtMillis = System.currentTimeMillis()
            )
        } catch (_: TimeoutException) {
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                errorCode = unknownCode, startedAtMillis = startedAt,
                finishedAtMillis = System.currentTimeMillis()
            )
        } catch (_: ExecutionException) {
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                errorCode = "DEVICE_ACTION_OUTCOME_UNKNOWN_AGENT_FAILURE",
                startedAtMillis = startedAt, finishedAtMillis = System.currentTimeMillis()
            )
        } catch (_: java.util.concurrent.CancellationException) {
            return ExecutionReceipt(
                envelope.taskId, envelope.correlationId, agentId, SahabAgentTaskState.FAILED,
                errorCode = "DEVICE_ACTION_OUTCOME_UNKNOWN_FUTURE_CANCELLED",
                startedAtMillis = startedAt, finishedAtMillis = System.currentTimeMillis()
            )
        } finally {
            if (interrupted) Thread.currentThread().interrupt()
        }
    }

    companion object {
        const val MIN_EXECUTION_TIMEOUT_MS = 100L
        const val MAX_EXECUTION_TIMEOUT_MS = 120_000L
        private const val POST_DISPATCH_SETTLE_TIMEOUT_MS = 15_000L
    }

    /**
     * Calls only the specialist's descriptive contract. This method does not
     * execute Android actions, publish content, or perform external side effects.
     */
    fun describe(prepared: PreparedTask): SahabAgentResult? {
        val agent = registry.get(prepared.agentId) ?: return null
        if (!agent.supports(prepared.envelope.task.kind)) return null
        val result = runCatching { agent.describe(prepared.envelope.task) }.getOrNull() ?: return null
        return result.takeIf { it.agentId == prepared.agentId && it.summary.isNotBlank() }
    }
}
