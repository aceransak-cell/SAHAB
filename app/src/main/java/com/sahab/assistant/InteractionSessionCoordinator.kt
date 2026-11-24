package com.sahab.assistant

/**
 * Process-local, single-owner lease for all target mutations.
 *
 * The lock is intentionally global rather than per-target: this prevents two
 * routes from racing while Android focus/window identity is changing. It stores
 * only target metadata and never retains field text or clipboard contents.
 */
internal data class InteractionSessionLease internal constructor(
    val id: Long,
    val target: InteractionTargetSnapshot,
    val route: UniversalInputRoute
)

internal object InteractionSessionCoordinator {
    private var nextLeaseId = 1L
    private var activeLease: InteractionSessionLease? = null

    @Synchronized
    fun acquire(
        target: InteractionTargetSnapshot,
        route: UniversalInputRoute
    ): InteractionSessionLease? {
        if (!target.isIdentifiable || activeLease != null) return null
        val lease = InteractionSessionLease(nextLeaseId++, target, route)
        activeLease = lease
        return lease
    }

    @Synchronized
    fun release(lease: InteractionSessionLease): Boolean {
        if (activeLease?.id != lease.id) return false
        activeLease = null
        return true
    }

    /**
     * InputMethodService must pass the same admission policy as Accessibility
     * and acquire the shared lease before touching its InputConnection.
     */
    fun acquireInputMethodLease(
        editor: InputMethodEditorSnapshot,
        textLength: Int
    ): InteractionSessionLease? {
        if (!InputMethodRoutePolicy.canCommitText(editor, textLength)) return null
        return acquire(editor.target, UniversalInputRoute.INPUT_METHOD)
    }

    @Synchronized
    fun currentLease(): InteractionSessionLease? = activeLease

    /**
     * Acquires before entering the mutation block and always releases afterward.
     * The busy result is supplied by the caller so each transaction preserves
     * its own typed outcome and reason code.
     */
    fun <T> withLease(
        target: InteractionTargetSnapshot,
        route: UniversalInputRoute,
        onBusy: () -> T,
        block: () -> T
    ): T {
        val lease = acquire(target, route) ?: return onBusy()
        return try {
            block()
        } finally {
            release(lease)
        }
    }
}
