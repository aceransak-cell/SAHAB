package com.sahab.assistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

internal data class NavigationKnowledgeStats(
    val appPackageRecords: Int,
    val voiceIntentTemplates: Int,
    val actionSkillTemplates: Int,
    val observedScreens: Int,
    val learnedRecipes: Int,
    val verifiedRecipes: Int,
    val observedFieldCandidates: Int = 0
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
        append("\nحقول مرصودة فريدة: ").append(stats.observedFieldCandidates)
        if (stats.learnedRecipes == 0) {
            append("\nلم تُسجل وصفات خاصة بواجهات التطبيقات بعد؛ يجب تعلمها من الجهاز والتحقق منها.")
        }
        append("\nتظل PackageManager وشجرة Accessibility الحية مصدر التحقق وقت التنفيذ.")
    }
}

/**
 * Privacy-minimized field observation policy. It classifies only transient
 * Accessibility metadata; persisted records contain hashes and enum labels,
 * never field labels, hints, values, transcripts, or screenshots.
 */
internal object FieldObservationPolicy {
    fun belongsToPrimaryApp(snapshot: ScreenSemanticSnapshot, element: ScreenElementSnapshot): Boolean {
        if (snapshot.windows.isEmpty()) return true
        val primaryWindowIds = snapshot.windows.asSequence()
            .filter { it.packageName == snapshot.packageName }
            .map { it.id }
            .toSet()
        return element.windowId in primaryWindowIds
    }

    fun isSafeCandidate(element: ScreenElementSnapshot): Boolean =
        element.editable && element.visible && element.enabled &&
            !isSensitive(element)

    fun role(element: ScreenElementSnapshot): String {
        val hints = listOf(element.hint, element.resourceId, element.className)
            .joinToString(" ").lowercase()
        return when {
            containsAny(hints, "search", "query", "بحث", "поиск") -> "search"
            containsAny(hints, "message", "composer", "chat_input", "رسالة", "сообщение") -> "message"
            containsAny(hints, "email", "e-mail", "البريد") -> "email"
            containsAny(hints, "phone", "telephone", "phone_number", "tel_number", "هاتف", "جوال") -> "phone"
            containsAny(hints, "address", "عنوان", "адрес") -> "address"
            containsAny(hints, "name", "اسم", "имя") -> "name"
            else -> "general"
        }
    }

    fun fieldSignature(element: ScreenElementSnapshot): String = digest(
        listOf(
            element.id, element.resourceId, element.className, element.windowId,
            if (element.resourceId.isBlank()) element.bounds.left else "",
            if (element.resourceId.isBlank()) element.bounds.top else "",
            if (element.resourceId.isBlank()) element.bounds.right else "",
            if (element.resourceId.isBlank()) element.bounds.bottom else ""
        ).joinToString("|")
    )

    fun screenSignature(snapshot: ScreenSemanticSnapshot): String = digest(
        (listOf(
            snapshot.packageName, snapshot.windowClass,
            snapshot.screenWidth.toString(), snapshot.screenHeight.toString(), snapshot.density.toString()
        ) +
            snapshot.elements.asSequence()
                .filter { belongsToPrimaryApp(snapshot, it) && it.visible }
                .map { element ->
                listOf(
                    element.resourceId, element.className, element.role,
                    element.bounds.left, element.bounds.top,
                    element.bounds.right, element.bounds.bottom,
                    element.editable, element.clickable, element.enabled, element.windowId
                ).joinToString("|")
            }.sorted().toList()).joinToString(";")
    )

    private fun isSensitive(element: ScreenElementSnapshot): Boolean =
        InteractionFieldSensitivityPolicy.classify(
            semanticHints = listOf(element.hint, element.resourceId, element.className)
                .joinToString(" "),
            password = element.password
        ) != InteractionFieldSensitivity.NORMAL

    private fun containsAny(value: String, vararg terms: String): Boolean =
        terms.any(value::contains)

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

/**
 * A previously observed field role is a weak navigation hint, never a write
 * authorization. Require repeated explicit observations and expire stale UI
 * knowledge so app redesigns cannot silently become permanent behavior.
 */
internal object FieldObservationHintPolicy {
    const val MIN_OBSERVATIONS = 2
    const val MAX_AGE_MILLIS = 90L * 24L * 60L * 60L * 1000L

