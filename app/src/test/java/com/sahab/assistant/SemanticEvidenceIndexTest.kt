package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SemanticEvidenceIndexTest {
    private fun index(maxEntries: Int = 16) = SemanticEvidenceIndex(3, maxEntries)

    @Test fun cosineSimilarityIsBoundedAndSymmetric() {
        val a = floatArrayOf(1f, 0f, 0f)
        val b = floatArrayOf(0f, 1f, 0f)
        assertEquals(0f, SahabEmbeddingSimilarity.cosine(a, b), 1e-6f)
        assertEquals(1f, SahabEmbeddingSimilarity.cosine(a, a), 1e-6f)
        assertEquals(-1f, SahabEmbeddingSimilarity.cosine(a, floatArrayOf(-1f, 0f, 0f)), 1e-6f)
        assertEquals(
            SahabEmbeddingSimilarity.cosine(a, floatArrayOf(2f, 1f, 0f)),
            SahabEmbeddingSimilarity.cosine(floatArrayOf(2f, 1f, 0f), a),
            1e-6f
        )
    }

    @Test fun zeroVectorScoresZeroInsteadOfFailing() {
        val zero = floatArrayOf(0f, 0f, 0f)
        assertEquals(0f, SahabEmbeddingSimilarity.cosine(floatArrayOf(1f, 0f, 0f), zero), 1e-6f)
    }

    @Test fun mismatchedEmbeddingLengthsAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            SahabEmbeddingSimilarity.cosine(floatArrayOf(1f, 0f), floatArrayOf(1f, 0f, 0f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            index().put("doc", floatArrayOf(1f, 0f))
        }
        assertThrows(IllegalArgumentException::class.java) {
            index().query(floatArrayOf(1f, 0f))
        }
    }

    @Test fun resultsAreOrderedByDescendingSimilarity() {
        val subject = index()
        subject.put("near", floatArrayOf(1f, 0.1f, 0f))
        subject.put("far", floatArrayOf(0f, 1f, 0f))
        subject.put("middle", floatArrayOf(1f, 1f, 0f))
        val hits = subject.query(floatArrayOf(1f, 0f, 0f), limit = 3)
        assertEquals(listOf("near", "middle"), hits.map { it.documentId })
        assertTrue(hits[0].similarity > hits[1].similarity)
    }

    @Test fun unrelatedPassagesAreExcludedByTheSimilarityFloor() {
        val subject = index()
        subject.put("orthogonal", floatArrayOf(0f, 1f, 0f))
        subject.put("aligned", floatArrayOf(1f, 0f, 0f))
        val hits = subject.query(floatArrayOf(1f, 0f, 0f))
        assertEquals(listOf("aligned"), hits.map { it.documentId })
    }

    @Test fun equalScoresAreOrderedDeterministically() {
        val subject = index()
        subject.put("b", floatArrayOf(1f, 0f, 0f))
        subject.put("a", floatArrayOf(1f, 0f, 0f))
        subject.put("c", floatArrayOf(0f, 1f, 0f))
        val hits = subject.query(floatArrayOf(1f, 0f, 0f), limit = 2)
        assertEquals(listOf("a", "b"), hits.map { it.documentId })
    }

    @Test fun puttingTheSameDocumentIdReplacesRatherThanDuplicates() {
        val subject = index()
        subject.put("doc", floatArrayOf(0f, 1f, 0f))
        subject.put("doc", floatArrayOf(1f, 0f, 0f))
        assertEquals(1, subject.size)
        assertEquals(
            listOf("doc"),
            subject.query(floatArrayOf(1f, 0f, 0f)).map { it.documentId }
        )
    }

    @Test fun storedEmbeddingsCannotBeMutatedThroughTheCallerArray() {
        val subject = index()
        val original = floatArrayOf(1f, 0f, 0f)
        subject.put("doc", original)
        original[0] = 0f
        assertEquals(1, subject.query(floatArrayOf(1f, 0f, 0f)).size)
    }

    @Test fun limitAndCapacityBoundsAreEnforced() {
        val subject = index(maxEntries = 2)
        subject.put("one", floatArrayOf(1f, 0f, 0f))
        subject.put("two", floatArrayOf(1f, 0f, 0f))
        assertThrows(IllegalArgumentException::class.java) {
            subject.query(floatArrayOf(1f, 0f, 0f), limit = 0)
        }
        assertEquals(1, subject.query(floatArrayOf(1f, 0f, 0f), limit = 1).size)
        assertThrows(IllegalStateException::class.java) {
            subject.put("three", floatArrayOf(1f, 0f, 0f))
        }
        // Replacing an existing document stays allowed at full capacity.
        subject.put("one", floatArrayOf(0f, 1f, 0f))
        assertEquals(2, subject.size)
    }

    @Test fun blankIdentifiersAreRejected() {
        assertThrows(IllegalArgumentException::class.java) {
            index().put("   ", floatArrayOf(1f, 0f, 0f))
        }
    }

    @Test fun removalAndClearReleaseEntries() {
        val subject = index()
        subject.put("doc", floatArrayOf(1f, 0f, 0f))
        assertTrue(subject.remove("doc"))
        assertFalse(subject.remove("doc"))
        subject.put("doc2", floatArrayOf(1f, 0f, 0f))
        subject.clear()
        assertEquals(0, subject.size)
        assertTrue(subject.query(floatArrayOf(1f, 0f, 0f)).isEmpty())
    }

    @Test fun emptyIndexReturnsNoEvidence() {
        assertTrue(index().query(floatArrayOf(1f, 0f, 0f)).isEmpty())
    }
}
