package com.sahab.assistant

import android.content.Context
import java.io.File
import java.util.UUID

/**
 * Process-wide status history. Durable state is metadata-only and authenticated with
 * the existing Android Keystore key; no task or result payload is retained.
 */
internal object SahabAgentExecutionStatusStore {
    data class Entry(
        val executionId: String,
        val kind: String,
        val state: String,
        val errorCode: String?,
        val startedAtMillis: Long,
        val finishedAtMillis: Long,
        val stepStates: List<String> = emptyList(),
        val sideEffectRisk: Boolean = false
    )

    private const val MAX_ENTRIES = 12
    private val entries = ArrayDeque<Entry>()
    private val listeners = LinkedHashSet<(List<Entry>) -> Unit>()
    private var persistence: SahabAgentExecutionStatusPersistence? = null
    private var initialized = false
    private var storageHealthy = false

    @Synchronized
    fun initialize(context: Context): Boolean {
        if (initialized) return storageHealthy
        val file = File(context.applicationContext.filesDir, "agent-execution-status/status.bin")
        val durable = SahabAgentExecutionStatusPersistence(file) { KnowledgeNotebookCrypto.getBinaryKey() }
        val loaded = try {
            durable.load()
        } catch (_: Exception) {
            initialized = true
            storageHealthy = false
            return false
        }
        val recovered = SahabAgentExecutionStatusPersistence.recoverAbandonedEntries(
            loaded, System.currentTimeMillis()
        )
        if (recovered != loaded && !durable.save(recovered)) {
            entries.clear()
            entries.addAll(recovered)
            initialized = true
            storageHealthy = false
            publish()
            return false
        }
        entries.clear()
        entries.addAll(recovered)
        persistence = durable
        initialized = true
        storageHealthy = true
        publish()
        return true
    }

    @Synchronized
    fun isStorageHealthy(): Boolean = initialized && storageHealthy

    @Synchronized
    fun addListener(listener: (List<Entry>) -> Unit) {
        listeners.add(listener)
        runCatching { listener(entries.toList()) }
    }

    @Synchronized
    fun removeListener(listener: (List<Entry>) -> Unit) {
        listeners.remove(listener)
    }

    /** Must be durably committed before invoking an agent or dispatching a device sequence. */
    @Synchronized
    fun recordStarted(
        executionId: String,
        kind: String,
        startedAtMillis: Long,
        sideEffectRisk: Boolean
    ): Boolean {
        if (!isStorageHealthy() || !executionId.matches(ID_PATTERN) ||
            kind !in ALLOWED_KINDS || startedAtMillis < 0L
        ) return false
        return append(
            Entry(
                executionId = executionId,
                kind = kind,
                state = "RUNNING",
                errorCode = null,
                startedAtMillis = startedAtMillis,
                finishedAtMillis = startedAtMillis,
                sideEffectRisk = sideEffectRisk
            ),
            requireDurableWrite = true
        )
    }

    @Synchronized
    fun hasSideEffectRisk(executionId: String): Boolean =
        entries.firstOrNull { it.executionId == executionId }?.sideEffectRisk == true

    /** Persists the transition from a planned sequence to a possible side-effect boundary. */
    @Synchronized
    fun markSideEffectRisk(executionId: String): Boolean {
        if (!isStorageHealthy()) return false
        val current = entries.firstOrNull {
            it.executionId == executionId && it.state == "RUNNING"
        } ?: return false
        if (current.sideEffectRisk) return true
        return append(current.copy(sideEffectRisk = true), requireDurableWrite = true)
    }

    @Synchronized
    fun record(receipt: SahabAgentRuntimeCore.ExecutionReceipt) {
        append(
            Entry(
                executionId = receipt.taskId,
                kind = "TASK",
                state = receipt.state.name,
                errorCode = safeErrorCode(receipt.errorCode),
                startedAtMillis = receipt.startedAtMillis.coerceAtLeast(0L),
                finishedAtMillis = maxOf(receipt.finishedAtMillis, receipt.startedAtMillis).coerceAtLeast(0L),
                sideEffectRisk = receipt.agentId == SahabAgentId.DEVICE
            )
        )
    }

    @Synchronized
    fun recordUnexpectedTaskFailure(taskId: String, errorCode: String) {
        val previous = entries.firstOrNull { it.executionId == taskId }
        if (previous == null || previous.state != "RUNNING") return
        val now = System.currentTimeMillis()
        val risk = previous.sideEffectRisk
        append(
            Entry(
                executionId = taskId,
                kind = "TASK",
                state = if (risk) "OUTCOME_UNKNOWN" else "INTERRUPTED",
                errorCode = safeErrorCode(errorCode),
                startedAtMillis = previous.startedAtMillis,
                finishedAtMillis = maxOf(now, previous.startedAtMillis),
                sideEffectRisk = risk
            )
        )
    }

