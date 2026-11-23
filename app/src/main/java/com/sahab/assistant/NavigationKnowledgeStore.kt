package com.sahab.assistant

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream

internal data class NavigationKnowledgeStats(
    val appPackageRecords: Int,
    val voiceIntentTemplates: Int,
    val actionSkillTemplates: Int,
    val observedScreens: Int,
    val learnedRecipes: Int,
    val verifiedRecipes: Int
)

internal object NavigationKnowledgeSummary {
    fun render(stats: NavigationKnowledgeStats): String = buildString {
        append("قاعدة معرفة التنقل الأولية:")
        append("\nحزم مرجعية: ").append(stats.appPackageRecords)
        append(" (ليست دليلاً على أن التطبيقات مثبتة حالياً)")
        append("\nقوالب أوامر صوتية: ").append(stats.voiceIntentTemplates)
        append("\nمهارات تنفيذ عامة: ").append(stats.actionSkillTemplates)
        append("\nملاحظات شاشات فعلية: ").append(stats.observedScreens)
        append("\nوصفات تنقل متعلمة: ").append(stats.learnedRecipes)
        append("\nوصفات موثقة: ").append(stats.verifiedRecipes)
        if (stats.learnedRecipes == 0) {
            append("\nلم تُسجل وصفات خاصة بواجهات التطبيقات بعد؛ يجب تعلمها من الجهاز والتحقق منها.")
        }
        append("\nتظل PackageManager وشجرة Accessibility الحية مصدر التحقق وقت التنفيذ.")
    }
}

/**
 * Read-only access to the shipped navigation seed.
 *
 * The seed is copied from assets into app-private files on demand. Runtime
 * learning remains owned by SkillMemory until app-specific, evidence-backed
 * recipe persistence is introduced; this class never stores transcripts,
 * message bodies, screenshots, or raw accessibility text.
 */
internal object NavigationKnowledgeStore {
    private const val ASSET_NAME = "sahab_navigation_memory.sqlite.gz.b64"
    private const val DIRECTORY_NAME = "navigation_knowledge"
    private const val DATABASE_NAME = "seed_v1.sqlite"

    @Synchronized
    fun summary(context: Context): String {
        return try {
            val databaseFile = ensureDatabase(context.applicationContext)
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            val stats = try {
                NavigationKnowledgeStats(
                    appPackageRecords = count(database, "app_catalog"),
                    voiceIntentTemplates = count(database, "voice_intents"),
                    actionSkillTemplates = count(database, "action_skills"),
                    observedScreens = count(database, "ui_observations"),
                    learnedRecipes = count(database, "learned_recipes"),
                    verifiedRecipes = countWhere(database, "learned_recipes", "status = ?", arrayOf("verified"))
                )
            } finally {
                database.close()
            }
            NavigationKnowledgeSummary.render(stats)
        } catch (_: Exception) {
            "تعذر فتح قاعدة معرفة التنقل الأولية. لم أغيّر ذاكرة التعلم الحالية."
        }
    }

    private fun ensureDatabase(context: Context): File {
        val directory = File(context.filesDir, DIRECTORY_NAME)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Cannot create navigation knowledge directory")
        }

        val target = File(directory, DATABASE_NAME)
        if (target.isFile && isValidDatabase(target)) return target
        if (target.exists() && !target.delete()) {
            throw IllegalStateException("Cannot replace invalid navigation seed")
        }

        val encoded = context.assets.open(ASSET_NAME).bufferedReader(Charsets.US_ASCII).use {
            it.readText()
        }
        val compressed = Base64.decode(encoded, Base64.DEFAULT)
        val databaseBytes = GZIPInputStream(ByteArrayInputStream(compressed)).use {
            it.readBytes()
        }

        val temporary = File(directory, "$DATABASE_NAME.tmp")
        FileOutputStream(temporary).use { output ->
            output.write(databaseBytes)
            output.fd.sync()
        }

        if (!isValidDatabase(temporary)) {
            temporary.delete()
            throw IllegalStateException("Navigation seed integrity check failed")
        }
        if (!temporary.renameTo(target)) {
            temporary.delete()
            throw IllegalStateException("Cannot install navigation seed")
        }
        return target
    }

    private fun isValidDatabase(file: File): Boolean {
        return try {
            val database = SQLiteDatabase.openDatabase(
                file.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            try {
                database.rawQuery("PRAGMA integrity_check", null).use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0) == "ok"
                } &&
                    count(database, "app_catalog") == 145 &&
                    count(database, "voice_intents") == 15 &&
                    count(database, "action_skills") == 7
            } finally {
                database.close()
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun count(database: SQLiteDatabase, table: String): Int =
        database.rawQuery("SELECT COUNT(*) FROM $table", null).use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }

    private fun countWhere(
        database: SQLiteDatabase,
        table: String,
        selection: String,
        selectionArgs: Array<String>
    ): Int = database.rawQuery(
        "SELECT COUNT(*) FROM $table WHERE $selection",
        selectionArgs
    ).use { cursor ->
        if (cursor.moveToFirst()) cursor.getInt(0) else 0
    }
}
