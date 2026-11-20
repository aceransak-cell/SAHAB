package com.sahab.assistant

/**
 * Main-thread recognition lifecycle guard. It prevents duplicate starts and
 * makes callback, retry, speech-output and shutdown transitions explicit.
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

    @Volatile private var phase: Phase = Phase.STOPPED

    @Synchronized
    fun activate() {
        if (phase == Phase.STOPPED) phase = Phase.IDLE
    }

    @Synchronized
    fun beginSession(): Boolean {
        if (phase != Phase.IDLE && phase != Phase.BACKOFF) return false
        phase = Phase.STARTING
        return true
    }

    @Synchronized
    fun markListening() {
        if (phase == Phase.STARTING || phase == Phase.LISTENING) phase = Phase.LISTENING
    }

    @Synchronized
    fun markFinalizing() {
        if (phase == Phase.STARTING || phase == Phase.LISTENING) phase = Phase.FINALIZING
    }

    @Synchronized
    fun markCompleted() {
        if (phase != Phase.STOPPED && phase != Phase.SPEAKING) phase = Phase.IDLE
    }

    @Synchronized
    fun markBackoff() {
        if (phase != Phase.STOPPED && phase != Phase.SPEAKING) phase = Phase.BACKOFF
    }

    @Synchronized
    fun markSpeaking() {
        if (phase != Phase.STOPPED) phase = Phase.SPEAKING
    }

    @Synchronized
    fun resumeAfterSpeech() {
        if (phase == Phase.SPEAKING) phase = Phase.IDLE
    }

    @Synchronized
    fun stop() {
        phase = Phase.STOPPED
    }

    @Synchronized
    fun snapshot(): Phase = phase
}
