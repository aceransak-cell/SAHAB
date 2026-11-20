package com.sahab.assistant

/**
 * Main-thread recognition lifecycle guard. It prevents duplicate starts and
 * makes callback, retry, speech-output and shutdown transitions explicit.
 *
 * All state mutations are synchronized. Callers should still normally invoke
 * it from the main thread because SpeechRecognizer callbacks are main-thread
 * oriented and the lifecycle mirrors that owner.
 */
class RecognitionLifecycle {
    enum class Phase {
        STOPPED,
        IDLE,
        STARTING,
        LISTENING,
        FINALIZING,
        BACKOFF,
        SPEAKING
    }

    data class Snapshot(
        val phase: Phase,
        val sessionCount: Int,
        val lastTransitionReason: String,
        val lastTransitionAtMs: Long
    )

    @Volatile private var phase: Phase = Phase.STOPPED
    @Volatile private var sessionCount: Int = 0
    @Volatile private var lastReason: String = "init"
    @Volatile private var lastTransitionAt: Long = 0L

    private fun transition(to: Phase, reason: String): Boolean {
        if (phase == to) return false
        phase = to
        lastReason = reason
        lastTransitionAt = System.currentTimeMillis()
        return true
    }

    @Synchronized
    fun activate() {
        if (phase == Phase.STOPPED) transition(Phase.IDLE, "activate")
    }

    @Synchronized
    fun beginSession(): Boolean {
        return when (phase) {
            Phase.IDLE, Phase.BACKOFF -> {
                sessionCount++
                transition(Phase.STARTING, "beginSession")
                true
            }
            else -> false
        }
    }

    @Synchronized
    fun markListening() {
        if (phase == Phase.STARTING || phase == Phase.LISTENING) {
            transition(Phase.LISTENING, "markListening")
        }
    }

    @Synchronized
    fun markFinalizing() {
        if (phase == Phase.STARTING || phase == Phase.LISTENING) {
            transition(Phase.FINALIZING, "markFinalizing")
        }
    }

    /**
     * Completes an active attempt, including a fast engine that reports results
     * before onReadyForSpeech. That edge case is explicitly recorded for diagnosis.
     */
    @Synchronized
    fun markCompleted() {
        when (phase) {
            Phase.STARTING -> transition(Phase.IDLE, "completed_before_ready")
            Phase.LISTENING, Phase.FINALIZING, Phase.BACKOFF ->
                transition(Phase.IDLE, "markCompleted")
            else -> Unit
        }
    }

    @Synchronized
    fun markBackoff() {
        if (phase != Phase.STOPPED && phase != Phase.SPEAKING) {
            transition(Phase.BACKOFF, "markBackoff")
        }
    }

    @Synchronized
    fun markSpeaking() {
        if (phase != Phase.STOPPED) transition(Phase.SPEAKING, "markSpeaking")
    }

    @Synchronized
    fun resumeAfterSpeech() {
        if (phase == Phase.SPEAKING) transition(Phase.IDLE, "resumeAfterSpeech")
    }

    @Synchronized
    fun stop() {
        transition(Phase.STOPPED, "stop")
    }

    /**
     * Full reset for explicit reinitialization. Unlike stop(), this also clears
     * accumulated diagnostics so a new lifecycle can be measured independently.
     */
    @Synchronized
    fun reset() {
        phase = Phase.STOPPED
        sessionCount = 0
        lastReason = "reset"
        lastTransitionAt = System.currentTimeMillis()
    }

    /**
     * Legacy phase-only snapshot retained for source compatibility.
     */
    @Synchronized
    fun snapshot(): Phase = phase

    /**
     * Diagnostic snapshot for logs, status screens and future watchdog logic.
     */
    @Synchronized
    fun diagnosticSnapshot(): Snapshot =
        Snapshot(phase, sessionCount, lastReason, lastTransitionAt)

    /**
     * Emergency recovery hook for a watchdog. It never revives a stopped service.
     */
    @Synchronized
    fun forceIdle(reason: String) {
        if (phase != Phase.STOPPED) transition(Phase.IDLE, "force: $reason")
    }
}
