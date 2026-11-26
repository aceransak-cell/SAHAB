package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessibilityTreeReportAnalyzerTest {
    private fun report(nodes: String, schema: Int = 1): String =
        """{"schemaVersion":$schema,"packageName":"com.whatsapp","nodeCount":3,"nodes":$nodes}"""

    @Test
    fun findsExactSemanticSendAndSearchCandidatesWithoutClaimingDelivery() {
        val inventory = AccessibilityTreeReportAnalyzer.analyze(
            report(
                """[
                    {"id":"n0.1","class":"android.widget.Button","viewId":"com.whatsapp:id/send","semanticLabel":"send","clickable":true,"enabled":true,"visible":true},
                    {"id":"n0.2","class":"android.widget.EditText","viewId":"com.whatsapp:id/search","semanticLabel":"search","clickable":false,"enabled":true,"visible":true}
                ]"""
            )
        )!!

        assertEquals(1, inventory.sendCandidates.size)
        assertTrue(inventory.sendCandidates.single().actionableByMetadata)
        assertEquals(1, inventory.searchCandidates.size)
        assertFalse(inventory.searchCandidates.single().actionableByMetadata)
        assertEquals("com.whatsapp", inventory.packageName)
    }

    @Test
    fun identifiesVisibleEditableAndScrollableNodes() {
        val inventory = AccessibilityTreeReportAnalyzer.analyze(
            report(
                """[
                    {"id":"n0.1","class":"android.widget.EditText","editable":true,"enabled":true,"visible":true},
                    {"id":"n0.2","class":"androidx.recyclerview.widget.RecyclerView","scrollable":true,"enabled":true,"visible":true},
                    {"id":"n0.3","class":"android.widget.EditText","editable":true,"enabled":true,"visible":false}
                ]"""
            )
        )!!

        assertEquals(1, inventory.editableFields.size)
        assertEquals(1, inventory.scrollableNodes.size)
    }

    @Test
    fun preservesTruncationAndRedactionBoundaries() {
        val inventory = AccessibilityTreeReportAnalyzer.analyze(
            """{"schemaVersion":1,"packageName":"com.whatsapp","truncated":true,"redactedSubtreeCount":2,"nodes":[{"id":"n0","class":"android.view.View"}]}"""
        )!!

        assertTrue(inventory.truncated)
        assertEquals(2, inventory.redactedSubtreeCount)
    }

    @Test
    fun rejectsUnsupportedSchemaAndMalformedReports() {
        assertNull(AccessibilityTreeReportAnalyzer.analyze(report("[]", schema = 99)))
        assertNull(AccessibilityTreeReportAnalyzer.analyze("not-json"))
        assertNull(
            AccessibilityTreeReportAnalyzer.analyze(
                """{"schemaVersion":1,"packageName":"","nodes":[]}"""
            )
        )
    }
}
