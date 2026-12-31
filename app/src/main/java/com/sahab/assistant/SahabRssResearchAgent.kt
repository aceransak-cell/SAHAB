package com.sahab.assistant

import android.content.Context
import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Executable RSS/Atom research adapter built on SAHAB's existing bounded reader and evidence ledger. */
internal class SahabRssResearchAgent(
    context: Context? = null
) : SahabAgent {
    private val appContext = context?.applicationContext
    override val id: SahabAgentId = SahabAgentId.RESEARCH

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.WEB_RESEARCH

    override fun describe(task: SahabAgentTask): SahabAgentResult =
        if (task.target.isNullOrBlank() && appContext == null) {
            SahabAgentResult(
                id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "يلزم تزويد رابط RSS/Atom أو إنشاء وكيل البحث بسياق التطبيق لاستخدام مزود البحث المختار."
            )
        } else {
            SahabAgentResult(
                id, SahabAgentOutcome.COMPLETED,
                if (appContext != null && task.target.isNullOrBlank()) {
                    "سيستخدم مزود البحث المحدد في إعدادات SAHAB للبحث على الويب وإرجاع ملخص ومصادر."
                } else {
                    "سيتم جلب موجز RSS/Atom وتحويل مدخلاته إلى أدلة مرتبطة بالمصادر."
                }
            )
        }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        val feedUrl = task.target?.trim()?.takeIf { it.isNotBlank() }
        if (feedUrl != null) {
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
            return SahabAgentResult(
                agentId = id,
                outcome = SahabAgentOutcome.COMPLETED,
                summary = "تم جمع ${evidence.size} مدخلاً من موجز ${feed.title} للموضوع: ${brief.topic}",
                evidence = evidence,
                nextAction = "يمكن تمرير الأدلة إلى كاتب السيناريو المرتبط بالمصادر."
            )
        }

        val contextForSearch = appContext ?: return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT,
            "لا يتوفر سياق التطبيق لتشغيل مزود البحث؛ أرسل رابط RSS أو Atom."
        )
        return searchWeb(contextForSearch, task.objective, context)
    }

    private fun searchWeb(
        app: Context,
        query: String,
        execution: SahabAgentExecutionContext
    ): SahabAgentResult {
        val cleanQuery = query.trim().take(500)
        if (cleanQuery.isBlank()) return SahabAgentResult(
            id, SahabAgentOutcome.NEEDS_USER_INPUT, "أدخل موضوع البحث."
        )
        val latch = CountDownLatch(1)
        val outcome = AtomicReference<GeminiSearchClient.Outcome?>(null)
        val callback: (GeminiSearchClient.Outcome) -> Unit = {
            outcome.set(it)
            latch.countDown()
        }
        when (ResearchProviderPreferences.current(app)) {
            ResearchProvider.GEMINI -> GeminiSearchClient.search(app, cleanQuery, callback)
            ResearchProvider.DEEPSEEK -> DeepSeekSearchClient.search(app, cleanQuery, callback)
        }

        while (!latch.await(250L, TimeUnit.MILLISECONDS)) {
            execution.ensureActive()
        }
        execution.ensureActive()
        return when (val response = outcome.get()) {
            is GeminiSearchClient.Outcome.Failure -> SahabAgentResult(
                id, SahabAgentOutcome.FAILED,
                "تعذر إكمال البحث: ${response.message.take(500)}"
            )
            is GeminiSearchClient.Outcome.Success -> {
                val sources = response.answer.sources
                    .mapNotNull { source ->
                        val uri = safeHttps(source.url) ?: return@mapNotNull null
                        val title = source.title.trim().take(300)
                        if (title.isBlank()) return@mapNotNull null
                        SahabAgentEvidence(
                            sourceId = digest(uri),
                            sourceUri = uri,
                            observedAtMillis = System.currentTimeMillis(),
                            description = title
                        )
                    }
                    .distinctBy { it.sourceUri }
                    .take(12)
                if (sources.isEmpty()) {
                    SahabAgentResult(
                        id, SahabAgentOutcome.FAILED,
                        "أعاد مزود البحث إجابة دون مصادر HTTPS قابلة للتحقق."
                    )
                } else if (response.answer.text.isBlank()) {
                    SahabAgentResult(
                        id, SahabAgentOutcome.FAILED,
                        "أعاد مزود البحث مصادر دون ملخص قابل للاستخدام."
                    )
                } else {
                    SahabAgentResult(
                        agentId = id,
                        outcome = SahabAgentOutcome.COMPLETED,
                        summary = response.answer.text.trim().take(8_000),
                        evidence = sources,
                        nextAction = "راجع المصادر المرتبطة بالنتيجة قبل اعتمادها أو تحويلها إلى محتوى."
                    )
                }
            }
            null -> SahabAgentResult(
                id, SahabAgentOutcome.FAILED,
                "انتهى انتظار مزود البحث دون نتيجة."
            )
        }
    }

    private fun safeHttps(value: String): String? = runCatching {
        val uri = URI(value.trim())
        if (uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null) {
            uri.toString()
        } else null
    }.getOrNull()

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .take(12)
        .joinToString("") { "%02x".format(Locale.ROOT, it) }
}

/** Creates the executable agents currently backed by real SAHAB subsystems. */
internal object SahabAgentRuntimeFactory {
    fun create(context: android.content.Context? = null): SahabAgentRuntimeCore {
        val agents = mutableListOf<SahabAgent>(
            SahabRssResearchAgent(context),
            SahabContentDraftAgent()
        )
        if (context != null) agents += SahabKnowledgeAgent(context.applicationContext)
        if (context != null) agents += SahabDocumentAgent(context.applicationContext)
        if (context != null) agents += SahabVisionAgent(context.applicationContext)
        if (context != null) agents += SahabDeviceAgent(context.applicationContext)
        return SahabAgentRuntimeCore(SahabAgentRegistry(agents))
    }
}