    fun isUsable(observationCount: Int, lastSeenAt: Long, nowMillis: Long): Boolean =
        observationCount >= MIN_OBSERVATIONS &&
            lastSeenAt > 0L &&
            nowMillis >= lastSeenAt &&
            nowMillis - lastSeenAt <= MAX_AGE_MILLIS
}

/**
 * A repeated, app-version-and-screen-scoped "message" observation may help
 * rank an already focused live composer. It is weaker than target identity
 * and never bypasses ambiguity or authorizes a mutation.
 */
internal object MessageComposerDiscoveryPolicy {
    const val MIN_SCORE = 18

    fun score(
        phraseScore: Int,
        geometryScore: Int,
        hasRepeatedMessageRole: Boolean
    ): Int = phraseScore.coerceAtLeast(0) +
        geometryScore.coerceAtLeast(0) +
        12 +
        if (hasRepeatedMessageRole) 8 else 0

    fun isEligible(score: Int): Boolean = score >= MIN_SCORE

    fun hasUniqueBest(scores: List<Int>): Boolean {
        val best = scores.maxOrNull() ?: return false
        return scores.count { it == best } == 1
    }
}

/** Conservative semantic gate for search-editor discovery. */
internal object SearchFieldDiscoveryPolicy {
    private val SEARCH_TERMS = listOf("search", "بحث", "ابحث", "query", "find")

    fun isSearchField(semanticMetadata: String, observedRole: String?): Boolean {
        val normalized = semanticMetadata.lowercase()
        return SEARCH_TERMS.any(normalized::contains) || observedRole == "search"
    }
}

/** Pure promotion policy for app-specific recipes. */
internal object NavigationRecipePolicy {
    fun recipeId(packageName: String, skillId: String, screenFingerprint: String): String {
        val input = "$packageName|$skillId|$screenFingerprint"
        return MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    fun updatedAtMillis(value: String?): Long? = try {
        value?.let { java.time.Instant.parse(it).toEpochMilli() }
    } catch (_: Exception) {
        null
    }

    fun isEvidenceFresh(updatedAt: String?, nowMillis: Long): Boolean =
        updatedAtMillis(updatedAt)?.let {
            SkillLearningPolicy.isEvidenceFresh(it, nowMillis)
        } == true

    fun nextCounters(
        successes: Int,
        failures: Int,
        updatedAt: String?,
        nowMillis: Long,
        succeeded: Boolean
    ): SkillLearningPolicy.Counters = SkillLearningPolicy.nextCounters(
        successes.toLong(),
        failures.toLong(),
        updatedAtMillis(updatedAt) ?: 0L,
        nowMillis,
        succeeded
    )

    fun status(
        successes: Int,
        failures: Int,
        updatedAt: String?,
        nowMillis: Long
    ): String = if (
        isEvidenceFresh(updatedAt, nowMillis) &&
        SkillLearningPolicy.isReliable(successes, failures)
    ) "verified" else "candidate"

    /**
     * A recipe is app-scoped only if every observed step boundary and the
     * terminal foreground package remain in the original app. Returning to
     * the start app after a detour does not make the workflow single-app.
     */
    fun isSingleAppSession(
        startPackage: String,
        observedPackages: Collection<String>,
        finalPackage: String
    ): Boolean = startPackage.isNotBlank() &&
        finalPackage == startPackage &&
        observedPackages.all { it == startPackage }

    fun retryBudget(
        successes: Int,
        failures: Int,
        updatedAt: String?,
        nowMillis: Long
    ): Int? = if (isEvidenceFresh(updatedAt, nowMillis)) {
        SkillLearningPolicy.retryBudget(successes, failures)
    } else {
        null
    }
}

/**
 * Reads the shipped navigation seed and stores only verified, privacy-minimized
 * outcomes for app-specific task recipes.
 *
 * The seed is copied from assets into app-private files on demand. No command
 * transcript, message body, screenshot, contact data, or raw accessibility
 * text is written to this database.
 */
internal object NavigationKnowledgeStore {
    private const val ASSET_NAME = "sahab_navigation_memory.sqlite.gz.b64"
    private const val DIRECTORY_NAME = "navigation_knowledge"
    private const val DATABASE_NAME = "seed_v1.sqlite"
    private const val MAX_FIELD_OBSERVATIONS = 5_000

