package com.sahab.assistant

import java.io.InputStream

/**
 * Commits sequential response bytes in bounded, crash-recoverable slices.
 *
 * The partial file is synced before each SQLite revision is advanced. A CAS
 * conflict stops the writer immediately and reconciles the file to the winning
 * database checkpoint before another writer may continue.
 *
 * Instances in this app process share striped per-transfer locks. The transfer
 * lifecycle must still have a single process owner; this is not a multi-process
 * file-locking protocol.
 */
internal class ModelAssetTransferCheckpointWriter internal constructor(
    private val loadTransfer: (String) -> ModelAssetTransferStore.VersionedTransfer?,
    private val commitRecord: (ModelAssetTransferRecord, Long) -> Long?,
    private val fileStore: ModelAssetFileStore
) {
    constructor(
        transferStore: ModelAssetTransferStore,
        fileStore: ModelAssetFileStore
    ) : this(transferStore::get, transferStore::compareAndSet, fileStore)
    enum class Status {
        COMPLETE,
        INPUT_EXHAUSTED,
        REVISION_CONFLICT_ROLLED_BACK,
        REVISION_CONFLICT_MANUAL_REVIEW,
        TRANSFER_NOT_DOWNLOADING,
        FILE_CHECKPOINT_MISMATCH
    }

    data class Report(
        val status: Status,
        val bytesWritten: Long,
        val checkpointsCommitted: Int,
        val latest: ModelAssetTransferStore.VersionedTransfer?
    )

    /**
     * Captures the validator from the first accepted full response before any
     * body bytes are committed. This allows a later process restart to resume
     * with If-Range even when no separate metadata probe was available.
     */
    fun persistInitialValidator(
        initial: ModelAssetTransferStore.VersionedTransfer,
        validator: ModelAssetTransferPolicy.Validator,
        nowEpochMillis: Long
    ): ModelAssetTransferStore.VersionedTransfer? {
        require(nowEpochMillis >= 0L) { "nowEpochMillis must not be negative" }
        require(validator.usableIfRangeValue() != null) {
            "A strong ETag or valid Last-Modified value is required"
        }
        val lock = transferLocks[(initial.record.transferId.hashCode() and Int.MAX_VALUE) %
            transferLocks.size]
        synchronized(lock) {
            val current = loadTransfer(initial.record.transferId) ?: return null
            if (current.revision != initial.revision || current.record != initial.record) {
                return null
            }
            if (current.record.state != ModelAssetTransferRecord.State.DOWNLOADING ||
                current.record.downloadedBytes != 0L
            ) return null
            val existing = current.record.validator
            if (existing != null) {
                return current.takeIf { existing.matches(validator) }
            }
            val updatedAt = nowEpochMillis.coerceAtLeast(current.record.updatedAtEpochMillis)
            val nextRecord = current.record.copy(
                validator = validator,
                updatedAtEpochMillis = updatedAt
            )
            val nextRevision = commitRecord(nextRecord, current.revision) ?: return null
            return ModelAssetTransferStore.VersionedTransfer(nextRecord, nextRevision)
        }
    }

    /**
     * Reads at most [chunkBytes] from [input] per durable checkpoint.
     * The caller owns and closes the stream and must compare the final byte
     * count with the HTTP policy's expected response body length.
     */
    fun append(
        initial: ModelAssetTransferStore.VersionedTransfer,
        input: InputStream,
        nowEpochMillis: Long,
        chunkBytes: Long = DEFAULT_CHUNK_BYTES
    ): Report {
        require(nowEpochMillis >= 0L) { "nowEpochMillis must not be negative" }
        require(chunkBytes in MIN_CHUNK_BYTES..MAX_CHUNK_BYTES) {
            "chunkBytes is outside the supported range"
        }

        val lock = transferLocks[(initial.record.transferId.hashCode() and Int.MAX_VALUE) %
            transferLocks.size]
        synchronized(lock) {
            var current = loadTransfer(initial.record.transferId)
                ?: return report(Status.REVISION_CONFLICT_MANUAL_REVIEW, 0L, 0, null)

            if (current.revision != initial.revision || current.record != initial.record) {
                return report(Status.REVISION_CONFLICT_MANUAL_REVIEW, 0L, 0, current)
            }

            var bytesWritten = 0L
            var checkpoints = 0

            while (current.record.downloadedBytes < current.record.expectedBytes) {
                val record = current.record
                if (record.state != ModelAssetTransferRecord.State.DOWNLOADING) {
                    return report(Status.TRANSFER_NOT_DOWNLOADING, bytesWritten, checkpoints, current)
                }

                when (fileStore.reconcile(record)) {
                    ModelAssetFileStore.Reconciliation.MATCHED,
                    ModelAssetFileStore.Reconciliation.TRUNCATED_UNCOMMITTED_TAIL,
                    ModelAssetFileStore.Reconciliation.MISSING_AT_ZERO -> Unit

                    ModelAssetFileStore.Reconciliation.SHORTER_THAN_CHECKPOINT ->
                        return report(Status.FILE_CHECKPOINT_MISMATCH, bytesWritten, checkpoints, current)
                }

                val slice = fileStore.append(
                    record = record,
                    input = input,
                    nowEpochMillis = nowEpochMillis.coerceAtLeast(record.updatedAtEpochMillis),
                    maxBytes = chunkBytes
                )
                if (slice.bytesWritten == 0L) {
                    return report(Status.INPUT_EXHAUSTED, bytesWritten, checkpoints, current)
                }

                val nextRecord = record.recordProgress(
                    newDownloadedBytes = slice.downloadedBytes,
                    nowEpochMillis = nowEpochMillis.coerceAtLeast(record.updatedAtEpochMillis)
                )
                val nextRevision = commitRecord(nextRecord, current.revision)
                if (nextRevision == null) {
                    val winner = loadTransfer(record.transferId)
                    if (winner == null) {
                        return report(Status.REVISION_CONFLICT_MANUAL_REVIEW, bytesWritten, checkpoints, null)
                    }
                    val rollback = fileStore.reconcile(winner.record)
                    val safelyReconciled = rollback in SAFE_RECONCILIATION_RESULTS
                    return report(
                        if (safelyReconciled) Status.REVISION_CONFLICT_ROLLED_BACK
                        else Status.REVISION_CONFLICT_MANUAL_REVIEW,
                        bytesWritten,
                        checkpoints,
                        winner
                    )
                }

                current = ModelAssetTransferStore.VersionedTransfer(nextRecord, nextRevision)
                bytesWritten += slice.bytesWritten
                checkpoints += 1
                if (slice.bytesWritten < chunkBytes &&
                    current.record.downloadedBytes < current.record.expectedBytes
                ) {
                    return report(Status.INPUT_EXHAUSTED, bytesWritten, checkpoints, current)
                }
            }

            return report(Status.COMPLETE, bytesWritten, checkpoints, current)
        }
    }

    private fun report(
        status: Status,
        bytesWritten: Long,
        checkpoints: Int,
        latest: ModelAssetTransferStore.VersionedTransfer?
    ) = Report(status, bytesWritten, checkpoints, latest)

    companion object {
        private const val DEFAULT_CHUNK_BYTES = 8L * 1024L * 1024L
        private const val MIN_CHUNK_BYTES = 64L * 1024L
        private const val MAX_CHUNK_BYTES = 32L * 1024L * 1024L
        private val transferLocks = Array(64) { Any() }

        private val SAFE_RECONCILIATION_RESULTS = setOf(
            ModelAssetFileStore.Reconciliation.MATCHED,
            ModelAssetFileStore.Reconciliation.TRUNCATED_UNCOMMITTED_TAIL,
            ModelAssetFileStore.Reconciliation.MISSING_AT_ZERO
        )
    }
}