    @Synchronized
    fun record(sequence: SahabAgentCoordinator.SequenceReceipt) {
        val now = System.currentTimeMillis()
        val previous = entries.firstOrNull { it.executionId == sequence.executionId }
        val startedAt = previous?.startedAtMillis
            ?: sequence.receipts.firstOrNull()?.startedAtMillis
            ?: now
        val finishedAt = maxOf(sequence.receipts.lastOrNull()?.finishedAtMillis ?: now, startedAt)
        append(
            Entry(
                executionId = sequence.executionId,
                kind = "DEVICE_SEQUENCE",
                state = when {
                    sequence.stopReason == "DEVICE_SEQUENCE_OUTCOME_UNKNOWN" ||
                        sequence.stopReason == "DEVICE_ACTION_OUTCOME_UNKNOWN" -> "OUTCOME_UNKNOWN"
                    sequence.stopReason == "DEVICE_SEQUENCE_INTERRUPTED" -> "INTERRUPTED"
                    sequence.completed -> "SUCCEEDED"
                    else -> "STOPPED"
                },
                errorCode = safeErrorCode(sequence.stopReason),
                startedAtMillis = startedAt,
                finishedAtMillis = finishedAt,
                stepStates = sequence.receipts.map { step ->
                    step.state.name + (safeErrorCode(step.errorCode)?.let { ":$it" } ?: "")
                },
                sideEffectRisk = true
            )
        )
    }

    @Synchronized
    fun recordSequenceFailure(errorCode: String) {
        recordSequenceFailure(UUID.randomUUID().toString(), errorCode)
    }

    @Synchronized
    fun recordSequenceFailure(executionId: String, errorCode: String) {
        val now = System.currentTimeMillis()
        append(
            Entry(
                executionId = executionId,
                kind = "DEVICE_SEQUENCE",
                state = "OUTCOME_UNKNOWN",
                errorCode = safeErrorCode(errorCode),
                startedAtMillis = now,
                finishedAtMillis = now,
                sideEffectRisk = true
            )
        )
    }

    @Synchronized
    fun recordRecoveredQueueTask(
        taskId: String,
        state: String,
        startedAtMillis: Long,
        finishedAtMillis: Long,
        sideEffectRisk: Boolean = false
    ) {
        val previous = entries.firstOrNull { it.executionId == taskId }
        if (previous != null && previous.state != "RUNNING") return
        val risk = sideEffectRisk || previous?.sideEffectRisk == true
        append(
            Entry(
                executionId = taskId,
                kind = "TASK",
                state = if (risk) "OUTCOME_UNKNOWN" else if (state == "EXPIRED") "EXPIRED" else "INTERRUPTED",
                errorCode = if (risk) "PROCESS_DIED_DURING_EXECUTION" else "PROCESS_RESTART_RECOVERY",
                startedAtMillis = startedAtMillis.coerceAtLeast(0L),
                finishedAtMillis = maxOf(finishedAtMillis, startedAtMillis).coerceAtLeast(0L),
                sideEffectRisk = risk
            )
        )
    }

    @Synchronized
    fun snapshot(): List<Entry> = entries.toList()

    @Synchronized
    fun clearForTests() {
        entries.clear()
    }

    private fun safeErrorCode(value: String?): String? =
        value?.takeIf { it.length <= 96 && it.matches(ERROR_PATTERN) }

    private fun append(entry: Entry, requireDurableWrite: Boolean = false): Boolean {
        val previous = entries.firstOrNull { it.executionId == entry.executionId }
        val safeEntry = entry.copy(
            stepStates = entry.stepStates.take(5).mapNotNull { step ->
                step.takeIf { it.length <= 128 && it.matches(STEP_PATTERN) }
            },
            sideEffectRisk = entry.sideEffectRisk || previous?.sideEffectRisk == true
        )
        val candidate = (listOf(safeEntry) + entries.filterNot {
            it.executionId == safeEntry.executionId
        }).take(MAX_ENTRIES)
        val saved = persistence?.save(candidate) == true
        if (requireDurableWrite && !saved) return false
        entries.clear()
        entries.addAll(candidate)
        publish()
        return saved
    }

    private fun publish() {
        val snapshot = entries.toList()
        listeners.toList().forEach { listener ->
            runCatching { listener(snapshot) }
        }
    }

    private val ID_PATTERN = Regex("[a-fA-F0-9-]{36}")
    private val ERROR_PATTERN = Regex("[A-Z0-9_:-]{1,96}")
    private val STEP_PATTERN = Regex("(SUCCEEDED|FAILED|REJECTED|EXPIRED|CANCELLED|BLOCKED|RUNNING|INTERRUPTED|OUTCOME_UNKNOWN|NEEDS_USER_INPUT)(:[A-Z0-9_:-]{1,96})?")
    private val ALLOWED_KINDS = setOf("TASK", "DEVICE_SEQUENCE")
}
