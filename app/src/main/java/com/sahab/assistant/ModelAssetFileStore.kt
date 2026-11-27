package com.sahab.assistant

import android.content.Context
import android.system.Os
import android.system.OsConstants
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Crash-aware app-private storage for model asset bytes.
 *
 * Ordering contract:
 * 1. append() writes bytes and syncs the partial file before returning progress.
 * 2. The caller persists the returned record with ModelAssetTransferStore CAS.
 * 3. If the process dies between those steps, reconcile() truncates the
 *    uncommitted tail back to the last durable database checkpoint.
 * 4. A shorter file is never silently accepted; the caller must restart safely.
 * 5. Only a READY_TO_INSTALL record with a matching manifest digest can promote.
 */
internal class ModelAssetFileStore internal constructor(
    private val root: File
) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, ROOT_NAME))

    init {
        if (!root.exists() && !root.mkdirs()) {
            throw IllegalStateException("Unable to create private model asset directory")
        }
        require(root.isDirectory) { "Model asset path is not a directory" }
        require(root.canonicalFile == root.absoluteFile) {
            "Model asset directory must not resolve through a symlink"
        }
    }

    enum class Reconciliation {
        MATCHED,
        TRUNCATED_UNCOMMITTED_TAIL,
        MISSING_AT_ZERO,
        SHORTER_THAN_CHECKPOINT
    }

    /**
     * Startup result across the SQLite row and both possible on-disk names.
     * A valid final file is authoritative only after its size and manifest
     * digest are rechecked. An invalid final file is never silently deleted.
     */
    enum class StartupReconciliation {
        VERIFIED_FINAL_PRESENT,
        VERIFIED_FINAL_AND_PARTIAL_PRESENT,
        INVALID_FINAL_PRESENT,
        PARTIAL_MATCHED,
        PARTIAL_TRUNCATED_UNCOMMITTED_TAIL,
        PARTIAL_MISSING_AT_ZERO,
        PARTIAL_SHORTER_THAN_CHECKPOINT
    }

    data class AppendResult(
        val downloadedBytes: Long,
        val bytesWritten: Long
    )

    fun partialFile(record: ModelAssetTransferRecord): File =
        childFile("${safeTransferId(record.transferId)}.part")

    fun installedFile(record: ModelAssetTransferRecord): File =
        childFile("${safeAssetId(record.assetId)}-${safeVersion(record.version)}.bin")

    /**
     * Appends exactly the next bytes, bounded by the manifest size. This method
     * does not update SQLite; persist its returned offset with compareAndSet().
     */
    @Synchronized
    fun append(
        record: ModelAssetTransferRecord,
        input: InputStream,
        nowEpochMillis: Long,
        bufferSize: Int = DEFAULT_BUFFER_SIZE,
        maxBytes: Long = Long.MAX_VALUE
    ): AppendResult {
        require(record.state == ModelAssetTransferRecord.State.DOWNLOADING) {
            "Only DOWNLOADING records may append bytes"
        }
        require(nowEpochMillis >= record.updatedAtEpochMillis) { "time must be monotonic" }
        require(bufferSize in 4 * 1024..256 * 1024) { "Unsupported transfer buffer size" }
        require(maxBytes > 0L) { "maxBytes must be positive" }

        val file = partialFile(record)
        val currentLength = if (file.exists()) file.length() else 0L
        require(currentLength == record.downloadedBytes) {
            "Partial file length does not match the durable database checkpoint"
        }

        val remainingManifestBytes = record.expectedBytes - currentLength
        val writeLimit = minOf(maxBytes, remainingManifestBytes)
        var written = 0L
        RandomAccessFile(file, "rw").use { output ->
            output.seek(currentLength)
            val buffer = ByteArray(bufferSize)
            while (written < writeLimit) {
                val allowedRead = minOf(
                    buffer.size.toLong(),
                    writeLimit - written
                ).toInt()
                val count = input.read(buffer, 0, allowedRead)
                if (count < 0) break
                if (count == 0) continue
                output.write(buffer, 0, count)
                written += count
            }
            // Preserve the over-length guard for the final manifest-sized append.
            // Intermediate checkpoints never consume bytes belonging to the next chunk.
            if (writeLimit == remainingManifestBytes && written == writeLimit) {
                require(input.read() == -1) {
                    "Response body exceeds the manifest byte length"
                }
            }
            output.fd.sync()
        }
        return AppendResult(
            downloadedBytes = currentLength + written,
            bytesWritten = written
        )
    }


    /**
     * Reconciles startup state after process death, including the window where
     * ATOMIC_MOVE completed but the caller did not get to finish its workflow.
     *
     * A valid final file remains READY_TO_INSTALL; promotion is not installation.
     * If both names exist, the verified final file wins but the partial is kept
     * for explicit cleanup after the caller has committed its metadata decision.
     */
    @Synchronized
    fun reconcileStartup(record: ModelAssetTransferRecord): StartupReconciliation {
        val finalFile = installedFile(record)
        if (finalFile.exists()) {
            val valid = finalFile.isFile &&
                finalFile.length() == record.expectedBytes &&
                calculateSha256ForPromotion(finalFile)
                    .equals(record.expectedSha256, ignoreCase = true)
            if (!valid) return StartupReconciliation.INVALID_FINAL_PRESENT
            return if (partialFile(record).exists()) {
                StartupReconciliation.VERIFIED_FINAL_AND_PARTIAL_PRESENT
            } else {
                StartupReconciliation.VERIFIED_FINAL_PRESENT
            }
        }

        return when (reconcile(record)) {
            Reconciliation.MATCHED -> StartupReconciliation.PARTIAL_MATCHED
            Reconciliation.TRUNCATED_UNCOMMITTED_TAIL ->
                StartupReconciliation.PARTIAL_TRUNCATED_UNCOMMITTED_TAIL
            Reconciliation.MISSING_AT_ZERO -> StartupReconciliation.PARTIAL_MISSING_AT_ZERO
            Reconciliation.SHORTER_THAN_CHECKPOINT ->
                StartupReconciliation.PARTIAL_SHORTER_THAN_CHECKPOINT
        }
    }

    /**
     * Reconciles the physical partial file with the last SQLite checkpoint.
     * An uncommitted tail is truncated; missing/short files are reported so
     * the caller can reset metadata and restart rather than guessing.
     */
    @Synchronized
    fun reconcile(record: ModelAssetTransferRecord): Reconciliation {
        val file = partialFile(record)
        if (!file.exists()) {
            return if (record.downloadedBytes == 0L) {
                Reconciliation.MISSING_AT_ZERO
            } else {
                Reconciliation.SHORTER_THAN_CHECKPOINT
            }
        }
        val actualLength = file.length()
        if (actualLength < record.downloadedBytes) {
            return Reconciliation.SHORTER_THAN_CHECKPOINT
        }
        if (actualLength == record.downloadedBytes) return Reconciliation.MATCHED

        RandomAccessFile(file, "rw").use { output ->
            output.setLength(record.downloadedBytes)
            output.fd.sync()
        }
        return Reconciliation.TRUNCATED_UNCOMMITTED_TAIL
    }

    /** Computes a streaming SHA-256 only when the exact expected byte count exists. */
    @Synchronized
    fun calculateSha256(record: ModelAssetTransferRecord): String {
        require(record.state == ModelAssetTransferRecord.State.VERIFYING) {
            "Digest calculation requires VERIFYING state"
        }
        require(record.downloadedBytes == record.expectedBytes) {
            "Record does not contain the expected byte count"
        }
        val file = partialFile(record)
        require(file.isFile && file.length() == record.expectedBytes) {
            "Partial file size does not match the manifest"
        }
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.joinToString("") { "%02x".format(it) }
    }

    /**
     * Re-hashes immediately before promotion, refuses overwrite, atomically
     * renames within the same private directory, then syncs the directory.
     */
    @Synchronized
    fun promoteVerified(record: ModelAssetTransferRecord): File {
        require(record.state == ModelAssetTransferRecord.State.READY_TO_INSTALL) {
            "Only READY_TO_INSTALL records may be promoted"
        }
        require(record.verifiedSha256.equals(record.expectedSha256, ignoreCase = true)) {
            "Record does not contain the manifest SHA-256"
        }
        val source = partialFile(record)
        require(source.isFile && source.length() == record.expectedBytes) {
            "Partial file is missing or has the wrong size"
        }
        val actualDigest = calculateSha256ForPromotion(source)
        require(actualDigest.equals(record.expectedSha256, ignoreCase = true)) {
            "SHA256_MISMATCH_BEFORE_PROMOTION"
        }

        val destination = installedFile(record)
        require(!destination.exists()) { "Refusing to overwrite an installed model asset" }
        Files.move(source.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE)
        syncDirectory()
        return destination
    }

    @Synchronized
    fun deletePartial(record: ModelAssetTransferRecord): Boolean {
        val file = partialFile(record)
        return !file.exists() || file.delete()
    }

    private fun calculateSha256ForPromotion(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                if (count > 0) digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun childFile(name: String): File {
        val candidate = File(root, name)
        require(candidate.canonicalFile.parentFile == root.canonicalFile) {
            "Resolved model asset path escaped the private directory"
        }
        return candidate
    }

    private fun syncDirectory() {
        val descriptor = Os.open(root.absolutePath, OsConstants.O_RDONLY or OsConstants.O_DIRECTORY, 0)
        try {
            Os.fsync(descriptor)
        } finally {
            Os.close(descriptor)
        }
    }

    private fun safeTransferId(value: String): String {
        require(value.matches(Regex("^[A-Za-z0-9_-]{1,80}$"))) { "Invalid transfer ID" }
        return value
    }

    private fun safeAssetId(value: String): String {
        require(value.matches(Regex("^[a-z0-9][a-z0-9._-]{1,63}$"))) { "Invalid asset ID" }
        return value
    }

    private fun safeVersion(value: String): String {
        require(value.matches(Regex("^[0-9A-Za-z][0-9A-Za-z.+_-]{0,63}$"))) {
            "Invalid asset version"
        }
        return value
    }

        companion object {
        private const val ROOT_NAME = "model-assets"
        private const val DEFAULT_BUFFER_SIZE = 64 * 1024
    }
}
