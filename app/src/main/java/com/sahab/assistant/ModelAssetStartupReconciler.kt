package com.sahab.assistant

import android.content.Context
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Reconciles durable transfer rows with app-private files after process startup.
 *
 * The final asset is accepted only when its exact manifest size and SHA-256
 * match. A promoted asset is never mislabeled INSTALLED: READY_TO_INSTALL
 * remains the terminal recovery state until a runtime activation is performed.
 */
internal class ModelAssetStartupReconciler(context: Context) {
    private val transferStore = ModelAssetTransferStore(context.applicationContext)
    private val fileStore = ModelAssetFileStore(context.applicationContext)

    enum class Outcome {
        FINAL_READY,
        FINAL_READY_WITH_STALE_PARTIAL,
        INVALID_FINAL_PRESERVED,
        RECOVERED_TO_PAUSED,
        RESET_TO_ZERO,
        UNCHANGED,
        REVISION_CONFLICT,
        MANUAL_REVIEW,
        ERROR
    }

    data class ItemResult(
        val transferId: String,
        val outcome: Outcome
    )

    data class Report(
        val scanned: Int,
        val results: List<ItemResult>
    ) {
        fun count(outcome: Outcome): Int = results.count { it.outcome == outcome }
    }

    fun reconcilePending(nowEpochMillis: Long): Report {
        require(nowEpochMillis >= 0L) { "nowEpochMillis must not be negative" }
        val pending = transferStore.listPending(MAX_PENDING_RECORDS)
        val results = pending.map { versioned ->
            try {
                reconcileOne(versioned, nowEpochMillis)
            } catch (error: Exception) {
                Log.e(TAG, "Failed to reconcile transfer ${versioned.record.transferId}", error)
                ItemResult(versioned.record.transferId, Outcome.ERROR)
            }
        }
        return Report(scanned = pending.size, results = results)
    }

    private fun reconcileOne(
        initial: ModelAssetTransferStore.VersionedTransfer,
        nowEpochMillis: Long
    ): ItemResult {
        var current = initial
        var record = current.record
        var recovered = false

        // Claim the interrupted row before touching its partial file. This
        // increments the SQLite revision so a stale worker cannot checkpoint
        // progress after recovery has begun.
        if (record.state in ACTIVE_STATES) {
            val recoveredRecord = record.recoverAfterProcessDeath(
                nowEpochMillis.coerceAtLeast(record.updatedAtEpochMillis)
            )
            val nextRevision = transferStore.compareAndSet(recoveredRecord, current.revision)
                ?: return result(record, Outcome.REVISION_CONFLICT)
            current = ModelAssetTransferStore.VersionedTransfer(recoveredRecord, nextRevision)
            record = recoveredRecord
            recovered = true
        }

        val initialFileState = fileStore.reconcileStartup(record)
        when (initialFileState) {
            ModelAssetFileStore.StartupReconciliation.VERIFIED_FINAL_PRESENT,
            ModelAssetFileStore.StartupReconciliation.VERIFIED_FINAL_AND_PARTIAL_PRESENT -> {
                if (record.state != ModelAssetTransferRecord.State.READY_TO_INSTALL) {
                    return result(record, Outcome.MANUAL_REVIEW)
                }
                if (initialFileState ==
                    ModelAssetFileStore.StartupReconciliation.VERIFIED_FINAL_AND_PARTIAL_PRESENT
                ) {
                    return result(
                        record,
                        if (fileStore.deletePartial(record)) {
                            Outcome.FINAL_READY
                        } else {
                            Outcome.FINAL_READY_WITH_STALE_PARTIAL
                        }
                    )
                }
                return result(record, Outcome.FINAL_READY)
            }

            ModelAssetFileStore.StartupReconciliation.INVALID_FINAL_PRESENT ->
                return result(record, Outcome.INVALID_FINAL_PRESERVED)

            else -> Unit
        }

        if (initialFileState ==
            ModelAssetFileStore.StartupReconciliation.PARTIAL_SHORTER_THAN_CHECKPOINT
        ) {
            if (record.state != ModelAssetTransferRecord.State.PAUSED) {
                return result(record, Outcome.MANUAL_REVIEW)
            }
            val resetRecord = record.restartFromZero(
                nowEpochMillis.coerceAtLeast(record.updatedAtEpochMillis),
                PARTIAL_SHORTER_THAN_CHECKPOINT
            )
            val nextRevision = transferStore.compareAndSet(resetRecord, current.revision)
                ?: return result(record, Outcome.REVISION_CONFLICT)

            // Metadata reaches offset zero first. If the process dies before
            // truncation, the next startup sees an uncommitted tail and trims it.
            val afterReset = fileStore.reconcileStartup(resetRecord)
            return if (afterReset in SAFE_ZERO_OFFSET_RESULTS) {
                result(resetRecord, Outcome.RESET_TO_ZERO)
            } else {
                result(resetRecord, Outcome.MANUAL_REVIEW)
            }
        }

        return if (recovered) {
            result(record, Outcome.RECOVERED_TO_PAUSED)
        } else {
            result(record, Outcome.UNCHANGED)
        }
    }

