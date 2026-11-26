package com.sahab.assistant

import android.content.Context

/**
 * Persists a small per-app graph of observed structural screen transitions.
 * Values are opaque fingerprints; user-visible content is never stored.
 */
internal object ScreenTransitionGraphMemory {
    private const val PREFS = "sahab_screen_context"
    private const val KEY = "transition_graph_v1"
    private const val SEPARATOR = "|"

    fun record(context: Context, packageName: String, fromFingerprint: String, toFingerprint: String) {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = preferences.getStringSet(KEY, emptySet()).orEmpty().toList()
        val updated = ScreenTransitionGraphPolicy.record(
            existing = stored.mapNotNull(::decode),
            packageName = packageName,
            fromFingerprint = fromFingerprint,
            toFingerprint = toFingerprint
        )
        preferences.edit().putStringSet(KEY, updated.map(::encode).toSet()).apply()
    }

    fun likelyNext(
        context: Context,
        packageName: String,
        fromFingerprint: String
    ): List<ScreenTransitionGraphPolicy.Edge> {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getStringSet(KEY, emptySet()).orEmpty()
        return ScreenTransitionGraphPolicy.likelyNext(stored.mapNotNull(::decode), packageName, fromFingerprint)
    }

    private fun encode(edge: ScreenTransitionGraphPolicy.Edge): String =
        listOf(edge.packageName, edge.fromFingerprint, edge.toFingerprint, edge.observations.toString())
            .joinToString(SEPARATOR)

    private fun decode(value: String): ScreenTransitionGraphPolicy.Edge? {
        val parts = value.split(SEPARATOR)
        if (parts.size != 4) return null
        val observations = parts[3].toIntOrNull()?.takeIf { it > 0 } ?: return null
        if (parts[0].isBlank() || parts[1].isBlank() || parts[2].isBlank()) return null
        return ScreenTransitionGraphPolicy.Edge(parts[0], parts[1], parts[2], observations)
    }
}