    @Synchronized
    fun summary(context: Context): String {
        return try {
            val databaseFile = ensureDatabase(context.applicationContext)
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            val now = System.currentTimeMillis()
            val (stats, details) = try {
                val summaryStats = NavigationKnowledgeStats(
                    appPackageRecords = count(database, "app_catalog"),
                    voiceIntentTemplates = count(database, "voice_intents"),
                    actionSkillTemplates = count(database, "action_skills"),
                    observedScreens = count(database, "ui_observations"),
                    learnedRecipes = count(database, "learned_recipes"),
                    verifiedRecipes = countFreshVerifiedRecipes(database, now),
                    observedFieldCandidates = count(database, "field_observations")
                )
                summaryStats to renderReviewableKnowledge(database)
            } finally {
                database.close()
            }
            NavigationKnowledgeSummary.render(stats) + details
        } catch (_: Exception) {
            "تعذر فتح قاعدة معرفة التنقل الأولية. لم أغيّر ذاكرة التعلم الحالية."
        }
    }

    private fun tableExists(database: SQLiteDatabase, table: String): Boolean =
        database.rawQuery(
            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
            arrayOf(table)
        ).use { it.moveToFirst() }

    /** Displays only app package, role, counters and dates; never field labels or hashes. */
    private fun renderReviewableKnowledge(database: SQLiteDatabase): String = buildString {
        if (tableExists(database, "learned_recipes")) {
            val recipes = mutableListOf<String>()
            database.rawQuery(
                """SELECT package, goal, status, success_count, failure_count, updated_at
                   FROM learned_recipes ORDER BY updated_at DESC LIMIT 10""",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val updated = cursor.getString(5).orEmpty().take(10)
                    recipes += "${cursor.getString(0)} · ${cursor.getString(1)} · ${cursor.getString(2)} · نجاح ${cursor.getInt(3)} / تعثر ${cursor.getInt(4)} · $updated"
                }
            }
            if (recipes.isNotEmpty()) {
                append("\n\nأحدث وصفات المهام المتعلمة (مراجعة فقط):\n")
                recipes.forEach { append("• ").append(it).append("\n") }
            }
        }
        if (tableExists(database, "field_observations")) {
            val observations = mutableListOf<String>()
            database.rawQuery(
                """SELECT package_name, app_version_code, field_role, observation_count, last_seen_at
                   FROM field_observations ORDER BY last_seen_at DESC LIMIT 12""",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val seenAt = runCatching {
                        java.time.Instant.ofEpochMilli(cursor.getLong(4)).toString().take(10)
                    }.getOrDefault("—")
                    observations += "${cursor.getString(0)} v${cursor.getLong(1)} · ${cursor.getString(2)} · رُصد ${cursor.getInt(3)} مرة · $seenAt"
                }
            }
            if (observations.isNotEmpty()) {
                append("\nأحدث ملاحظات الحقول (من دون نصوص أو عناوين):\n")
                observations.forEach { append("• ").append(it).append("\n") }
            }
        }
    }

