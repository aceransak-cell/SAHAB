package com.sahab.assistant

/**
 * Monotonic invalidation counter for short-lived Accessibility target snapshots.
 * It stores only package identity and a counter, never screen or field content.
 */
internal class InteractionGenerationTracker {
    private var generation: Long = 0L
    private var observedPackage: String? = null

    @Synchronized
    fun observe(packageName: String, windowOrFocusChanged: Boolean): Long {
        val packageChanged = observedPackage != packageName
        if (packageChanged || windowOrFocusChanged) generation++
        observedPackage = packageName
        return generation
    }

    @Synchronized
    fun invalidate(): Long {
        generation++
        observedPackage = null
        return generation
    }

    @Synchronized
    fun current(): Long = generation
}
