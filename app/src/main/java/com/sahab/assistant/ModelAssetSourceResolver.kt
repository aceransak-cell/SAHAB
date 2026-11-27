package com.sahab.assistant

import java.net.URI
import java.security.MessageDigest
import java.util.Locale

/**
 * Resolves a transfer to an ephemeral URL only from a catalog whose exact bytes
 * were verified against a digest supplied by a trusted app configuration.
 *
 * The resolver does not fetch catalogs, persist URLs, log URLs, or mutate transfer
 * state. The caller owns catalog acquisition and must keep the digest trust root
 * outside the untrusted catalog itself.
 */
internal class ModelAssetSourceResolver(
    allowedSourceHosts: Set<String>
) {
    private val normalizedAllowedSourceHosts = allowedSourceHosts.map { it.lowercase(Locale.ROOT) }.toSet()
    data class ResolvedSource internal constructor(
        val asset: ModelAssetManifest.Asset,
        val sourceUrl: String,
        val allowedHosts: Set<String>
    )

    init {
        require(normalizedAllowedSourceHosts.isNotEmpty()) { "At least one trusted source host is required" }
        require(allowedSourceHosts.all(::isValidHost)) { "Invalid trusted source host" }
    }

    /**
     * Resolve only an exact asset identity and immutable byte contract.
     * Signed query parameters may exist in sourceUrl, but the returned value is
     * ephemeral and must never be copied into JobInfo, SQLite, logs or notices.
     */
    fun resolve(
        catalog: ModelAssetManifest.VerifiedCatalog,
        transfer: ModelAssetTransferRecord
    ): ResolvedSource {
        require(transfer.state in RESOLVABLE_STATES) { "Transfer state cannot resolve a source" }

        val asset = catalog.catalog.assets.singleOrNull {
            it.assetId == transfer.assetId && it.version == transfer.version
        } ?: throw IllegalArgumentException("ASSET_NOT_IN_VERIFIED_CATALOG")

        require(asset.byteLength == transfer.expectedBytes) {
            "ASSET_SIZE_DOES_NOT_MATCH_TRANSFER"
        }
        require(asset.sha256.equals(transfer.expectedSha256, ignoreCase = true)) {
            "ASSET_DIGEST_DOES_NOT_MATCH_TRANSFER"
        }

        val uri = runCatching { URI(asset.sourceUrl) }.getOrNull()
            ?: throw IllegalArgumentException("INVALID_ASSET_SOURCE")
        val host = uri.host?.lowercase(Locale.ROOT)
            ?: throw IllegalArgumentException("INVALID_ASSET_SOURCE_HOST")
        require(uri.scheme.equals("https", ignoreCase = true)) {
            "ASSET_SOURCE_MUST_USE_HTTPS"
        }
        require(uri.userInfo == null && uri.fragment == null) {
            "ASSET_SOURCE_CONTAINS_FORBIDDEN_COMPONENTS"
        }
        require(uri.port == -1 || uri.port == 443) {
            "ASSET_SOURCE_PORT_NOT_ALLOWED"
        }
        require(host in normalizedAllowedSourceHosts) {
            "ASSET_SOURCE_HOST_NOT_ALLOWLISTED"
        }

        return ResolvedSource(
            asset = asset,
            sourceUrl = asset.sourceUrl,
            allowedHosts = normalizedAllowedSourceHosts
        )
    }

    companion object {
        private val RESOLVABLE_STATES = setOf(
            ModelAssetTransferRecord.State.QUEUED,
            ModelAssetTransferRecord.State.PROBING,
            ModelAssetTransferRecord.State.DOWNLOADING,
            ModelAssetTransferRecord.State.PAUSED
        )

        private fun Char.isAsciiAlphaNumeric(): Boolean =
            this in 'a'..'z' || this in '0'..'9'

        private fun isValidHost(value: String): Boolean {
            val host = value.trim()
            if (host != value || host.isEmpty() || host.length > 253) return false
            if (host != host.lowercase(Locale.ROOT)) return false
            if (host.startsWith(".") || host.endsWith(".") || ".." in host) return false
            return host.split('.').all { label ->
                label.isNotEmpty() && label.length <= 63 &&
                    label.first().isAsciiAlphaNumeric() && label.last().isAsciiAlphaNumeric() &&
                    label.all { it.isAsciiAlphaNumeric() || it == '-' }
            }
        }
    }
}
