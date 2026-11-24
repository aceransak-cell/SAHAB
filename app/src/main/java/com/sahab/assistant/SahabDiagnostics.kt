package com.sahab.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure bounds and validation for the local diagnostics event envelope.
 * Only fixed event codes, timestamps and optional Boolean outcomes are accepted.
 */
internal object SahabDiagnosticPolicy {
    const val MAX_EVENTS = 100

    fun eventName(value: String): String =
        value.takeIf { it.matches(Regex("^[A-Z_]{2,32}$")) } ?: "OTHER"

    fun displayLimit(value: Int): Int = value.coerceIn(1, MAX_EVENTS)

    fun retainedStart(existingCount: Int): Int =
        (existingCount - MAX_EVENTS + 1).coerceAtLeast(0)

    fun isValidTimestamp(value: Long): Boolean = value > 0L

    fun isValidSuccess(value: Any?): Boolean = value is Boolean
}

/**
 * Privacy-first local diagnostics. Never stores transcripts, screen text, screenshots,
 * contact data, URLs, or message contents.
 */
object SahabDiagnostics {
    private const val PREFS = "sahab_local_diagnostics"
    private const val KEY_EVENTS = "events"

    @Synchronized
    fun record(context: Context, event: String, success: Boolean? = null) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = readEvents(prefs.getString(KEY_EVENTS, "[]"))
        val updated = JSONArray()
        val start = SahabDiagnosticPolicy.retainedStart(existing.length())
        for (index in start until existing.length()) {
            val item = existing.optJSONObject(index) ?: continue
            val normalized = normalizeEvent(item) ?: continue
            updated.put(normalized)
        }
        val item = JSONObject()
            .put("at", System.currentTimeMillis())
            .put("event", SahabDiagnosticPolicy.eventName(event))
        if (success != null) item.put("success", success)
        updated.put(item)
        prefs.edit().putString(KEY_EVENTS, updated.toString()).apply()
    }

    fun recent(context: Context, limit: Int = 30): String {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_EVENTS, "[]")
        val stored = readEvents(raw)
        val events = JSONArray()
        for (index in 0 until stored.length()) {
            val normalized = normalizeEvent(stored.optJSONObject(index) ?: continue) ?: continue
            events.put(normalized)
        }
        if (events.length() == 0) return "لا توجد أحداث تشخيصية بعد."
        val count = SahabDiagnosticPolicy.displayLimit(limit)
        val start = (events.length() - count).coerceAtLeast(0)
        return buildString {
            for (index in events.length() - 1 downTo start) {
                val item = events.optJSONObject(index) ?: continue
                val time = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.getDefault())
                    .format(java.util.Date(item.optLong("at")))
                val state = when {
                    !item.has("success") -> ""
                    item.optBoolean("success") -> " · نجاح"
                    else -> " · تعذر"
                }
                append(time).append(" · ").append(item.optString("event")).append(state).append('\\n')
            }
            append("\\nالسجل محلي ومحدود. لا يحتوي على الكلام المنطوق أو محتوى الشاشة أو الرسائل.")
        }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_EVENTS).apply()
    }

    private fun readEvents(raw: String?): JSONArray =
        try {
            if (raw.isNullOrBlank()) JSONArray() else JSONArray(raw)
        } catch (_: Exception) {
            JSONArray()
        }

    private fun normalizeEvent(item: JSONObject): JSONObject? {
        val timestamp = item.optLong("at", -1L)
        if (!SahabDiagnosticPolicy.isValidTimestamp(timestamp)) return null
        val rawEvent = item.optString("event", "")
        if (rawEvent != SahabDiagnosticPolicy.eventName(rawEvent)) return null
        val normalized = JSONObject()
            .put("at", timestamp)
            .put("event", rawEvent)
        if (item.has("success")) {
            val success = item.opt("success")
            if (!SahabDiagnosticPolicy.isValidSuccess(success)) return null
            normalized.put("success", success)
        }
        return normalized
    }
}
