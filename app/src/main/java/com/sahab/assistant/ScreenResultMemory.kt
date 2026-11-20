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

    @Synchronized
    fun clear() {
        latest = null
    }
}
