package com.sahab.assistant

/**
 * Metadata-only dialogue context. It intentionally does not retain transcripts,
 * typed text, screenshots, clipboard contents, or contact details.
 */
object DialogueContextMemory {
    data class Snapshot(
        val lastIntent: SahabIntentDomain,
        val packageName: String?,
        val screenSignature: String?,
        val updatedAtMillis: Long
    )

    private const val MAX_AGE_MILLIS = 45_000L
    @Volatile private var latest: Snapshot? = null

    @Synchronized
    fun record(
        analysis: SahabIntentAnalysis,
        packageName: String?,
        screenSignature: String?,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (!analysis.isActionable) return
        latest = Snapshot(analysis.domain, packageName, screenSignature, nowMillis)
    }

    @Synchronized
    fun current(
        packageName: String?,
        nowMillis: Long = System.currentTimeMillis()
    ): Snapshot? {
        val snapshot = latest ?: return null
        if (nowMillis < snapshot.updatedAtMillis ||
            nowMillis - snapshot.updatedAtMillis > MAX_AGE_MILLIS ||
            (!snapshot.packageName.isNullOrBlank() && snapshot.packageName != packageName)
        ) {
            latest = null
            return null
        }
        return snapshot
    }

    @Synchronized
    fun clear() {
        latest = null
    }
}
