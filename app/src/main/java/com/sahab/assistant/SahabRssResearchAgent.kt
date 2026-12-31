package com.sahab.assistant

/** Executable RSS/Atom research adapter built on SAHAB's existing bounded reader and evidence ledger. */
internal class SahabRssResearchAgent : SahabAgent {
    override val id: SahabAgentId = SahabAgentId.RESEARCH

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.WEB_RESEARCH

    override fun describe(task: SahabAgentTask): SahabAgentResult =
        if (task.target.isNullOrBlank()) {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "يلزم تحديد رابط RSS أو Atom آمن لإجراء البحث."
            )
        } else {
            SahabAgentResult(
                id, SahabAgentOutcome.COMPLETED,
                "سيتم جلب موجز RSS/Atom وتحويل مدخلاته إلى أدلة مرتبطة بالمصادر."
            )
        }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        val feedUrl = task.target?.trim()?.takeIf { it.isNotBlank() }
            ?: return SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "أرسل رابط RSS أو Atom بصيغة HTTPS لبدء البحث."
            )

        val feed = RssResearchAgent.fetch(feedUrl)
        context.ensureActive()
        val brief = ResearchEvidenceLedger.fromRss(task.objective, feed)
        if (!ResearchEvidenceLedger.validate(brief) || brief.sources.isEmpty()) {
            return SahabAgentResult(
                id, SahabAgentOutcome.FAILED,
                "لم يتم العثور على عناصر بحث صالحة ومرتبطة بمصادر."
            )
        }

        val evidence = brief.sources.map { source ->
            SahabAgentEvidence(
                sourceId = source.id,
                sourceUri = source.uri,
                observedAtMillis = source.capturedAtMillis,
                description = buildString {
                    append(source.title)
                    if (source.excerpt.isNotBlank()) append(" — ").append(source.excerpt)
                }.take(1_500)
            )
        }
        context.ensureActive()
        return SahabAgentResult(
            agentId = id,
            outcome = SahabAgentOutcome.COMPLETED,
            summary = "تم جمع ${evidence.size} مدخلاً من موجز ${feed.title} للموضوع: ${brief.topic}",
            evidence = evidence,
            nextAction = "يمكن تمرير الأدلة إلى كاتب السيناريو المرتبط بالمصادر."
        )
    }
}

/** Creates the executable agents currently backed by real SAHAB subsystems. */
internal object SahabAgentRuntimeFactory {
    fun create(context: android.content.Context? = null): SahabAgentRuntimeCore {
        val agents = mutableListOf<SahabAgent>(
            SahabRssResearchAgent(),
            SahabContentDraftAgent()
        )
        if (context != null) agents += SahabKnowledgeAgent(context.applicationContext)
        return SahabAgentRuntimeCore(SahabAgentRegistry(agents))
    }
}
