package com.sahab.assistant

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/** Persistent, provenance-first registry for licensed media candidates linked to storyboard scenes. */
internal object ContentAssetRegistry {
    private const val PREFS = "sahab_content_asset_registry"
    private const val KEY_RECORDS = "records_json"
    private const val MAX_RECORDS = 500
    private const val MAX_JSON_CHARS = 1_000_000

    data class AssetRecord(
        val id: String,
        val sceneNumber: Int,
        val title: String,
        val assetUrl: String,
        val sourcePageUrl: String,
        val creator: String?,
        val licenseId: String,
        val licenseUrl: String?,
        val attributionRequired: Boolean,
        val attributionText: String,
        val capturedAtMillis: Long,
        val localFileName: String? = null
    )

    data class SaveResult(val saved: Boolean, val totalRecords: Int, val addedRecords: Int)

    /** Returns null unless the current license policy independently accepts the supplied image. */
    fun fromLicensedImage(
        image: CommonsImageSearchAgent.LicensedImage,
        sceneNumber: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): AssetRecord? {
        if (sceneNumber !in 1..120) return null
        val assessment = ImageLicensePolicy.assess(
            ImageLicensePolicy.ImageAttribution(
                image.sourcePageUrl, image.creator, image.licenseId, image.licenseUrl, image.title
            )
        )
        if (assessment.decision != ImageLicensePolicy.Decision.ALLOW_PUBLIC_DOMAIN &&
            assessment.decision != ImageLicensePolicy.Decision.ALLOW_WITH_ATTRIBUTION) return null
        val title = image.title.trim().take(240)
        val creator = image.creator?.trim()?.take(500)?.ifBlank { null }
        val license = image.licenseId.trim().take(120)
        if (title.isBlank() || !https(image.imageUrl) || !https(image.sourcePageUrl)) return null
        if (assessment.requiresAttribution && (creator.isNullOrBlank() || !https(image.licenseUrl.orEmpty()))) return null
        val attribution = buildString {
            append(title)
            if (!creator.isNullOrBlank()) append(" — ").append(creator)
            append(" — ").append(license)
            image.licenseUrl?.takeIf(::https)?.let { append(" (").append(it).append(")") }
            append(" — المصدر: ").append(image.sourcePageUrl)
        }
        val identity = "$sceneNumber\n${image.imageUrl}\n${image.sourcePageUrl}\n$license"
        return AssetRecord(
            id = digest(identity),
            sceneNumber = sceneNumber,
            title = title,
            assetUrl = image.imageUrl,
            sourcePageUrl = image.sourcePageUrl,
            creator = creator,
            licenseId = license,
            licenseUrl = image.licenseUrl?.takeIf(::https),
            attributionRequired = assessment.requiresAttribution,
            attributionText = attribution.take(1600),
            capturedAtMillis = nowMillis
        )
    }

    fun validate(record: AssetRecord): Boolean {
        if (record.sceneNumber !in 1..120 || record.title.isBlank() ||
            (record.localFileName != null && !record.localFileName.matches(Regex("[a-f0-9]{32}\\.(jpg|png|webp)"))) ||
            !https(record.assetUrl) || !https(record.sourcePageUrl) ||
            record.licenseId.isBlank() || record.attributionText.isBlank()) return false
        val identity = "${record.sceneNumber}\n${record.assetUrl}\n${record.sourcePageUrl}\n${record.licenseId}"
        if (record.id != digest(identity)) return false
        val assessment = ImageLicensePolicy.assess(
            ImageLicensePolicy.ImageAttribution(
                record.sourcePageUrl, record.creator, record.licenseId, record.licenseUrl, record.title
            )
        )
        return (assessment.decision == ImageLicensePolicy.Decision.ALLOW_PUBLIC_DOMAIN ||
            assessment.decision == ImageLicensePolicy.Decision.ALLOW_WITH_ATTRIBUTION) &&
            assessment.requiresAttribution == record.attributionRequired &&
            (!record.attributionRequired || (!record.creator.isNullOrBlank() && https(record.licenseUrl.orEmpty())))
    }

    /** Merges records by stable ID and persists only bounded, validated metadata; media bytes are not downloaded. */
    fun save(context: Context, records: List<AssetRecord>): SaveResult {
        require(records.size <= 120) { "Too many asset records in one save" }
        require(records.all(::validate)) { "One or more asset records failed validation" }
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = load(context).associateBy { it.id }
        val merged = LinkedHashMap(existing)
        records.forEach { merged[it.id] = it }
        require(merged.size <= MAX_RECORDS) { "Asset registry capacity reached" }
        val json = JSONArray().apply { merged.values.forEach { put(it.toJson()) } }.toString()
        require(json.length <= MAX_JSON_CHARS) { "Asset registry size limit reached" }
        val committed = prefs.edit().putString(KEY_RECORDS, json).commit()
        return SaveResult(committed, merged.size, (merged.keys - existing.keys).size)
    }

    fun load(context: Context): List<AssetRecord> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null) ?: return emptyList()
        if (raw.length > MAX_JSON_CHARS) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until minOf(array.length(), MAX_RECORDS)) {
                    val record = array.optJSONObject(index)?.toRecord() ?: continue
                    if (validate(record)) add(record)
                }
            }.distinctBy { it.id }
        }.getOrDefault(emptyList())
    }

    fun renderAttribution(records: List<AssetRecord>): String = records
        .filter(::validate)
        .sortedWith(compareBy<AssetRecord> { it.sceneNumber }.thenBy { it.title })
        .joinToString("\n") { "المشهد ${it.sceneNumber}: ${it.attributionText}" }

    private fun AssetRecord.toJson() = JSONObject().apply {
        put("id", id); put("sceneNumber", sceneNumber); put("title", title)
        put("assetUrl", assetUrl); put("sourcePageUrl", sourcePageUrl)
        put("creator", creator ?: JSONObject.NULL); put("licenseId", licenseId)
        put("licenseUrl", licenseUrl ?: JSONObject.NULL); put("attributionRequired", attributionRequired)
        put("attributionText", attributionText); put("capturedAtMillis", capturedAtMillis)
        put("localFileName", localFileName ?: JSONObject.NULL)
    }

    private fun JSONObject.toRecord() = AssetRecord(
        id = optString("id"), sceneNumber = optInt("sceneNumber"),
        title = optString("title"), assetUrl = optString("assetUrl"),
        sourcePageUrl = optString("sourcePageUrl"),
        creator = optString("creator").takeUnless { it.isBlank() || it == "null" },
        licenseId = optString("licenseId"),
        licenseUrl = optString("licenseUrl").takeUnless { it.isBlank() || it == "null" },
        attributionRequired = optBoolean("attributionRequired"),
        attributionText = optString("attributionText"), capturedAtMillis = optLong("capturedAtMillis"),
        localFileName = optString("localFileName").takeUnless { it.isBlank() || it == "null" }
    )

    private fun https(value: String): Boolean = runCatching {
        val uri = URI(value)
        uri.scheme.equals("https", true) && !uri.host.isNullOrBlank() && uri.userInfo == null
    }.getOrDefault(false)

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8)).take(16)
        .joinToString("") { "%02x".format(Locale.ROOT, it) }
}
