package com.sahab.assistant

/**
 * Remembers only the last two external foreground package names in process
 * memory. System UI, launchers, keyboards, permission controllers, and SAHAB
 * itself are excluded; no screen text or app content is retained.
 */
object AppFocusMemory {
    private const val MAX_AGE_MILLIS = 30L * 60L * 1000L
    private val ignoredExact = setOf(
        "com.sahab.assistant",
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller"
    )
    private var currentPackage: String? = null
    private var previousPackage: String? = null
    private var previousAtMillis: Long = 0L

    @Synchronized
    fun record(packageName: String, nowMillis: Long = System.currentTimeMillis()) {
        val pkg = packageName.trim()
        if (pkg.isBlank() || isIgnored(pkg)) return
        if (pkg == currentPackage) return
        previousPackage = currentPackage
        previousAtMillis = nowMillis
        currentPackage = pkg
    }

    @Synchronized
    fun previousPackage(nowMillis: Long = System.currentTimeMillis()): String? {
        val previous = previousPackage ?: return null
        if (nowMillis < previousAtMillis || nowMillis - previousAtMillis > MAX_AGE_MILLIS) {
            previousPackage = null
            previousAtMillis = 0L
            return null
        }
        return previous
    }

    @Synchronized
    fun clear() {
        currentPackage = null
        previousPackage = null
        previousAtMillis = 0L
    }

    private fun isIgnored(packageName: String): Boolean {
        val normalized = packageName.lowercase()
        return normalized in ignoredExact ||
            normalized.contains("inputmethod") ||
            normalized.contains("keyboard") ||
            normalized.contains("launcher") ||
            normalized.contains("ime")
    }
}
