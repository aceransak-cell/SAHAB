package com.sahab.assistant

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Bounded, on-device PDF page rendering and Arabic/English OCR.
 *
 * A short-lived plaintext copy is created only in the app-private cache because
 * PdfRenderer requires a seekable file descriptor. It is deleted in finally.
 */
internal object KnowledgeNotebookPdfOcr {
    data class Extraction(
        val text: String,
        val totalPages: Int,
        val processedPages: Int,
        val meanConfidence: Int,
        val truncated: Boolean
    )

    data class Outcome(val extraction: Extraction? = null, val error: String? = null)

    private const val MAX_PAGES = 20
    private const val MAX_RENDER_DIMENSION = 1_800
    private const val MAX_EXTRACTED_CHARS = 26_000
    private const val PAGE_TIMEOUT_SECONDS = 90L
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun extract(
        context: Context,
        pdfId: String,
        expectedSha256: String,
        callback: (Outcome) -> Unit
    ) {
        val app = context.applicationContext
        executor.execute {
            val outcome = runCatching { extractBlocking(app, pdfId, expectedSha256) }
                .fold(
                    onSuccess = { Outcome(extraction = it) },
                    onFailure = { Outcome(error = it.message ?: "تعذر تحليل ملف PDF") }
                )
            mainHandler.post { callback(outcome) }
        }
    }

    private fun extractBlocking(
        context: Context,
        pdfId: String,
        expectedSha256: String
    ): Extraction {
        val pdfBytes = KnowledgeNotebookPdfVault.readVerified(context, pdfId, expectedSha256)
            ?: error("تعذر التحقق من سلامة PDF قبل التحليل المحلي")
        val temporaryPdf = try {
            File.createTempFile("sahab_pdf_ocr_", ".pdf", context.cacheDir)
        } catch (error: Exception) {
            pdfBytes.fill(0)
            throw error
        }
        try {
            temporaryPdf.outputStream().use { it.write(pdfBytes) }
            pdfBytes.fill(0)

            val pageTexts = mutableListOf<String>()
            val confidences = mutableListOf<Int>()
            var processed = 0
            var truncated = false

            ParcelFileDescriptor.open(temporaryPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val totalPages = renderer.pageCount
                    require(totalPages > 0) { "ملف PDF لا يحتوي صفحات قابلة للعرض" }
                    val pageLimit = minOf(totalPages, MAX_PAGES)
                    truncated = totalPages > pageLimit

                    for (pageIndex in 0 until pageLimit) {
                        val page = renderer.openPage(pageIndex)
                        val bitmap: Bitmap
                        try {
                            val scale = minOf(
                                1f,
                                MAX_RENDER_DIMENSION.toFloat() /
                                    maxOf(page.width, page.height).coerceAtLeast(1)
                            )
                            val width = (page.width * scale).toInt().coerceAtLeast(1)
                            val height = (page.height * scale).toInt().coerceAtLeast(1)
                            bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                            page.render(bitmap, Rect(0, 0, width, height), null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        } finally {
                            page.close()
                        }

                        val latch = CountDownLatch(1)
                        var ocrResult: OcrResult? = null
                        ArabicOcrEngine.recognizeDetailed(context, bitmap) { result ->
                            ocrResult = result
                            latch.countDown()
                        }
                        if (!latch.await(PAGE_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                            error("انتهت مهلة OCR عند الصفحة ${pageIndex + 1}")
                        }
                        val result = ocrResult ?: error("لم تُرجع OCR نتيجة للصفحة ${pageIndex + 1}")
                        if (result.failureMessage != null) {
                            error("فشل OCR في الصفحة ${pageIndex + 1}: ${result.failureMessage}")
                        }
                        confidences += result.meanConfidence
                        processed++
                        val pageText = result.text.trim()
                        if (pageText.isNotBlank()) {
                            val pageLabel = "[صفحة ${pageIndex + 1} | OCR محلي | ثقة ${result.meanConfidence}%]"
                            val remaining = MAX_EXTRACTED_CHARS - pageTexts.sumOf { it.length } - pageLabel.length - 1
                            if (remaining <= 0) {
                                truncated = true
                                break
                            }
                            pageTexts += pageLabel + "\n" + pageText.take(remaining)
                            if (pageText.length > remaining) {
                                truncated = true
                                break
                            }
                        }
                    }
                    if (pageTexts.isEmpty()) error("لم يتمكن OCR من استخراج نص واضح من الصفحات المعالجة")
                    val text = pageTexts.joinToString("\n\n").take(MAX_EXTRACTED_CHARS)
                    return Extraction(
                        text = text,
                        totalPages = totalPages,
                        processedPages = processed,
                        meanConfidence = if (confidences.isEmpty()) 0 else confidences.average().toInt().coerceIn(0, 100),
                        truncated = truncated
                    )
                }
            }
        } finally {
            pdfBytes.fill(0)
            temporaryPdf.delete()
        }
    }
}

internal object PdfOcrSourceContent {
    private const val MARKER = "\nPDF_OCR_V1\n"

    fun textFrom(sourceContent: String): String =
        sourceContent.substringAfter(MARKER, "")
            .substringAfter('\n', "")
            .trim()
            .takeIf { it.isNotBlank() }
            .orEmpty()

    fun attach(sourceContent: String, extraction: KnowledgeNotebookPdfOcr.Extraction): String {
        val descriptor = sourceContent.substringBefore(MARKER).trimEnd()
        val metadata = "pages=${extraction.processedPages}/${extraction.totalPages}; " +
            "mean_confidence=${extraction.meanConfidence}; truncated=${extraction.truncated}"
        return descriptor + MARKER + metadata + "\n" + extraction.text
    }
}
