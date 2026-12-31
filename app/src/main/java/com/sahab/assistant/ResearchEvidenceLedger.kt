package com.sahab.assistant

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/** Source-grounded research records. Claims remain linked to the exact source entry that supplied them. */
internal object ResearchEvidenceLedger {
    data class SourceRecord(
        val id: String,
        val title: String,
        val uri: String,
        val publisher: String,
        val publishedAt: String?,
        val capturedAtMillis: Long,
        val excerpt: String
    )
    data class Brief(val topic: String, val createdAtMillis: Long, val sources: List<SourceRecord>) {
        val hasEvidence: Boolean get() = sources.isNotEmpty()
    }

    fun fromRss(topic: String, feed: RssResearchAgent.Feed, nowMillis: Long = System.currentTimeMillis()): Brief {
        val cleanTopic = topic.trim().take(240)
        require(cleanTopic.isNotBlank()) { "Research topic is required" }
        val publisher = runCatching { URI(feed.sourceUrl).host.orEmpty() }.getOrDefault("")
        val sources = feed.entries.mapNotNull { entry ->
            val uri = safeHttps(entry.url) ?: return@mapNotNull null
            val title = entry.title.trim().take(300)
            if (title.isBlank()) return@mapNotNull null
            val excerpt = entry.summary.trim().take(1200)
            SourceRecord(
                id = digest(uri),
                title = title,
                uri = uri,
                publisher = publisher,
                publishedAt = entry.publishedAt?.take(100),
                capturedAtMillis = nowMillis,
                excerpt = excerpt
            )
        }.distinctBy { it.uri }.take(30)
        return Brief(cleanTopic, nowMillis, sources)
    }

    /** Converts typed upstream agent evidence into the same validated source ledger. */
    fun fromAgentEvidence(
        topic: String,
        evidence: List<SahabAgentEvidence>,
        nowMillis: Long = System.currentTimeMillis()
    ): Brief {
        val sources = evidence.mapNotNull { item ->
            val uri = safeHttps(item.sourceUri ?: return@mapNotNull null) ?: return@mapNotNull null
            val title = item.description.trim().take(300)
            if (title.isBlank()) return@mapNotNull null
            SourceRecord(
                id = digest(uri),
                title = title,
                uri = uri,
                publisher = runCatching { URI(uri).host.orEmpty() }.getOrDefault(""),
                publishedAt = null,
                capturedAtMillis = item.observedAtMillis.coerceAtMost(nowMillis),
                excerpt = item.description.trim().take(1_200)
            )
        }.distinctBy { it.uri }.take(30)
        return Brief(topic.trim().take(240), nowMillis, sources)
    }

    fun validate(brief: Brief): Boolean =
        brief.topic.isNotBlank() && brief.sources.size <= 30 &&
            brief.sources.all { source ->
                source.id == digest(source.uri) && safeHttps(source.uri) != null &&
                    source.title.isNotBlank() && source.title.length <= 300 &&
                    source.excerpt.length <= 1200
            }

    private fun safeHttps(value: String): String? = runCatching {
        val uri = URI(value.trim())
        if (uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null) uri.toString() else null
    }.getOrNull()

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).take(12).joinToString("") { "%02x".format(Locale.ROOT, it) }
}
