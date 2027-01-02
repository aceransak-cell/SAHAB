package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class ModelAssetTransferRecordTest {
    private fun record(
        state: ModelAssetTransferRecord.State = ModelAssetTransferRecord.State.QUEUED,
        downloaded: Long = 0L,
        validator: ModelAssetTransferPolicy.Validator? = null,
        failure: String? = null
    ) = ModelAssetTransferRecord(
        transferId = "transfer-1",
        assetId = "arabic-intent-model",
        version = "1.0",
        expectedBytes = 1_000L,
        expectedSha256 = "a".repeat(64),
        downloadedBytes = downloaded,
        validator = validator,
        state = state,
        failureCode = failure
    )

    private val validator = ModelAssetTransferPolicy.Validator(etag = "\"asset-v1\"")

    @Test
    fun enforcesExpectedHashAndByteBounds() {
        assertThrows(IllegalArgumentException::class.java) {
            record().copy(expectedSha256 = "bad")
        }
        assertThrows(IllegalArgumentException::class.java) {
            record().copy(downloadedBytes = 1_001L)
        }
    }

    @Test
    fun acceptsOnlyDeclaredLifecycleTransitions() {
        val probing = record().transitionTo(ModelAssetTransferRecord.State.PROBING, 1L)
        val downloading = probing.transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 2L)
        assertEquals(ModelAssetTransferRecord.State.DOWNLOADING, downloading.state)
        assertThrows(IllegalArgumentException::class.java) {
            record().transitionTo(ModelAssetTransferRecord.State.INSTALLED, 1L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            record(state = ModelAssetTransferRecord.State.CANCELLED)
                .transitionTo(ModelAssetTransferRecord.State.PROBING, 1L)
        }
    }

    @Test
    fun progressIsMonotonicAndCannotExceedManifestSize() {
        val downloading = record()
            .transitionTo(ModelAssetTransferRecord.State.PROBING, 1L)
            .transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 2L)
        val advanced = downloading.recordProgress(500L, 3L)
        assertEquals(500L, advanced.downloadedBytes)
        // recordProgress returns a new record; the monotonicity check must run
        // against the record that already carries the advanced progress.
        assertThrows(IllegalArgumentException::class.java) {
            advanced.recordProgress(400L, 3L)
        }
        assertThrows(IllegalArgumentException::class.java) {
            downloading.recordProgress(1_001L, 3L)
        }
    }

    @Test
    fun processDeathMovesActiveWorkToPausedAndRequiresRevalidation() {
        val interrupted = record(state = ModelAssetTransferRecord.State.DOWNLOADING, downloaded = 400L)
            .recoverAfterProcessDeath(10L)
        assertEquals(ModelAssetTransferRecord.State.PAUSED, interrupted.state)
        assertEquals(400L, interrupted.downloadedBytes)
        assertEquals(
            ModelAssetTransferRecord.RECOVERY_REVALIDATION_REQUIRED,
            interrupted.failureCode
        )
    }

    @Test
    fun restartFromZeroDropsOldProgressAndRemoteValidator() {
        val reset = record(
            state = ModelAssetTransferRecord.State.PAUSED,
            downloaded = 400L,
            validator = validator
        ).restartFromZero(5L, "REMOTE_OBJECT_CHANGED")
        assertEquals(ModelAssetTransferRecord.State.PROBING, reset.state)
        assertEquals(0L, reset.downloadedBytes)
        assertNull(reset.validator)
        assertNull(reset.failureCode)
        assertEquals("REMOTE_OBJECT_CHANGED", reset.lastResetReasonCode)
    }

    @Test
    fun failedTransitionRequiresStableReasonCodeAndCanBeRetried() {
        val downloading = record()
            .transitionTo(ModelAssetTransferRecord.State.PROBING, 1L)
            .transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 2L)
        assertThrows(IllegalArgumentException::class.java) {
            downloading.transitionTo(ModelAssetTransferRecord.State.FAILED, 3L)
        }
        val failed = downloading.transitionTo(
            ModelAssetTransferRecord.State.FAILED,
            3L,
            "NETWORK_TIMEOUT"
        )
        val retry = failed.restartFromZero(4L, "RETRY_FROM_ZERO")
        assertEquals(ModelAssetTransferRecord.State.PROBING, retry.state)
        assertEquals(0L, retry.downloadedBytes)
    }

    @Test
    fun verificationAndInstallationRequireAllExpectedBytes() {
        val partial = record(state = ModelAssetTransferRecord.State.DOWNLOADING, downloaded = 999L)
        assertThrows(IllegalArgumentException::class.java) {
            partial.transitionTo(ModelAssetTransferRecord.State.VERIFYING, 2L)
        }
        val verifying = record(state = ModelAssetTransferRecord.State.DOWNLOADING, downloaded = 1_000L)
            .transitionTo(ModelAssetTransferRecord.State.VERIFYING, 2L)
        assertThrows(IllegalArgumentException::class.java) {
            verifying.transitionTo(ModelAssetTransferRecord.State.READY_TO_INSTALL, 3L)
        }
        val ready = verifying.verifySha256("a".repeat(64), 3L)
            .transitionTo(ModelAssetTransferRecord.State.READY_TO_INSTALL, 4L)
        val installed = ready.transitionTo(ModelAssetTransferRecord.State.INSTALLED, 5L)
        assertEquals(ModelAssetTransferRecord.State.INSTALLED, installed.state)
    }


    @Test
    fun digestMismatchFailsAndCannotBeInstalled() {
        val verifying = record(state = ModelAssetTransferRecord.State.DOWNLOADING, downloaded = 1_000L)
            .transitionTo(ModelAssetTransferRecord.State.VERIFYING, 2L)
        val failed = verifying.verifySha256("b".repeat(64), 3L)
        assertEquals(ModelAssetTransferRecord.State.FAILED, failed.state)
        assertEquals("SHA256_MISMATCH", failed.failureCode)
        assertThrows(IllegalArgumentException::class.java) {
            failed.transitionTo(ModelAssetTransferRecord.State.INSTALLED, 4L)
        }
    }

    @Test
    fun timestampsCannotMoveBackwards() {
        val probing = record().transitionTo(ModelAssetTransferRecord.State.PROBING, 10L)
        assertThrows(IllegalArgumentException::class.java) {
            probing.transitionTo(ModelAssetTransferRecord.State.DOWNLOADING, 9L)
        }
    }
}
