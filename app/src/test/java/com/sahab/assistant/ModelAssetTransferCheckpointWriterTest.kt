package com.sahab.assistant

import java.io.ByteArrayInputStream
import java.nio.file.Files
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssetTransferCheckpointWriterTest {
    private val root = Files.createTempDirectory("sahab-checkpoint-writer").toFile()
    private val fileStore = ModelAssetFileStore(root)
    private var current: ModelAssetTransferStore.VersionedTransfer = initialVersioned()

    @After
    fun cleanup() {
        root.deleteRecursively()
    }

    @Test
    fun commitsEachBoundedSliceBeforeAdvancingToTheNext() {
        val payload = ByteArray(150_000) { (it % 251).toByte() }
        val writer = writer()
        val report = writer.append(
            initial(),
            ByteArrayInputStream(payload),
            nowEpochMillis = 10L,
            chunkBytes = 64L * 1024L
        )

        assertEquals(ModelAssetTransferCheckpointWriter.Status.COMPLETE, report.status)
        assertEquals(payload.size.toLong(), report.bytesWritten)
        assertEquals(3, report.checkpointsCommitted)
        assertEquals(payload.size.toLong(), report.latest?.record?.downloadedBytes)
        assertEquals(payload.size.toLong(), fileStore.partialFile(initial().record).length())
        assertEquals(3L, report.latest?.revision)
    }

    @Test
    fun rollsBackUncommittedFileTailWhenPauseWinsCasRace() {
        val writer = ModelAssetTransferCheckpointWriter(
            loadTransfer = { current },
            commitRecord = { _, _ ->
                val paused = current.record.transitionTo(
                    ModelAssetTransferRecord.State.PAUSED,
                    nowEpochMillis = 11L
                )
                current = ModelAssetTransferStore.VersionedTransfer(paused, current.revision + 1L)
                null
            },
            fileStore = fileStore
        )

        val report = writer.append(
            initial(),
            ByteArrayInputStream(ByteArray(80_000) { 7 }),
            nowEpochMillis = 10L,
            chunkBytes = 64L * 1024L
        )

        assertEquals(
            ModelAssetTransferCheckpointWriter.Status.REVISION_CONFLICT_ROLLED_BACK,
            report.status
        )
        assertEquals(ModelAssetTransferRecord.State.PAUSED, report.latest?.record?.state)
        assertEquals(0L, report.latest?.record?.downloadedBytes)
        assertEquals(0L, fileStore.partialFile(initial().record).length())
    }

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

    private fun initial() = initialVersioned()

    private fun initialVersioned(): ModelAssetTransferStore.VersionedTransfer {
        val record = ModelAssetTransferRecord(
            transferId = "checkpoint-test",
            assetId = "sahab-checkpoint",
            version = "1.0",
            expectedBytes = 150_000L,
            expectedSha256 = "a".repeat(64)
        ).transitionTo(ModelAssetTransferRecord.State.PROBING, 1L)
            .transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 2L)
        return ModelAssetTransferStore.VersionedTransfer(record, 0L)
    }
}
