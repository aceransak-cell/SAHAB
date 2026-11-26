package com.sahab.assistant

/**
 * Bounded, privacy-neutral UI transition graph policy.
 * Only package names and opaque structural fingerprints are stored.
 */
internal object ScreenTransitionGraphPolicy {
    data class Edge(
        val packageName: String,
        val fromFingerprint: String,
        val toFingerprint: String,
        val observations: Int
    )

    fun record(
        existing: List<Edge>,
        packageName: String,
        fromFingerprint: String,
        toFingerprint: String,
        maxEdges: Int = DEFAULT_MAX_EDGES
    ): List<Edge> {
        if (packageName.isBlank() || fromFingerprint.isBlank() ||
            toFingerprint.isBlank() || fromFingerprint == toFingerprint || maxEdges <= 0
        ) return existing.take(maxEdges.coerceAtLeast(0))

        val index = existing.indexOfFirst {
            it.packageName == packageName &&
                it.fromFingerprint == fromFingerprint &&
                it.toFingerprint == toFingerprint
        }
        if (index >= 0) {
            return existing.mapIndexed { current, edge ->
                if (current == index) edge.copy(
                    observations = (edge.observations + 1).coerceAtMost(MAX_OBSERVATIONS)
                ) else edge
            }.take(maxEdges)
        }

        val next = existing.toMutableList()
        if (next.size >= maxEdges) {
            val leastObservedIndex = next.indices.minByOrNull { next[it].observations }
            if (leastObservedIndex != null) next.removeAt(leastObservedIndex)
        }
        next.add(Edge(packageName, fromFingerprint, toFingerprint, 1))
        return next
    }

    fun likelyNext(
        edges: List<Edge>,
        packageName: String,
        fromFingerprint: String,
        limit: Int = DEFAULT_SUGGESTION_LIMIT
    ): List<Edge> {
        if (packageName.isBlank() || fromFingerprint.isBlank() || limit <= 0) return emptyList()
        return edges.asSequence()
            .filter {
                it.packageName == packageName &&
                    it.fromFingerprint == fromFingerprint &&
                    it.toFingerprint.isNotBlank() &&
                    it.observations > 0
            }
            .sortedWith(compareByDescending<Edge> { it.observations }.thenBy { it.toFingerprint })
            .take(limit)
            .toList()
    }

    const val DEFAULT_MAX_EDGES = 128
    const val DEFAULT_SUGGESTION_LIMIT = 5
    private const val MAX_OBSERVATIONS = 100_000
}
