package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KnowledgeNotebookPdfOcrTest {

    @Test
    fun attachesPageTaggedTextWithoutChangingPdfDescriptor() {
        val descriptor = "PDF_LOCAL_ONLY:123e4567-e89b-12d3-a456-426614174000:2048:" + "a".repeat(64)
        val extraction = KnowledgeNotebookPdfOcr.Extraction(
            text = "[صفحة 1 | OCR محلي | ثقة 91%]\nهذا نص الصفحة الأولى",
            totalPages = 4,
            processedPages = 4,
            meanConfidence = 91,
            truncated = false
        )

        val stored = PdfOcrSourceContent.attach(descriptor, extraction)

        assertEquals(descriptor, stored.substringBefore("\n"))
        assertTrue(stored.contains("PDF_OCR_V1"))
        assertTrue(stored.contains("pages=4/4"))
        assertEquals(extraction.text, PdfOcrSourceContent.textFrom(stored))
    }

    @Test
    fun sourceWithoutOcrHasNoExtractedText() {
        assertEquals("", PdfOcrSourceContent.textFrom("PDF_LOCAL_ONLY:id:1:" + "b".repeat(64)))
    }

    @Test
    fun replacingOcrDoesNotDuplicateOldPageText() {
        val descriptor = "PDF_LOCAL_ONLY:id:1:" + "c".repeat(64)
        val first = KnowledgeNotebookPdfOcr.Extraction("old page", 1, 1, 80, false)
        val second = KnowledgeNotebookPdfOcr.Extraction("new page", 1, 1, 90, false)

        val replaced = PdfOcrSourceContent.attach(PdfOcrSourceContent.attach(descriptor, first), second)

        assertEquals(descriptor, replaced.substringBefore("\n"))
        assertEquals("new page", PdfOcrSourceContent.textFrom(replaced))
    }
}
