package com.sahab.assistant

import android.util.Xml
import org.xmlpull.v1.XmlPullParser
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

/** Bounded RSS 2.0 / Atom reader. Call only from a worker thread. */
internal object RssResearchAgent {
    data class Entry(val title: String, val url: String, val summary: String, val publishedAt: String?)
    data class Feed(val title: String, val sourceUrl: String, val entries: List<Entry>)
    private const val MAX_BYTES = 1_000_000
    private const val MAX_ENTRIES = 30

    fun fetch(feedUrl: String): Feed {
        var current = validate(feedUrl)
        repeat(4) { attempt ->
            val connection = URL(current.toString()).openConnection() as HttpURLConnection
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 8_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("Accept", "application/rss+xml, application/atom+xml, application/xml, text/xml")
            connection.setRequestProperty("User-Agent", "SAHAB-Android/1.0 RSS reader")
            val status = connection.responseCode
            if (status in 300..399) {
                val location = connection.getHeaderField("Location")
                connection.disconnect()
                require(!location.isNullOrBlank() && attempt < 3) { "RSS redirect limit exceeded" }
                current = validate(current.resolve(location).toString())
                return@repeat
            }
            try {
                require(status in 200..299) { "RSS server returned HTTP " + status }
                require(connection.contentLengthLong <= MAX_BYTES) { "RSS feed exceeds 1 MB" }
                val bytes = connection.inputStream.use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= MAX_BYTES) { "RSS feed exceeds 1 MB" }
                        out.write(buffer, 0, count)
                    }
                    out.toByteArray()
                }
                return parse(bytes, current.toString())
            } finally { connection.disconnect() }
        }
        error("RSS redirect limit exceeded")
    }

    internal fun parse(bytes: ByteArray, sourceUrl: String): Feed {
        require(bytes.isNotEmpty() && bytes.size <= MAX_BYTES) { "Invalid RSS payload size" }
        val parser = Xml.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(bytes.inputStream(), null)
        var event = parser.eventType
        var feedTitle = ""
        val entries = mutableListOf<Entry>()
        var inside = false
        var title = ""; var link = ""; var summary = ""; var date: String? = null
        var capture: String? = null
        var captureDepth = -1
        val buffer = StringBuilder()
        while (event != XmlPullParser.END_DOCUMENT && entries.size < MAX_ENTRIES) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    if (name == "item" || name == "entry") {
                        inside = true; title = ""; link = ""; summary = ""; date = null
                    }
                    if (inside && name == "link") {
                        val href = parser.getAttributeValue(null, "href")
                        if (!href.isNullOrBlank()) link = href
                    }
                    if (name in setOf("title", "description", "summary", "content", "pubdate", "published", "updated")) {
                        capture = name; captureDepth = parser.depth; buffer.setLength(0)
                    }
                }
                XmlPullParser.TEXT, XmlPullParser.CDSECT -> if (capture != null && buffer.length < 4000) {
                    buffer.append(parser.text.take(4000 - buffer.length))
                }
                XmlPullParser.END_TAG -> {
                    val name = parser.name.lowercase(Locale.ROOT)
                    if (capture != null && parser.depth == captureDepth) {
                        val value = clean(buffer.toString())
                        if (inside) when (capture) {
                            "title" -> if (title.isBlank()) title = value
                            "description", "summary", "content" -> if (value.length > summary.length) summary = value
                            "pubdate", "published", "updated" -> if (date == null) date = value
                        } else if (capture == "title" && feedTitle.isBlank()) feedTitle = value
                        capture = null
                    }
                    if (inside && (name == "item" || name == "entry")) {
                        val safe = runCatching { URI(sourceUrl).resolve(link) }.getOrNull()
                        if (title.isNotBlank() && safe?.scheme == "https" && !safe.host.isNullOrBlank()) {
                            entries += Entry(title.take(300), safe.toString().take(2000), summary.take(1200), date?.take(100))
                        }
                        inside = false
                    }
                }
            }
            event = parser.next()
        }
        require(entries.isNotEmpty()) { "No valid RSS or Atom entries were found" }
        return Feed(feedTitle.ifBlank { URI(sourceUrl).host ?: "RSS feed" }.take(200), sourceUrl, entries)
    }

    private fun validate(value: String): URI {
        val uri = URI(value.trim())
        require(uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null) {
            "Only valid HTTPS feed URLs are allowed"
        }
        return uri
    }

    private fun clean(value: String): String = value
        .replace(Regex("<[^>]{0,500}>"), " ")
        .replace("&nbsp;", " ", true).replace("&amp;", "&", true)
        .replace("&lt;", "<", true).replace("&gt;", ">", true)
        .replace(Regex("\\\\s+"), " ").trim()
}
