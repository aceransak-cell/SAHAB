package com.sahab.assistant

import android.view.accessibility.AccessibilityEvent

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

    /**
     * Observes an Accessibility event even when no application root is
     * currently available. A rootless window/focus transition invalidates all
     * outstanding targets instead of silently preserving the old generation.
     */
    @Synchronized
    fun observeEvent(packageName: String?, invalidatingEvent: Boolean): Long {
        val safePackage = packageName?.takeIf { it.isNotBlank() }
        return if (safePackage == null) {
            if (invalidatingEvent) invalidate() else generation
        } else {
            observe(safePackage, invalidatingEvent)
        }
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

/** Event classes that make a previously captured target identity stale. */
internal object AccessibilityGenerationEventPolicy {
    fun invalidatesTarget(eventType: Int): Boolean =
        eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ||
            eventType == AccessibilityEvent.TYPE_WINDOWS_CHANGED ||
            eventType == AccessibilityEvent.TYPE_VIEW_FOCUSED ||
            eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED
}
