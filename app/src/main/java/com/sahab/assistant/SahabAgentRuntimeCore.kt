package com.sahab.assistant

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
