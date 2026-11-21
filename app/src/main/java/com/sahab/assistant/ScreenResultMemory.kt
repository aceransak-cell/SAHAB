package com.sahab.assistant

/**
 * Short-lived in-memory context for the most recently read result list.
 * It is invalidated by package/screen changes and is never persisted.
 */
object ScreenResultMemory {
    private const val MAX_AGE_MILLIS = 30_000L

    data class Snapshot(
        val packageName: String,
        val screenFingerprint: String,
        val labels: List<String>,
        val capturedAtMillis: Long
    )

    @Volatile private var latest: Snapshot? = null

    @Synchronized
    fun update(
        packageName: String,
        screenFingerprint: String,
        labels: List<String>,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        latest = if (packageName.isNotBlank() && screenFingerprint.isNotBlank() && labels.isNotEmpty()) {
            Snapshot(packageName, screenFingerprint, labels.take(12).toList(), nowMillis)
        } else null
    }

    @Synchronized
    fun resolve(
        packageName: String,
        screenFingerprint: String,
        index: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val snapshot = latest ?: return null
        if (isExpired(snapshot.capturedAtMillis, nowMillis) ||
            snapshot.packageName != packageName ||
            snapshot.screenFingerprint != screenFingerprint
        ) {
            latest = null
            return null
        }
        return snapshot.labels.getOrNull(index)
    }

    fun resolveCandidateIndex(candidateLabels: List<String>, targetLabel: String): Int? {
        val targets = targetLabel.split(" · ").map { normalizeResultLabel(it) }.filter { it.isNotBlank() }
        if (targets.isEmpty()) return null
        val matches = candidateLabels.mapIndexedNotNull { index, raw ->
            val label = normalizeResultLabel(raw)
            if (label.isNotBlank() && targets.any { target ->
                    label == target || label.contains(target) || target.contains(label)
                }) index else null
        }
        return matches.distinct().singleOrNull()
    }

    private fun normalizeResultLabel(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")

    data class Target(
        val packageName: String,
        val screenFingerprint: String,
        val label: String,
        val capturedAtMillis: Long
    )
    @Volatile private var lastVerifiedTarget: Target? = null

    @Synchronized
    fun rememberTarget(
        packageName: String,
        screenFingerprint: String,
        label: String,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        lastVerifiedTarget = if (
            packageName.isNotBlank() && screenFingerprint.isNotBlank() && label.isNotBlank()
        ) Target(packageName, screenFingerprint, label.take(180), nowMillis) else null
    }

    @Synchronized
    fun resolveReference(
        packageName: String,
        screenFingerprint: String,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val target = lastVerifiedTarget ?: return null
        if (isExpired(target.capturedAtMillis, nowMillis) ||
            target.packageName != packageName ||
            target.screenFingerprint != screenFingerprint
        ) {
            lastVerifiedTarget = null
            return null
        }
        return target.label
    }

    @Synchronized
    fun clear() {
        latest = null
        lastVerifiedTarget = null
    }

    private fun isExpired(capturedAtMillis: Long, nowMillis: Long): Boolean =
        nowMillis < capturedAtMillis || nowMillis - capturedAtMillis > MAX_AGE_MILLIS
}
