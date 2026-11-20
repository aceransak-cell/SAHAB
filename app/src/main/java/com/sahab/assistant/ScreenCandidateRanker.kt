package com.sahab.assistant

/**
 * Conservative ordering for visible result-like controls.
 * Geometry preserves reading order; role and label quality break ties.
 */
object ScreenCandidateRanker {
    data class Candidate(
        val label: String,
        val top: Int,
        val left: Int,
        val width: Int,
        val height: Int,
        val role: String,
        val enabled: Boolean = true,
        val visible: Boolean = true
    )

    fun orderedIndices(items: List<Candidate>, minWidth: Int, minHeight: Int): List<Int> =
        items.indices.filter { index ->
            val item = items[index]
            item.visible && item.enabled && item.label.isNotBlank() &&
                item.width >= minWidth && item.height >= minHeight
        }.sortedWith(
            compareBy<Int> { items[it].top }
                .thenBy { items[it].left }
                .thenByDescending { score(items[it]) }
        )

    private fun score(item: Candidate): Int {
        val label = item.label.trim()
        val role = item.role.lowercase()
        var score = 0
        if (label.length in 8..180) score += 3
        if (role.contains("text") || role.contains("button")) score += 2
        if (role.contains("recycler") || role.contains("card")) score += 3
        if (label.length <= 2) score -= 2
        return score
    }
}
