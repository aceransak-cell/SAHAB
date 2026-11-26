package com.sahab.assistant

import org.json.JSONObject

/**
 * Converts a privacy-minimized N10 report into generic control candidates.
 * It never promotes a candidate into an app-specific executable selector.
 */
internal object AccessibilityTreeReportAnalyzer {
    data class Candidate(
        val snapshotId: String,
        val role: String,
        val className: String,
        val viewIdResourceName: String?,
        val clickable: Boolean,
        val enabled: Boolean,
        val visible: Boolean,
        val actionableByMetadata: Boolean
    )

    data class Inventory(
        val packageName: String,
        val nodeCount: Int,
        val truncated: Boolean,
        val redactedSubtreeCount: Int,
        val sendCandidates: List<Candidate>,
        val searchCandidates: List<Candidate>,
        val editableFields: List<Candidate>,
        val scrollableNodes: List<Candidate>
    )

    fun analyze(json: String): Inventory? = runCatching {
        val root = JSONObject(json)
        require(root.optInt("schemaVersion", -1) == 1)
        val packageName = root.optString("packageName").takeIf { it.isNotBlank() }
            ?: return null
        val nodes = root.optJSONArray("nodes") ?: return null
        require(nodes.length() in 1..AccessibilityTreeDiagnostics.MAX_NODES)
        val candidates = mutableListOf<Candidate>()
        val editable = mutableListOf<Candidate>()
        val scrollable = mutableListOf<Candidate>()

        for (index in 0 until nodes.length()) {
            val node = nodes.optJSONObject(index) ?: continue
            val id = node.optString("id").takeIf { it.isNotBlank() } ?: continue
            val className = node.optString("class")
            val viewId = node.optString("viewId").takeIf {
                it.isNotBlank() && it != "null"
            }
            val clickable = node.optBoolean("clickable")
            val enabled = node.optBoolean("enabled")
            val visible = node.optBoolean("visible")
            val candidate = Candidate(
                snapshotId = id,
                role = node.optString("semanticLabel"),
                className = className,
                viewIdResourceName = viewId,
                clickable = clickable,
                enabled = enabled,
                visible = visible,
                actionableByMetadata = clickable && enabled && visible
            )
            when (candidate.role) {
                "send", "search" -> candidates += candidate
            }
            if (node.optBoolean("editable") && visible && enabled) editable += candidate
            if (node.optBoolean("scrollable") && visible && enabled) scrollable += candidate
        }

        Inventory(
            packageName = packageName,
            nodeCount = nodes.length(),
            truncated = root.optBoolean("truncated", false),
            redactedSubtreeCount = root.optInt("redactedSubtreeCount", 0).coerceAtLeast(0),
            sendCandidates = candidates.filter { it.role == "send" },
            searchCandidates = candidates.filter { it.role == "search" },
            editableFields = editable,
            scrollableNodes = scrollable
        )
    }.getOrNull()
}
