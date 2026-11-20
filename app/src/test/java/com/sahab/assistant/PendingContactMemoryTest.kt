package com.sahab.assistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PendingContactMemoryTest {
    @Test
    fun keepsChoicesOnlyInShortLivedMemory() {
        PendingContactMemory.clear()
        PendingContactMemory.store(
            listOf(SahabContactMatch("Ali", "+46000000001")),
            1_000L
        )
        assertEquals("Ali", PendingContactMemory.get(0, 2_000L)?.name)
        assertNull(PendingContactMemory.get(0, 301_001L))
        PendingContactMemory.clear()
    }

    @Test
    fun rejectsInvalidIndexAndClockRollback() {
        PendingContactMemory.clear()
        PendingContactMemory.store(
            listOf(SahabContactMatch("Ali", "+46000000001")),
            10_000L
        )
        assertNull(PendingContactMemory.get(1, 11_000L))
        assertNull(PendingContactMemory.get(0, 9_999L))
        PendingContactMemory.clear()
    }
}
