package com.sahab.assistant

import android.net.Uri
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.zip.GZIPInputStream

/**
 * Device-derived deep-link hints. The source dump aggregates values per package
 * and does not retain intent-filter boundaries; Android's resolver remains the
 * final authority before any activity is launched.
 */
internal object AppNavigationCatalog {
    private data class Entry(
        val packageName: String,
        val schemes: Set<String>,
        val hosts: Set<String>
    )

    private const val PAYLOAD = AppNavigationPayload.GZIP_BASE64

    @Volatile private var cachedEntries: List<Entry>? = null

    fun packagesFor(uri: Uri): Set<String> {
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        if (scheme.isBlank() && host.isBlank()) return emptySet()
        return entries().asSequence()
            .filter { entry ->
                (scheme.isNotBlank() && scheme in entry.schemes) ||
                    (host.isNotBlank() && host in entry.hosts)
            }
            .map { it.packageName }
            .toSet()
    }

    private fun entries(): List<Entry> {
        cachedEntries?.let { return it }
        return synchronized(this) {
            cachedEntries ?: run {
                val compressed = Base64.decode(PAYLOAD, Base64.DEFAULT)
                val json = GZIPInputStream(ByteArrayInputStream(compressed))
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                val packages = JSONObject(json).getJSONArray("a")
                val parsed = ArrayList<Entry>(packages.length())
                for (index in 0 until packages.length()) {
                    val item = packages.getJSONObject(index)
                    parsed += Entry(
                        packageName = item.getString("p"),
                        schemes = item.getStringArray("s"),
                        hosts = item.getStringArray("h")
                    )
                }
                parsed.also { cachedEntries = it }
            }
        }
    }

    private fun JSONObject.getStringArray(name: String): Set<String> {
        val array: JSONArray = optJSONArray(name) ?: return emptySet()
        return buildSet {
            for (index in 0 until array.length()) {
                array.optString(index).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }
}
