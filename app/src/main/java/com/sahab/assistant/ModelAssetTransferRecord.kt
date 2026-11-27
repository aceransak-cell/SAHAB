package com.sahab.assistant

/**
 * Immutable, persistence-friendly metadata for one model-asset transfer.
 *
 * This record deliberately excludes the source URL, credentials, headers and
 * response bodies. A repository may serialize it, but must store it privately
 * and atomically. This class performs no I/O.
 */
internal data class ModelAssetTransferRecord(
    val transferId: String,
    val assetId: String,
    val version: String,
    val expectedBytes: Long,
    val expectedSha256: String,
    val downloadedBytes: Long = 0L,
    val validator: ModelAssetTransferPolicy.Validator? = null,
    val state: State = State.QUEUED,
    val updatedAtEpochMillis: Long = 0L,
    val failureCode: String? = null,
    val lastResetReasonCode: String? = null,
    val verifiedSha256: String? = null
) {
    enum class State {
        QUEUED,
        PROBING,
        DOWNLOADING,
        PAUSED,
        VERIFYING,
        READY_TO_INSTALL,
        INSTALLED,
        FAILED,
        CANCELLED
    }

    init {
        require(transferId.isNotBlank()) { "transferId must not be blank" }
        require(assetId.isNotBlank()) { "assetId must not be blank" }
        require(version.isNotBlank()) { "version must not be blank" }
        require(expectedBytes > 0L) { "expectedBytes must be positive" }
        require(expectedSha256.matches(Regex("^[a-fA-F0-9]{64}$"))) {
            "expectedSha256 must contain exactly 64 hexadecimal characters"
        }
        require(downloadedBytes in 0L..expectedBytes) {
            "downloadedBytes must be within the expected file size"
        }
        require(updatedAtEpochMillis >= 0L) { "updatedAtEpochMillis must not be negative" }
        require(lastResetReasonCode == null || lastResetReasonCode.isNotBlank()) {
            "lastResetReasonCode must be null or non-blank"
        }
        require(failureCode == null || failureCode.isNotBlank()) {
            "failureCode must be null or non-blank"
        }
        require(state != State.FAILED || failureCode != null) {
            "FAILED records require a stable failure code"
        }
        require(verifiedSha256 == null || verifiedSha256.matches(Regex("^[a-fA-F0-9]{64}$"))) {
            "verifiedSha256 must be null or exactly 64 hexadecimal characters"
        }
        require(verifiedSha256 == null || verifiedSha256.equals(expectedSha256, ignoreCase = true)) {
            "verifiedSha256 must match the manifest digest"
        }
        require(state != State.READY_TO_INSTALL && state != State.INSTALLED ||
            verifiedSha256 != null
        ) { "$state requires a verified SHA-256 digest" }
        require(state != State.INSTALLED || downloadedBytes == expectedBytes) {
            "INSTALLED records must have all expected bytes"
        }
    }

    fun transitionTo(
        next: State,
        nowEpochMillis: Long,
        reasonCode: String? = null
    ): ModelAssetTransferRecord {
        require(nowEpochMillis >= updatedAtEpochMillis) { "time must be monotonic" }
        require(next in allowedTransitions.getValue(state)) {
            "Illegal transfer transition: $state -> $next"
        }
        if (next == State.FAILED) {
            require(!reasonCode.isNullOrBlank()) { "FAILED transition requires a reason code" }
        }
        if (next == State.VERIFYING || next == State.READY_TO_INSTALL || next == State.INSTALLED) {
            require(downloadedBytes == expectedBytes) {
                "$next requires the complete expected byte count"
            }
        }
        if (next == State.READY_TO_INSTALL || next == State.INSTALLED) {
            require(verifiedSha256?.equals(expectedSha256, ignoreCase = true) == true) {
                "$next requires a matching verified SHA-256 digest"
            }
        }
        return copy(
            state = next,
            updatedAtEpochMillis = nowEpochMillis,
            failureCode = if (next == State.FAILED) reasonCode else null
        )
    }

    /** Hash verification is the only path that can authorize READY_TO_INSTALL. */
    fun verifySha256(
        actualSha256: String,
        nowEpochMillis: Long
    ): ModelAssetTransferRecord {
        require(state == State.VERIFYING) { "digest verification is valid only while VERIFYING" }
        require(nowEpochMillis >= updatedAtEpochMillis) { "time must be monotonic" }
        require(downloadedBytes == expectedBytes) { "all expected bytes must be present before hashing" }
        require(actualSha256.matches(Regex("^[a-fA-F0-9]{64}$"))) {
            "actualSha256 must contain exactly 64 hexadecimal characters"
        }
        return if (actualSha256.equals(expectedSha256, ignoreCase = true)) {
            copy(
                verifiedSha256 = actualSha256.lowercase(),
                updatedAtEpochMillis = nowEpochMillis,
                failureCode = null
            )
        } else {
            copy(
                state = State.FAILED,
                verifiedSha256 = null,
                updatedAtEpochMillis = nowEpochMillis,
                failureCode = "SHA256_MISMATCH"
            )
        }
    }

    /** Progress is monotonic within a transfer attempt and is accepted only while downloading. */
    fun recordProgress(
        newDownloadedBytes: Long,
        nowEpochMillis: Long
    ): ModelAssetTransferRecord {
        require(state == State.DOWNLOADING) { "progress is valid only while DOWNLOADING" }
        require(nowEpochMillis >= updatedAtEpochMillis) { "time must be monotonic" }
        require(newDownloadedBytes in downloadedBytes..expectedBytes) {
            "progress cannot move backwards or exceed expectedBytes"
        }
        return copy(
            downloadedBytes = newDownloadedBytes,
            updatedAtEpochMillis = nowEpochMillis,
            failureCode = null
        )
    }

    /** Store only a validator obtained from the metadata probe, never credentials or a URL. */
    fun withValidator(
        newValidator: ModelAssetTransferPolicy.Validator,
        nowEpochMillis: Long
    ): ModelAssetTransferRecord {
        require(state == State.PROBING) { "validator can be captured only while PROBING" }
        require(nowEpochMillis >= updatedAtEpochMillis) { "time must be monotonic" }
        require(newValidator.usableIfRangeValue() != null) {
            "a strong ETag or Last-Modified validator is required"
        }
        return copy(validator = newValidator, updatedAtEpochMillis = nowEpochMillis)
    }

    /**
     * Active work is never replayed blindly after process death. The caller must
     * re-probe the remote object and validate the partial file before resuming.
     */
    fun recoverAfterProcessDeath(nowEpochMillis: Long): ModelAssetTransferRecord {
        require(nowEpochMillis >= updatedAtEpochMillis) { "time must be monotonic" }
        require(state == State.PROBING || state == State.DOWNLOADING ||
            state == State.VERIFYING
        ) { "only active work requires process-death recovery" }
        return copy(
            state = State.PAUSED,
            updatedAtEpochMillis = nowEpochMillis,
            failureCode = RECOVERY_REVALIDATION_REQUIRED
        )
    }

    /** A changed remote object or rejected resume must start a clean attempt at byte zero. */
    fun restartFromZero(
        nowEpochMillis: Long,
        reasonCode: String
    ): ModelAssetTransferRecord {
        require(nowEpochMillis >= updatedAtEpochMillis) { "time must be monotonic" }
        require(state == State.PROBING || state == State.DOWNLOADING ||
            state == State.PAUSED || state == State.FAILED
        ) { "current state cannot be restarted from zero" }
        require(reasonCode.isNotBlank()) { "reasonCode must not be blank" }
        return copy(
            downloadedBytes = 0L,
            validator = null,
            state = State.PROBING,
            updatedAtEpochMillis = nowEpochMillis,
            failureCode = null,
            lastResetReasonCode = reasonCode,
            verifiedSha256 = null
        )
    }

    companion object {
        const val RECOVERY_REVALIDATION_REQUIRED = "PROCESS_INTERRUPTED_REVALIDATE_PARTIAL"

        private val allowedTransitions = mapOf(
            State.QUEUED to setOf(State.PROBING, State.CANCELLED),
            State.PROBING to setOf(State.DOWNLOADING, State.PAUSED, State.FAILED, State.CANCELLED),
            State.DOWNLOADING to setOf(State.PAUSED, State.VERIFYING, State.FAILED, State.CANCELLED),
            State.PAUSED to setOf(State.PROBING, State.FAILED, State.CANCELLED),
            State.VERIFYING to setOf(State.READY_TO_INSTALL, State.FAILED),
            State.READY_TO_INSTALL to setOf(State.INSTALLED, State.FAILED),
            State.INSTALLED to emptySet(),
            State.FAILED to setOf(State.CANCELLED),
            State.CANCELLED to emptySet()
        )
    }
}
