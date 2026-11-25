package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

class KnowledgeNotebookPdfVaultTest {

    @Test
    fun acceptsOriginalPdfDigest() {
        val bytes = "%PDF-1.7 sample".toByteArray()
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

        assertTrue(KnowledgeNotebookPdfVault.matchesSha256(bytes, digest))
    }

    @Test
    fun rejectsChangedPdfBytes() {
        val original = "%PDF-1.7 original".toByteArray()
        val digest = MessageDigest.getInstance("SHA-256").digest(original)
            .joinToString("") { "%02x".format(it) }

        assertFalse(KnowledgeNotebookPdfVault.matchesSha256("%PDF-1.7 altered".toByteArray(), digest))
    }

    @Test
    fun rejectsMalformedDigest() {
        assertFalse(KnowledgeNotebookPdfVault.matchesSha256("%PDF-1.7 sample".toByteArray(), "not-a-sha256"))
    }
}
