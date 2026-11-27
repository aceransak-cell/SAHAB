package com.sahab.assistant

/**
 * Conservative, pure preflight policy for installing and loading an on-device model.
 *
 * The caller must supply device measurements and runtime-specific memory estimates.
 * Missing capacity data is never interpreted as unlimited capacity.
 */
internal object ModelAssetStoragePolicy {
    enum class Status {
        READY,
        UNKNOWN_CAPACITY,
        INSUFFICIENT_STORAGE,
        INSUFFICIENT_MEMORY,
        INVALID_ESTIMATE
    }

    data class Request(
        val assetBytes: Long,
        val alreadyDownloadedBytes: Long,
        val availableStorageBytes: Long?,
        val storageReserveBytes: Long,
        /** Extra space needed only when promotion copies instead of same-volume atomic rename. */
        val promotionCopyBytes: Long,
        /** Peak model-weight memory, not compressed/download file size. */
        val modelWeightRamBytes: Long,
        val runtimeOverheadRamBytes: Long,
        /** Runtime-measured or catalog-estimated KV/context cache peak. */
        val contextCacheRamBytes: Long,
        val availableRamBytes: Long?,
        val ramReserveBytes: Long
    )

    data class Result(
        val status: Status,
        val requiredStorageBytes: Long?,
        val requiredRamBytes: Long?,
        val storageShortfallBytes: Long?,
        val ramShortfallBytes: Long?
    ) {
        val canProceed: Boolean get() = status == Status.READY
    }

    fun evaluate(request: Request): Result {
        if (!isValid(request)) {
            return Result(Status.INVALID_ESTIMATE, null, null, null, null)
        }

        val remainingBytes = request.assetBytes - request.alreadyDownloadedBytes
        val requiredStorage = safeSum(
            remainingBytes,
            request.storageReserveBytes,
            request.promotionCopyBytes
        ) ?: return Result(Status.INVALID_ESTIMATE, null, null, null, null)

        val requiredRam = safeSum(
            request.modelWeightRamBytes,
            request.runtimeOverheadRamBytes,
            request.contextCacheRamBytes,
            request.ramReserveBytes
        ) ?: return Result(Status.INVALID_ESTIMATE, null, null, null, null)

        val storageShortfall = request.availableStorageBytes?.let {
            (requiredStorage - it).coerceAtLeast(0L)
        }
        val ramShortfall = request.availableRamBytes?.let {
            (requiredRam - it).coerceAtLeast(0L)
        }

        val status = when {
            storageShortfall != null && storageShortfall > 0L ->
                Status.INSUFFICIENT_STORAGE
            ramShortfall != null && ramShortfall > 0L ->
                Status.INSUFFICIENT_MEMORY
            request.availableStorageBytes == null || request.availableRamBytes == null ->
                Status.UNKNOWN_CAPACITY
            else -> Status.READY
        }

        return Result(status, requiredStorage, requiredRam, storageShortfall, ramShortfall)
    }

    private fun isValid(request: Request): Boolean =
        request.assetBytes > 0L &&
            request.alreadyDownloadedBytes in 0L..request.assetBytes &&
            request.availableStorageBytes?.let { it >= 0L } != false &&
            request.storageReserveBytes >= 0L &&
            request.promotionCopyBytes >= 0L &&
            request.modelWeightRamBytes > 0L &&
            request.runtimeOverheadRamBytes >= 0L &&
            request.contextCacheRamBytes >= 0L &&
            request.availableRamBytes?.let { it >= 0L } != false &&
            request.ramReserveBytes >= 0L

    private fun safeSum(vararg values: Long): Long? = try {
        values.fold(0L) { total, value -> Math.addExact(total, value) }
    } catch (_: ArithmeticException) {
        null
    }
}
