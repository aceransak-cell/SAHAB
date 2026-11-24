package com.sahab.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Stores summaries and source metadata only; article bodies and page snapshots are never persisted.
 */
internal object ArticleSummaryStore {
    private const val PREFS = "sahab_article_summaries"
    private const val HISTORY_KEY = "history"
    private const val MAX_HISTORY = 30

    fun save(context: Context, summary: ArticleSummary) {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val history = readHistory(preferences.getString(HISTORY_KEY, null))
            .filterNot { it == summary.id }
            .toMutableList()
        history.add(0, summary.id)
        val editor = preferences.edit()
            .putString(summaryKey(summary.id), encode(summary).toString())
            .putString(HISTORY_KEY, JSONArray(history.take(MAX_HISTORY)).toString())
        history.drop(MAX_HISTORY).forEach { editor.remove(summaryKey(it)) }
        editor.apply()
    }

    fun get(context: Context, id: String): ArticleSummary? {
        if (id.isBlank()) return null
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(summaryKey(id), null) ?: return null
        return runCatching { decode(JSONObject(raw)) }.getOrNull()
    }

    fun latest(context: Context): ArticleSummary? {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = readHistory(preferences.getString(HISTORY_KEY, null)).firstOrNull()
            ?: return null
        return get(context, id)
    }

    fun history(context: Context): List<ArticleSummary> {
        val preferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return readHistory(preferences.getString(HISTORY_KEY, null)).mapNotNull { get(context, it) }
    }

    private fun encode(summary: ArticleSummary): JSONObject = JSONObject().apply {
        put("id", summary.id)
        put("title", summary.title)
        put("sourceUrl", summary.sourceUrl)
        put("points", JSONArray(summary.points))
        put("conclusion", summary.conclusion)
        put("createdAtMillis", summary.createdAtMillis)
        put("sourceWordCount", summary.sourceWordCount)
        put("readingComplete", summary.readingComplete)
        put("summaryText", summary.summaryText)
    }

    private fun decode(value: JSONObject): ArticleSummary {
        val pointsJson = value.optJSONArray("points") ?: JSONArray()
        val points = (0 until pointsJson.length()).mapNotNull { pointsJson.optString(it).takeIf(String::isNotBlank) }
        return ArticleSummary(
            id = value.getString("id"),
            title = value.optString("title"),
            sourceUrl = value.optString("sourceUrl"),
            points = points,
            conclusion = value.optString("conclusion"),
            createdAtMillis = value.optLong("createdAtMillis"),
            sourceWordCount = value.optInt("sourceWordCount"),
            readingComplete = value.optBoolean("readingComplete"),
            summaryText = value.optString("summaryText")
        )
    }

    private fun readHistory(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
        }.getOrDefault(emptyList())
    }

    private fun summaryKey(id: String) = "summary_$id"
}
