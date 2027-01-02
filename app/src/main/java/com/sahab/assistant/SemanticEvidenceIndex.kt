package com.sahab.assistant

import kotlin.math.sqrt

/**
 * Source of dense vector embeddings for text.
 *
 * The interface exists so retrieval can be tested without a native inference
 * runtime: on device the implementation is backed by an on-device text embedder,
 * while unit tests supply deterministic vectors.
 */
internal interface SahabEmbeddingProvider {
    /** Returns a non-empty, fixed-length embedding for [text]. */
    fun embed(text: String): FloatArray
}

/**
 * Cosine similarity between two embeddings.
 *
 * Ported from `ai.langindex.core.similarity.SimilarityCalculator` in the
 * `third_party/langindex` repository (Apache-2.0), which is the reference
 * implementation for on-device semantic retrieval. Behaviour is preserved for
 * mismatched lengths and zero vectors, with the error type adapted to Kotlin
 * preconditions.
 */
internal object SahabEmbeddingSimilarity {
    fun cosine(a: FloatArray, b: FloatArray): Float {
        require(a.size == b.size) { "embeddings must have the same length" }
        require(a.isNotEmpty()) { "embeddings must not be empty" }
        var dot = 0f
        var normA = 0f
        var normB = 0f
        for (index in a.indices) {
            dot += a[index] * b[index]
            normA += a[index] * a[index]
            normB += b[index] * b[index]
        }
        if (!dot.isFinite() || !normA.isFinite() || !normB.isFinite()) return 0f
        val denominator = sqrt(normA) * sqrt(normB)
        if (denominator == 0f || !denominator.isFinite()) return 0f
        val similarity = dot / denominator
        if (!similarity.isFinite()) return 0f
        return similarity.coerceIn(-1f, 1f)
    }
}

/**
 * One retrieved passage and its semantic score.
 *
 * [documentId] is a stable identifier for the source passage; no passage text is
 * retained here so retrieval results never duplicate user content.
 */
internal data class SemanticEvidenceHit(
    val documentId: String,
    val similarity: Float
)

/**
 * In-memory semantic evidence index over already-embedded passages.
 *
 * This provides the retrieval half of the on-device RAG capability taken from
 * `third_party/langindex`: cosine similarity ranking with a bounded result set.
 * Unlike the reference implementation, which scans an unbounded table and takes
 * the first three scores, this index enforces a single embedding dimension, a
 * bounded capacity, stable ordering for equal scores, and rejects blank
 * identifiers, so a corrupted or mismatched model cannot silently produce
 * meaningless neighbours.
 */
internal class SemanticEvidenceIndex(
    private val expectedDimensions: Int,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    init {
        require(expectedDimensions > 0) { "embedding dimension must be positive" }
        require(maxEntries > 0) { "maxEntries must be positive" }
    }

    private val embeddings = LinkedHashMap<String, FloatArray>()

    val size: Int get() = embeddings.size

    /** Adds or replaces the embedding stored for [documentId]. */
    fun put(documentId: String, embedding: FloatArray) {
        require(documentId.isNotBlank()) { "documentId must not be blank" }
        require(embedding.size == expectedDimensions) {
            "embedding dimension ${embedding.size} does not match $expectedDimensions"
        }
        require(embedding.all { it.isFinite() }) { "embedding must contain finite values" }
        if (!embeddings.containsKey(documentId) && embeddings.size >= maxEntries) {
            throw IllegalStateException("semantic index capacity $maxEntries reached")
        }
        embeddings[documentId] = embedding.copyOf()
    }

    fun remove(documentId: String): Boolean = embeddings.remove(documentId) != null

    fun clear() = embeddings.clear()

    /**
     * Returns at most [limit] passages ordered by descending similarity.
     *
     * Ties are broken by ascending document identifier so the ranking is
     * deterministic across runs. Passages scoring at or below [minimumSimilarity]
     * are omitted rather than returned as weak neighbours.
     */
    fun query(
        embedding: FloatArray,
        limit: Int = DEFAULT_LIMIT,
        minimumSimilarity: Float = DEFAULT_MINIMUM_SIMILARITY
    ): List<SemanticEvidenceHit> {
        require(limit > 0) { "limit must be positive" }
        require(embedding.size == expectedDimensions) {
            "query dimension ${embedding.size} does not match $expectedDimensions"
        }
        require(minimumSimilarity in -1f..1f) { "minimumSimilarity must be a similarity" }
        return embeddings.entries
            .map { (documentId, stored) ->
                SemanticEvidenceHit(documentId, SahabEmbeddingSimilarity.cosine(embedding, stored))
            }
            .filter { it.similarity > minimumSimilarity }
            .sortedWith(compareByDescending<SemanticEvidenceHit> { it.similarity }
                .thenBy { it.documentId })
            .take(limit)
    }

    private companion object {
        const val DEFAULT_LIMIT = 3
        const val DEFAULT_MAX_ENTRIES = 4_096

        /**
         * A weak-neighbour cut-off. Below this a passage is lexically or
         * semantically unrelated, and returning it would dilute the evidence
         * passed to the model.
         */
        const val DEFAULT_MINIMUM_SIMILARITY = 0.15f
    }
}
