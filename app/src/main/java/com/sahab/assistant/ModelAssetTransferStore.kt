package com.sahab.assistant

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Durable, app-private persistence for model transfer metadata.
 *
 * The database intentionally stores no source URL, query string, authorization
 * header, bearer token, cookie, or response body. Partial bytes remain the
 * responsibility of a separate app-private file store.
 *
 * [revision] is an optimistic-concurrency token. A worker must compare-and-set
 * the revision it read, so stale workers cannot overwrite newer pause/cancel
 * decisions after process or scheduler races.
 */
internal class ModelAssetTransferStore(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    DATABASE_NAME,
    null,
    DATABASE_VERSION
) {
    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE (
                transfer_id TEXT PRIMARY KEY NOT NULL,
                asset_id TEXT NOT NULL,
                asset_version TEXT NOT NULL,
                expected_bytes INTEGER NOT NULL CHECK(expected_bytes > 0),
                expected_sha256 TEXT NOT NULL,
                downloaded_bytes INTEGER NOT NULL CHECK(downloaded_bytes >= 0),
                etag TEXT,
                last_modified TEXT,
                state TEXT NOT NULL,
                updated_at INTEGER NOT NULL CHECK(updated_at >= 0),
                failure_code TEXT,
                last_reset_reason_code TEXT,
                verified_sha256 TEXT,
                revision INTEGER NOT NULL DEFAULT 0 CHECK(revision >= 0),
                CHECK(downloaded_bytes <= expected_bytes)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_model_transfer_state_updated ON $TABLE(state, updated_at)")
        db.execSQL("CREATE INDEX idx_model_transfer_asset ON $TABLE(asset_id, asset_version)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // This first schema is additive by construction. Future versions must
        // add explicit migrations; never drop transfer records during upgrade.
        if (oldVersion < 1) onCreate(db)
    }

    /** Inserts a new transfer at revision zero. Returns false for a duplicate ID. */
    fun insert(record: ModelAssetTransferRecord): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        return try {
            val inserted = db.insertWithOnConflict(
                TABLE,
                null,
                record.toContentValues(revision = 0L),
                SQLiteDatabase.CONFLICT_IGNORE
            ) != -1L
            db.setTransactionSuccessful()
            inserted
        } finally {
            db.endTransaction()
        }
    }

    fun get(transferId: String): VersionedTransfer? {
        val db = readableDatabase
        db.query(
            TABLE,
            COLUMNS,
            "transfer_id = ?",
            arrayOf(transferId),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toVersionedTransfer() else null
        }
    }

    /** Returns active and recoverable records; terminal records are excluded. */
    fun listPending(limit: Int = DEFAULT_LIST_LIMIT): List<VersionedTransfer> {
        require(limit in 1..MAX_LIST_LIMIT) { "limit is outside the supported range" }
        val result = ArrayList<VersionedTransfer>()
        readableDatabase.query(
            TABLE,
            COLUMNS,
            "state NOT IN (?, ?)",
            arrayOf(
                ModelAssetTransferRecord.State.INSTALLED.name,
                ModelAssetTransferRecord.State.CANCELLED.name
            ),
            null,
            null,
            "updated_at ASC",
            limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) result += cursor.toVersionedTransfer()
        }
        return result
    }

    /**
     * Atomically replaces a record only if the caller still owns the revision.
     * Returns the next revision, or null when another actor changed the row.
     */
    fun compareAndSet(
        record: ModelAssetTransferRecord,
        expectedRevision: Long
    ): Long? {
        require(expectedRevision in 0 until Long.MAX_VALUE) { "invalid revision" }
        val nextRevision = expectedRevision + 1L
        val changed = writableDatabase.update(
            TABLE,
            record.toContentValues(nextRevision),
            "transfer_id = ? AND revision = ? AND asset_id = ? AND asset_version = ? AND expected_bytes = ? AND expected_sha256 = ?",
            arrayOf(
                record.transferId,
                expectedRevision.toString(),
                record.assetId,
                record.version,
                record.expectedBytes.toString(),
                record.expectedSha256.lowercase()
            )
        )
        return if (changed == 1) nextRevision else null
    }

    private fun ModelAssetTransferRecord.toContentValues(revision: Long) =
        ContentValues().apply {
            put("transfer_id", transferId)
            put("asset_id", assetId)
            put("asset_version", version)
            put("expected_bytes", expectedBytes)
            put("expected_sha256", expectedSha256.lowercase())
            put("downloaded_bytes", downloadedBytes)
            put("etag", validator?.etag)
            put("last_modified", validator?.lastModified)
            put("state", state.name)
            put("updated_at", updatedAtEpochMillis)
            put("failure_code", failureCode)
            put("last_reset_reason_code", lastResetReasonCode)
            put("verified_sha256", verifiedSha256)
            put("revision", revision)
        }

    private fun Cursor.toVersionedTransfer(): VersionedTransfer {
        val etag = getString(getColumnIndexOrThrow("etag"))
        val lastModified = getString(getColumnIndexOrThrow("last_modified"))
        val stateName = getString(getColumnIndexOrThrow("state"))
        val state = runCatching { ModelAssetTransferRecord.State.valueOf(stateName) }
            .getOrElse { throw IllegalStateException("Unknown persisted transfer state") }
        val record = ModelAssetTransferRecord(
            transferId = getString(getColumnIndexOrThrow("transfer_id")),
            assetId = getString(getColumnIndexOrThrow("asset_id")),
            version = getString(getColumnIndexOrThrow("asset_version")),
            expectedBytes = getLong(getColumnIndexOrThrow("expected_bytes")),
            expectedSha256 = getString(getColumnIndexOrThrow("expected_sha256")),
            downloadedBytes = getLong(getColumnIndexOrThrow("downloaded_bytes")),
            validator = if (etag == null && lastModified == null) null else
                ModelAssetTransferPolicy.Validator(etag, lastModified),
            state = state,
            updatedAtEpochMillis = getLong(getColumnIndexOrThrow("updated_at")),
            failureCode = getString(getColumnIndexOrThrow("failure_code")),
            lastResetReasonCode = getString(getColumnIndexOrThrow("last_reset_reason_code")),
            verifiedSha256 = getString(getColumnIndexOrThrow("verified_sha256"))
        )
        return VersionedTransfer(
            record = record,
            revision = getLong(getColumnIndexOrThrow("revision"))
        )
    }

    internal data class VersionedTransfer(
        val record: ModelAssetTransferRecord,
        val revision: Long
    )

    companion object {
        private const val DATABASE_NAME = "sahab_model_asset_transfers.db"
        private const val DATABASE_VERSION = 1
        private const val TABLE = "model_asset_transfers"
        private const val DEFAULT_LIST_LIMIT = 100
        private const val MAX_LIST_LIMIT = 500
        private val COLUMNS = arrayOf(
            "transfer_id", "asset_id", "asset_version", "expected_bytes",
            "expected_sha256", "downloaded_bytes", "etag", "last_modified",
            "state", "updated_at", "failure_code", "last_reset_reason_code",
            "verified_sha256", "revision"
        )
    }
}
