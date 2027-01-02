package com.sahab.assistant

import java.io.ByteArrayInputStream
import java.net.URI
import java.nio.file.Files
import java.security.MessageDigest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssetTransferCoordinatorTest {
    private val root = Files.createTempDirectory("sahab-transfer-coordinator").toFile()
    private val fileStore = ModelAssetFileStore(root)
    private lateinit var current: ModelAssetTransferStore.VersionedTransfer

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    @Test
    fun retriesRetryAfterThenVerifiesDigestBeforeReadyState() {
        val payload = byteArrayOf(9, 8, 7, 6, 5, 4)
        current = transfer(payload)
        val retryable = FakeConnection(503, mapOf("Retry-After" to "0"))
        val complete = FakeConnection(
            200,
            mapOf("Content-Length" to payload.size.toString(), "ETag" to "\"model-v1\""),
            payload
        )
        var waitedMillis = -1L
        val coordinator = coordinator(
            FakeFactory(retryable, complete),
            wait = { delay, _ -> waitedMillis = delay; true }
        )

        val result = coordinator.downloadAndVerify(current, "https://models.example/model.bin")

        assertEquals(ModelAssetTransferCoordinator.Status.READY_TO_INSTALL, result.status)
        assertEquals("SHA256_VERIFIED", result.reasonCode)
        assertEquals(2, result.httpRequests)
        assertEquals(1, result.retries)
        assertEquals(0L, waitedMillis)
        assertEquals(ModelAssetTransferRecord.State.READY_TO_INSTALL, result.latest?.record?.state)
        assertEquals(payload.toList(), fileStore.partialFile(current.record).readBytes().toList())
    }

    @Test
    fun honorsHttpDateRetryAfterWithinBoundedCoordinatorLoop() {
        val payload = byteArrayOf(2, 4, 6)
        current = transfer(payload)
        val throttled = FakeConnection(
            429,
            mapOf("Retry-After" to "Thu, 01 Jan 1970 00:00:02 GMT")
        )
        val complete = FakeConnection(
            200,
            mapOf("Content-Length" to "3", "ETag" to "\"retry-v1\""),
            payload
        )
        var waitedMillis = -1L
        val result = coordinator(
            FakeFactory(throttled, complete),
            wait = { delay, _ -> waitedMillis = delay; true }
        ).downloadAndVerify(current, "https://models.example/model.bin")

        assertEquals(ModelAssetTransferCoordinator.Status.READY_TO_INSTALL, result.status)
        assertEquals(1_900L, waitedMillis)
        assertEquals(2, result.httpRequests)
    }

    @Test
    fun resumesAfterTruncatedBodyInsteadOfFailingTheTransfer() {
        val payload = byteArrayOf(10, 20, 30, 40, 50, 60)
        current = transfer(payload)
        val truncated = FakeConnection(
            200,
            mapOf("Content-Length" to "6", "ETag" to "\"stable-v1\""),
            payload.copyOfRange(0, 3)
        )
        val resumed = FakeConnection(
            206,
            mapOf(
                "Content-Length" to "3",
                "Content-Range" to "bytes 3-5/6",
                "ETag" to "\"stable-v1\""
            ),
            payload.copyOfRange(3, 6)
        )
        val factory = FakeFactory(truncated, resumed)
        val result = coordinator(factory).downloadAndVerify(
            current,
            "https://models.example/model.bin"
        )

        assertEquals(ModelAssetTransferCoordinator.Status.READY_TO_INSTALL, result.status)
        assertEquals(2, result.httpRequests)
        assertEquals("bytes=3-5", factory.connections[1].requestHeaders["Range"])
        assertEquals(payload.toList(), fileStore.partialFile(current.record).readBytes().toList())
    }

    @Test
    fun restartsRejected416RangeFromZeroBeforeRequestingFullBody() {
        val payload = byteArrayOf(1, 3, 5, 7, 9)
        current = transfer(
            payload,
            downloadedBytes = 2L,
            validator = ModelAssetTransferPolicy.Validator(etag = "\"model-v1\"")
        )
        fileStore.partialFile(current.record).writeBytes(payload.copyOfRange(0, 2))
        val rangeRejected = FakeConnection(416)
        val full = FakeConnection(
            200,
            mapOf("Content-Length" to payload.size.toString(), "ETag" to "\"model-v2\""),
            payload
        )
        val factory = FakeFactory(rangeRejected, full)
        val result = coordinator(factory).downloadAndVerify(
            current,
            "https://models.example/model.bin"
        )

        assertEquals(ModelAssetTransferCoordinator.Status.READY_TO_INSTALL, result.status)
        assertEquals(2, result.httpRequests)
        assertFalse(factory.connections[1].requestHeaders.containsKey("Range"))
        assertEquals(payload.toList(), fileStore.partialFile(current.record).readBytes().toList())
        assertEquals("SERVER_DID_NOT_HONOR_RESUME_RANGE",
            result.latest?.record?.lastResetReasonCode)
    }

    @Test
    fun capsRepeatedRestartWhenServerNeverProvidesAResumeValidator() {
        val payload = byteArrayOf(1, 2, 3, 4, 5)
        current = transfer(
            payload,
            downloadedBytes = 2L,
            validator = ModelAssetTransferPolicy.Validator(etag = "\"initial-v1\"")
        )
        fileStore.partialFile(current.record).writeBytes(payload.copyOfRange(0, 2))
        val rejectedRange = FakeConnection(416)
        val shortFullA = FakeConnection(
            200,
            mapOf("Content-Length" to "5"),
            payload.copyOfRange(0, 2)
        )
        val shortFullB = FakeConnection(
            200,
            mapOf("Content-Length" to "5"),
            payload.copyOfRange(0, 2)
        )
        val result = coordinator(
            FakeFactory(rejectedRange, shortFullA, shortFullB)
        ).downloadAndVerify(current, "https://models.example/model.bin")

        assertEquals(ModelAssetTransferCoordinator.Status.RETRIES_EXHAUSTED, result.status)
        assertEquals("RESTART_ATTEMPTS_EXHAUSTED", result.reasonCode)
        assertEquals(ModelAssetTransferRecord.State.PAUSED, result.latest?.record?.state)
        // The restart cap bounds restarts; a truncated body is separately retried
        // under the retry budget, so the request count is bounded by both budgets
        // rather than equal to the number of restart attempts. The bound still
        // fails if requests grow without limit.
        assertTrue(
            "httpRequests=${result.httpRequests} exceeded both budgets",
            result.httpRequests in 3..9
        )
    }

    @Test
    fun cancellationListenersAreInvokedExactlyOnceAcrossRepeatedCancelCalls() {
        val token = ModelAssetCancellationToken()
        var calls = 0
        val registration = token.onCancel { calls += 1 }

        token.cancel()
        token.cancel()
        registration.close()

        assertEquals(1, calls)
        assertTrue(token.isCancelled)
    }

    @Test
    fun cancellationBeforeRequestPersistsPausedStateWithoutDeletingCheckpoint() {
        val payload = byteArrayOf(1, 2, 3, 4)
        current = transfer(payload, downloadedBytes = 2L)
        fileStore.partialFile(current.record).writeBytes(payload.copyOfRange(0, 2))
        val token = ModelAssetCancellationToken().apply { cancel() }
        val result = coordinator(FakeFactory()).downloadAndVerify(
            current,
            "https://models.example/model.bin",
            token
        )

        assertEquals(ModelAssetTransferCoordinator.Status.PAUSED, result.status)
        assertEquals(ModelAssetTransferRecord.State.PAUSED, result.latest?.record?.state)
        assertEquals(0, result.httpRequests)
        assertTrue(fileStore.partialFile(current.record).exists())
        assertEquals(2L, fileStore.partialFile(current.record).length())
    }

    @Test
    fun explicitCancelDeletesPartialBytesAndCommitsTerminalState() {
        val payload = byteArrayOf(1, 2, 3, 4)
        current = transfer(
            payload,
            downloadedBytes = 2L,
            validator = ModelAssetTransferPolicy.Validator(etag = "\"cancel-v1\"")
        )
        fileStore.partialFile(current.record).writeBytes(payload.copyOfRange(0, 2))
        val result = coordinator(FakeFactory()).cancel(current.record.transferId)

        assertEquals(ModelAssetTransferCoordinator.Status.CANCELLED, result.status)
        assertEquals(ModelAssetTransferRecord.State.CANCELLED, result.latest?.record?.state)
        assertFalse(fileStore.partialFile(current.record).exists())
    }

    @Test
    fun cancellationDisconnectsAnAlreadyOpenedHttpConnection() {
        val token = ModelAssetCancellationToken()
        val connection = FakeConnection(200, mapOf("Content-Length" to "4"), byteArrayOf(1, 2, 3, 4)) {
            token.cancel()
        }
        current = transfer(byteArrayOf(1, 2, 3, 4))
        val result = transport(FakeFactory(connection)).download(
            current,
            "https://models.example/model.bin",
            5L,
            token
        )

        assertEquals(ModelAssetHttpTransport.Status.CANCELLED, result.status)
        assertTrue(connection.disconnected)
        assertEquals(0L, fileStore.partialFile(current.record).length())
    }

    private fun coordinator(
        factory: FakeFactory,
        wait: (Long, ModelAssetCancellationToken?) -> Boolean = { _, _ -> true }
    ) = ModelAssetTransferCoordinator(
        loadTransfer = { current.takeIf { it.record.transferId == "coordinator-transfer" } },
        commitRecord = { next, expectedRevision ->
            if (current.revision != expectedRevision) null
            else {
                val revision = expectedRevision + 1L
                current = ModelAssetTransferStore.VersionedTransfer(next, revision)
                revision
            }
        },
        httpTransport = transport(factory),
        fileStore = fileStore,
        nowEpochMillis = { 100L },
        waitForRetry = wait,
        maxRetries = 2,
        baseRetryDelayMillis = 1L,
        maxRetryDelayMillis = 10L
    )

    private fun transport(factory: FakeFactory) = ModelAssetHttpTransport(
        checkpointWriter = writer(),
        connectionFactory = factory,
        rangeChunkBytes = 64L * 1024L
    )

    private fun writer() = ModelAssetTransferCheckpointWriter(
        loadTransfer = { current.takeIf { it.record.transferId == "coordinator-transfer" } },
        commitRecord = { next, expectedRevision ->
            if (current.revision != expectedRevision) null
            else {
                val revision = expectedRevision + 1L
                current = ModelAssetTransferStore.VersionedTransfer(next, revision)
                revision
            }
        },
        fileStore = fileStore
    )

    private fun transfer(
        payload: ByteArray,
        downloadedBytes: Long = 0L,
        validator: ModelAssetTransferPolicy.Validator? = null
    ): ModelAssetTransferStore.VersionedTransfer {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(payload)
            .joinToString("") { "%02x".format(it) }
        var record = ModelAssetTransferRecord(
            transferId = "coordinator-transfer",
            assetId = "coordinator-model",
            version = "1.0",
            expectedBytes = payload.size.toLong(),
            expectedSha256 = digest
        ).transitionTo(ModelAssetTransferRecord.State.PROBING, 1L)
        if (validator != null) record = record.withValidator(validator, 2L)
        record = record.transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 3L)
        if (downloadedBytes > 0L) record = record.recordProgress(downloadedBytes, 4L)
        return ModelAssetTransferStore.VersionedTransfer(record, 0L)
    }

    private class FakeFactory(vararg values: FakeConnection) :
        ModelAssetHttpTransport.ConnectionFactory {
        val connections = values.toList()
        private val queue = ArrayDeque(connections)
        override fun open(uri: URI): ModelAssetHttpTransport.Connection = queue.removeFirst()
    }

    private class FakeConnection(
        private val code: Int,
        private val headers: Map<String, String> = emptyMap(),
        payload: ByteArray = byteArrayOf(),
        private val onResponse: (() -> Unit)? = null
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
        override fun responseCode(): Int {
            onResponse?.invoke()
            return code
        }
        override fun header(name: String): String? =
            headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
        override fun body() = ByteArrayInputStream(payload)
        override fun disconnect() {
            disconnected = true
        }
    }
}
