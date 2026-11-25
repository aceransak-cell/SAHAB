package com.sahab.assistant

import android.content.Context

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
    private var expectedForegroundPackage: String? = null

    @Synchronized
    fun expectedPackage(): String? = expectedForegroundPackage

    @Synchronized
    fun bindExpectedPackage(packageName: String): Boolean {
        val normalized = packageName.trim().take(180)
        if (normalized.isBlank()) return false
        expectedForegroundPackage = normalized
        return true
    }

    @Synchronized
    fun start(stepCount: Int): Boolean {
        if (stepCount <= 0 || phase == Phase.RUNNING || phase == Phase.WAITING) return false
        phase = Phase.RUNNING
        currentStep = 0
        totalSteps = stepCount.coerceAtLeast(0)
        retryCount = 0
        expectedForegroundPackage = null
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
            expectedForegroundPackage = null
        }
    }

    @Synchronized
    fun cancel() {
        phase = Phase.CANCELLED
        expectedForegroundPackage = null
    }

    @Synchronized
    fun isActive(): Boolean = phase == Phase.RUNNING || phase == Phase.WAITING

    @Synchronized
    fun snapshot(): Snapshot = Snapshot(phase, currentStep, totalSteps, retryCount)
}


/**
 * Durable, privacy-minimized interruption marker.
 * It stores only step counts, a timestamp and the foreground package name.
 * It never stores task plans, queries, URLs, dictated text or screen content.
 * A recovered marker is informational only; unknown in-flight actions are
 * never replayed after process death. The user must issue the task again.
 */
object TaskCheckpointStore {
    data class InterruptedTask(val step: Int, val totalSteps: Int, val startedAt: Long, val packageName: String)

    private const val PREFS = "task_checkpoint_metadata"
    private const val KEY_ACTIVE = "active"
    private const val KEY_STEP = "step"
    private const val KEY_TOTAL = "total"
    private const val KEY_STARTED_AT = "started_at"
    private const val KEY_PACKAGE = "package"

    /**
     * Checkpoint writes are synchronous by design: the corresponding action
     * must not start until its recovery marker has reached persistent storage.
     * The payload is deliberately limited to progress metadata.
     */
    fun begin(context: Context, totalSteps: Int, packageName: String?): Boolean {
        if (totalSteps <= 0) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ACTIVE, true)
            .putInt(KEY_STEP, 1)
            .putInt(KEY_TOTAL, totalSteps)
            .putLong(KEY_STARTED_AT, System.currentTimeMillis())
            .putString(KEY_PACKAGE, packageName.orEmpty().take(180))
            .commit()
    }

    fun update(context: Context, step: Int, totalSteps: Int, packageName: String?): Boolean {
        if (totalSteps <= 0) return false
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_STEP, step.coerceIn(0, totalSteps))
            .putInt(KEY_TOTAL, totalSteps)
            .putString(KEY_PACKAGE, packageName.orEmpty().take(180))
            .commit()
    }

    fun clear(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()

    /** Decode persisted metadata without acknowledging or clearing it. */
    internal fun decodeInterrupted(
        active: Boolean,
        step: Int,
        totalSteps: Int,
        startedAt: Long,
        packageName: String?
    ): InterruptedTask? {
        if (!active || totalSteps <= 0) return null
        return InterruptedTask(
            step.coerceIn(0, totalSteps),
            totalSteps,
            startedAt.coerceAtLeast(0L),
            packageName.orEmpty().take(180)
        )
    }

    /** Read without acknowledging; callers clear only after the notice is delivered. */
    fun readInterrupted(context: Context): InterruptedTask? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val active = prefs.getBoolean(KEY_ACTIVE, false)
        if (!active) return null
        val totalSteps = prefs.getInt(KEY_TOTAL, 0)
        if (totalSteps <= 0) {
            clear(context)
            return null
        }
        return decodeInterrupted(
            active = true,
            step = prefs.getInt(KEY_STEP, 0),
            totalSteps = totalSteps,
            startedAt = prefs.getLong(KEY_STARTED_AT, 0L),
            packageName = prefs.getString(KEY_PACKAGE, "")
        )
    }
}
