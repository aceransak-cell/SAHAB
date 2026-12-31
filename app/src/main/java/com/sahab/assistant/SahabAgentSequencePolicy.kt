package com.sahab.assistant

/** Deterministic guardrails for caller-supplied, explicitly separated device steps. */
internal object SahabAgentSequencePolicy {
    const val MIN_STEPS = 2
    const val MAX_STEPS = 5
    const val MAX_STEP_CHARS = 2_000

    data class Validation(
        val requests: List<String>,
        val errorCode: String? = null
    )

    fun validate(requests: List<String>): Validation {
        if (requests.size !in MIN_STEPS..MAX_STEPS) {
            return Validation(emptyList(), "DEVICE_SEQUENCE_STEP_COUNT_OUT_OF_RANGE")
        }
        val clean = requests.map { it.trim() }
        if (clean.any { it.isBlank() || it.length > MAX_STEP_CHARS }) {
            return Validation(emptyList(), "DEVICE_SEQUENCE_INVALID_STEP_TEXT")
        }
        if (clean.any { SahabAgentOrchestrator.classify(it) != SahabAgentTaskKind.DEVICE_TASK }) {
            return Validation(emptyList(), "DEVICE_SEQUENCE_CONTAINS_NON_DEVICE_STEP")
        }
        return Validation(clean)
    }
}
