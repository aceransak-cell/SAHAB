package com.sahab.assistant

import android.content.Context
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Read-only document adapter over the user's encrypted local knowledge notebook.
 * PDF bytes are authenticated by the existing vault and OCR runs on-device.
 * This agent does not upload documents, persist extracted text, or modify notebook records.
 * The notebook ID is supplied in task.target.
 */
internal class SahabDocumentAgent(context: Context) : SahabAgent {
    private val appContext = context.applicationContext
    private val store = KnowledgeNotebookStore(appContext)

    override val id: SahabAgentId = SahabAgentId.DOCUMENTS

    override fun supports(kind: SahabAgentTaskKind): Boolean =
        kind == SahabAgentTaskKind.DOCUMENT_READING

    override fun describe(task: SahabAgentTask): SahabAgentResult =
        if (task.target.isNullOrBlank()) {
            SahabAgentResult(id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "حدد معرف دفتر المعرفة الذي يحتوي على المستند المطلوب.")
        } else {
            SahabAgentResult(id, SahabAgentOutcome.COMPLETED,
                "سيقرأ وكيل المستندات المصادر المحددة في دفتر المعرفة محلياً، ويستخدم OCR على الجهاز لملفات PDF التي لم يُستخرج نصها بعد.")
        }

    override fun execute(
        task: SahabAgentTask,
        context: SahabAgentExecutionContext
    ): SahabAgentResult {
        context.ensureActive()
        val notebookId = task.target?.trim()?.takeIf { it.isNotBlank() }
            ?: return needsNotebook()
        val notebook = store.getNotebook(notebookId)
            ?: return SahabAgentResult(id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "لم يتم العثور على دفتر المعرفة المحدد.")
        val selected = store.listSources(notebookId).filter { it.selected }
        if (selected.isEmpty()) {
            return SahabAgentResult(id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "لا توجد مصادر محددة في دفتر \${notebook.title}.")
        }

        val pdfSources = selected.filter { it.kind == KnowledgeNotebookStore.SOURCE_PDF }
        if (pdfSources.size > MAX_PDF_FILES) {
            return SahabAgentResult(id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "يحتوي الدفتر على \${pdfSources.size} ملفات PDF محددة. حد القراءة في المهمة الواحدة هو $MAX_PDF_FILES؛ أزل تحديد الملفات الزائدة ثم أعد المحاولة.")
        }

        val sections = mutableListOf<String>()
        val evidence = mutableListOf<SahabAgentEvidence>()
        var remaining = MAX_RESULT_CHARS
        for (source in selected) {
            context.ensureActive()
            if (remaining <= 0) break
            val body = if (source.kind == KnowledgeNotebookStore.SOURCE_PDF) {
                readPdfSource(source.content, context)
                    ?: return SahabAgentResult(id, SahabAgentOutcome.FAILED,
                        "تعذر استخراج نص موثوق من ملف PDF «\${source.title}». لم يُرسل الملف إلى أي خدمة خارجية.")
            } else source.content.trim()
            if (body.isBlank()) continue
            val excerpt = body.take(minOf(remaining, MAX_SOURCE_CHARS))
            if (excerpt.isBlank()) continue
            sections += "## \${source.title}\n$excerpt"
            evidence += SahabAgentEvidence(
                sourceId = source.id,
                observedAtMillis = source.createdAtMillis,
                description = "محتوى محلي من دفتر \${notebook.title}: \${source.title}".take(500)
            )
            remaining -= excerpt.length
        }

        context.ensureActive()
        if (sections.isEmpty()) {
            return SahabAgentResult(id, SahabAgentOutcome.NEEDS_USER_INPUT,
                "لم أعثر على نص قابل للقراءة في المصادر المحددة.")
        }
        val summary = buildString {
            append("قراءة محلية من دفتر: ").append(notebook.title).append("\n\n")
            append(sections.joinToString("\n\n"))
            if (remaining <= 0) append("\n\n[تم اقتطاع النتيجة عند حد الإخراج الآمن.]")
        }.take(MAX_RESULT_CHARS)
        return SahabAgentResult(
            agentId = id,
            outcome = SahabAgentOutcome.COMPLETED,
            summary = summary,
            evidence = evidence,
            nextAction = "يمكنك طلب تلخيص أو استخراج نقاط محددة من النص المعروض."
        )
    }

    private fun readPdfSource(
        sourceContent: String,
        context: SahabAgentExecutionContext
    ): String? {
        val cached = PdfOcrSourceContent.textFrom(sourceContent)
        if (cached.isNotBlank()) return cached.take(MAX_SOURCE_CHARS)
        val descriptor = SahabPdfAgentDescriptor.parse(sourceContent) ?: return null
        val latch = CountDownLatch(1)
        val outcome = AtomicReference<KnowledgeNotebookPdfOcr.Outcome?>()
        KnowledgeNotebookPdfOcr.extract(appContext, descriptor.id, descriptor.sha256) {
            outcome.set(it)
            latch.countDown()
        }
        while (true) {
            context.ensureActive()
            if (latch.await(POLL_INTERVAL_MS, TimeUnit.MILLISECONDS)) break
        }
        context.ensureActive()
        val extraction = outcome.get()?.extraction ?: return null
        return buildString {
            append("[PDF OCR محلي: صفحات ").append(extraction.processedPages)
                .append('/').append(extraction.totalPages)
                .append("؛ الثقة ").append(extraction.meanConfidence).append("%]")
            append("\n").append(extraction.text)
            if (extraction.truncated) append("\n[النص مقتطع وفق حدود OCR.]")
        }.take(MAX_SOURCE_CHARS)
    }

    private fun needsNotebook() = SahabAgentResult(
        id, SahabAgentOutcome.NEEDS_USER_INPUT,
        "حدد معرف دفتر المعرفة الذي يحتوي على المستند المطلوب."
    )

    companion object {
        private const val MAX_PDF_FILES = 3
        private const val MAX_SOURCE_CHARS = 12_000
        private const val MAX_RESULT_CHARS = 18_000
        private const val POLL_INTERVAL_MS = 250L
    }
}

/** Strict parser for the first-line local PDF vault descriptor. */
internal object SahabPdfAgentDescriptor {
    data class Parsed(val id: String, val sizeBytes: Long, val sha256: String)

    fun parse(sourceContent: String): Parsed? {
        val parts = sourceContent.substringBefore('\n').trim().split(':')
        if (parts.size != 4 || parts[0] != "PDF_LOCAL_ONLY") return null
        val id = parts[1]
        val size = parts[2].toLongOrNull() ?: return null
        val digest = parts[3]
        if (!id.matches(Regex("[a-f0-9-]{36}"))) return null
        if (size !in 1L..(12L * 1024L * 1024L)) return null
        if (!digest.matches(Regex("[a-fA-F0-9]{64}"))) return null
        return Parsed(id, size, digest.lowercase())
    }
}
