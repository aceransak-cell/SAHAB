package com.sahab.assistant

import java.io.ByteArrayInputStream
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssetFileStoreTest {
    private val root = Files.createTempDirectory("sahab-model-transfer").toFile()
    private val store = ModelAssetFileStore(root)

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    @Test
    fun appendSyncsBytesBeforeReturningCheckpoint() {
        val record = downloadingRecord()
        val result = store.append(record, ByteArrayInputStream(PAYLOAD), nowEpochMillis = 3)

        assertEquals(5L, result.downloadedBytes)
        assertEquals(5L, result.bytesWritten)
        assertEquals(5L, store.partialFile(record).length())

        val checkpointed = record.recordProgress(result.downloadedBytes, 3)
        assertEquals(
            ModelAssetFileStore.Reconciliation.MATCHED,
            store.reconcile(checkpointed)
        )
    }

    @Test
    fun boundedAppendsCreateIndependentDurableCheckpoints() {
        val firstRecord = downloadingRecord()
        val first = store.append(
            firstRecord,
            ByteArrayInputStream(PAYLOAD),
            nowEpochMillis = 3,
            maxBytes = 2L
        )

        assertEquals(2L, first.downloadedBytes)
        assertEquals(2L, first.bytesWritten)
        assertEquals(2L, store.partialFile(firstRecord).length())

        val secondRecord = firstRecord.recordProgress(first.downloadedBytes, 3)
        val second = store.append(
            secondRecord,
            ByteArrayInputStream(PAYLOAD.copyOfRange(2, PAYLOAD.size)),
            nowEpochMillis = 4,
            maxBytes = 3L
        )

        assertEquals(5L, second.downloadedBytes)
        assertEquals(3L, second.bytesWritten)
        assertEquals(5L, store.partialFile(secondRecord).length())
        assertEquals(
            ModelAssetFileStore.Reconciliation.MATCHED,
            store.reconcile(secondRecord.recordProgress(second.downloadedBytes, 5))
        )
    }

    @Test
    fun boundedAppendDoesNotConsumeBytesBeyondItsCheckpoint() {
        val record = downloadingRecord()
        val input = ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5))
        val result = store.append(record, input, nowEpochMillis = 3, maxBytes = 2L)

        assertEquals(2L, result.bytesWritten)
        assertEquals(3, input.available())
    }

    @Test
    fun reconcileTruncatesBytesWrittenAfterLastDatabaseCheckpoint() {
        val record = downloadingRecord()
        store.partialFile(record).writeBytes(PAYLOAD)

        assertEquals(
            ModelAssetFileStore.Reconciliation.TRUNCATED_UNCOMMITTED_TAIL,
            store.reconcile(record)
        )
        assertEquals(0L, store.partialFile(record).length())
    }

    @Test
    fun reconcileReportsFileShorterThanDurableCheckpoint() {
        val record = downloadingRecord().recordProgress(4, 3)
        store.partialFile(record).writeBytes(byteArrayOf(1, 2))

        assertEquals(
            ModelAssetFileStore.Reconciliation.SHORTER_THAN_CHECKPOINT,
            store.reconcile(record)
        )
        assertEquals(2L, store.partialFile(record).length())
    }

    @Test
    fun digestIsCalculatedAsStreamAndMatchesManifest() {
        val record = downloadingRecord()
            .recordProgress(5, 3)
            .transitionTo(ModelAssetTransferRecord.State.VERIFYING, 4)
        store.partialFile(record).writeBytes(PAYLOAD)

        assertEquals(SHA256_HELLO, store.calculateSha256(record))
        assertTrue(store.partialFile(record).isFile)
    }

    @Test
    fun startupRecognizesVerifiedFinalAfterPromotionCrash() {
        val record = readyRecord()
        store.installedFile(record).writeBytes(PAYLOAD)
        store.partialFile(record).writeBytes(PAYLOAD)

        assertEquals(
            ModelAssetFileStore.StartupReconciliation.VERIFIED_FINAL_AND_PARTIAL_PRESENT,
            store.reconcileStartup(record)
        )
        assertEquals(ModelAssetTransferRecord.State.READY_TO_INSTALL, record.state)
        assertTrue(store.installedFile(record).isFile)
        assertTrue(store.partialFile(record).isFile)
    }

    @Test
    fun startupDoesNotAcceptOrDeleteInvalidFinalFile() {
        val record = readyRecord()
        val finalFile = store.installedFile(record)
        finalFile.writeBytes(byteArrayOf(1, 2, 3, 4, 5))

        assertEquals(
            ModelAssetFileStore.StartupReconciliation.INVALID_FINAL_PRESENT,
            store.reconcileStartup(record)
        )
        assertTrue(finalFile.isFile)
        assertEquals(5L, finalFile.length())
    }

    @Test(expected = IllegalArgumentException::class)
    fun appendRejectsBytesBeyondManifestLength() {
        store.append(
            downloadingRecord(),
            ByteArrayInputStream(byteArrayOf(1, 2, 3, 4, 5, 6)),
            nowEpochMillis = 3
        )
    }

    private fun readyRecord(): ModelAssetTransferRecord =
        downloadingRecord()
            .recordProgress(5, 3)
            .transitionTo(ModelAssetTransferRecord.State.VERIFYING, 4)
            .verifySha256(SHA256_HELLO, 5)
            .transitionTo(ModelAssetTransferRecord.State.READY_TO_INSTALL, 6)

    private fun downloadingRecord(): ModelAssetTransferRecord =
        ModelAssetTransferRecord(
            transferId = "transfer-test-1",
            assetId = "sahab-test-model",
            version = "1.0.0",
            expectedBytes = 5,
            expectedSha256 = SHA256_HELLO
        ).transitionTo(ModelAssetTransferRecord.State.PROBING, 1)
            .transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 2)

    companion object {
        private val PAYLOAD = "hello".toByteArray(Charsets.UTF_8)
        private const val SHA256_HELLO =
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824"
    }
}
