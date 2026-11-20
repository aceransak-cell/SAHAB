package com.sahab.assistant

/**
 * Short-lived in-memory context for the most recently read result list.
 * It is invalidated by package or screen changes and is never persisted.
 */
object ScreenResultMemory {
    data class Snapshot(
        val packageName: String,
        val screenFingerprint: String,
        val labels: List<String>
    )

    @Volatile private var latest: Snapshot? = null

    @Synchronized
    fun update(packageName: String, screenFingerprint: String, labels: List<String>) {
        latest = if (packageName.isNotBlank() && screenFingerprint.isNotBlank() && labels.isNotEmpty()) {
            Snapshot(packageName, screenFingerprint, labels.take(12).toList())
        } else null
    }

    @Synchronized
    fun resolve(packageName: String, screenFingerprint: String, index: Int): String? {
        val snapshot = latest ?: return null
        if (snapshot.packageName != packageName || snapshot.screenFingerprint != screenFingerprint) {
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
            if (targets.any { target ->
                    label == target || label.contains(target) || target.contains(label)
                }) index else null
        }
        return matches.distinct().singleOrNull()
    }

    private fun normalizeResultLabel(value: String): String =
        value.trim().lowercase().replace(Regex("\\s+"), " ")

    data class Target(val packageName: String, val screenFingerprint: String, val label: String)
    @Volatile private var lastVerifiedTarget: Target? = null

    @Synchronized
    fun rememberTarget(packageName: String, screenFingerprint: String, label: String) {
        lastVerifiedTarget = if (packageName.isNotBlank() && screenFingerprint.isNotBlank() && label.isNotBlank())
            Target(packageName, screenFingerprint, label.take(180)) else null
    }

    @Synchronized
    fun resolveReference(packageName: String, screenFingerprint: String): String? {
        val target = lastVerifiedTarget ?: return null
        if (target.packageName != packageName || target.screenFingerprint != screenFingerprint) {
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
}
