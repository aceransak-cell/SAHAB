package com.sahab.assistant

import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Small thread-safe cancellation primitive shared by the transfer coordinator
 * and active HTTP connection. Cancellation is cooperative and never interrupts
 * an unrelated thread.
 */
internal class ModelAssetCancellationToken {
    private val cancelled = AtomicBoolean(false)
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    val isCancelled: Boolean
        get() = cancelled.get()

    fun cancel() {
        if (!cancelled.compareAndSet(false, true)) return
        listeners.forEach { listener -> runCatching(listener) }
        listeners.clear()
    }

    fun onCancel(listener: () -> Unit): AutoCloseable {
        val fired = AtomicBoolean(false)
        fun fireOnce() {
            if (fired.compareAndSet(false, true)) runCatching(listener)
        }
        if (cancelled.get()) {
            fireOnce()
            return AutoCloseable {}
        }
        val registered: () -> Unit = { fireOnce() }
        listeners += registered
        if (cancelled.get()) {
            listeners.remove(registered)
            fireOnce()
        }
        return AutoCloseable { listeners.remove(registered) }
    }
}
