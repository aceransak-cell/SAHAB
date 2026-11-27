package com.sahab.assistant

import android.content.Context
import java.util.UUID

/**
 * Durable metadata-only journal for irreversible task actions.
 *
 * It deliberately never stores message text, recipient identity, URLs, OCR or
 * accessibility node content. DISPATCHED is persisted before the platform
 * action is invoked; after a crash it is conservatively recovered as UNKNOWN.
 */
internal object TaskActionJournal {
    enum class State { PREPARED, DISPATCHED, VERIFIED, FAILED, UNKNOWN }

    data class Record(
        val id: String,
        val actionType: String,
        val packageName: String,
        val stepIndex: Int,
        val state: State,
        val updatedAt: Long
    )

    private const val PREFS = "task_action_journal"
    private const val KEY_ID = "id"
    private const val KEY_ACTION = "action"
    private const val KEY_PACKAGE = "package"
    private const val KEY_STEP = "step"
    private const val KEY_STATE = "state"
    private const val KEY_UPDATED = "updated"

    /** Pure transition policy, also used by unit tests. */
    internal fun canTransition(from: State, to: State): Boolean = when (from) {
        State.PREPARED -> to == State.DISPATCHED || to == State.FAILED
        State.DISPATCHED -> to == State.VERIFIED || to == State.FAILED || to == State.UNKNOWN
        State.VERIFIED, State.FAILED, State.UNKNOWN -> false
    }

    internal fun recoverState(state: State): State = when (state) {
        State.PREPARED -> State.FAILED // no durable dispatch marker: action was not invoked
        State.DISPATCHED -> State.UNKNOWN // invocation may have happened; never replay
        State.VERIFIED, State.FAILED, State.UNKNOWN -> state
    }

    /**
     * Persist PREPARED before an irreversible action. Existing in-flight work
     * blocks replacement; terminal records may be superseded by a new explicit
     * user task. Returns null when metadata cannot be safely persisted.
     */
    fun prepareSend(
        context: Context,
        packageName: String,
        stepIndex: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val normalizedPackage = packageName.trim().take(180)
        if (!normalizedPackage.matches(Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$"))) return null
        if (stepIndex < 0 || nowMillis < 0L) return null

        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val currentState = prefs.getString(KEY_STATE, null)?.let {
            runCatching { State.valueOf(it) }.getOrNull()
        }
        if (currentState == State.PREPARED || currentState == State.DISPATCHED) return null

        val id = UUID.randomUUID().toString()
        val saved = prefs.edit()
            .putString(KEY_ID, id)
            .putString(KEY_ACTION, "SEND_MESSAGE")
            .putString(KEY_PACKAGE, normalizedPackage)
            .putInt(KEY_STEP, stepIndex)
            .putString(KEY_STATE, State.PREPARED.name)
            .putLong(KEY_UPDATED, nowMillis)
            .commit()
        return id.takeIf { saved }
    }

    fun markDispatched(context: Context, id: String): Boolean =
        transition(context, id, State.DISPATCHED)

    fun markVerified(context: Context, id: String): Boolean =
        transition(context, id, State.VERIFIED)

    fun markFailed(context: Context, id: String): Boolean =
        transition(context, id, State.FAILED)

    fun markUnknown(context: Context, id: String): Boolean =
        transition(context, id, State.UNKNOWN)

    private fun transition(context: Context, id: String, target: State): Boolean {
        if (id.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_ID, null) != id) return false
        val current = prefs.getString(KEY_STATE, null)?.let {
            runCatching { State.valueOf(it) }.getOrNull()
        } ?: return false
        if (!canTransition(current, target)) return false
        return prefs.edit()
            .putString(KEY_STATE, target.name)
            .putLong(KEY_UPDATED, System.currentTimeMillis())
            .commit()
    }

    fun read(context: Context): Record? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getString(KEY_ID, null) ?: return null
        val action = prefs.getString(KEY_ACTION, null) ?: return null
        val packageName = prefs.getString(KEY_PACKAGE, null) ?: return null
        val state = prefs.getString(KEY_STATE, null)?.let {
            runCatching { State.valueOf(it) }.getOrNull()
        } ?: return null
        return Record(
            id = id,
            actionType = action,
            packageName = packageName,
            stepIndex = prefs.getInt(KEY_STEP, -1),
            state = state,
            updatedAt = prefs.getLong(KEY_UPDATED, 0L).coerceAtLeast(0L)
        )
    }

    /**
     * Call during startup/recovery. A durable DISPATCHED marker is ambiguous
     * after process death; turn it into UNKNOWN and never retry automatically.
     */
    fun recoverInterrupted(context: Context): Record? {
        val record = read(context) ?: return null
        val recovered = recoverState(record.state)
        if (recovered != record.state) {
            val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_STATE, recovered.name)
                .putLong(KEY_UPDATED, System.currentTimeMillis())
                .commit()
            if (!saved) return null
        }
        return read(context)
    }
}
