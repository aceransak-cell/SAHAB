package com.sahab.assistant

import android.content.Context
import org.json.JSONObject

data class SkillOutcome(
    val skillId: String,
    val successes: Int,
    val failures: Int,
    val updatedAt: Long
)

/**
 * Persistence adapter for locally observed skill outcomes.
 *
 * Evaluation policy lives in SkillLearningPolicy so storage and decision rules
 * can evolve and be tested independently.
 */
object SkillMemory {
    private const val PREFS = "sahab_skill_memory"
    private const val KEY_DATA = "skill_outcomes"
    private const val MAX_SKILLS = 60

    fun skillId(actions: List<SahabTaskAction>): String =
        actions.joinToString("_") { action ->
            when (action) {
                SahabTaskAction.OpenChatGPT -> "open_chat"
                is SahabTaskAction.TypeText -> "type_text"
                SahabTaskAction.SendMessage -> "send"
                is SahabTaskAction.OpenInstalledApp -> "open_app"
                is SahabTaskAction.ClickScreenElement -> "click_screen"
                is SahabTaskAction.SearchInApp -> "search_app"
                is SahabTaskAction.SearchCurrentApp -> "search_current"
                is SahabTaskAction.OpenUrl -> "open_web"
            }
        }.take(64).ifBlank { "unknown_task" }

    @Synchronized
    fun recordOutcome(context: Context, skillId: String, succeeded: Boolean) {
        if (!skillId.matches(Regex("^[a-z_]{1,64}$"))) return

        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val root = read(prefs.getString(KEY_DATA, "{}"))
        val previous = root.optJSONObject(skillId) ?: JSONObject()
        val now = System.currentTimeMillis()

        val counters = SkillLearningPolicy.nextCounters(
            previous.optLong("successes", 0L),
            previous.optLong("failures", 0L),
            previous.optLong("updatedAt", 0L),
            now,
            succeeded
        )

        root.put(
            skillId,
            JSONObject()
                .put("successes", counters.successes)
                .put("failures", counters.failures)
                .put("updatedAt", now)
        )

        if (root.length() > MAX_SKILLS) {
            val excess = root.length() - MAX_SKILLS
            val oldestKeys = root.keys().asSequence()
                .mapNotNull { key ->
                    root.optJSONObject(key)?.let { key to it.optLong("updatedAt") }
                }
                .sortedBy { it.second }
                .take(excess)
                .map { it.first }
                .toList()
            oldestKeys.forEach(root::remove)
        }

        prefs.edit().putString(KEY_DATA, root.toString()).apply()
    }

    fun outcomes(context: Context): List<SkillOutcome> {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val root = read(prefs.getString(KEY_DATA, "{}"))

        return root.keys().asSequence().mapNotNull { key ->
            val item = root.optJSONObject(key) ?: return@mapNotNull null
            SkillOutcome(
                skillId = key,
                successes = item.optLong("successes")
                    .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                failures = item.optLong("failures")
                    .coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
                updatedAt = item.optLong("updatedAt")
            )
        }.sortedByDescending { it.updatedAt }.toList()
    }

    fun summary(context: Context): String {
        val records = outcomes(context)
        val learnedSummary = if (records.isEmpty()) {
            "لا توجد نتائج مهام مسجلة بعد."
        } else {
            val now = System.currentTimeMillis()
            buildString {
                append("مهارات مرصودة: ").append(records.size).append("\n\n")

                records.take(20).forEach { item ->
                    val fresh = SkillLearningPolicy.isEvidenceFresh(item.updatedAt, now)
                    val confidence = (
                        SkillLearningPolicy.confidence(item.successes, item.failures) * 100
                        ).toInt()
                    val trust = when {
                        !fresh -> "الأدلة قديمة؛ لا تعتمد عليها"
                        SkillLearningPolicy.isReliable(
                            item.successes, item.failures, item.updatedAt, now
                        ) -> "موثوقة بعد تكرار النجاح"
                        else -> "تحتاج إلى ملاحظات إضافية"
                    }

                    append(item.skillId.replace('_', ' '))
                        .append("\nنجاح: ").append(item.successes)
                        .append(" · تعثر: ").append(item.failures)
                        .append(if (fresh) " · مؤشر الثقة: $confidence%" else "")
                        .append("\n").append(trust).append("\n\n")
                }

                append(
                    "إحصاءات محلية فقط؛ لا تحفظ الكلام أو الرسائل أو الشاشة أو الصور أو بيانات الاتصال."
                )
            }
        }

        return learnedSummary + "\n\n" + NavigationKnowledgeStore.summary(context)
    }

    fun clear(context: Context) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_DATA)
            .apply()
    }

    private fun read(raw: String?): JSONObject =
        try {
            JSONObject(raw ?: "{}")
        } catch (_: Exception) {
            JSONObject()
        }
}