    /**
     * Clears only dynamic learned recipes and explicit field observations.
     * Shipped navigation seed tables remain intact.
     */
    @Synchronized
    fun clearLearnedKnowledge(context: Context): Pair<Int, Int> {
        fieldObservationEpoch++
        fieldObservationExecutor.queue.clear()
        return try {
            val databaseFile = ensureDatabase(context.applicationContext)
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE
            )
            try {
                database.beginTransaction()
                try {
                    ensureFieldObservationsTable(database)
                    val recipes = if (tableExists(database, "learned_recipes")) {
                        database.delete("learned_recipes", null, null)
                    } else 0
                    val fields = database.delete("field_observations", null, null)
                    database.setTransactionSuccessful()
                    recipes to fields
                } finally {
                    database.endTransaction()
                }
            } finally {
                database.close()
            }
        } catch (_: Exception) {
            0 to 0
        }
    }

    /**
     * Records a bounded inventory only when the user explicitly asks SAHAB to
     * read the live screen. Values and labels are never persisted; field and
     * screen identities are one-way hashes of structural metadata.
     */
    private var fieldObservationEpoch = 0L

    private val fieldObservationExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS,
        ArrayBlockingQueue<Runnable>(1),
        ThreadPoolExecutor.DiscardOldestPolicy()
    )

    @Synchronized
    fun enqueueFieldObservations(context: Context, snapshot: ScreenSemanticSnapshot) {
        val appContext = context.applicationContext
        val epoch = fieldObservationEpoch
        fieldObservationExecutor.execute {
            recordQueuedFieldObservations(epoch, appContext, snapshot)
        }
    }

    @Synchronized
    private fun recordQueuedFieldObservations(
        epoch: Long,
        context: Context,
        snapshot: ScreenSemanticSnapshot
    ) {
        if (epoch != fieldObservationEpoch) return
        recordFieldObservations(context, snapshot)
    }

    @Synchronized
    fun recordFieldObservations(context: Context, snapshot: ScreenSemanticSnapshot): Int {
        val packageName = snapshot.packageName
        if (packageName.isBlank() || packageName == context.applicationContext.packageName) return 0
        val fields = snapshot.elements.asSequence()
            .filter { FieldObservationPolicy.belongsToPrimaryApp(snapshot, it) }
            .filter(FieldObservationPolicy::isSafeCandidate)
            .take(100)
            .toList()
        if (fields.isEmpty()) return 0

        return try {
            val appContext = context.applicationContext
            val databaseFile = ensureDatabase(appContext)
            @Suppress("DEPRECATION")
            val versionCode = runCatching {
                appContext.packageManager.getPackageInfo(packageName, 0).versionCode.toLong()
            }.getOrDefault(0L)
            val screenSignature = FieldObservationPolicy.screenSignature(snapshot)
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READWRITE
            )
            try {
                ensureFieldObservationsTable(database)
                database.beginTransaction()
                try {
                    val now = System.currentTimeMillis()
                    fields.forEach { field ->
                        val signature = FieldObservationPolicy.fieldSignature(field)
                        val key = MessageDigest.getInstance("SHA-256")
                            .digest("$packageName|$versionCode|$screenSignature|$signature".toByteArray(Charsets.UTF_8))
                            .joinToString("") { "%02x".format(it) }
                        val values = ContentValues().apply {
                            put("field_key", key)
                            put("package_name", packageName)
                            put("app_version_code", versionCode)
                            put("screen_signature", screenSignature)
                            put("field_signature", signature)
                            put("field_role", FieldObservationPolicy.role(field))
                            put("observation_count", 1)
                            put("first_seen_at", now)
                            put("last_seen_at", now)
                        }
                        val inserted = database.insertWithOnConflict(
                            "field_observations", null, values, SQLiteDatabase.CONFLICT_IGNORE
                        ) != -1L
                        if (!inserted) {
                            database.execSQL(
                                "UPDATE field_observations SET observation_count = observation_count + 1, last_seen_at = ? WHERE field_key = ?",
                                arrayOf(now, key)
                            )
                        }
                    }
                    database.execSQL(
                        "DELETE FROM field_observations WHERE field_key NOT IN (SELECT field_key FROM field_observations ORDER BY last_seen_at DESC LIMIT $MAX_FIELD_OBSERVATIONS)"
                    )
                    database.setTransactionSuccessful()
                    fields.size
                } finally {
                    database.endTransaction()
                }
            } finally {
                database.close()
            }
        } catch (_: Exception) {
            0
        }
    }

    private fun ensureFieldObservationsTable(database: SQLiteDatabase) {
        database.execSQL(
            """CREATE TABLE IF NOT EXISTS field_observations (
                field_key TEXT PRIMARY KEY NOT NULL,
                package_name TEXT NOT NULL,
                app_version_code INTEGER NOT NULL,
                screen_signature TEXT NOT NULL,
                field_signature TEXT NOT NULL,
                field_role TEXT NOT NULL CHECK(field_role IN ('search','message','email','phone','address','name','general')),
                observation_count INTEGER NOT NULL DEFAULT 1,
                first_seen_at INTEGER NOT NULL,
                last_seen_at INTEGER NOT NULL
            )"""
        )
        database.execSQL(
            "CREATE INDEX IF NOT EXISTS index_field_observations_package ON field_observations(package_name, app_version_code)"
        )
    }

    /**
     * Looks up a role learned from repeated explicit screen reads. The result
     * is scoped to the exact installed app version, structural screen and field
     * identity; it is only a discovery hint and never authorizes a mutation.
     */
    @Synchronized
    fun observedFieldRole(
        context: Context,
        snapshot: ScreenSemanticSnapshot,
        element: ScreenElementSnapshot,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val packageName = snapshot.packageName
        if (packageName.isBlank() || packageName == context.applicationContext.packageName ||
            !FieldObservationPolicy.belongsToPrimaryApp(snapshot, element) ||
            !FieldObservationPolicy.isSafeCandidate(element)
        ) return null

        return try {
            val appContext = context.applicationContext
            @Suppress("DEPRECATION")
            val versionCode = appContext.packageManager
                .getPackageInfo(packageName, 0).versionCode.toLong()
            val databaseFile = File(File(appContext.filesDir, DIRECTORY_NAME), DATABASE_NAME)
            if (!databaseFile.isFile) return null
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY
            )
            try {
                val tableExists = database.rawQuery(
                    "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                    arrayOf("field_observations")
                ).use { it.moveToFirst() }
                if (!tableExists) return null

                val screenSignature = FieldObservationPolicy.screenSignature(snapshot)
                val fieldSignature = FieldObservationPolicy.fieldSignature(element)
                database.rawQuery(
                    """SELECT field_role, observation_count, last_seen_at
                       FROM field_observations
                       WHERE package_name = ? AND app_version_code = ?
                         AND screen_signature = ? AND field_signature = ?""",
                    arrayOf(packageName, versionCode.toString(), screenSignature, fieldSignature)
                ).use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val role = cursor.getString(0)
                    val count = cursor.getInt(1)
                    val lastSeen = cursor.getLong(2)
                    if (!FieldObservationHintPolicy.isUsable(count, lastSeen, nowMillis)) {
                        null
                    } else {
                        role.takeIf {
                            it in setOf("search", "message", "email", "phone", "address", "name")
                        }
                    }
                }
            } finally {
                database.close()
            }
        } catch (_: Exception) {
            null
        }
    }


    /**
     * Records only a verified task result when the foreground app and starting
     * structural screen fingerprint are still attributable to the same app.
     * The steps contain action categories only, never user-entered payloads.
     */
    @Synchronized
    fun recordOutcome(
        context: Context,
        packageName: String,
        skillId: String,
        steps: List<String>,
        screenFingerprint: String,
        succeeded: Boolean
    ): Boolean {
        if (!packageName.matches(Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$"))) return false
        if (packageName == context.applicationContext.packageName) return false
        if (!skillId.matches(Regex("^[a-z_]{1,64}$"))) return false
        if (steps.isEmpty() || steps.any { !it.matches(Regex("^[a-z_]{1,32}$")) }) return false
        if (!screenFingerprint.matches(Regex("^[a-f0-9]{64}$"))) return false

        return try {
            val databaseFile = ensureDatabase(context.applicationContext)
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE
            )
            try {
                database.beginTransaction()
                try {
                    ensurePackageRecord(database, packageName)

                    val recipeId = NavigationRecipePolicy.recipeId(
                        packageName,
                        skillId,
                        screenFingerprint
                    )
                    var successes = 0
                    var failures = 0
                    var previousUpdatedAt: String? = null
                    database.rawQuery(
                        "SELECT success_count, failure_count, updated_at FROM learned_recipes WHERE recipe_id = ?",
                        arrayOf(recipeId)
                    ).use { cursor ->
                        if (cursor.moveToFirst()) {
                            successes = cursor.getInt(0).coerceAtLeast(0)
                            failures = cursor.getInt(1).coerceAtLeast(0)
                            previousUpdatedAt = cursor.getString(2)
                        }
                    }

                    val nowMillis = System.currentTimeMillis()
                    val counters = NavigationRecipePolicy.nextCounters(
                        successes,
                        failures,
                        previousUpdatedAt,
                        nowMillis,
                        succeeded
                    )
                    successes = counters.successes
                    failures = counters.failures

                    val updatedAt = java.time.Instant.ofEpochMilli(nowMillis).toString()
                    val status = NavigationRecipePolicy.status(successes, failures, updatedAt, nowMillis)
                    val evidence = JSONObject()
                        .put("source", "SAHAB_TASK_ACTION_VERIFIER")
                        .put("outcome", if (succeeded) "verified_success" else "verified_failure")
                        .put("payload_persisted", false)
                        .toString()
                    val stepsJson = JSONArray().apply { steps.forEach { put(it) } }.toString()
                    val values = ContentValues().apply {
                        put("package", packageName)
                        put("goal", skillId)
                        put("screen_fingerprint", screenFingerprint)
                        put("steps_json", stepsJson)
                        put("evidence_json", evidence)
                        put("confidence", SkillLearningPolicy.confidence(successes, failures))
                        put("status", status)
                        put("success_count", successes)
                        put("failure_count", failures)
                        put("updated_at", updatedAt)
                    }

                    val existing = database.rawQuery(
                        "SELECT 1 FROM learned_recipes WHERE recipe_id = ?",
                        arrayOf(recipeId)
                    ).use { it.moveToFirst() }
                    if (existing) {
                        database.update(
                            "learned_recipes",
                            values,
                            "recipe_id = ?",
                            arrayOf(recipeId)
                        )
                    } else {
                        values.put("recipe_id", recipeId)
                        database.insertOrThrow("learned_recipes", null, values)
                    }

                    database.setTransactionSuccessful()
                    true
                } finally {
                    database.endTransaction()
                }
            } finally {
                database.close()
            }
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns a retry budget only for a fresh recipe tied to this exact app
     * and structural starting screen. Missing/stale evidence stays unknown.
     */
    @Synchronized
    fun retryBudget(
        context: Context,
        packageName: String,
        skillId: String,
        screenFingerprint: String,
        nowMillis: Long
    ): Int? {
        if (!packageName.matches(Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")) ||
            packageName == context.applicationContext.packageName ||
            !skillId.matches(Regex("^[a-z_]{1,64}$")) ||
            !screenFingerprint.matches(Regex("^[a-f0-9]{64}$"))
        ) return null

        return try {
            val appContext = context.applicationContext
            val databaseFile = File(
                File(appContext.filesDir, DIRECTORY_NAME),
                DATABASE_NAME
            )
            // Do not unpack the shipped seed just to look up an optional retry hint.
            if (!databaseFile.isFile) return null
            val database = SQLiteDatabase.openDatabase(
                databaseFile.absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY
            )
            try {
                val recipeId = NavigationRecipePolicy.recipeId(
                    packageName, skillId, screenFingerprint
                )
                database.rawQuery(
                    "SELECT success_count, failure_count, updated_at FROM learned_recipes WHERE recipe_id = ?",
                    arrayOf(recipeId)
                ).use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    NavigationRecipePolicy.retryBudget(
                        cursor.getInt(0).coerceAtLeast(0),
                        cursor.getInt(1).coerceAtLeast(0),
                        cursor.getString(2),
                        nowMillis
                    )
                }
            } finally {
                database.close()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun ensurePackageRecord(database: SQLiteDatabase, packageName: String) {
        val values = ContentValues().apply {
            put("package", packageName)
            put("inventory_order", 100000)
            put("launch_strategy", "resolve_ACTION_MAIN_CATEGORY_LAUNCHER_at_runtime")
            put("deep_links_json", "[]")
            put("verification_status", "observed_at_runtime")
            put("source", "SAHAB_verified_task_observation")
        }
        database.insertWithOnConflict(
            "app_catalog",
            null,
            values,
            SQLiteDatabase.CONFLICT_IGNORE
        )
    }

    private fun ensureDatabase(context: Context): File {
        val directory = File(context.filesDir, DIRECTORY_NAME)
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("Cannot create navigation knowledge directory")
        }

        val target = File(directory, DATABASE_NAME)
        if (target.isFile && isValidDatabase(target)) {
            SQLiteDatabase.openDatabase(target.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                ensureFieldObservationsTable(db)
            }
            return target
        }
        if (target.exists()) {
            val recoveryCopy = File(
                directory,
                "$DATABASE_NAME.corrupt-${System.currentTimeMillis()}"
            )
            if (!target.renameTo(recoveryCopy)) {
                throw IllegalStateException("Cannot preserve invalid navigation database")
            }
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
        SQLiteDatabase.openDatabase(target.absolutePath, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            ensureFieldObservationsTable(db)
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
                    count(database, "app_catalog") >= 145 &&
                    count(database, "voice_intents") >= 15 &&
                    count(database, "action_skills") >= 7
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

    private fun countFreshVerifiedRecipes(
        database: SQLiteDatabase,
        nowMillis: Long
    ): Int = database.rawQuery(
        "SELECT success_count, failure_count, updated_at FROM learned_recipes",
        null
    ).use { cursor ->
        var verified = 0
        while (cursor.moveToNext()) {
            if (NavigationRecipePolicy.status(
                    cursor.getInt(0).coerceAtLeast(0),
                    cursor.getInt(1).coerceAtLeast(0),
                    cursor.getString(2),
                    nowMillis
                ) == "verified"
            ) {
                verified++
            }
        }
        verified
    }
}
