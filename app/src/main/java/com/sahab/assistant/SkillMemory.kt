package com.sahab.assistant

import android.content.Context
import org.json.JSONObject

data class SkillOutcome(val skillId: String, val successes: Int, val failures: Int, val updatedAt: Long)

object SkillLearningPolicy {
    data class Counters(val successes: Int, val failures: Int)

    private const val MAX_EVIDENCE_AGE_MILLIS = 90L * 24L * 60L * 60L * 1000L

    fun isEvidenceFresh(updatedAt: Long, nowMillis: Long): Boolean =
        updatedAt > 0L && nowMillis >= updatedAt &&
            nowMillis - updatedAt <= MAX_EVIDENCE_AGE_MILLIS

    fun nextCounters(
        successes: Long,
        failures: Long,
        updatedAt: Long,
        nowMillis: Long,
        succeeded: Boolean
    ): Counters {
        val fresh = isEvidenceFresh(updatedAt, nowMillis)
        val safeSuccesses = if (fresh) successes.coerceIn(0L, Int.MAX_VALUE.toLong()) else 0L
        val safeFailures = if (fresh) failures.coerceIn(0L, Int.MAX_VALUE.toLong()) else 0L
        return Counters(
            successes = (safeSuccesses + if (succeeded) 1L else 0L)
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            failures = (safeFailures + if (succeeded) 0L else 1L)
                .coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
        )
    }

    fun confidence(successes: Int, failures: Int): Float {
        val s = successes.coerceAtLeast(0).toDouble()
        val f = failures.coerceAtLeast(0).toDouble()
        return ((s + 1.0) / (s + f + 2.0)).toFloat()
    }
    fun retryBudget(successes: Int, failures: Int): Int {
        val observations = successes.coerceAtLeast(0).toLong() + failures.coerceAtLeast(0).toLong()
        if (observations < 3L) return 2
        return when {
            confidence(successes, failures) >= 0.80f -> 3
            confidence(successes, failures) <= 0.35f -> 1
            else -> 2
        }
    }
    fun isReliable(
        successes: Int,
        failures: Int,
        updatedAt: Long,
        nowMillis: Long
    ): Boolean = isEvidenceFresh(updatedAt, nowMillis) && isReliable(successes, failures)

    fun isReliable(successes: Int, failures: Int): Boolean {
        if (successes < 0 || failures < 0) return false
        val safeSuccesses = successes
        val safeFailures = failures
        val observations = safeSuccesses.toLong() + safeFailures.toLong()
        // A skill is not trusted from a lucky first run. Require five observations
        // and a smoothed success estimate of at least 70%; one failure among five
        // remains acceptable, while 4/2 and weaker histories remain untrusted.
        return observations >= 5L && confidence(safeSuccesses, safeFailures) >= 0.70f
    }
}

object SkillMemory {
    private const val PREFS = "sahab_skill_memory"
    private const val KEY_DATA = "skill_outcomes"
    private const val MAX_SKILLS = 60

    fun skillId(actions: List<SahabTaskAction>): String = actions.joinToString("_") { action ->
        when (action) {
            SahabTaskAction.OpenChatGPT -> "open_chat"
            is SahabTaskAction.TypeText -> "type_text"
            SahabTaskAction.SendMessage -> "send"
            is SahabTaskAction.OpenInstalledApp -> "open_app"
            is SahabTaskAction.SearchInApp -> "search_app"
            is SahabTaskAction.SearchCurrentApp -> "search_current"
            is SahabTaskAction.OpenUrl -> "open_web"
        }
    }.take(64).ifBlank { "unknown_task" }

    @Synchronized
    fun recordOutcome(context: Context, skillId: String, succeeded: Boolean) {
        if (!skillId.matches(Regex("^[a-z_]{1,64}$"))) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val root = read(prefs.getString(KEY_DATA, "{}"))
        val old = root.optJSONObject(skillId) ?: JSONObject()
        val now = System.currentTimeMillis()
        val counters = SkillLearningPolicy.nextCounters(
            old.optLong("successes", 0L),
            old.optLong("failures", 0L),
            old.optLong("updatedAt", 0L),
            now,
            succeeded
        )
        root.put(skillId, JSONObject().put("successes", counters.successes)
            .put("failures", counters.failures).put("updatedAt", now))
        if (root.length() > MAX_SKILLS) {
            val oldest = root.keys().asSequence().mapNotNull { key -> root.optJSONObject(key)?.let { key to it.optLong("updatedAt") } }
                .sortedBy { it.second }.take(root.length() - MAX_SKILLS).map { it.first }.toList()
            oldest.forEach(root::remove)
        }
        prefs.edit().putString(KEY_DATA, root.toString()).apply()
    }

    fun outcomes(context: Context): List<SkillOutcome> {
        val root = read(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_DATA, "{}"))
        return root.keys().asSequence().mapNotNull { key ->
            val item = root.optJSONObject(key) ?: return@mapNotNull null
            SkillOutcome(
                key,
                item.optLong("successes").coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                item.optLong("failures").coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                item.optLong("updatedAt")
            )
        }.sortedByDescending { it.updatedAt }.toList()
    }

    fun summary(context: Context): String {
        val records = outcomes(context)
        if (records.isEmpty()) return "لا توجد نتائج مهام مسجلة بعد."
        return buildString {
            append("مهارات مرصودة: ").append(records.size).append("\n\n")
            records.take(20).forEach { item ->
                val now = System.currentTimeMillis()
                val fresh = SkillLearningPolicy.isEvidenceFresh(item.updatedAt, now)
                val confidence = (SkillLearningPolicy.confidence(item.successes, item.failures) * 100).toInt()
                val trust = when {
                    !fresh -> "الأدلة قديمة؛ لا تعتمد عليها"
                    SkillLearningPolicy.isReliable(item.successes, item.failures, item.updatedAt, now) ->
                        "موثوقة بعد تكرار النجاح"
                    else -> "تحتاج إلى ملاحظات إضافية"
                }
                append(item.skillId.replace('_', ' ')).append("\nنجاح: ").append(item.successes)
                    .append(" · تعثر: ").append(item.failures)
                    .append(if (fresh) " · مؤشر الثقة: $confidence%" else "")
                    .append("\n").append(trust).append("\n\n")
            }
            append(item.skillId.replace('_', ' ')).append("\nنجاح: ").append(item.successes)
                    .append(" · تعثر: ").append(item.failures).append(" · مؤشر الثقة: ").append(confidence).append("%\n\n")
            }
            append("إحصاءات محلية فقط؛ لا تحفظ الكلام أو الرسائل أو الشاشة أو الصور أو بيانات الاتصال.")
        }
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_DATA).apply()
    }
    private fun read(raw: String?): JSONObject = try { JSONObject(raw ?: "{}") } catch (_: Exception) { JSONObject() }
}
