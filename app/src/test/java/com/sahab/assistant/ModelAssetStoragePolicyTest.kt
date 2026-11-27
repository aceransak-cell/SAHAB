package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelAssetStoragePolicyTest {
    private fun request(
        availableStorageBytes: Long? = 2_000L,
        availableRamBytes: Long? = 2_000L,
        alreadyDownloadedBytes: Long = 0L,
        promotionCopyBytes: Long = 0L,
        contextCacheRamBytes: Long = 300L
    ) = ModelAssetStoragePolicy.Request(
        assetBytes = 1_000L,
        alreadyDownloadedBytes = alreadyDownloadedBytes,
        availableStorageBytes = availableStorageBytes,
        storageReserveBytes = 200L,
        promotionCopyBytes = promotionCopyBytes,
        modelWeightRamBytes = 700L,
        runtimeOverheadRamBytes = 200L,
        contextCacheRamBytes = contextCacheRamBytes,
        availableRamBytes = availableRamBytes,
        ramReserveBytes = 100L
    )

    @Test
    fun acceptsWhenBothStorageAndPeakRamFit() {
        val result = ModelAssetStoragePolicy.evaluate(request())
        assertEquals(ModelAssetStoragePolicy.Status.READY, result.status)
        assertEquals(1_200L, result.requiredStorageBytes)
        assertEquals(1_300L, result.requiredRamBytes)
        assertTrue(result.canProceed)
    }

    @Test
    fun countsOnlyRemainingDownloadAndOptionalPromotionCopy() {
        val result = ModelAssetStoragePolicy.evaluate(
            request(alreadyDownloadedBytes = 400L, promotionCopyBytes = 500L)
        )
        assertEquals(1_300L, result.requiredStorageBytes)
        assertEquals(ModelAssetStoragePolicy.Status.READY, result.status)
    }

    @Test
    fun rejectsInsufficientStorageEvenWhenRamFits() {
        val result = ModelAssetStoragePolicy.evaluate(
            request(availableStorageBytes = 1_199L)
        )
        assertEquals(ModelAssetStoragePolicy.Status.INSUFFICIENT_STORAGE, result.status)
        assertEquals(1L, result.storageShortfallBytes)
        assertFalse(result.canProceed)
    }

    @Test
    fun rejectsInsufficientPeakRamEvenWhenStorageFits() {
        val result = ModelAssetStoragePolicy.evaluate(
            request(availableRamBytes = 1_299L)
        )
        assertEquals(ModelAssetStoragePolicy.Status.INSUFFICIENT_MEMORY, result.status)
        assertEquals(1L, result.ramShortfallBytes)
    }

    @Test
    fun missingCapacityNeverMeansReady() {
        val result = ModelAssetStoragePolicy.evaluate(
            request(availableStorageBytes = null)
        )
        assertEquals(ModelAssetStoragePolicy.Status.UNKNOWN_CAPACITY, result.status)
        assertFalse(result.canProceed)
    }

    @Test
    fun rejectsNegativeAndOutOfRangeMeasurements() {
        assertEquals(
            ModelAssetStoragePolicy.Status.INVALID_ESTIMATE,
            ModelAssetStoragePolicy.evaluate(request(alreadyDownloadedBytes = 1_001L)).status
        )
        assertEquals(
            ModelAssetStoragePolicy.Status.INVALID_ESTIMATE,
            ModelAssetStoragePolicy.evaluate(request(availableRamBytes = -1L)).status
        )
    }

    @Test
    fun rejectsArithmeticOverflowInsteadOfWrappingCapacity() {
        val invalid = request().copy(
            runtimeOverheadRamBytes = Long.MAX_VALUE,
            contextCacheRamBytes = 1L
        )
        assertEquals(
            ModelAssetStoragePolicy.Status.INVALID_ESTIMATE,
            ModelAssetStoragePolicy.evaluate(invalid).status
        )
    }
}
