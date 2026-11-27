package com.sahab.assistant

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelAssetManifestTest {
    private fun validManifest(overrides: Map<String, Any> = emptyMap()): String {
        val asset = JSONObject()
            .put("assetId", "sahab.arabic.small")
            .put("version", "1.0.0")
            .put("kind", "LANGUAGE_MODEL")
            .put("fileName", "arabic-small.gguf")
            .put("byteLength", 400_000_000L)
            .put("sha256", "a".repeat(64))
            .put("sourceUrl", "https://models.example.org/arabic-small.gguf")
            .put("licenseId", "Apache-2.0")
            .put("licenseUrl", "https://licenses.example.org/apache-2.0")
            .put("runtimeId", "llama.cpp")
            .put("minimumAppVersion", "0.43.11")
            .put("estimatedRamBytes", 1_200_000_000L)
            .put("requiredFreeStorageBytes", 450_000_000L)
            .put("contextLength", 4096)
            .put("modalities", org.json.JSONArray().put("text").put("arabic"))
        overrides.forEach { (key, value) -> asset.put(key, value) }
        return JSONObject()
            .put("schemaVersion", ModelAssetManifest.SUPPORTED_SCHEMA_VERSION)
            .put("assets", org.json.JSONArray().put(asset))
            .toString()
    }

    @Test
    fun parsesValidCatalogWithoutLoadingModelBytes() {
        val catalog = ModelAssetManifest.parse(validManifest())
        assertEquals(1, catalog.assets.size)
        assertEquals("sahab.arabic.small", catalog.assets.single().assetId)
        assertEquals(400_000_000L, catalog.assets.single().byteLength)
        assertEquals(listOf("text", "arabic"), catalog.assets.single().modalities)
    }

    @Test
    fun rejectsNonHttpsSourceAndLicenseUrls() {
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("sourceUrl" to "http://models.example.org/model.gguf")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("licenseUrl" to "file:///tmp/license")))
        }
    }

    @Test
    fun rejectsPathTraversalAndInvalidDigest() {
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("fileName" to "../model.gguf")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("sha256" to "not-a-hash")))
        }
    }

    @Test
    fun rejectsAssetLargerThanOneGigabyteAndInsufficientStorageEstimate() {
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("byteLength" to 1_000_000_001L)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("requiredFreeStorageBytes" to 100_000L)))
        }
    }

    @Test
    fun rejectsMalformedModalitiesAndUnknownProperties() {
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("modalities" to "text")))
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(validManifest(mapOf("unexpectedExecutableField" to "run")))
        }
    }

    @Test
    fun rejectsDuplicateIdentityAndUnknownSchema() {
        val asset = JSONObject(validManifest()).getJSONArray("assets").getJSONObject(0)
        val duplicate = JSONObject()
            .put("schemaVersion", 1)
            .put("assets", org.json.JSONArray().put(asset).put(JSONObject(asset.toString())))
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(duplicate.toString())
        }
        assertThrows(IllegalArgumentException::class.java) {
            ModelAssetManifest.parse(JSONObject().put("schemaVersion", 99).put("assets", org.json.JSONArray()).toString())
        }
    }
}
