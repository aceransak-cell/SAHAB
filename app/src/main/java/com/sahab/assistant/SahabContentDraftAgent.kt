package com.sahab.assistant

/** Source-grounded content-draft adapter over SAHAB's existing RSS, evidence and script components. */
internal class SahabContentDraftAgent : SahabAgent {
    override val id: SahabAgentId = SahabAgentId.CONTENT

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.CONTENT_PRODUCTION

    override fun describe(task: SahabAgentTask): SahabAgentResult =
        if (task.upstreamEvidence.isNotEmpty()) {
            SahabAgentResult(
                id, SahabAgentOutcome.COMPLETED,
                "سيتم إعداد مسودة من ${task.upstreamEvidence.size} أدلة واردة من وكيل البحث، مع الاحتفاظ بروابط المصادر."
            )
        } else if (task.target.isNullOrBlank()) {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "يلزم رابط RSS أو Atom حتى يكون السيناريو مرتبطاً بمصادر."
            )
        } else {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "الخطة: جمع المصادر، إنشاء سجل أدلة، ثم كتابة مسودة مشاهد مرتبطة بالمراجع."
            )
        }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        val brief = if (task.upstreamEvidence.isNotEmpty()) {
            ResearchEvidenceLedger.fromAgentEvidence(task.objective, task.upstreamEvidence)
        } else {
            val feedUrl = task.target?.trim()?.takeIf { it.isNotBlank() }
                ?: return SahabAgentResult(
                    id, SahabAgentOutcome.NEEDS_USER_INPUT,
                    "أرسل رابط RSS أو مرر أدلة موثقة من وكيل البحث لإنشاء مسودة."
                )
            val feed = RssResearchAgent.fetch(feedUrl)
            context.ensureActive()
            ResearchEvidenceLedger.fromRss(task.objective, feed)
        }
        if (!ResearchEvidenceLedger.validate(brief) || brief.sources.isEmpty()) {
            return SahabAgentResult(
                id, SahabAgentOutcome.FAILED,
                "لم تتوفر أدلة صالحة لإنشاء السيناريو."
            )
        }

        val draft = SourceGroundedScriptAgent.draft(brief, maxScenes = 8)
            ?: return SahabAgentResult(
                id, SahabAgentOutcome.FAILED,
                "تعذر إنشاء مسودة مرتبطة بالمصادر."
            )
        context.ensureActive()
        val rendered = SourceGroundedScriptAgent.render(draft).take(MAX_DRAFT_CHARS)
        val evidence = brief.sources.map { source ->
            SahabAgentEvidence(
                sourceId = source.id,
                sourceUri = source.uri,
                observedAtMillis = source.capturedAtMillis,
                description = source.title + if (source.excerpt.isBlank()) "" else " — " + source.excerpt
            )
        }
        return SahabAgentResult(
            agentId = id,
            outcome = SahabAgentOutcome.COMPLETED,
            summary = rendered,
            evidence = evidence,
            nextAction = "راجع المصادر ثم مرر المسودة إلى ContentStoryboardBuilder."
        )
    }

    companion object {
        private const val MAX_DRAFT_CHARS = 8_000
    }
}
