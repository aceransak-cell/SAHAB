package com.sahab.assistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.os.Handler
import android.os.Looper
import java.util.concurrent.atomic.AtomicBoolean

/** A process-local, single-owner gate for gestures dispatched by SAHAB engines. */
internal class AccessibilityGestureLeaseCoordinator {
    data class Lease internal constructor(val token: Long)

    private var nextToken = 0L
    private var active: Lease? = null

    @Synchronized
    fun acquire(): Lease? {
        if (active != null) return null
        nextToken = if (nextToken == Long.MAX_VALUE) 1L else nextToken + 1L
        return Lease(nextToken).also { active = it }
    }

    @Synchronized
    fun release(lease: Lease): Boolean {
        if (active != lease) return false
        active = null
        return true
    }

    @Synchronized
    fun currentLease(): Lease? = active
}

/**
 * Serializes every SAHAB dispatchGesture call. Android can cancel an in-flight
 * gesture when another service dispatches one; this gate prevents SAHAB's own
 * tap/drag/long-press/scroll engines from cancelling one another.
 */
internal object AccessibilityGestureCoordinator {
    private val leases = AccessibilityGestureLeaseCoordinator()
    private val mainHandler = Handler(Looper.getMainLooper())

    fun dispatch(
        service: AccessibilityService,
        gesture: GestureDescription,
        timeoutMillis: Long = DEFAULT_TIMEOUT_MILLIS,
        callback: (Boolean) -> Unit = {}
    ): Boolean {
        val lease = leases.acquire()
        if (lease == null) {
            callback(false)
            return false
        }

        val completed = AtomicBoolean(false)
        val watchdog = Runnable { finish(lease, completed, callback, false) }
        fun complete(success: Boolean) = finish(lease, completed, callback, success)

        if (!mainHandler.postDelayed(watchdog, timeoutMillis.coerceIn(500L, 15_000L))) {
            complete(false)
            return false
        }
        val accepted = try {
            service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        mainHandler.removeCallbacks(watchdog)
                        complete(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        mainHandler.removeCallbacks(watchdog)
                        complete(false)
                    }
                },
                mainHandler
            )
        } catch (_: Exception) {
            false
        }

        if (!accepted) {
            mainHandler.removeCallbacks(watchdog)
            complete(false)
        }
        return accepted
    }

    private fun finish(
        lease: AccessibilityGestureLeaseCoordinator.Lease,
        completed: AtomicBoolean,
        callback: (Boolean) -> Unit,
        success: Boolean
    ) {
        if (!completed.compareAndSet(false, true)) return
        leases.release(lease)
        callback(success)
    }

    private const val DEFAULT_TIMEOUT_MILLIS = 8_000L
}
