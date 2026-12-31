package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test

class SahabDocumentAgentTest {
    private val validId = "123e4567-e89b-12d3-a456-426614174000"
    private val validHash = "a".repeat(64)

    @Test fun parsesValidLocalPdfDescriptor() {
        val parsed = SahabPdfAgentDescriptor.parse(
            "PDF_LOCAL_ONLY:$validId:4096:$validHash\nPDF_OCR_V1\ncached text"
        )
        assertNotNull(parsed)
        assertEquals(validId, parsed?.id)
        assertEquals(4096L, parsed?.sizeBytes)
        assertEquals(validHash, parsed?.sha256)
    }

    @Test fun rejectsUnknownDescriptorAndMalformedFields() {
        assertNull(SahabPdfAgentDescriptor.parse("REMOTE_PDF:$validId:4096:$validHash"))
        assertNull(SahabPdfAgentDescriptor.parse("PDF_LOCAL_ONLY:$validId:not-a-size:$validHash"))
        assertNull(SahabPdfAgentDescriptor.parse("PDF_LOCAL_ONLY:../../escape:4096:$validHash"))
        assertNull(SahabPdfAgentDescriptor.parse("PDF_LOCAL_ONLY:$validId:4096:short"))
    }

    @Test fun rejectsEmptyAndOversizedPdfDescriptors() {
        assertNull(SahabPdfAgentDescriptor.parse("PDF_LOCAL_ONLY:$validId:0:$validHash"))
        assertNull(SahabPdfAgentDescriptor.parse("PDF_LOCAL_ONLY:$validId:12582913:$validHash"))
    }

    @Test fun parserUsesOnlyTheDescriptorFirstLine() {
        val parsed = SahabPdfAgentDescriptor.parse(
            "PDF_LOCAL_ONLY:$validId:4096:$validHash\nattacker-controlled:extra"
        )
        assertNotNull(parsed)
        assertEquals(validId, parsed?.id)
    }
}
