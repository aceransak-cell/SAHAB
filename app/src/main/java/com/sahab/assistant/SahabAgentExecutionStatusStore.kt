package com.sahab.assistant

import java.util.UUID

/**
 * Process-scoped, bounded handoff for execution outcomes that outlive a dashboard Activity.
 *
 * Only lifecycle metadata is retained: never task objectives, screen text, message text,
 * summaries, evidence, URLs, or other user payloads. This is not a durable task journal.
 */
internal object SahabAgentExecutionStatusStore {
    data class Entry(
        val executionId: String,
        val kind: String,
        val state: String,
        val errorCode: String?,
        val startedAtMillis: Long,
        val finishedAtMillis: Long,
        val stepStates: List<String> = emptyList()
    )

    private const val MAX_ENTRIES = 12
    private val entries = ArrayDeque<Entry>()
    private val listeners = LinkedHashSet<(List<Entry>) -> Unit>()

    @Synchronized
    fun addListener(listener: (List<Entry>) -> Unit) {
        listeners.add(listener)
        listener(entries.toList())
    }

    @Synchronized
    fun removeListener(listener: (List<Entry>) -> Unit) {
        listeners.remove(listener)
    }

    @Synchronized
    fun record(receipt: SahabAgentRuntimeCore.ExecutionReceipt) {
        append(
            Entry(
                executionId = receipt.taskId,
                kind = "TASK",
                state = receipt.state.name,
                errorCode = safeErrorCode(receipt.errorCode),
                startedAtMillis = receipt.startedAtMillis,
                finishedAtMillis = receipt.finishedAtMillis
            )
        )
    }

    @Synchronized
    fun record(sequence: SahabAgentCoordinator.SequenceReceipt) {
        val now = System.currentTimeMillis()
        append(
            Entry(
                executionId = UUID.randomUUID().toString(),
                kind = "DEVICE_SEQUENCE",
                state = if (sequence.completed) "SUCCEEDED" else "STOPPED",
                errorCode = safeErrorCode(sequence.stopReason),
                startedAtMillis = sequence.receipts.firstOrNull()?.startedAtMillis ?: now,
                finishedAtMillis = sequence.receipts.lastOrNull()?.finishedAtMillis ?: now,
                stepStates = sequence.receipts.map { step ->
                    step.state.name + (step.errorCode?.let { ":$it" } ?: "")
                }
            )
        )
    }

    @Synchronized
    fun recordSequenceFailure(errorCode: String) {
        val now = System.currentTimeMillis()
        append(
            Entry(
                executionId = UUID.randomUUID().toString(),
                kind = "DEVICE_SEQUENCE",
                state = "FAILED",
                errorCode = safeErrorCode(errorCode),
                startedAtMillis = now,
                finishedAtMillis = now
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
        value?.takeIf { it.length <= 96 && it.matches(Regex("[A-Z0-9_:-]+")) }

    private fun append(entry: Entry) {
        entries.removeAll { it.executionId == entry.executionId }
        entries.addFirst(entry.copy(stepStates = entry.stepStates.take(5).map { it.take(128) }))
        while (entries.size > MAX_ENTRIES) entries.removeLast()
        val snapshot = entries.toList()
        listeners.toList().forEach { listener ->
            runCatching { listener(snapshot) }
        }
    }
}