    private fun result(
        record: ModelAssetTransferRecord,
        outcome: Outcome
    ) = ItemResult(record.transferId, outcome)

    companion object {
        private const val TAG = "SahabModelRecovery"
        private const val MAX_PENDING_RECORDS = 500
        private const val PARTIAL_SHORTER_THAN_CHECKPOINT =
            "PARTIAL_FILE_SHORTER_THAN_CHECKPOINT"

        private val ACTIVE_STATES = setOf(
            ModelAssetTransferRecord.State.PROBING,
            ModelAssetTransferRecord.State.DOWNLOADING,
            ModelAssetTransferRecord.State.VERIFYING
        )

        private val SAFE_ZERO_OFFSET_RESULTS = setOf(
            ModelAssetFileStore.StartupReconciliation.PARTIAL_MATCHED,
            ModelAssetFileStore.StartupReconciliation.PARTIAL_TRUNCATED_UNCOMMITTED_TAIL,
            ModelAssetFileStore.StartupReconciliation.PARTIAL_MISSING_AT_ZERO
        )
    }
}

/** Runs expensive SHA-256 reconciliation away from the UI thread, once at a time. */
internal object ModelAssetStartupReconciliationScheduler {
    private const val TAG = "SahabModelRecovery"

    // One scan per process: never reclassify a live transfer as interrupted
    // when MainActivity is recreated while a foreground transfer is running.
    private val scheduled = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "sahab-model-asset-recovery").apply { isDaemon = true }
    }

    fun schedule(context: Context) {
        if (!scheduled.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        executor.execute {
            try {
                val report = ModelAssetStartupReconciler(appContext)
                    .reconcilePending(System.currentTimeMillis())
                Log.i(
                    TAG,
                    "Startup reconciliation scanned=${report.scanned}, " +
                        "finalReady=${report.count(ModelAssetStartupReconciler.Outcome.FINAL_READY)}, " +
                        "paused=${report.count(ModelAssetStartupReconciler.Outcome.RECOVERED_TO_PAUSED)}, " +
                        "reset=${report.count(ModelAssetStartupReconciler.Outcome.RESET_TO_ZERO)}, " +
                        "invalidFinal=${report.count(ModelAssetStartupReconciler.Outcome.INVALID_FINAL_PRESERVED)}, " +
                        "stalePartial=${report.count(ModelAssetStartupReconciler.Outcome.FINAL_READY_WITH_STALE_PARTIAL)}, " +
                        "revisionConflicts=${report.count(ModelAssetStartupReconciler.Outcome.REVISION_CONFLICT)}, " +
                        "manualReview=${report.count(ModelAssetStartupReconciler.Outcome.MANUAL_REVIEW)}, " +
                        "errors=${report.count(ModelAssetStartupReconciler.Outcome.ERROR)}"
                )
            } catch (error: Exception) {
                Log.e(TAG, "Startup model asset reconciliation failed", error)
            }
        }
    }
}
