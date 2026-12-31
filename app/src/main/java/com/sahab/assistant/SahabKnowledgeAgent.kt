package com.sahab.assistant

import android.content.Context
import java.util.Locale

/** Local-only keyword retrieval adapter over the encrypted notebook store. */
internal class SahabKnowledgeAgent(context: Context) : SahabAgent {
    private val store = KnowledgeNotebookStore(context.applicationContext)

    override val id: SahabAgentId = SahabAgentId.KNOWLEDGE

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.KNOWLEDGE_RETRIEVAL

    override fun describe(task: SahabAgentTask): SahabAgentResult =
        if (task.upstreamEvidence.isNotEmpty() && task.target.isNullOrBlank()) {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "حدد دفتر المعرفة المستهدف قبل حفظ أدلة البحث."
            )
        } else if (task.upstreamEvidence.isNotEmpty()) {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "سيتم عرض أدلة البحث للتحقق ثم حفظها محلياً بعد موافقتك الصريحة."
            )
        } else if (task.target.isNullOrBlank()) {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "حدد دفتر المعرفة الذي تريد البحث داخله."
            )
        } else {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "سيتم البحث محلياً داخل مصادر الدفتر المحدد دون إرسال محتوياته إلى الشبكة."
            )
        }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        val notebookId = task.target?.trim()?.takeIf { it.isNotBlank() }
            ?: return SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "حدد معرف دفتر المعرفة المطلوب."
            )
        if (task.upstreamEvidence.isNotEmpty()) {
            val notebook = store.getNotebook(notebookId)
                ?: return SahabAgentResult(id, SahabAgentOutcome.NEEDS_USER_INPUT, "لم يتم العثور على دفتر المعرفة المحدد.")
            val saved = task.upstreamEvidence.asSequence()
                .filter { it.sourceUri?.startsWith("https://", ignoreCase = true) == true }
                .take(MAX_INGEST_ITEMS)
                .mapNotNull { item ->
                    val title = item.description.trim().take(120).ifBlank { "مصدر بحث" }
                    val body = buildString {
                        append(item.description.trim().take(MAX_INGEST_CHARS))
                        item.sourceUri?.let { appendLine().append("المصدر: ").append(it) }
                    }.take(MAX_INGEST_CHARS)
                    store.addTextSource(notebook.id, title, body, kind = "agent_research_evidence")
                }
                .toList()
            context.ensureActive()
            return SahabAgentResult(
                agentId = id,
                outcome = if (saved.isEmpty()) SahabAgentOutcome.FAILED else SahabAgentOutcome.COMPLETED,
                summary = "حُفظت ${saved.size} من أدلة البحث داخل دفتر المعرفة ${notebook.title}.",
                evidence = saved.map { source ->
                    SahabAgentEvidence(source.id, observedAtMillis = source.createdAtMillis,
                        description = source.title)
                },
                nextAction = "راجع المصادر المحفوظة داخل دفتر المعرفة."
            )
        }
        val notebook = store.getNotebook(notebookId)
            ?: return SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "لم يتم العثور على دفتر المعرفة المحدد."
            )

        val terms = task.objective.lowercase(Locale.ROOT)
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 }
            .distinct()
            .take(20)
        if (terms.isEmpty()) return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "أدخل كلمات بحث واضحة لاسترجاع المعرفة."
        )

        val ranked = store.listSources(notebookId)
            .asSequence()
            .filter { it.selected }
            .map { source ->
                val normalizedTitle = source.title.lowercase(Locale.ROOT)
                val normalizedContent = source.content.lowercase(Locale.ROOT)
                val score = terms.sumOf { term ->
                    (if (normalizedTitle.contains(term)) 3 else 0) +
                        countOccurrences(normalizedContent, term, MAX_OCCURRENCES_PER_TERM)
                }
                source to score
            }
            .filter { it.second > 0 }
            .sortedWith(compareByDescending<Pair<KnowledgeSource, Int>> { it.second }
                .thenByDescending { it.first.createdAtMillis })
            .take(MAX_RESULTS)
            .toList()

        context.ensureActive()
        if (ranked.isEmpty()) return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "لم يتم العثور على تطابق داخل المصادر المحددة في دفتر ${notebook.title}."
        )

        val evidence = ranked.map { (source, _) ->
            SahabAgentEvidence(
                sourceId = source.id,
                observedAtMillis = source.createdAtMillis,
                description = (source.title + " — " + source.content).take(MAX_EXCERPT_CHARS)
            )
        }
        return SahabAgentResult(
            agentId = id,
            outcome = SahabAgentOutcome.COMPLETED,
            summary = "تم العثور على ${evidence.size} مصادر مطابقة داخل دفتر ${notebook.title}.",
            evidence = evidence,
            nextAction = "يمكن تلخيص الأدلة محلياً أو طلب موافقة المستخدم قبل إرسال أي محتوى إلى مزود خارجي."
        )
    }

    private fun countOccurrences(value: String, term: String, limit: Int): Int {
        var count = 0
        var offset = 0
        while (count < limit) {
            val found = value.indexOf(term, offset)
            if (found < 0) break
            count++
            offset = found + term.length
        }
        return count
    }

    companion object {
        private const val MAX_INGEST_ITEMS = 20
        private const val MAX_INGEST_CHARS = 1_500
        private const val MAX_RESULTS = 5
        private const val MAX_EXCERPT_CHARS = 700
        private const val MAX_OCCURRENCES_PER_TERM = 5
    }
}
