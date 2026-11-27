package com.sahab.assistant

import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** Strict, metadata-only catalog parser. It never downloads or opens asset files. */
internal object ModelAssetManifest {
    const val SUPPORTED_SCHEMA_VERSION = 1
    const val MAX_ASSETS = 128
    const val MAX_ASSET_BYTES = 1_000_000_000L

    enum class Kind { LANGUAGE_MODEL, VISION_MODEL, OCR_MODEL, ASR_MODEL, TTS_MODEL, EMBEDDING_MODEL, KNOWLEDGE_PACK }

    data class Asset(
        val assetId: String,
        val version: String,
        val kind: Kind,
        val fileName: String,
        val byteLength: Long,
        val sha256: String,
        val sourceUrl: String,
        val licenseId: String,
        val licenseUrl: String,
        val runtimeId: String,
        val minimumAppVersion: String,
        val estimatedRamBytes: Long,
        val requiredFreeStorageBytes: Long,
        val contextLength: Int?,
        val modalities: List<String>
    )

    data class Catalog(val schemaVersion: Int, val assets: List<Asset>)

    /**
     * A catalog becomes trusted only after its exact UTF-8 bytes match a digest
     * supplied by a trust root outside the catalog (for example, app-pinned
     * release configuration). A digest copied from the same untrusted response
     * is not an authenticity check.
     */
    data class VerifiedCatalog internal constructor(
        val catalog: Catalog,
        val sha256: String
    )

