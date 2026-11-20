package com.sahab.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Privacy-first local diagnostics. Never stores transcripts, screen text, screenshots,
 * contact data, URLs, or message contents.
 */
object SahabDiagnostics {
    private const val PREFS = "sahab_local_diagnostics"
    private const val KEY_EVENTS = "events"
    private const val MAX_EVENTS = 100

    @Synchronized
    fun record(context: Context, event: String, success: Boolean? = null) {
        val safeEvent = event.takeIf { it.matches(Regex("^[A-Z_]{2,32}$")) } ?: "OTHER"
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = try {
            JSONArray(prefs.getString(KEY_EVENTS, "[]") ?: "[]")
        } catch (_: Exception) {
            JSONArray()
        }
        val updated = JSONArray()
        val start = (existing.length() - MAX_EVENTS + 1).coerceAtLeast(0)
        for (index in start until existing.length()) {
            updated.put(existing.getJSONObject(index))
        }
        val item = JSONObject()
            .put("at", System.currentTimeMillis())
            .put("event", safeEvent)
        if (success != null) item.put("success", success)
        updated.put(item)
        prefs.edit().putString(KEY_EVENTS, updated.toString()).apply()
    }

    fun recent(context: Context, limit: Int = 30): String {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_EVENTS, "[]") ?: "[]"
        val events = try { JSONArray(raw) } catch (_: Exception) { JSONArray() }
        if (events.length() == 0) return "لا توجد أحداث تشخيصية بعد."
        val start = (events.length() - limit.coerceIn(1, MAX_EVENTS)).coerceAtLeast(0)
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
                append(time).append(" · ").append(item.optString("event")).append(state).append('\n')
            }
            append("\nالسجل محلي ومحدود. لا يحتوي على الكلام المنطوق أو محتوى الشاشة أو الرسائل.")
        }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_EVENTS).apply()
    }
}
