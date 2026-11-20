package com.sahab.assistant

/**
 * In-memory task lifecycle and checkpoint tracker.
 * It deliberately stores no command text or user content.
 */
class TaskExecutionState {
    enum class Phase { IDLE, RUNNING, WAITING, COMPLETED, CANCELLED }

    data class Snapshot(
        val phase: Phase,
        val currentStep: Int,
        val totalSteps: Int,
        val retryCount: Int
    )

    private var phase = Phase.IDLE
    private var currentStep = 0
    private var totalSteps = 0
    private var retryCount = 0

    @Synchronized
    fun start(stepCount: Int): Boolean {
        if (phase == Phase.RUNNING || phase == Phase.WAITING) return false
        phase = Phase.RUNNING
        currentStep = 0
        totalSteps = stepCount.coerceAtLeast(0)
        retryCount = 0
        return true
    }

    @Synchronized
    fun checkpoint(step: Int) {
        if (phase == Phase.RUNNING || phase == Phase.WAITING) {
            currentStep = step.coerceIn(0, totalSteps)
            phase = Phase.RUNNING
        }
    }

    @Synchronized
    fun waiting() {
        if (phase == Phase.RUNNING) phase = Phase.WAITING
    }

    @Synchronized
    fun resumed() {
        if (phase == Phase.WAITING) phase = Phase.RUNNING
    }

    @Synchronized
    fun retry(maxRetries: Int): Boolean {
        if (phase != Phase.RUNNING && phase != Phase.WAITING) return false
        if (retryCount >= maxRetries.coerceAtLeast(0)) return false
        retryCount++
        phase = Phase.RUNNING
        return true
    }

    @Synchronized
    fun complete() {
        if (phase != Phase.CANCELLED) {
            currentStep = totalSteps
            phase = Phase.COMPLETED
        }
    }

    @Synchronized
    fun cancel() {
        phase = Phase.CANCELLED
    }

    @Synchronized
    fun snapshot(): Snapshot = Snapshot(phase, currentStep, totalSteps, retryCount)
}
