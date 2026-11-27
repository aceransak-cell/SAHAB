package com.sahab.assistant

import java.io.ByteArrayInputStream
import java.net.URI
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssetHttpTransportTest {
    private val root = Files.createTempDirectory("sahab-http-transport").toFile()
    private val fileStore = ModelAssetFileStore(root)
    private lateinit var current: ModelAssetTransferStore.VersionedTransfer

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    @Test
    fun acceptsExactHttpsFullResponseAndUsesIdentityEncoding() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        current = transfer(expectedBytes = payload.size.toLong())
        val connection = FakeConnection(
            code = 200,
            headers = mapOf("Content-Length" to "5", "ETag" to "\"model-v1\""),
            payload = payload
        )
        val factory = FakeFactory(connection)
        val result = transport(factory).download(current, "https://models.example/model.bin", 4L)

        assertEquals(ModelAssetHttpTransport.Status.COMPLETE, result.status)
        assertEquals(5L, result.bytesCommitted)
        assertEquals("\"model-v1\"", result.latest?.record?.validator?.etag)
        assertEquals("identity", connection.requestHeaders["Accept-Encoding"])
        assertFalse(connection.requestHeaders.containsKey("Range"))
        assertTrue(connection.disconnected)
        assertEquals(payload.toList(), fileStore.partialFile(current.record).readBytes().toList())
    }

    @Test
    fun resumesWithExactRangeAndIfRangeValidator() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        current = transfer(
            expectedBytes = 5L,
            downloadedBytes = 2L,
            validator = ModelAssetTransferPolicy.Validator(etag = "\"model-v1\"")
        )
        fileStore.partialFile(current.record).writeBytes(byteArrayOf(1, 2))
        val connection = FakeConnection(
            code = 206,
            headers = mapOf(
                "Content-Length" to "3",
                "Content-Range" to "bytes 2-4/5",
                "ETag" to "\"model-v1\""
            ),
            payload = payload.copyOfRange(2, 5)
        )
        val factory = FakeFactory(connection)
        val result = transport(factory).download(current, "https://models.example/model.bin", 5L)

        assertEquals(ModelAssetHttpTransport.Status.COMPLETE, result.status)
        assertEquals("bytes=2-4", connection.requestHeaders["Range"])
        assertEquals("\"model-v1\"", connection.requestHeaders["If-Range"])
        assertEquals(payload.toList(), fileStore.partialFile(current.record).readBytes().toList())
    }

    @Test
    fun rejectsHttpsDowngradeBeforeOpeningRedirectTarget() {
        current = transfer(expectedBytes = 5L)
        val connection = FakeConnection(
            code = 302,
            headers = mapOf("Location" to "http://attacker.example/model.bin")
        )
        val factory = FakeFactory(connection)
        val result = transport(factory).download(current, "https://models.example/model.bin", 4L)

        assertEquals(ModelAssetHttpTransport.Status.REDIRECT_REJECTED, result.status)
        assertEquals("HTTPS_REDIRECT_REQUIRED", result.reasonCode)
        assertEquals(1, factory.opened.size)
        assertTrue(connection.disconnected)
    }

    @Test
    fun rejectsMalformedContentLengthBeforeReadingBody() {
        current = transfer(expectedBytes = 5L)
        val connection = FakeConnection(
            code = 200,
            headers = mapOf("Content-Length" to "not-a-number"),
            payload = byteArrayOf(1, 2, 3, 4, 5)
        )
        val result = transport(FakeFactory(connection))
            .download(current, "https://models.example/model.bin", 4L)

        assertEquals(ModelAssetHttpTransport.Status.RESPONSE_REJECTED, result.status)
        assertEquals("NEGATIVE_CONTENT_LENGTH", result.reasonCode)
        assertEquals(0L, result.bytesCommitted)
        assertTrue(fileStore.partialFile(current.record).length() == 0L)
    }

    @Test
    fun detectsBodyLongerThanValidatedContentRange() {
        current = transfer(
            expectedBytes = 5L,
            downloadedBytes = 2L,
            validator = ModelAssetTransferPolicy.Validator(etag = "\"model-v1\"")
        )
        fileStore.partialFile(current.record).writeBytes(byteArrayOf(1, 2))
        val connection = FakeConnection(
            code = 206,
            headers = mapOf(
                "Content-Length" to "3",
                "Content-Range" to "bytes 2-4/5",
                "ETag" to "\"model-v1\""
            ),
            payload = byteArrayOf(3, 4, 5, 6)
        )
        val result = transport(FakeFactory(connection))
            .download(current, "https://models.example/model.bin", 5L)

        assertEquals(ModelAssetHttpTransport.Status.OVERLONG_RESPONSE_BODY, result.status)
        assertEquals(3L, result.bytesCommitted)
    }

    @Test
    fun followsHttpsRedirectWithoutForwardingCredentialsOrCookies() {
        current = transfer(expectedBytes = 5L)
        val redirect = FakeConnection(
            code = 302,
            headers = mapOf("Location" to "https://cdn.example/model.bin")
        )
        val destination = FakeConnection(
            code = 200,
            headers = mapOf("Content-Length" to "5"),
            payload = byteArrayOf(1, 2, 3, 4, 5)
        )
        val factory = FakeFactory(redirect, destination)
        val result = transport(factory).download(current, "https://models.example/model.bin", 4L)

        assertEquals(ModelAssetHttpTransport.Status.COMPLETE, result.status)
        assertEquals(2, factory.opened.size)
        assertEquals("https", factory.opened.last().scheme)
        assertFalse(destination.requestHeaders.containsKey("Authorization"))
        assertFalse(destination.requestHeaders.containsKey("Proxy-Authorization"))
        assertEquals("", destination.requestHeaders["Cookie"])
        assertTrue(redirect.disconnected)
        assertTrue(destination.disconnected)
    }

    @Test
    fun acceptsRedirectOnlyWhenBothHostsAreInVerifiedAllowlist() {
        current = transfer(expectedBytes = 5L)
        val redirect = FakeConnection(
            code = 302,
            headers = mapOf("Location" to "https://cdn.example/model.bin")
        )
        val destination = FakeConnection(
            code = 200,
            headers = mapOf("Content-Length" to "5"),
            payload = byteArrayOf(1, 2, 3, 4, 5)
        )
        val factory = FakeFactory(redirect, destination)
        val result = transport(factory).download(
            transfer = current,
            sourceUrl = "https://models.example/model.bin",
            nowEpochMillis = 4L,
            allowedRedirectHosts = setOf("models.example", "cdn.example")
        )

        assertEquals(ModelAssetHttpTransport.Status.COMPLETE, result.status)
        assertEquals(2, factory.opened.size)
    }

    @Test
    fun rejectsHttpsRedirectOutsideVerifiedSourceAllowlist() {
        current = transfer(expectedBytes = 5L)
        val redirect = FakeConnection(
            code = 302,
            headers = mapOf("Location" to "https://untrusted.example/model.bin")
        )
        val factory = FakeFactory(redirect)
        val result = transport(factory).download(
            transfer = current,
            sourceUrl = "https://models.example/model.bin",
            nowEpochMillis = 4L,
            allowedRedirectHosts = setOf("models.example", "cdn.example")
        )

        assertEquals(ModelAssetHttpTransport.Status.REDIRECT_REJECTED, result.status)
        assertEquals("REDIRECT_HOST_NOT_ALLOWLISTED", result.reasonCode)
        assertEquals(1, factory.opened.size)
        assertTrue(redirect.disconnected)
    }

    @Test
    fun rejectsNonDefaultPortOnAllowlistedRedirectHost() {
        current = transfer(expectedBytes = 5L)
        val redirect = FakeConnection(
            code = 302,
            headers = mapOf("Location" to "https://cdn.example:8443/model.bin")
        )
        val factory = FakeFactory(redirect)
        val result = transport(factory).download(
            transfer = current,
            sourceUrl = "https://models.example/model.bin",
            nowEpochMillis = 4L,
            allowedRedirectHosts = setOf("models.example", "cdn.example")
        )

        assertEquals(ModelAssetHttpTransport.Status.REDIRECT_REJECTED, result.status)
        assertEquals("HTTPS_REDIRECT_REQUIRED", result.reasonCode)
        assertEquals(1, factory.opened.size)
    }

    @Test
    fun requestsRestartWhenResumeValidatorChanges() {
        current = transfer(
            expectedBytes = 5L,
            downloadedBytes = 2L,
            validator = ModelAssetTransferPolicy.Validator(etag = "\"model-v1\"")
        )
        fileStore.partialFile(current.record).writeBytes(byteArrayOf(1, 2))
        val connection = FakeConnection(
            code = 206,
            headers = mapOf(
                "Content-Length" to "3",
                "Content-Range" to "bytes 2-4/5",
                "ETag" to "\"model-v2\""
            ),
            payload = byteArrayOf(3, 4, 5)
        )
        val result = transport(FakeFactory(connection))
            .download(current, "https://models.example/model.bin", 5L)

        assertEquals(ModelAssetHttpTransport.Status.RESTART_REQUIRED, result.status)
        assertEquals("REMOTE_VALIDATOR_CHANGED", result.reasonCode)
        assertEquals(2L, fileStore.partialFile(current.record).length())
    }

    @Test
    fun reportsShortBodyWithoutClaimingTransferComplete() {
        current = transfer(expectedBytes = 5L)
        val connection = FakeConnection(
            code = 200,
            headers = mapOf("Content-Length" to "5", "ETag" to "\\"model-v1\\""),
            payload = byteArrayOf(1, 2, 3)
        )
        val result = transport(FakeFactory(connection))
            .download(current, "https://models.example/model.bin", 4L)

        assertEquals(ModelAssetHttpTransport.Status.SHORT_RESPONSE_BODY, result.status)
        assertEquals(3L, result.bytesCommitted)
        assertEquals(3L, result.latest?.record?.downloadedBytes)
        assertEquals("\"model-v1\"", result.latest?.record?.validator?.etag)
    }

    private fun transport(factory: FakeFactory) = ModelAssetHttpTransport(
        checkpointWriter = writer(),
        connectionFactory = factory
    )

    private fun writer() = ModelAssetTransferCheckpointWriter(
        loadTransfer = { current },
        commitRecord = { next, expectedRevision ->
            if (current.revision != expectedRevision) {
                null
            } else {
                val revision = expectedRevision + 1L
                current = ModelAssetTransferStore.VersionedTransfer(next, revision)
                revision
            }
        },
        fileStore = fileStore
    )

    private fun transfer(
        expectedBytes: Long,
        downloadedBytes: Long = 0L,
        validator: ModelAssetTransferPolicy.Validator? = null
    ): ModelAssetTransferStore.VersionedTransfer {
        var record = ModelAssetTransferRecord(
            transferId = "http-transfer",
            assetId = "http-model",
            version = "1.0",
            expectedBytes = expectedBytes,
            expectedSha256 = "a".repeat(64)
        ).transitionTo(ModelAssetTransferRecord.State.PROBING, 1L)
        if (validator != null) record = record.withValidator(validator, 2L)
        record = record.transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 3L)
        if (downloadedBytes > 0L) record = record.recordProgress(downloadedBytes, 4L)
        return ModelAssetTransferStore.VersionedTransfer(record, 0L)
    }

    private class FakeFactory(vararg connections: FakeConnection) :
        ModelAssetHttpTransport.ConnectionFactory {
        private val queue = ArrayDeque(connections.toList())
        val opened = mutableListOf<URI>()

        override fun open(uri: URI): ModelAssetHttpTransport.Connection {
            opened += uri
            return queue.removeFirst()
        }
    }

    private class FakeConnection(
        private val code: Int,
        private val headers: Map<String, String> = emptyMap(),
        payload: ByteArray = byteArrayOf()
    ) : ModelAssetHttpTransport.Connection {
        private val payload = payload.copyOf()
        val requestHeaders = linkedMapOf<String, String>()
        var disconnected = false
        override var connectTimeout: Int = 0
        override var readTimeout: Int = 0
        override var useCaches: Boolean = true
        override var allowUserInteraction: Boolean = true
        override var instanceFollowRedirects: Boolean = true

        override fun setRequestMethod(method: String) {
            assertEquals("GET", method)
        }

        override fun setRequestProperty(name: String, value: String) {
            requestHeaders[name] = value
        }

        override fun responseCode(): Int = code
        override fun header(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        override fun body() = ByteArrayInputStream(payload)
        override fun disconnect() {
            disconnected = true
        }
    }
}
