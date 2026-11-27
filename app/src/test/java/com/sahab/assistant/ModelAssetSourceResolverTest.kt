package com.sahab.assistant

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.security.MessageDigest

class ModelAssetSourceResolverTest {
    private val digest = "a".repeat(64)

    private fun manifest(sourceUrl: String = "https://models.example.org/arabic-small.gguf"): String {
        val asset = JSONObject()
            .put("assetId", "sahab.arabic.small")
            .put("version", "1.0.0")
            .put("kind", "LANGUAGE_MODEL")
            .put("fileName", "arabic-small.gguf")
            .put("byteLength", 400_000_000L)
            .put("sha256", digest)
            .put("sourceUrl", sourceUrl)
            .put("licenseId", "Apache-2.0")
            .put("licenseUrl", "https://licenses.example.org/apache-2.0")
            .put("runtimeId", "onnxruntime")
            .put("minimumAppVersion", "0.43.11")
            .put("estimatedRamBytes", 1_200_000_000L)
            .put("requiredFreeStorageBytes", 450_000_000L)
            .put("modalities", JSONArray().put("text"))
        return JSONObject()
            .put("schemaVersion", ModelAssetManifest.SUPPORTED_SCHEMA_VERSION)
            .put("assets", JSONArray().put(asset))
            .toString()
    }

    private fun verifiedCatalog(json: String = manifest()) =
        ModelAssetManifest.verifyAndParse(json, sha256(json))

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun transfer(
        assetId: String = "sahab.arabic.small",
        version: String = "1.0.0",
        bytes: Long = 400_000_000L,
        sha: String = digest,
        state: ModelAssetTransferRecord.State = ModelAssetTransferRecord.State.DOWNLOADING
    ) = ModelAssetTransferRecord(
        transferId = "transfer-001",
        assetId = assetId,
        version = version,
        expectedBytes = bytes,
        expectedSha256 = sha,
        state = state
    )

    @Test
    fun resolvesExactAssetAndReturnsEphemeralSource() {
        val json = manifest()
        val catalog = ModelAssetManifest.verifyAndParse(json, sha256(json))
        val resolved = ModelAssetSourceResolver(setOf("models.example.org"))
            .resolve(catalog, transfer())

        assertEquals("sahab.arabic.small", resolved.asset.assetId)
        assertEquals("https://models.example.org/arabic-small.gguf", resolved.sourceUrl)
    }

    @Test
    fun rejectsCatalogBytesThatDoNotMatchTrustedDigest() {
        val json = manifest()
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.verifyAndParse(json, "b".repeat(64))
        }
    }

    @Test
    fun rejectsAssetIdentitySizeAndDigestMismatches() {
        val resolver = ModelAssetSourceResolver(setOf("models.example.org"))
        val catalog = verifiedCatalog()
        assertThrows(IllegalArgumentException::class.java) {
            resolver.resolve(catalog, transfer(assetId = "different.model"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            resolver.resolve(catalog, transfer(bytes = 10L))
        }
        assertThrows(IllegalArgumentException::class.java) {
            resolver.resolve(catalog, transfer(sha = "b".repeat(64)))
        }
    }

    @Test
    fun rejectsUntrustedHostsAndNonDefaultPorts() {
        val resolver = ModelAssetSourceResolver(setOf("models.example.org"))
        val untrusted = verifiedCatalog(manifest("https://evil.example.org/model.gguf"))
        assertThrows(IllegalArgumentException::class.java) {
            resolver.resolve(untrusted, transfer())
        }
        val nonDefaultPort = verifiedCatalog(manifest("https://models.example.org:8443/model.gguf"))
        assertThrows(IllegalArgumentException::class.java) {
            resolver.resolve(nonDefaultPort, transfer())
        }
    }

    @Test
    fun rejectsNonResolvableTransferStates() {
        val resolver = ModelAssetSourceResolver(setOf("models.example.org"))
        assertThrows(IllegalArgumentException::class.java) {
            resolver.resolve(
                verifiedCatalog(),
                transfer(state = ModelAssetTransferRecord.State.CANCELLED)
            )
        }
    }

    @Test
    fun rejectsInvalidTrustedHostConfiguration() {
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetSourceResolver(setOf(".example.org"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetSourceResolver(emptySet())
        }
    }
}