    fun verifyAndParse(json: String, trustedSha256: String): VerifiedCatalog {
        require(trustedSha256.matches(Regex("^[a-fA-F0-9]{64}$"))) {
            "Invalid trusted catalog digest"
        }
        val actual = java.security.MessageDigest.getInstance("SHA-256")
            .digest(json.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        require(java.security.MessageDigest.isEqual(
            actual.toByteArray(Charsets.US_ASCII),
            trustedSha256.lowercase().toByteArray(Charsets.US_ASCII)
        )) { "Catalog digest does not match trusted configuration" }
        return VerifiedCatalog(parse(json), actual)
    }

    fun parse(json: String): Catalog {
        require(json.length <= 1_000_000) { "Manifest exceeds 1 MB" }
        val root = JSONObject(json)
        require(root.keys().asSequence().all { it in setOf("schemaVersion", "assets") }) {
            "Unknown catalog property"
        }
        val schemaValue = root.opt("schemaVersion")
        require(schemaValue is Number && schemaValue.toDouble() % 1.0 == 0.0) {
            "schemaVersion must be an integer"
        }
        val schemaVersion = schemaValue.toInt()
        require(schemaVersion == SUPPORTED_SCHEMA_VERSION) { "Unsupported manifest schema version" }
        val array = root.optJSONArray("assets") ?: throw IllegalArgumentException("assets array is required")
        require(array.length() <= MAX_ASSETS) { "Too many assets in one catalog" }

        val assets = ArrayList<Asset>(array.length())
        val identities = HashSet<String>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index)
                ?: throw IllegalArgumentException("Asset entry $index must be an object")
            val asset = parseAsset(item)
            require(identities.add("${asset.assetId}@${asset.version}")) {
                "Duplicate asset identity"
            }
            assets += asset
        }
        return Catalog(schemaVersion, assets)
    }

    private fun parseAsset(item: JSONObject): Asset {
        val allowedKeys = setOf(
            "assetId", "version", "kind", "fileName", "byteLength", "sha256",
            "sourceUrl", "licenseId", "licenseUrl", "runtimeId", "minimumAppVersion",
            "estimatedRamBytes", "requiredFreeStorageBytes", "contextLength", "modalities"
        )
        require(item.keys().asSequence().all { it in allowedKeys }) { "Unknown asset property" }

        val assetId = requiredString(item, "assetId")
        require(assetId.matches(Regex("^[a-z0-9][a-z0-9._-]{1,63}$"))) { "Invalid assetId" }

        val version = requiredString(item, "version")
        require(version.matches(Regex("^[0-9A-Za-z][0-9A-Za-z.+_-]{0,63}$"))) { "Invalid asset version" }

        val kind = runCatching { Kind.valueOf(requiredString(item, "kind")) }
            .getOrElse { throw IllegalArgumentException("Unsupported asset kind") }

        val fileName = requiredString(item, "fileName")
        require(fileName.length <= 180 && fileName != "." && fileName != ".." && !fileName.startsWith(".")) {
            "Invalid fileName"
        }
        require(!fileName.contains('/') && !fileName.contains('\\') && !fileName.contains("..")) {
            "Asset fileName must be a plain filename"
        }

        val byteLength = requiredLong(item, "byteLength")
        require(byteLength in 1..MAX_ASSET_BYTES) { "Asset byteLength is outside the supported range" }

        val sha256 = requiredString(item, "sha256").lowercase()
        require(sha256.matches(Regex("^[a-f0-9]{64}$"))) { "Invalid SHA-256 digest" }

        val sourceUrl = requiredHttpsUrl(item, "sourceUrl")
        val licenseId = requiredString(item, "licenseId")
        require(licenseId.length <= 100) { "Invalid licenseId" }
        val licenseUrl = requiredHttpsUrl(item, "licenseUrl")
        val runtimeId = requiredString(item, "runtimeId")
        require(runtimeId.matches(Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$"))) { "Invalid runtimeId" }
        val minimumAppVersion = requiredString(item, "minimumAppVersion")
        require(minimumAppVersion.matches(Regex("^[0-9A-Za-z][0-9A-Za-z.+_-]{0,63}$"))) {
            "Invalid minimumAppVersion"
        }

        val estimatedRamBytes = requiredLong(item, "estimatedRamBytes")
        require(estimatedRamBytes > 0L) { "estimatedRamBytes must be positive" }
        val requiredFreeStorageBytes = requiredLong(item, "requiredFreeStorageBytes")
        require(requiredFreeStorageBytes >= byteLength) {
            "requiredFreeStorageBytes cannot be smaller than the asset"
        }

        val contextLength = if (item.has("contextLength") && !item.isNull("contextLength")) {
            val rawContextLength = item.opt("contextLength")
            require(rawContextLength is Number && rawContextLength.toDouble() % 1.0 == 0.0) {
                "contextLength must be an integer"
            }
            rawContextLength.toInt().also {
                require(it in 1..1_000_000) { "Invalid contextLength" }
            }
        } else null

        val modalitiesArray = if (item.has("modalities") && !item.isNull("modalities")) {
            item.optJSONArray("modalities")
                ?: throw IllegalArgumentException("modalities must be an array")
        } else {
            JSONArray()
        }
        require(modalitiesArray.length() <= 16) { "Too many modalities" }
        val modalities = (0 until modalitiesArray.length()).map { i ->
            val rawValue = modalitiesArray.opt(i)
            require(rawValue is String) { "Modality must be a string" }
            val value = rawValue.trim()
            require(value.matches(Regex("^[a-z][a-z0-9_-]{0,31}$"))) { "Invalid modality" }
            value
        }.distinct()

        return Asset(
            assetId = assetId,
            version = version,
            kind = kind,
            fileName = fileName,
            byteLength = byteLength,
            sha256 = sha256,
            sourceUrl = sourceUrl,
            licenseId = licenseId,
            licenseUrl = licenseUrl,
            runtimeId = runtimeId,
            minimumAppVersion = minimumAppVersion,
            estimatedRamBytes = estimatedRamBytes,
            requiredFreeStorageBytes = requiredFreeStorageBytes,
            contextLength = contextLength,
            modalities = modalities
        )
    }

    private fun requiredString(item: JSONObject, key: String): String {
        val rawValue = item.opt(key)
        require(rawValue is String) { "Missing or invalid $key" }
        val value = rawValue.trim()
        require(value.isNotEmpty() && value.length <= 2048) { "Missing or invalid $key" }
        return value
    }

    private fun requiredLong(item: JSONObject, key: String): Long {
        require(item.has(key) && !item.isNull(key)) { "Missing $key" }
        val rawValue = item.opt(key)
        require(rawValue is Number) { "Invalid $key" }
        val number = rawValue.toDouble()
        require(number.isFinite() && number >= 0.0 && number % 1.0 == 0.0 &&
            number <= Long.MAX_VALUE.toDouble()
        ) { "Invalid $key" }
        return rawValue.toLong()
    }

    private fun requiredHttpsUrl(item: JSONObject, key: String): String {
        val value = requiredString(item, key)
        val uri = runCatching { URI(value) }.getOrNull()
            ?: throw IllegalArgumentException("Invalid $key")
        require(uri.scheme.equals("https", ignoreCase = true) && !uri.host.isNullOrBlank()) {
            "$key must be an absolute HTTPS URL"
        }
        require(uri.userInfo == null) { "$key must not contain embedded credentials" }
        return value
    }
}
