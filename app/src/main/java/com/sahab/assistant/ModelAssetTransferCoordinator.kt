package com.sahab.assistant

/**
 * Owns the complete sequential transfer lifecycle above the one-response HTTP
 * adapter. Every durable state change is revision-checked; the coordinator
 * never promotes or activates a model asset.
 */
internal class ModelAssetTransferCoordinator internal constructor(
    private val loadTransfer: (String) -> ModelAssetTransferStore.VersionedTransfer?,
    private val commitRecord: (ModelAssetTransferRecord, Long) -> Long?,
    private val httpTransport: ModelAssetHttpTransport,
    private val fileStore: ModelAssetFileStore,
    private val nowEpochMillis: () -> Long = System::currentTimeMillis,
    private val waitForRetry: (Long, ModelAssetCancellationToken?) -> Boolean = { delay, token -> Companion.defaultWaitForRetry(delay, token) },
    private val maxRetries: Int = DEFAULT_MAX_RETRIES,
    private val baseRetryDelayMillis: Long = DEFAULT_BASE_RETRY_DELAY_MILLIS,
    private val maxRetryDelayMillis: Long = DEFAULT_MAX_RETRY_DELAY_MILLIS,
    private val maxHttpRequests: Int = DEFAULT_MAX_HTTP_REQUESTS
) {
    constructor(
        transferStore: ModelAssetTransferStore,
        httpTransport: ModelAssetHttpTransport,
        fileStore: ModelAssetFileStore,
        maxRetries: Int = DEFAULT_MAX_RETRIES
    ) : this(
        transferStore::get,
        transferStore::compareAndSet,
        httpTransport,
        fileStore,
        maxRetries = maxRetries
    )

    enum class Status {
        READY_TO_INSTALL,
        PAUSED,
        CANCELLED,
        FAILED,
        RETRIES_EXHAUSTED,
        STATE_CONFLICT,
        MANUAL_REVIEW_REQUIRED,
        INVALID_INITIAL_STATE,
        REQUEST_BUDGET_EXHAUSTED
    }

    data class Result(
        val status: Status,
        val reasonCode: String,
        val latest: ModelAssetTransferStore.VersionedTransfer?,
        val httpRequests: Int,
        val retries: Int
    )

    init {
        require(maxRetries in 0..20) { "maxRetries must be between 0 and 20" }
        require(baseRetryDelayMillis in 1L..60_000L) { "Invalid base retry delay" }
        require(maxRetryDelayMillis in baseRetryDelayMillis..300_000L) {
            "Invalid maximum retry delay"
        }
        require(maxHttpRequests in 1..MAX_HTTP_REQUESTS) {
            "maxHttpRequests is outside the supported range"
        }
    }

    /**
     * Downloads sequential ranges until all bytes are checkpointed, then
     * verifies SHA-256 and moves metadata to READY_TO_INSTALL.
     */
    @Deprecated(
        message = "Use the VerifiedCatalog-backed ResolvedSource overload so redirect hosts stay allowlisted"
    )
    fun downloadAndVerify(
        initial: ModelAssetTransferStore.VersionedTransfer,
        sourceUrl: String,
        cancellation: ModelAssetCancellationToken? = null
    ): Result = downloadAndVerifyInternal(initial, sourceUrl, null, cancellation)

    /**
     * Preferred entry point: only a digest-verified catalog resolution can
     * supply this source object, and its host allowlist also constrains redirects.
     */
    fun downloadAndVerify(
        initial: ModelAssetTransferStore.VersionedTransfer,
        source: ModelAssetSourceResolver.ResolvedSource,
        cancellation: ModelAssetCancellationToken? = null
    ): Result = downloadAndVerifyInternal(
        initial,
        source.sourceUrl,
        source.allowedHosts,
        cancellation
    )

    private fun downloadAndVerifyInternal(
        initial: ModelAssetTransferStore.VersionedTransfer,
        sourceUrl: String,
        allowedRedirectHosts: Set<String>?,
        cancellation: ModelAssetCancellationToken?
    ): Result {
        var current = loadTransfer(initial.record.transferId) ?: return result(
            Status.STATE_CONFLICT, "TRANSFER_RECORD_MISSING", null, 0, 0
        )
        if (current.revision != initial.revision || current.record != initial.record) {
            return result(Status.STATE_CONFLICT, "INITIAL_REVISION_STALE", current, 0, 0)
        }
        if (current.record.state != ModelAssetTransferRecord.State.DOWNLOADING) {
            return result(Status.INVALID_INITIAL_STATE, "TRANSFER_NOT_DOWNLOADING", current, 0, 0)
        }

        var requests = 0
        var retries = 0
        var restartAttempts = 0
        while (true) {
            if (current.record.downloadedBytes == current.record.expectedBytes) {
                return verifyAndPrepare(current, requests, retries)
            }
            if (requests >= maxHttpRequests) {
                val paused = pauseCurrent(current, requests, retries)
                return paused.copy(
                    status = Status.REQUEST_BUDGET_EXHAUSTED,
                    reasonCode = "HTTP_REQUEST_BUDGET_EXHAUSTED"
                )
            }
            if (cancellation?.isCancelled == true) {
                current = loadTransfer(current.record.transferId) ?: current
                return pauseCurrent(current, requests, retries)
            }

            val response = try {
                httpTransport.download(
                    transfer = current,
                    sourceUrl = sourceUrl,
                    nowEpochMillis = nowEpochMillis(),
                    cancellation = cancellation,
                    allowedRedirectHosts = allowedRedirectHosts
                )
            } catch (_: Exception) {
                current = loadTransfer(current.record.transferId) ?: current
                return failCurrent(current, "TRANSFER_INTERNAL_OR_PERSISTENCE_FAILURE", requests, retries)
            }
            requests += 1
            current = loadTransfer(current.record.transferId) ?: return result(
                Status.STATE_CONFLICT, "TRANSFER_RECORD_DISAPPEARED", null, requests, retries
            )

            when (response.status) {
                ModelAssetHttpTransport.Status.COMPLETE -> {
                    return verifyAndPrepare(current, requests, retries)
                }

                ModelAssetHttpTransport.Status.PARTIAL_RESPONSE_COMMITTED -> {
                    retries = 0
                    if (current.record.state != ModelAssetTransferRecord.State.DOWNLOADING) {
                        return result(Status.STATE_CONFLICT, "TRANSFER_STATE_CHANGED", current, requests, retries)
                    }
                    if (current.record.downloadedBytes >= current.record.expectedBytes) {
                        return verifyAndPrepare(current, requests, retries)
                    }
                }

                ModelAssetHttpTransport.Status.RESTART_REQUIRED -> {
                    if (restartAttempts >= MAX_RESTART_ATTEMPTS) {
                        val paused = pauseCurrent(current, requests, retries)
                        return paused.copy(
                            status = Status.RETRIES_EXHAUSTED,
                            reasonCode = "RESTART_ATTEMPTS_EXHAUSTED"
                        )
                    }
                    restartAttempts += 1
                    val restarted = restartFromZero(current, response.reasonCode)
                        ?: return result(
                            Status.STATE_CONFLICT,
                            "RESTART_CHECKPOINT_CONFLICT",
                            loadTransfer(current.record.transferId),
                            requests,
                            retries
                        )
                    current = restarted
                    retries = 0
                }

                ModelAssetHttpTransport.Status.RETRYABLE_HTTP,
                ModelAssetHttpTransport.Status.NETWORK_ERROR,
                ModelAssetHttpTransport.Status.SHORT_RESPONSE_BODY -> {
                    if (retries >= maxRetries) {
                        val paused = pauseCurrent(current, requests, retries)
                        return paused.copy(
                            status = Status.RETRIES_EXHAUSTED,
                            reasonCode = response.reasonCode
                        )
                    }
                    retries += 1
                    val delay = response.retryAfterMillis ?: exponentialDelay(retries)
                    if (!waitForRetry(delay, cancellation) || cancellation?.isCancelled == true) {
                        current = loadTransfer(current.record.transferId) ?: current
                        return pauseCurrent(current, requests, retries)
                    }
                }

                ModelAssetHttpTransport.Status.CANCELLED -> {
                    return pauseCurrent(current, requests, retries)
                }

                ModelAssetHttpTransport.Status.IO_FAILURE -> {
                    return failCurrent(current, "LOCAL_STORAGE_IO_FAILURE", requests, retries)
                }

                ModelAssetHttpTransport.Status.CHECKPOINT_NOT_COMMITTED -> {
                    when (current.record.state) {
                        ModelAssetTransferRecord.State.PAUSED ->
                            return result(Status.PAUSED, response.reasonCode, current, requests, retries)
                        ModelAssetTransferRecord.State.CANCELLED ->
                            return result(Status.CANCELLED, response.reasonCode, current, requests, retries)
                        else -> Unit
                    }
                    if (response.reasonCode == ModelAssetTransferCheckpointWriter.Status.REVISION_CONFLICT_ROLLED_BACK.name &&
                        current.record.state == ModelAssetTransferRecord.State.DOWNLOADING
                    ) {
                        val reconciliation = runCatching { fileStore.reconcile(current.record) }.getOrNull()
                        if (reconciliation != null && reconciliation in SAFE_RECONCILIATION_RESULTS) continue
                    }
                    return result(
                        Status.MANUAL_REVIEW_REQUIRED,
                        response.reasonCode,
                        current,
                        requests,
                        retries
                    )
                }

                ModelAssetHttpTransport.Status.OVERLONG_RESPONSE_BODY,
                ModelAssetHttpTransport.Status.RESPONSE_REJECTED,
                ModelAssetHttpTransport.Status.REDIRECT_REJECTED -> {
                    if (current.record.state == ModelAssetTransferRecord.State.PAUSED ||
                        current.record.state == ModelAssetTransferRecord.State.CANCELLED
                    ) {
                        return result(
                            if (current.record.state == ModelAssetTransferRecord.State.PAUSED) Status.PAUSED else Status.CANCELLED,
                            response.reasonCode,
                            current,
                            requests,
                            retries
                        )
                    }
                    return failCurrent(current, response.reasonCode, requests, retries)
                }
            }
        }
    }

    /** Explicit terminal cancellation; unlike cooperative pause, this deletes the partial file. */
    fun cancel(
        transferId: String,
        cancellation: ModelAssetCancellationToken? = null
    ): Result {
        cancellation?.cancel()
        var current = loadTransfer(transferId) ?: return result(
            Status.STATE_CONFLICT, "TRANSFER_RECORD_MISSING", null, 0, 0
        )
        if (current.record.state == ModelAssetTransferRecord.State.CANCELLED) {
            val deleted = runCatching { fileStore.deletePartial(current.record) }.getOrDefault(false)
            return result(
                if (deleted) Status.CANCELLED else Status.MANUAL_REVIEW_REQUIRED,
                if (deleted) "ALREADY_CANCELLED" else "CANCELLED_PARTIAL_CLEANUP_FAILED",
                current,
                0,
                0
            )
        }
        val cancelled = runCatching {
            current.record.transitionTo(ModelAssetTransferRecord.State.CANCELLED, monotonicNow(current.record))
        }.getOrNull() ?: return result(Status.INVALID_INITIAL_STATE, "CANCEL_NOT_ALLOWED", current, 0, 0)
        val revision = commitRecordSafely(cancelled, current.revision) ?: return result(
            Status.STATE_CONFLICT, "CANCEL_REVISION_CONFLICT", loadTransfer(transferId), 0, 0
        )
        current = ModelAssetTransferStore.VersionedTransfer(cancelled, revision)
        val deleted = runCatching { fileStore.deletePartial(cancelled) }.getOrDefault(false)
        return result(
            if (deleted) Status.CANCELLED else Status.MANUAL_REVIEW_REQUIRED,
            if (deleted) "TRANSFER_CANCELLED" else "CANCELLED_PARTIAL_CLEANUP_FAILED",
            current,
            0,
            0
        )
    }

    private fun restartFromZero(
        current: ModelAssetTransferStore.VersionedTransfer,
        reasonCode: String
    ): ModelAssetTransferStore.VersionedTransfer? {
        val reset = current.record.restartFromZero(monotonicNow(current.record), reasonCode)
        val resetRevision = commitRecordSafely(reset, current.revision) ?: return null
        var versioned = ModelAssetTransferStore.VersionedTransfer(reset, resetRevision)

        val resetReconciliation = runCatching { fileStore.reconcile(reset) }.getOrNull()
            ?: return null
        when (resetReconciliation) {
            ModelAssetFileStore.Reconciliation.MATCHED,
            ModelAssetFileStore.Reconciliation.TRUNCATED_UNCOMMITTED_TAIL,
            ModelAssetFileStore.Reconciliation.MISSING_AT_ZERO -> Unit
            ModelAssetFileStore.Reconciliation.SHORTER_THAN_CHECKPOINT -> return null
        }
        if (!runCatching { fileStore.deletePartial(reset) }.getOrDefault(false)) return null

        val downloading = reset.transitionTo(
            ModelAssetTransferRecord.State.DOWNLOADING,
            monotonicNow(reset)
        )
        val downloadingRevision = commitRecordSafely(downloading, versioned.revision) ?: return null
        versioned = ModelAssetTransferStore.VersionedTransfer(downloading, downloadingRevision)
        return versioned
    }

    private fun verifyAndPrepare(
        current: ModelAssetTransferStore.VersionedTransfer,
        requests: Int,
        retries: Int
    ): Result {
        if (current.record.state != ModelAssetTransferRecord.State.DOWNLOADING ||
            current.record.downloadedBytes != current.record.expectedBytes
        ) {
            return result(Status.STATE_CONFLICT, "EXPECTED_BYTES_NOT_COMPLETE", current, requests, retries)
        }

        val verifying = current.record.transitionTo(
            ModelAssetTransferRecord.State.VERIFYING,
            monotonicNow(current.record)
        )
        val verifyingRevision = commitRecordSafely(verifying, current.revision) ?: return result(
            Status.STATE_CONFLICT, "VERIFYING_REVISION_CONFLICT", loadTransfer(current.record.transferId), requests, retries
        )
        var versioned = ModelAssetTransferStore.VersionedTransfer(verifying, verifyingRevision)

        val digest = try {
            fileStore.calculateSha256(verifying)
        } catch (_: Exception) {
            return failCurrent(versioned, "LOCAL_SHA256_READ_FAILED", requests, retries)
        }
        val checked = verifying.verifySha256(digest, monotonicNow(verifying))
        val checkedRevision = commitRecordSafely(checked, versioned.revision) ?: return result(
            Status.STATE_CONFLICT, "DIGEST_REVISION_CONFLICT", loadTransfer(current.record.transferId), requests, retries
        )
        versioned = ModelAssetTransferStore.VersionedTransfer(checked, checkedRevision)

        if (checked.state == ModelAssetTransferRecord.State.FAILED) {
            return result(Status.FAILED, checked.failureCode ?: "SHA256_MISMATCH", versioned, requests, retries)
        }

        val ready = checked.transitionTo(
            ModelAssetTransferRecord.State.READY_TO_INSTALL,
            monotonicNow(checked)
        )
        val readyRevision = commitRecordSafely(ready, versioned.revision) ?: return result(
            Status.STATE_CONFLICT, "READY_REVISION_CONFLICT", loadTransfer(current.record.transferId), requests, retries
        )
        versioned = ModelAssetTransferStore.VersionedTransfer(ready, readyRevision)
        return result(Status.READY_TO_INSTALL, "SHA256_VERIFIED", versioned, requests, retries)
    }

    private fun pauseCurrent(
        current: ModelAssetTransferStore.VersionedTransfer,
        requests: Int,
        retries: Int
    ): Result {
        if (current.record.state == ModelAssetTransferRecord.State.PAUSED) {
            val reconciliation = runCatching { fileStore.reconcile(current.record) }.getOrNull()
            if (reconciliation == ModelAssetFileStore.Reconciliation.SHORTER_THAN_CHECKPOINT ||
                reconciliation == null
            ) {
                return result(Status.MANUAL_REVIEW_REQUIRED, "PARTIAL_FILE_RECONCILIATION_FAILED",
                    current, requests, retries)
            }
            return result(Status.PAUSED, "TRANSFER_PAUSED", current, requests, retries)
        }
        if (current.record.state != ModelAssetTransferRecord.State.DOWNLOADING) {
            return result(Status.STATE_CONFLICT, "PAUSE_NOT_ALLOWED", current, requests, retries)
        }
        val paused = current.record.transitionTo(
            ModelAssetTransferRecord.State.PAUSED,
            monotonicNow(current.record)
        )
        val revision = commitRecordSafely(paused, current.revision) ?: return result(
            Status.STATE_CONFLICT, "PAUSE_REVISION_CONFLICT", loadTransfer(current.record.transferId), requests, retries
        )
        val reconciliation = runCatching { fileStore.reconcile(paused) }.getOrNull()
        if (reconciliation == ModelAssetFileStore.Reconciliation.SHORTER_THAN_CHECKPOINT ||
            reconciliation == null
        ) {
            return result(Status.MANUAL_REVIEW_REQUIRED, "PARTIAL_FILE_SHORTER_THAN_CHECKPOINT", 
                ModelAssetTransferStore.VersionedTransfer(paused, revision), requests, retries)
        }
        return result(
            Status.PAUSED,
            "TRANSFER_PAUSED",
            ModelAssetTransferStore.VersionedTransfer(paused, revision),
            requests,
            retries
        )
    }

    private fun failCurrent(
        current: ModelAssetTransferStore.VersionedTransfer,
        reasonCode: String,
        requests: Int,
        retries: Int
    ): Result {
        val state = current.record.state
        if (state == ModelAssetTransferRecord.State.DOWNLOADING) {
            val reconciliation = runCatching { fileStore.reconcile(current.record) }.getOrNull()
            if (reconciliation == ModelAssetFileStore.Reconciliation.SHORTER_THAN_CHECKPOINT ||
                reconciliation == null
            ) {
                return result(Status.MANUAL_REVIEW_REQUIRED, "PARTIAL_FILE_RECONCILIATION_FAILED",
                    current, requests, retries)
            }
        }
        if (state == ModelAssetTransferRecord.State.FAILED) {
            return result(Status.FAILED, current.record.failureCode ?: reasonCode, current, requests, retries)
        }
        val failed = runCatching {
            current.record.transitionTo(
                ModelAssetTransferRecord.State.FAILED,
                monotonicNow(current.record),
                reasonCode
            )
        }.getOrNull() ?: return result(Status.STATE_CONFLICT, "FAILURE_TRANSITION_NOT_ALLOWED", current, requests, retries)
        val revision = commitRecordSafely(failed, current.revision) ?: return result(
            Status.STATE_CONFLICT, "FAILURE_REVISION_CONFLICT", loadTransfer(current.record.transferId), requests, retries
        )
        return result(
            Status.FAILED,
            reasonCode,
            ModelAssetTransferStore.VersionedTransfer(failed, revision),
            requests,
            retries
        )
    }

    private fun exponentialDelay(attempt: Int): Long {
        var delay = baseRetryDelayMillis
        repeat((attempt - 1).coerceAtMost(20)) {
            delay = (delay * 2L).coerceAtMost(maxRetryDelayMillis)
        }
        return delay.coerceAtMost(maxRetryDelayMillis)
    }

    private fun commitRecordSafely(
        record: ModelAssetTransferRecord,
        expectedRevision: Long
    ): Long? = runCatching {
        commitRecord(record, expectedRevision)
    }.getOrNull()

    private fun monotonicNow(record: ModelAssetTransferRecord): Long =
        nowEpochMillis().coerceAtLeast(record.updatedAtEpochMillis)

    private fun result(
        status: Status,
        reason: String,
        latest: ModelAssetTransferStore.VersionedTransfer?,
        requests: Int,
        retries: Int
    ) = Result(status, reason, latest, requests, retries)

    companion object {
        private val SAFE_RECONCILIATION_RESULTS = setOf(
            ModelAssetFileStore.Reconciliation.MATCHED,
            ModelAssetFileStore.Reconciliation.TRUNCATED_UNCOMMITTED_TAIL,
            ModelAssetFileStore.Reconciliation.MISSING_AT_ZERO
        )
        private const val DEFAULT_MAX_RETRIES = 3
        private const val MAX_RESTART_ATTEMPTS = 2
        private const val DEFAULT_MAX_HTTP_REQUESTS = 8_192
        private const val MAX_HTTP_REQUESTS = 65_536
        private const val DEFAULT_BASE_RETRY_DELAY_MILLIS = 1_000L
        private const val DEFAULT_MAX_RETRY_DELAY_MILLIS = 30_000L

        private fun defaultWaitForRetry(
            delayMillis: Long,
            cancellation: ModelAssetCancellationToken?
        ): Boolean {
            var remaining = delayMillis
            while (remaining > 0L) {
                if (cancellation?.isCancelled == true) return false
                val slice = minOf(remaining, 100L)
                try {
                    Thread.sleep(slice)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    return false
                }
                remaining -= slice
            }
            return cancellation?.isCancelled != true
        }
    }
}
