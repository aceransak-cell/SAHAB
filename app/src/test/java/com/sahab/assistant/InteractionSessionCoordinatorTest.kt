package com.sahab.assistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractionSessionCoordinatorTest {
    private fun target(generation: Long = 1L) = InteractionTargetSnapshot(
        packageName = "example.app",
        windowId = 2,
        viewIdResourceName = "example:id/editor",
        className = "android.widget.EditText",
        bounds = InteractionBounds(10, 20, 300, 80),
        generation = generation
    )

    @Test
    fun onlyOneMutationLeaseCanBeActiveAtATime() {
        val first = InteractionSessionCoordinator.acquire(
            target(), UniversalInputRoute.ACCESSIBILITY
        )
        assertNotNull(first)
        assertNull(
            InteractionSessionCoordinator.acquire(
                target(), UniversalInputRoute.CLIPBOARD
            )
        )
        assertTrue(InteractionSessionCoordinator.release(first!!))
    }

    @Test
    fun staleLeaseCannotReleaseNewerOwner() {
        val first = InteractionSessionCoordinator.acquire(
            target(), UniversalInputRoute.ACCESSIBILITY
        )!!
        assertTrue(InteractionSessionCoordinator.release(first))
        val second = InteractionSessionCoordinator.acquire(
            target(generation = 2L), UniversalInputRoute.CLIPBOARD
        )!!
        assertFalse(InteractionSessionCoordinator.release(first))
        assertNotNull(InteractionSessionCoordinator.currentLease())
        assertTrue(InteractionSessionCoordinator.release(second))
        assertNull(InteractionSessionCoordinator.currentLease())
    }

    @Test
    fun nonIdentifiableTargetCannotAcquireLease() {
        val invalid = target().copy(viewIdResourceName = null, bounds = null)
        assertNull(
            InteractionSessionCoordinator.acquire(
                invalid, UniversalInputRoute.ACCESSIBILITY
            )
        )
    }

    @Test
    fun leaseIsReleasedWhenMutationBlockThrows() {
        val thrown = runCatching {
            InteractionSessionCoordinator.withLease(
                target(),
                UniversalInputRoute.ACCESSIBILITY,
                onBusy = { false }
            ) {
                throw IllegalStateException("expected test exception")
            }
        }.isFailure
        assertTrue(thrown)
        val next = InteractionSessionCoordinator.acquire(
            target(), UniversalInputRoute.CLIPBOARD
        )
        assertNotNull(next)
        assertTrue(InteractionSessionCoordinator.release(next!!))
    }

    @Test
    fun withLeaseReturnsBusyValueWithoutRunningMutation() {
        val first = InteractionSessionCoordinator.acquire(
            target(), UniversalInputRoute.ACCESSIBILITY
        )!!
        var ran = false
        val result = InteractionSessionCoordinator.withLease(
            target(),
            UniversalInputRoute.CLIPBOARD,
            onBusy = { "busy" }
        ) {
            ran = true
            "ran"
        }
        assertTrue(result == "busy")
        assertFalse(ran)
        assertTrue(InteractionSessionCoordinator.release(first))
    }
}


    @Test
    fun inputMethodMustPassAdmissionPolicyAndAcquireInputMethodRouteLease() {
        val editor = InputMethodEditorSnapshot(
            packageName = "example.app",
            fieldId = 12,
            inputType = 0x00000001,
            selectionStart = 0,
            selectionEnd = 0,
            sensitivity = InteractionFieldSensitivity.NORMAL,
            target = target(),
            generation = 1L,
            inputConnectionAvailable = true
        )
        val lease = InteractionSessionCoordinator.acquireInputMethodLease(editor, 5)
        assertNotNull(lease)
        assertTrue(lease!!.route == UniversalInputRoute.INPUT_METHOD)
        assertTrue(InteractionSessionCoordinator.release(lease))
    }

    @Test
    fun inputMethodCannotAcquireLeaseForProtectedOrStaleEditor() {
        val protectedEditor = InputMethodEditorSnapshot(
            packageName = "example.app",
            fieldId = 12,
            inputType = 0x00000001,
            selectionStart = 0,
            selectionEnd = 0,
            sensitivity = InteractionFieldSensitivity.PASSWORD,
            target = target(),
            generation = 1L,
            inputConnectionAvailable = true
        )
        assertNull(InteractionSessionCoordinator.acquireInputMethodLease(protectedEditor, 5))

        val staleEditor = protectedEditor.copy(
            sensitivity = InteractionFieldSensitivity.NORMAL,
            generation = 2L
        )
        assertNull(InteractionSessionCoordinator.acquireInputMethodLease(staleEditor, 5))
    }
