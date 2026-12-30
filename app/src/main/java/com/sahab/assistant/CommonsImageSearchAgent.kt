package com.sahab.assistant

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.net.URLEncoder

/** Bounded Wikimedia Commons search. Only entries passing the local license gate are returned. */
internal object CommonsImageSearchAgent {
    data class LicensedImage(
        val title: String, val imageUrl: String, val sourcePageUrl: String,
        val creator: String?, val licenseId: String, val licenseUrl: String?,
        val assessment: ImageLicensePolicy.Assessment
    )
    data class SearchResult(val query: String, val images: List<LicensedImage>, val reviewedOrRejectedCount: Int)

    private const val ENDPOINT = "https://commons.wikimedia.org/w/api.php"
    private const val MAX_RESPONSE_BYTES = 2_000_000
    private const val MAX_RESULTS = 12

    fun search(query: String, limit: Int = MAX_RESULTS): SearchResult {
        val cleanQuery = query.trim().take(160)
        require(cleanQuery.isNotBlank()) { "Enter an image search term" }
        val boundedLimit = limit.coerceIn(1, MAX_RESULTS)
        val encoded = URLEncoder.encode(cleanQuery, "UTF-8")
        val requestUrl = "$ENDPOINT?action=query&generator=search&gsrsearch=$encoded&gsrnamespace=6&gsrlimit=$boundedLimit&prop=imageinfo&iiprop=url%7Cextmetadata&iiurlwidth=960&format=json"
        val connection = URL(requestUrl).openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 8_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "SAHAB-Android/1.0 (Wikimedia Commons image research)")
        try {
            val status = connection.responseCode
            require(status in 200..299) { "Wikimedia Commons returned HTTP $status" }
            require(connection.contentLengthLong <= MAX_RESPONSE_BYTES) { "Image search response is too large" }
            val bytes = connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    require(total <= MAX_RESPONSE_BYTES) { "Image search response is too large" }
                    out.write(buffer, 0, count)
                }
                out.toByteArray()
            }
            return parse(cleanQuery, bytes)
        } finally {
            connection.disconnect()
        }
    }

    internal fun parse(query: String, bytes: ByteArray): SearchResult {
        require(bytes.isNotEmpty() && bytes.size <= MAX_RESPONSE_BYTES) { "Invalid image search response size" }
        val root = JSONObject(String(bytes, Charsets.UTF_8))
        val pages = root.optJSONObject("query")?.optJSONObject("pages")
        val accepted = mutableListOf<LicensedImage>()
        var rejected = 0
        if (pages != null) {
            val keys = pages.keys()
            while (keys.hasNext() && accepted.size < MAX_RESULTS) {
                val page = pages.optJSONObject(keys.next()) ?: continue
                val info = page.optJSONArray("imageinfo")?.optJSONObject(0) ?: continue
                val metadata = info.optJSONObject("extmetadata") ?: JSONObject()
                val title = page.optString("title").removePrefix("File:").take(240)
                val imageUrl = safeHttps(info.optString("thumburl").ifBlank { info.optString("url") })
                val sourceUrl = safeHttps(info.optString("descriptionurl"))
                val licenseId = metadata.metadataValue("LicenseShortName")
                val licenseUrl = safeHttps(metadata.metadataValue("LicenseUrl"))
                val creator = metadata.metadataValue("Artist").take(500).ifBlank { null }
                if (imageUrl == null || sourceUrl == null || licenseId.isBlank()) {
                    rejected++
                    continue
                }
                val assessment = ImageLicensePolicy.assess(
                    ImageLicensePolicy.ImageAttribution(sourceUrl, creator, licenseId, licenseUrl, title)
                )
                if (assessment.decision == ImageLicensePolicy.Decision.ALLOW_PUBLIC_DOMAIN ||
                    assessment.decision == ImageLicensePolicy.Decision.ALLOW_WITH_ATTRIBUTION) {
                    accepted += LicensedImage(title, imageUrl, sourceUrl, creator, licenseId, licenseUrl, assessment)
                } else rejected++
            }
        }
        return SearchResult(query, accepted, rejected)
    }

    private fun safeHttps(value: String): String? = runCatching {
        val uri = URI(value.trim())
        if (uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null) uri.toString() else null
    }.getOrNull()

    private fun JSONObject.metadataValue(key: String): String = optJSONObject(key)?.optString("value").orEmpty().replace(Regex("<[^>]{0,1000}>"), " ")
        .replace("&nbsp;", " ", true).replace("&amp;", "&", true)
        .replace("&quot;", "\"", true).replace("&#39;", "'", true)
        .replace(Regex("\\s+"), " ").trim()
}
