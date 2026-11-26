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
        maxEdgesPerPackage: Int = DEFAULT_MAX_EDGES_PER_PACKAGE,
        maxTotalEdges: Int = DEFAULT_MAX_TOTAL_EDGES
    ): List<Edge> {
        if (packageName.isBlank() || fromFingerprint.isBlank() ||
            toFingerprint.isBlank() || fromFingerprint == toFingerprint ||
            maxEdgesPerPackage <= 0 || maxTotalEdges <= 0
        ) return existing.take(maxTotalEdges.coerceAtLeast(0))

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
            }.take(maxTotalEdges)
        }

        val next = existing.toMutableList()
        val samePackageIndices = next.indices.filter { next[it].packageName == packageName }
        if (samePackageIndices.size >= maxEdgesPerPackage) {
            val leastObservedIndex = samePackageIndices.minByOrNull { next[it].observations }
            if (leastObservedIndex != null) next.removeAt(leastObservedIndex)
        }
        next.add(Edge(packageName, fromFingerprint, toFingerprint, 1))
        while (next.size > maxTotalEdges) {
            val leastObservedIndex = next.indices.minByOrNull { next[it].observations } ?: break
            next.removeAt(leastObservedIndex)
        }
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

    const val DEFAULT_MAX_EDGES_PER_PACKAGE = 32
    const val DEFAULT_MAX_TOTAL_EDGES = 512
    const val DEFAULT_SUGGESTION_LIMIT = 5
    private const val MAX_OBSERVATIONS = 100_000
}
