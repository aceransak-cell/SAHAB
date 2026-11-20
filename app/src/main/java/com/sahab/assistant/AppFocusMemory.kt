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
    private var currentAtMillis: Long = 0L
    private var previousPackage: String? = null
    private var previousAtMillis: Long = 0L

    @Synchronized
    fun record(packageName: String, nowMillis: Long = System.currentTimeMillis()) {
        val pkg = packageName.trim()
        if (pkg.isBlank() || isIgnored(pkg)) return
        if (pkg == currentPackage) {
            currentAtMillis = nowMillis
            return
        }
        previousPackage = currentPackage
        previousAtMillis = currentAtMillis
        currentPackage = pkg
        currentAtMillis = nowMillis
    }

    /**
     * If the actual foreground is the last observed app, return the app before
     * it. If the user is on SAHAB, Home, System UI, or a keyboard, return the
     * last observed external app instead.
     */
    @Synchronized
    fun previousPackage(
        foregroundPackage: String? = null,
        nowMillis: Long = System.currentTimeMillis()
    ): String? {
        val foreground = foregroundPackage?.trim().orEmpty()
        val target = if (foreground.isBlank() || isIgnored(foreground) ||
            foreground != currentPackage
        ) currentPackage else previousPackage
        val timestamp = if (target == currentPackage) currentAtMillis else previousAtMillis
        if (target == null) return null
        if (nowMillis < timestamp || nowMillis - timestamp > MAX_AGE_MILLIS) {
            if (target == currentPackage) {
                currentPackage = null
                currentAtMillis = 0L
            } else {
                previousPackage = null
                previousAtMillis = 0L
            }
            return null
        }
        return target
    }

    @Synchronized
    fun clear() {
        currentPackage = null
        currentAtMillis = 0L
        previousPackage = null
        previousAtMillis = 0L
    }

    private fun isIgnored(packageName: String): Boolean {
        val normalized = packageName.lowercase()
        return normalized in ignoredExact ||
            normalized.contains("inputmethod") ||
            normalized.contains("keyboard") ||
            normalized.contains("launcher") ||
            normalized.endsWith(".ime")
    }
}
