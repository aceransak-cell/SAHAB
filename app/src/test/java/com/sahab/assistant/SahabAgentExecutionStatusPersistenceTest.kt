package com.sahab.assistant

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.UUID
import javax.crypto.spec.SecretKeySpec

class SahabAgentExecutionStatusPersistenceTest {
    private fun withPersistence(block: (SahabAgentExecutionStatusPersistence, File) -> Unit) {
        val directory = File(
            System.getProperty("java.io.tmpdir"),
            "sahab-status-${UUID.randomUUID()}"
        )
        check(directory.mkdirs())
        val key = SecretKeySpec(ByteArray(32) { (it + 1).toByte() }, "AES")
        try {
            block(
                SahabAgentExecutionStatusPersistence(
                    File(directory, "status.bin")
                ) { key },
                directory
            )
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun entry(
        id: String = "7f5f4b52-2f4d-4c0a-a4a1-84e6e3d8d1c1",
        state: String = "RUNNING",
        sideEffectRisk: Boolean = true
    ) = SahabAgentExecutionStatusStore.Entry(
        executionId = id,
        kind = "TASK",
        state = state,
        errorCode = null,
        startedAtMillis = 100L,
        finishedAtMillis = 100L,
        sideEffectRisk = sideEffectRisk
    )

    @Test fun encryptedJournalRoundTripsMetadataWithoutPlaintextIdentifiers() = withPersistence { store, directory ->
        val expected = listOf(entry())
        assertTrue(store.save(expected))
        val encoded = File(directory, "status.bin").readBytes()
        val asText = String(encoded, Charsets.ISO_8859_1)
        assertFalse(asText.contains(expected.single().executionId))
        assertEquals(expected, store.load())
    }

    @Test fun modifiedCiphertextIsRejectedWithoutPartialRecovery() = withPersistence { store, directory ->
        assertTrue(store.save(listOf(entry())))
        val file = File(directory, "status.bin")
        val bytes = file.readBytes()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0x40).toByte()
        file.writeBytes(bytes)

        var rejected = false
        try {
            store.load()
        } catch (_: Exception) {
            rejected = true
        }
        assertTrue(rejected)
    }

    @Test fun journalRejectsMoreThanTwelveEntriesAndUnsafeMetadata() = withPersistence { store, _ ->
        val tooMany = (0..12).map { index ->
            entry(id = "7f5f4b52-2f4d-4c0a-a4a1-84e6e3d8d1c${index % 10}")
        }
        assertFalse(store.save(tooMany))
        assertFalse(store.save(listOf(entry().copy(errorCode = "PRIVATE SCREEN TEXT"))))
        assertFalse(store.save(listOf(entry().copy(state = "UNKNOWN_STATE"))))
    }



    @Test fun sequenceAwaitingApprovalIsInterruptedUntilRiskBoundaryIsPersisted() {
        val waiting = entry(
            id = "8f5f4b52-2f4d-4c0a-a4a1-84e6e3d8d1c3",
            sideEffectRisk = false
        ).copy(kind = "DEVICE_SEQUENCE")
        val dispatched = waiting.copy(sideEffectRisk = true)

        val beforeDispatch = SahabAgentExecutionStatusPersistence.recoverAbandonedEntries(
            listOf(waiting), nowMillis = 600L
        ).single()
        val afterDispatch = SahabAgentExecutionStatusPersistence.recoverAbandonedEntries(
            listOf(dispatched), nowMillis = 700L
        ).single()

        assertEquals("INTERRUPTED", beforeDispatch.state)
        assertEquals("OUTCOME_UNKNOWN", afterDispatch.state)
    }

    @Test fun recoveredOutcomeSurvivesASecondProcessLoad() = withPersistence { store, _ ->
        assertTrue(store.save(listOf(entry())))
        val recovered = SahabAgentExecutionStatusPersistence.recoverAbandonedEntries(
            store.load(),
            nowMillis = 900L
        )
        assertEquals("OUTCOME_UNKNOWN", recovered.single().state)
        assertTrue(store.save(recovered))

        val afterRestart = store.load()
        assertEquals("OUTCOME_UNKNOWN", afterRestart.single().state)
        assertEquals("PROCESS_DIED_DURING_EXECUTION", afterRestart.single().errorCode)
    }

    @Test fun abandonedDeviceWorkBecomesUnknownAndNonDeviceWorkInterrupted() {
        val device = entry()
        val nonDevice = entry(
            id = "8f5f4b52-2f4d-4c0a-a4a1-84e6e3d8d1c2",
            sideEffectRisk = false
        )
        val recovered = SahabAgentExecutionStatusPersistence.recoverAbandonedEntries(
            listOf(device, nonDevice),
            nowMillis = 500L
        )

        assertEquals("OUTCOME_UNKNOWN", recovered[0].state)
        assertEquals("INTERRUPTED", recovered[1].state)
        assertEquals("PROCESS_DIED_DURING_EXECUTION", recovered[0].errorCode)
        assertEquals(500L, recovered[0].finishedAtMillis)
    }
}
