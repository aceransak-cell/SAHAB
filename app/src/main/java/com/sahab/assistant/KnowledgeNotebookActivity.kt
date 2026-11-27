package com.sahab.assistant

import android.app.Activity
import android.app.AlertDialog
import android.app.ProgressDialog
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputFilter
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.nio.charset.StandardCharsets

/** Native, private SAHAB notebooks. Uploading selected sources requires a separate confirmation. */
class KnowledgeNotebookActivity : Activity() {
    private lateinit var store: KnowledgeNotebookStore
    private var notebookId: String? = null
    private var progressDialog: ProgressDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = KnowledgeNotebookStore(this)
        notebookId = intent.getStringExtra(EXTRA_NOTEBOOK_ID)
        render()
    }

    override fun onDestroy() {
        progressDialog?.dismiss()
        store.close()
        super.onDestroy()
    }

    @Deprecated("Uses the platform document picker result contract for API 26 compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val id = notebookId ?: return
        when (requestCode) {
            REQUEST_TEXT_FILE -> importTextFile(id, uri)
            REQUEST_PDF_FILE -> importPdfFile(id, uri)
        }
    }

    private fun render() {
        val id = notebookId
        if (id.isNullOrBlank()) renderNotebookList() else renderNotebookDetail(id)
    }

    private fun renderNotebookList() {
        val root = page()
        SahabGlassUi.addFull(root, SahabGlassUi.hero(this,
            "SAHAB / PRIVATE LIBRARY", "دفاتر المعرفة",
            "مكتبتك الخاصة، منظمة ومحفوظة محلياً."
        ), bottom = 14)
        root.addView(title("مساحات المعرفة"))
        root.addView(paragraph(
            "أنشئ دفاتر خاصة على جهازك، وأضف إليها نصوصاً وملاحظات وملفات TXT وMarkdown وPDF. لا تُرفع المصادر تلقائياً."
        ))
        root.addView(actionButton("إنشاء دفتر جديد") { showCreateNotebookDialog() })
        val notebooks = store.listNotebooks()
        if (notebooks.isEmpty()) {
            root.addView(paragraph("لا توجد دفاتر بعد. أنشئ أول دفتر لتجميع مصادرك."))
        } else {
            notebooks.forEach { notebook ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = SahabGlassUi.glassDrawable(this@KnowledgeNotebookActivity, 20f, false)
                }
                card.addView(title(notebook.title, 18f))
                card.addView(paragraph(
                    "${notebook.sourceCount} مصدر · آخر تحديث ${android.text.format.DateFormat.format("yyyy-MM-dd", notebook.updatedAtMillis)}"
                ))
                card.addView(actionButton("فتح الدفتر") {
                    startActivity(Intent(this, KnowledgeNotebookActivity::class.java)
                        .putExtra(EXTRA_NOTEBOOK_ID, notebook.id))
                })
                root.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(spacer())
            }
        }
        root.addView(actionButton("إغلاق") { finish() })
        setContentView(wrap(root))
    }

    private fun renderNotebookDetail(id: String) {
        val notebook = store.getNotebook(id)
        if (notebook == null) {
            Toast.makeText(this, "هذا الدفتر لم يعد موجوداً.", Toast.LENGTH_LONG).show()
            notebookId = null
            renderNotebookList()
            return
        }
        val root = page()
        SahabGlassUi.addFull(root, SahabGlassUi.hero(this,
            "SAHAB / KNOWLEDGE SPACE", notebook.title,
            "مصادر موثوقة في مساحة محلية تتحكم بها أنت."
        ), bottom = 14)
        root.addView(title("إدارة الدفتر"))
        root.addView(paragraph(
            "المصادر محفوظة محلياً ومشفّرة على الجهاز. عند طرح سؤال، سترى أسماء المصادر المحددة وتوافق قبل إرسال محتواها إلى Gemini."
        ))
        root.addView(actionButton("إضافة نص أو ملاحظة") { showAddTextDialog(id) })
        root.addView(actionButton("استيراد ملف TXT أو Markdown") { chooseTextFile() })
        root.addView(actionButton("استيراد ملف PDF مشفّر") { choosePdfFile() })
        root.addView(paragraph("ملفات PDF تُحفظ مشفّرة محلياً. يمكنك اختيارها مع السؤال وإرسالها إلى Gemini بعد موافقتك الصريحة؛ لا تُرفع تلقائياً ولا تُنشأ نسخة سحابية دائمة."))
        root.addView(actionButton("إضافة ملخص من المقالات المحفوظة") { showSavedArticleSummaries(notebook) })
        root.addView(actionButton("اسأل المصادر المحددة عبر Gemini") { showQuestionDialog(notebook) })
        root.addView(actionButton("إعادة تسمية الدفتر") { showRenameDialog(notebook) })
        root.addView(actionButton("حذف الدفتر ومصادره") { confirmDeleteNotebook(notebook) })
        root.addView(actionButton("العودة إلى الدفاتر") {
            notebookId = null
            renderNotebookList()
        })
        root.addView(title("مصادر الدفتر", 19f))
        val sources = store.listSources(id)
        if (sources.isEmpty()) {
            root.addView(paragraph("أضف نصاً أو ملفاً نصياً ليصبح هذا الدفتر قابلاً للسؤال."))
        } else {
            sources.forEach { source ->
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    background = SahabGlassUi.glassDrawable(this@KnowledgeNotebookActivity, 18f, false)
                }
                val check = CheckBox(this).apply {
                    text = source.title
                    textSize = 14f
                    setTextColor(SahabGlassUi.TEXT)
                    buttonTintList = android.content.res.ColorStateList.valueOf(SahabGlassUi.ACCENT)
                    isChecked = source.selected
                    setOnCheckedChangeListener { _, checked ->
                        store.setSourceSelected(source.id, checked)
                    }
                }
                row.addView(check)
                val sourceKindLabel = when (source.kind) {
                    KnowledgeNotebookStore.SOURCE_FILE -> "ملف نصي"
                    KnowledgeNotebookStore.SOURCE_ARTICLE_SUMMARY -> "ملخص مقال محفوظ"
                    KnowledgeNotebookStore.SOURCE_PDF -> "ملف PDF مشفّر محلياً"
                    else -> "نص / ملاحظة"
                }
                val sourceDetail = if (source.kind == KnowledgeNotebookStore.SOURCE_PDF) {
                    val extracted = PdfOcrSourceContent.textFrom(source.content).isNotBlank()
                    "ملف محفوظ محلياً · ${pdfSizeFromDescriptor(source.content)} بايت" +
                        if (extracted) " · يتوفر نص OCR محلي" else " · لم يُستخرج النص بعد"
                } else {
                    "$sourceKindLabel · ${source.content.length} حرفاً"
                }
                row.addView(paragraph(sourceDetail))
                if (source.kind == KnowledgeNotebookStore.SOURCE_PDF) {
                    row.addView(actionButton("استخراج النص محلياً من صفحات PDF") {
                        extractPdfText(id, source)
                    })
                    row.addView(actionButton("التحقق من سلامة ملف PDF") {
                        val pdfId = pdfIdFromDescriptor(source.content)
                        val expectedHash = pdfSha256FromDescriptor(source.content)
                        val valid = pdfId != null && expectedHash != null &&
                            KnowledgeNotebookPdfVault.verify(this, pdfId, expectedHash)
                        toast(if (valid) "الملف سليم واجتاز فحص التشفير والبصمة." else "تعذر فك الملف أو لم تطابق بصمته النسخة المحفوظة.")
                    })
                }
                row.addView(actionButton("حذف هذا المصدر") {
                    AlertDialog.Builder(this)
                        .setMessage("حذف المصدر «${source.title}» من هذا الدفتر؟")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("حذف") { _, _ ->
                            if (source.kind == KnowledgeNotebookStore.SOURCE_PDF) {
                                pdfIdFromDescriptor(source.content)?.let { KnowledgeNotebookPdfVault.delete(this, it) }
                            }
                            store.deleteSource(source.id)
                            renderNotebookDetail(id)
                        }
                        .show()
                })
                root.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                root.addView(spacer())
            }
        }
        setContentView(wrap(root))
    }

    private fun showCreateNotebookDialog() {
        val input = EditText(this).apply {
            hint = "اسم الدفتر"
            filters = arrayOf(InputFilter.LengthFilter(120))
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("دفتر معرفة جديد")
            .setView(input)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("إنشاء") { _, _ ->
                val notebook = store.createNotebook(input.text?.toString().orEmpty())
                if (notebook == null) {
                    toast("تعذر إنشاء الدفتر؛ تحقق من الاسم أو حد الدفاتر.")
                } else {
                    notebookId = notebook.id
                    renderNotebookDetail(notebook.id)
                }
            }
            .show()
    }

    private fun showRenameDialog(notebook: KnowledgeNotebook) {
        val input = EditText(this).apply {
            setText(notebook.title)
            filters = arrayOf(InputFilter.LengthFilter(120))
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("إعادة تسمية الدفتر")
            .setView(input)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                if (store.renameNotebook(notebook.id, input.text?.toString().orEmpty())) {
                    renderNotebookDetail(notebook.id)
                } else toast("لم أستطع حفظ الاسم.")
            }
            .show()
    }

    private fun confirmDeleteNotebook(notebook: KnowledgeNotebook) {
        AlertDialog.Builder(this)
            .setMessage("سيُحذف دفتر «${notebook.title}» وجميع مصادره المحلية. لا يمكن التراجع.")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حذف الدفتر") { _, _ ->
                store.listSources(notebook.id)
                    .filter { it.kind == KnowledgeNotebookStore.SOURCE_PDF }
                    .forEach { source ->
                        pdfIdFromDescriptor(source.content)?.let { KnowledgeNotebookPdfVault.delete(this, it) }
                    }
                store.deleteNotebook(notebook.id)
                notebookId = null
                renderNotebookList()
            }
            .show()
    }

    private fun showAddTextDialog(id: String) {
        val fields = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(8), dp(18), dp(4))
        }
        val name = EditText(this).apply {
            hint = "عنوان المصدر"
            filters = arrayOf(InputFilter.LengthFilter(120))
            setSingleLine(true)
        }
        val body = EditText(this).apply {
            hint = "الصق النص أو اكتب ملاحظتك هنا"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE or
                InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            minLines = 7
            maxLines = 12
            filters = arrayOf(InputFilter.LengthFilter(KnowledgeNotebookStore.MAX_SOURCE_CHARS))
            gravity = Gravity.TOP or Gravity.RIGHT
        }
        fields.addView(name)
        fields.addView(body)
        AlertDialog.Builder(this)
            .setTitle("إضافة مصدر محلي")
            .setView(fields)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ على الجهاز") { _, _ ->
                val saved = store.addTextSource(
                    id,
                    name.text?.toString().orEmpty().ifBlank { "ملاحظة جديدة" },
                    body.text?.toString().orEmpty()
                )
                if (saved == null) {
                    toast("تعذر حفظ المصدر. تحقق من النص وحدود الدفتر.")
                } else renderNotebookDetail(id)
            }
            .show()
    }

    private fun chooseTextFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "text/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("text/plain", "text/markdown", "text/x-markdown"))
        }
        startActivityForResult(intent, REQUEST_TEXT_FILE)
    }

    private fun choosePdfFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/pdf"
        }
        startActivityForResult(intent, REQUEST_PDF_FILE)
    }

    private fun importPdfFile(id: String, uri: Uri) {
        val displayName = queryDisplayName(uri) ?: "document.pdf"
        if (!displayName.lowercase().endsWith(".pdf") &&
            contentResolver.getType(uri)?.lowercase() != "application/pdf"
        ) {
            toast("الملف المحدد ليس PDF.")
            return
        }
        val saved = KnowledgeNotebookPdfVault.import(this, uri, displayName)
        if (saved == null) {
            toast("تعذر استيراد PDF. تحقق من سلامة الملف وأن حجمه لا يتجاوز 12 MB.")
            return
        }
        val descriptor = "PDF_LOCAL_ONLY:${saved.id}:${saved.sizeBytes}:${saved.sha256}"
        val source = store.addTextSource(id, saved.displayName, descriptor, KnowledgeNotebookStore.SOURCE_PDF)
        if (source == null) {
            KnowledgeNotebookPdfVault.delete(this, saved.id)
            toast("لم يُحفظ PDF؛ تحقق من حدود الدفتر.")
        } else {
            toast("حُفظ ملف PDF مشفّراً على الجهاز. لم يُرسل إلى Google.")
            renderNotebookDetail(id)
        }
    }

    private fun pdfDescriptorLine(value: String): String = value.substringBefore("\n")

    private fun pdfIdFromDescriptor(value: String): String? =
        pdfDescriptorLine(value).takeIf { it.startsWith("PDF_LOCAL_ONLY:") }?.split(":")?.getOrNull(1)
            ?.takeIf { it.matches(Regex("[a-f0-9-]{36}")) }

    private fun pdfSha256FromDescriptor(value: String): String? =
        pdfDescriptorLine(value).takeIf { it.startsWith("PDF_LOCAL_ONLY:") }?.split(":")?.getOrNull(3)
            ?.takeIf { it.matches(Regex("[a-fA-F0-9]{64}")) }

    private fun pdfSizeFromDescriptor(value: String): String =
        pdfDescriptorLine(value).takeIf { it.startsWith("PDF_LOCAL_ONLY:") }?.split(":")?.getOrNull(2) ?: "غير معروف"

    private fun extractPdfText(notebookId: String, source: KnowledgeSource) {
        val pdfId = pdfIdFromDescriptor(source.content)
        val digest = pdfSha256FromDescriptor(source.content)
        if (pdfId == null || digest == null) {
            toast("بيانات PDF غير مكتملة. أعد استيراد الملف.")
            return
        }
        AlertDialog.Builder(this)
            .setTitle("استخراج PDF على الجهاز")
            .setMessage(
                "سيُعرض المستند صفحةً صفحة ويُستخرج النص باستخدام OCR عربي وإنجليزي على الهاتف. " +
                    "قد يحتاج التطبيق إلى تنزيل نماذج OCR عند أول استخدام. لن يُرسل ملف PDF أو النص المستخرج إلى Google بهذه العملية. " +
                    "قد يُستخدم ملف مؤقت داخل مساحة التطبيق الخاصة ثم يُحذف بعد انتهاء التحليل."
            )
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("بدء الاستخراج") { _, _ ->
                runPdfTextExtraction(notebookId, source, pdfId, digest)
            }
            .show()
    }

    private fun runPdfTextExtraction(
        notebookId: String,
        source: KnowledgeSource,
        pdfId: String,
        digest: String
    ) {
        progressDialog = ProgressDialog(this).apply {
            setMessage("يُعرض PDF صفحةً صفحة ويُستخرج النص محلياً بالعربية والإنجليزية...")
            setCancelable(false)
            show()
        }
        KnowledgeNotebookPdfOcr.extract(this, pdfId, digest) { outcome ->
            progressDialog?.dismiss()
            progressDialog = null
            if (isFinishing || isDestroyed) return@extract
            val extraction = outcome.extraction
            if (extraction == null) {
                toast(outcome.error ?: "تعذر استخراج النص من PDF.")
                return@extract
            }
            val latest = store.listSources(notebookId).firstOrNull { it.id == source.id }
            if (latest == null || pdfIdFromDescriptor(latest.content) != pdfId ||
                pdfSha256FromDescriptor(latest.content) != digest
            ) {
                toast("تغير مصدر PDF أو حُذف أثناء التحليل؛ لم تُحفظ نتيجة OCR.")
                return@extract
            }
            val updatedContent = PdfOcrSourceContent.attach(latest.content, extraction)
            if (!store.updateSourceContent(source.id, updatedContent)) {
                toast("اكتمل OCR لكن تعذر حفظ النص بسبب حدود مساحة الدفتر.")
                return@extract
            }
            val pageStatus = if (extraction.truncated) "؛ وصلنا إلى حد المعالجة" else ""
            toast("استُخرج النص محلياً من ${extraction.processedPages} صفحة من أصل ${extraction.totalPages}$pageStatus. لم يُرسل النص إلى Google.")
            renderNotebookDetail(notebookId)
        }
    }

    private fun importTextFile(id: String, uri: Uri) {
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_IMPORT_BYTES) throw IllegalArgumentException("file too large")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } ?: throw IllegalStateException("empty stream")
        }.getOrElse {
            toast("تعذر قراءة الملف أو تجاوز حجمه الحد المسموح.")
            return
        }
        val text = String(bytes, StandardCharsets.UTF_8).trim()
        if (text.isBlank()) {
            toast("الملف فارغ أو لا يحتوي نص UTF-8 صالحاً.")
            return
        }
        val displayName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "مستند نصي"
        val mimeType = contentResolver.getType(uri)?.lowercase().orEmpty()
        val supportedName = displayName.lowercase().endsWith(".txt") ||
            displayName.lowercase().endsWith(".md") ||
            displayName.lowercase().endsWith(".markdown")
        val supportedMime = mimeType == "text/plain" ||
            mimeType == "text/markdown" ||
            mimeType == "text/x-markdown"
        if (!supportedName && !supportedMime) {
            toast("يدعم الاستيراد حالياً ملفات TXT وMarkdown فقط.")
            return
        }
        val saved = store.addTextSource(id, displayName, text, KnowledgeNotebookStore.SOURCE_FILE)
        if (saved == null) {
            toast("لم يُحفظ الملف؛ قد يتجاوز حدود المصدر أو مساحة الدفتر.")
        } else {
            toast("حُفظ الملف محلياً داخل الدفتر.")
            renderNotebookDetail(id)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor?.moveToFirst() == true) cursor.getString(0) else null
        } catch (_: Exception) {
            null
        } finally {
            cursor?.close()
        }
    }

    private fun showSavedArticleSummaries(notebook: KnowledgeNotebook) {
        val summaries = ArticleSummaryStore.history(this)
        if (summaries.isEmpty()) {
            toast("لا توجد ملخصات مقالات محفوظة لإضافتها.")
            return
        }
        val labels = summaries.map { summary ->
            "${summary.title} — ${android.text.format.DateFormat.format("yyyy-MM-dd", summary.createdAtMillis)}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("اختر ملخصاً محفوظاً")
            .setItems(labels) { _, which ->
                val summary = summaries.getOrNull(which) ?: return@setItems
                val sourceText = buildString {
                    append("ملخص مقال محفوظ داخل سحاب. هذا ليس النص الأصلي للمقالة.\n\n")
                    append(summary.summaryText.ifBlank {
                        (summary.points + summary.conclusion).joinToString("\n")
                    })
                    append("\n\nرابط المقالة الأصلية: ")
                    append(summary.sourceUrl)
                }
                val saved = store.addTextSource(
                    notebook.id,
                    "ملخص: ${summary.title}",
                    sourceText,
                    KnowledgeNotebookStore.SOURCE_ARTICLE_SUMMARY
                )
                if (saved == null) toast("تعذر إضافة الملخص؛ تحقق من حدود مساحة الدفتر.")
                else renderNotebookDetail(notebook.id)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showQuestionDialog(notebook: KnowledgeNotebook) {
        val allSelected = store.listSources(notebook.id).filter { it.selected }
        val selectedPdfs = allSelected.filter { it.kind == KnowledgeNotebookStore.SOURCE_PDF }
        if (allSelected.isEmpty()) {
            toast("حدد مصدراً واحداً على الأقل أولاً.")
            return
        }
        if (selectedPdfs.size > 3) {
            toast("يمكن تحليل ثلاثة ملفات PDF كحد أقصى في السؤال الواحد.")
            return
        }
        // Relevance is evaluated against the actual question after it is entered.
        val questionInput = EditText(this).apply {
            hint = "ما السؤال الذي تريد الإجابة عنه من هذه المصادر؟"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 3
            maxLines = 5
            filters = arrayOf(InputFilter.LengthFilter(1_000))
            gravity = Gravity.TOP or Gravity.RIGHT
        }
        AlertDialog.Builder(this)
            .setTitle("اسأل دفتر «${notebook.title}»")
            .setView(questionInput)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("متابعة") { _, _ ->
                val question = questionInput.text?.toString().orEmpty()
                if (question.isBlank()) toast("اكتب سؤالاً أولاً.")
                else confirmSendToGemini(notebook, question, allSelected)
            }
            .show()
    }

    private fun confirmSendToGemini(
        notebook: KnowledgeNotebook,
        question: String,
        selected: List<KnowledgeSource>
    ) {
        val sourceNames = selected.joinToString("\n") { source ->
            val kind = if (source.kind == KnowledgeNotebookStore.SOURCE_PDF) {
                "PDF · ${pdfSizeFromDescriptor(source.content)} بايت"
            } else "نص"
            "• ${source.title} ($kind)"
        }
        AlertDialog.Builder(this)
            .setTitle("تأكيد إرسال المصادر إلى Gemini")
            .setMessage(
                "سيُرسل نص المصادر المحددة وملفات PDF نفسها إلى Google Gemini لتحليل النصوص والصور والجداول والصفحات الممسوحة ضوئياً. " +
                    "الملفات تُرسل ضمن هذا الطلب فقط ولا تُحفظ كدفتر سحابي. لن تُرسل المصادر غير المحددة. " +
                    "لا تتابع إذا كانت تحتوي على معلومات لا تريد مشاركتها.\n\n" +
                    sourceNames
            )
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("إرسال السؤال") { _, _ ->
                askGemini(notebook, question, selected)
            }
            .show()
    }

    private fun askGemini(
        notebook: KnowledgeNotebook,
        question: String,
        selected: List<KnowledgeSource>
    ) {
        val selectedText = selected.filter { it.kind != KnowledgeNotebookStore.SOURCE_PDF }
        val selectedPdfSources = selected.filter { it.kind == KnowledgeNotebookStore.SOURCE_PDF }
        val pdfInputs = mutableListOf<NotebookPdfPromptSource>()
        var totalPdfBytes = 0L
        for (source in selectedPdfSources) {
            val pdfId = pdfIdFromDescriptor(source.content)
            val expectedHash = pdfSha256FromDescriptor(source.content)
            val bytes = if (pdfId != null && expectedHash != null) {
                KnowledgeNotebookPdfVault.readVerified(this, pdfId, expectedHash)
            } else null
            if (bytes == null) {
                toast("تعذر التحقق من سلامة PDF «${source.title}» أو أن بصمته لا تطابق النسخة المستوردة. أعد استيراده إذا لزم.")
                return
            }
            totalPdfBytes += bytes.size
            if (totalPdfBytes > 12L * 1024 * 1024) {
                toast("إجمالي ملفات PDF المحددة يتجاوز 12 MiB. أزل بعض الملفات ثم أعد السؤال.")
                return
            }
            pdfInputs += NotebookPdfPromptSource(source.title, bytes)
        }
        progressDialog = ProgressDialog(this).apply {
            setMessage("يفحص Gemini النصوص وملفات PDF المحددة...")
            setCancelable(true)
            setOnCancelListener { GeminiSearchClient.cancelPendingSearches() }
            show()
        }
        val extractedPdfText = selectedPdfSources.mapNotNull { source ->
            PdfOcrSourceContent.textFrom(source.content)
                .takeIf { it.isNotBlank() }
                ?.let { NotebookPromptSource("${source.title} — نص OCR محلي مع علامات الصفحات", it) }
        }
        val textInputs = selectedText.map { NotebookPromptSource(it.title, it.content) } + extractedPdfText
        val callback: (GeminiSearchClient.Outcome) -> Unit = callback@{ outcome ->
            progressDialog?.dismiss()
            progressDialog = null
            if (isFinishing || isDestroyed) return@callback
            when (outcome) {
                is GeminiSearchClient.Outcome.Failure -> toast(outcome.message)
                is GeminiSearchClient.Outcome.Success -> {
                    val answer = outcome.answer.text
                    val refs = buildString {
                        if (textInputs.isNotEmpty()) {
                            append("مصادر النصوص ومقاطع OCR (ترقيمها يطابق فهرس الأدلة):\n")
                            append(textInputs.mapIndexed { index, source ->
                                "[${index + 1}] ${source.title}"
                            }.joinToString("\n"))
                        }
                        if (selectedPdfSources.isNotEmpty()) {
                            if (isNotEmpty()) append("\n\n")
                            append("ملفات PDF المرفقة مباشرة إلى Gemini:\n")
                            append(selectedPdfSources.joinToString("\n") { "• ${it.title}" })
                        }
                    }
                    AlertDialog.Builder(this)
                        .setTitle("إجابة دفتر المعرفة")
                        .setMessage(
                            "$answer\n\nالمصادر المرسلة:\n$refs" +
                                "\n\nتنبيه: أرقام المصادر وأرقام الصفحات التي يذكرها النموذج ليست اقتباسات حرفية تم التحقق منها آلياً؛ راجع المستند الأصلي قبل الاعتماد عليها."
                        )
                        .setNegativeButton("إغلاق", null)
                        .setPositiveButton("حفظ الإجابة كملحوظة") { _, _ ->
                            val note = buildString {
                                append("السؤال: ").append(question)
                                append("\n\nالإجابة:\n").append(answer)
                                append("\n\nالمصادر المرسلة:\n").append(refs)
                                append("\n\nتنبيه: هذه إجابة مولدة وليست اقتباساً حرفياً موثقاً.")
                            }
                            val saved = store.addTextSource(
                                notebook.id,
                                "إجابة: ${question.take(70)}",
                                note
                            )
                            if (saved == null) toast("تعذر حفظ الإجابة؛ تحقق من حدود الدفتر.")
                            else renderNotebookDetail(notebook.id)
                        }
                        .show()
                }
            }
        }
        if (pdfInputs.isNotEmpty()) {
            GeminiSearchClient.answerNotebookQuestionWithPdfs(
                this, notebook.title, question, textInputs, pdfInputs, callback
            )
        } else {
            GeminiSearchClient.answerNotebookQuestion(
                this, notebook.title, question, textInputs, callback
            )
        }
    }

    private fun page() = SahabGlassUi.screen(this)

    private fun wrap(content: LinearLayout) = SahabGlassUi.scrollRoot(this, content)

    private fun title(value: String, size: Float = 24f) =
        SahabGlassUi.label(this, value, size, true, SahabGlassUi.TEXT).apply {
            setPadding(0, dp(8), 0, dp(8))
        }

    private fun paragraph(value: String) =
        SahabGlassUi.body(this, value).apply {
            setPadding(0, dp(6), 0, dp(8))
        }

    private fun actionButton(value: String, action: () -> Unit) =
        SahabGlassUi.action(this, value, false, action)

    private fun spacer() = SahabGlassUi.space(this, 10f)

    private fun toast(message: String) =
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_NOTEBOOK_ID = "com.sahab.assistant.extra.NOTEBOOK_ID"
        private const val REQUEST_TEXT_FILE = 9201
        private const val REQUEST_PDF_FILE = 9202
        private const val MAX_IMPORT_BYTES = 120_000
    }
}
