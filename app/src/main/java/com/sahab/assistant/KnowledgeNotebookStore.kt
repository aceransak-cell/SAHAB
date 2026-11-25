package com.sahab.assistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.UUID

internal data class KnowledgeNotebook(
    val id: String,
    val title: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long,
    val sourceCount: Int
)

internal data class KnowledgeSource(
    val id: String,
    val notebookId: String,
    val title: String,
    val kind: String,
    val content: String,
    val createdAtMillis: Long,
    val selected: Boolean
)

/**
 * Private, on-device notebook storage. Source bodies never leave the app unless
 * the user explicitly confirms a Gemini question for selected sources.
 */
internal class KnowledgeNotebookStore(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE notebooks (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE sources (
                id TEXT PRIMARY KEY NOT NULL,
                notebook_id TEXT NOT NULL,
                title TEXT NOT NULL,
                kind TEXT NOT NULL,
                content TEXT NOT NULL,
                created_at INTEGER NOT NULL,
                selected INTEGER NOT NULL DEFAULT 1,
                FOREIGN KEY(notebook_id) REFERENCES notebooks(id) ON DELETE CASCADE
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_sources_notebook ON sources(notebook_id, created_at DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Schema migrations must be additive; never silently discard user notebooks.
    }

    fun createNotebook(title: String): KnowledgeNotebook? {
        val clean = title.trim().take(MAX_TITLE_CHARS)
        if (clean.isBlank()) return null
        val db = writableDatabase
        if (countNotebooks(db) >= MAX_NOTEBOOKS) return null
        val now = System.currentTimeMillis()
        val notebook = KnowledgeNotebook(UUID.randomUUID().toString(), clean, now, now, 0)
        db.insertOrThrow("notebooks", null, ContentValues().apply {
            put("id", notebook.id)
            put("title", notebook.title)
            put("created_at", now)
            put("updated_at", now)
        })
        return notebook
    }

    fun listNotebooks(): List<KnowledgeNotebook> {
        val db = readableDatabase
        val result = mutableListOf<KnowledgeNotebook>()
        db.rawQuery(
            """
            SELECT n.id, n.title, n.created_at, n.updated_at, COUNT(s.id)
            FROM notebooks n LEFT JOIN sources s ON s.notebook_id = n.id
            GROUP BY n.id ORDER BY n.updated_at DESC
            """.trimIndent(), null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += KnowledgeNotebook(
                    id = cursor.getString(0),
                    title = cursor.getString(1),
                    createdAtMillis = cursor.getLong(2),
                    updatedAtMillis = cursor.getLong(3),
                    sourceCount = cursor.getInt(4)
                )
            }
        }
        return result
    }

    fun getNotebook(id: String): KnowledgeNotebook? =
        listNotebooks().firstOrNull { it.id == id }

    fun renameNotebook(id: String, title: String): Boolean {
        val clean = title.trim().take(MAX_TITLE_CHARS)
        if (clean.isBlank()) return false
        return writableDatabase.update(
            "notebooks",
            ContentValues().apply {
                put("title", clean)
                put("updated_at", System.currentTimeMillis())
            },
            "id = ?",
            arrayOf(id)
        ) == 1
    }

    fun deleteNotebook(id: String): Boolean =
        writableDatabase.delete("notebooks", "id = ?", arrayOf(id)) == 1

    fun addTextSource(
        notebookId: String,
        title: String,
        content: String,
        kind: String = SOURCE_TEXT
    ): KnowledgeSource? {
        val cleanTitle = title.trim().take(MAX_TITLE_CHARS)
        val cleanContent = content.trim()
        if (cleanTitle.isBlank() || cleanContent.isBlank() || cleanContent.length > MAX_SOURCE_CHARS) {
            return null
        }
        val encryptedContent = KnowledgeNotebookCrypto.encrypt(cleanContent) ?: return null
        val db = writableDatabase
        val notebook = getNotebook(notebookId) ?: return null
        val currentSources = listSources(notebookId)
        if (currentSources.size >= MAX_SOURCES_PER_NOTEBOOK) return null
        if (currentSources.sumOf { it.content.length } + cleanContent.length > MAX_TOTAL_CHARS_PER_NOTEBOOK) {
            return null
        }
        val now = System.currentTimeMillis()
        val source = KnowledgeSource(
            id = UUID.randomUUID().toString(),
            notebookId = notebookId,
            title = cleanTitle,
            kind = kind,
            content = cleanContent,
            createdAtMillis = now,
            selected = true
        )
        db.insertOrThrow("sources", null, ContentValues().apply {
            put("id", source.id)
            put("notebook_id", notebookId)
            put("title", cleanTitle)
            put("kind", kind)
            put("content", encryptedContent)
            put("created_at", now)
            put("selected", 1)
        })
        db.update(
            "notebooks",
            ContentValues().apply { put("updated_at", now) },
            "id = ?",
            arrayOf(notebookId)
        )
        return source
    }

    fun updateSourceContent(sourceId: String, content: String): Boolean {
        val cleanContent = content.trim()
        if (cleanContent.isBlank() || cleanContent.length > MAX_SOURCE_CHARS) return false
        val db = writableDatabase
        var notebookId: String? = null
        var previousContent = ""
        db.query(
            "sources",
            arrayOf("notebook_id", "content"),
            "id = ?",
            arrayOf(sourceId),
            null, null, null
        ).use { cursor ->
            if (!cursor.moveToFirst()) return false
            notebookId = cursor.getString(0)
            previousContent = KnowledgeNotebookCrypto.decrypt(cursor.getString(1)).orEmpty()
        }
        val ownerId = notebookId ?: return false
        val currentTotal = listSources(ownerId).sumOf { it.content.length }
        if (currentTotal - previousContent.length + cleanContent.length > MAX_TOTAL_CHARS_PER_NOTEBOOK) {
            return false
        }
        val encrypted = KnowledgeNotebookCrypto.encrypt(cleanContent) ?: return false
        val now = System.currentTimeMillis()
        val updated = db.update(
            "sources",
            ContentValues().apply { put("content", encrypted) },
            "id = ?",
            arrayOf(sourceId)
        ) == 1
        if (updated) {
            db.update(
                "notebooks",
                ContentValues().apply { put("updated_at", now) },
                "id = ?",
                arrayOf(ownerId)
            )
        }
        return updated
    }

    fun listSources(notebookId: String): List<KnowledgeSource> {
        val result = mutableListOf<KnowledgeSource>()
        readableDatabase.query(
            "sources",
            arrayOf("id", "notebook_id", "title", "kind", "content", "created_at", "selected"),
            "notebook_id = ?",
            arrayOf(notebookId),
            null, null,
            "created_at DESC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += KnowledgeSource(
                    id = cursor.getString(0),
                    notebookId = cursor.getString(1),
                    title = cursor.getString(2),
                    kind = cursor.getString(3),
                    content = KnowledgeNotebookCrypto.decrypt(cursor.getString(4)).orEmpty(),
                    createdAtMillis = cursor.getLong(5),
                    selected = cursor.getInt(6) == 1
                )
            }
        }
        return result
    }

    fun setSourceSelected(sourceId: String, selected: Boolean): Boolean =
        writableDatabase.update(
            "sources",
            ContentValues().apply { put("selected", if (selected) 1 else 0) },
            "id = ?",
            arrayOf(sourceId)
        ) == 1

    fun deleteSource(sourceId: String): Boolean =
        writableDatabase.delete("sources", "id = ?", arrayOf(sourceId)) == 1

    private fun countNotebooks(db: SQLiteDatabase): Int =
        db.rawQuery("SELECT COUNT(*) FROM notebooks", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    companion object {
        const val SOURCE_TEXT = "text"
        const val SOURCE_FILE = "file"
        const val SOURCE_ARTICLE_SUMMARY = "article_summary"
        const val SOURCE_PDF = "pdf_binary"
        const val MAX_SOURCE_CHARS = 30_000
        const val MAX_TOTAL_CHARS_PER_NOTEBOOK = 120_000
        const val MAX_SOURCES_PER_NOTEBOOK = 30
        private const val MAX_NOTEBOOKS = 50
        private const val MAX_TITLE_CHARS = 120
        private const val DATABASE_NAME = "sahab_knowledge_notebooks.db"
        private const val DATABASE_VERSION = 1
    }
}
