package com.sahab.assistant

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Authenticated, bounded persistence for status metadata only.
 * Task text, summaries, evidence, and URLs are intentionally absent from this format.
 */
internal class SahabAgentExecutionStatusPersistence(
    private val file: File,
    private val keyProvider: () -> SecretKey
) {
    fun load(): List<SahabAgentExecutionStatusStore.Entry> {
        if (!file.exists()) return emptyList()
        require(file.isFile && file.length() in (MAGIC.size + 30L)..MAX_ENCRYPTED_BYTES) {
            "STATUS_JOURNAL_INVALID_SIZE"
        }
        val encoded = file.readBytes()
        val plain = try {
            decrypt(encoded)
        } finally {
            encoded.fill(0)
        }
        return try {
            decode(plain)
        } finally {
            plain.fill(0)
        }
    }

    fun save(entries: List<SahabAgentExecutionStatusStore.Entry>): Boolean = runCatching {
        validateEntries(entries)
        val plain = encode(entries)
        var encrypted: ByteArray? = null
        var temporary: File? = null
        try {
            val parent = file.parentFile ?: error("STATUS_JOURNAL_PARENT_MISSING")
            check(parent.exists() || parent.mkdirs()) { "STATUS_JOURNAL_DIRECTORY_FAILED" }
            val temp = File(parent, file.name + ".tmp")
            temporary = temp
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, keyProvider())
            val ciphertext = cipher.doFinal(plain)
            encrypted = ciphertext
            FileOutputStream(temp).use { output ->
                output.write(MAGIC)
                output.write(cipher.iv.size)
                output.write(cipher.iv)
                output.write(ciphertext)
                output.fd.sync()
            }
            check(temp.length() <= MAX_ENCRYPTED_BYTES) { "STATUS_JOURNAL_TOO_LARGE" }
            check(temp.renameTo(file)) { "STATUS_JOURNAL_ATOMIC_RENAME_FAILED" }
        } finally {
            temporary?.delete()
            plain.fill(0)
            encrypted?.fill(0)
        }
    }.isSuccess

    private fun decrypt(encoded: ByteArray): ByteArray =
        DataInputStream(ByteArrayInputStream(encoded)).use { input ->
            val magic = ByteArray(MAGIC.size)
            input.readFully(magic)
            require(magic.contentEquals(MAGIC)) { "STATUS_JOURNAL_BAD_MAGIC" }
            val ivLength = input.read()
            require(ivLength in 12..16) { "STATUS_JOURNAL_BAD_IV" }
            val iv = ByteArray(ivLength)
            var encrypted = ByteArray(0)
            try {
                input.readFully(iv)
                encrypted = ByteArray(input.available())
                input.readFully(encrypted)
                require(encrypted.size >= 17) { "STATUS_JOURNAL_TRUNCATED" }
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, keyProvider(), GCMParameterSpec(128, iv))
                cipher.doFinal(encrypted)
            } finally {
                iv.fill(0)
                encrypted.fill(0)
            }
        }

    private fun encode(entries: List<SahabAgentExecutionStatusStore.Entry>): ByteArray =
        ByteArrayOutputStream().use { buffer ->
            DataOutputStream(buffer).use { output ->
                output.writeInt(FORMAT_VERSION)
                output.writeInt(entries.size)
                entries.forEach { entry ->
                    output.writeUTF(entry.executionId)
                    output.writeUTF(entry.kind)
                    output.writeUTF(entry.state)
                    output.writeBoolean(entry.errorCode != null)
                    entry.errorCode?.let(output::writeUTF)
                    output.writeLong(entry.startedAtMillis)
                    output.writeLong(entry.finishedAtMillis)
                    output.writeBoolean(entry.sideEffectRisk)
                    output.writeInt(entry.stepStates.size)
                    entry.stepStates.forEach(output::writeUTF)
                }
            }
            buffer.toByteArray()
        }

    private fun decode(plain: ByteArray): List<SahabAgentExecutionStatusStore.Entry> =
        DataInputStream(ByteArrayInputStream(plain)).use { input ->
            require(input.readInt() == FORMAT_VERSION) { "STATUS_JOURNAL_VERSION_UNSUPPORTED" }
            val count = input.readInt()
            require(count in 0..MAX_ENTRIES) { "STATUS_JOURNAL_ENTRY_COUNT_INVALID" }
            val entries = ArrayList<SahabAgentExecutionStatusStore.Entry>(count)
            repeat(count) {
                val id = input.readUTF()
                val kind = input.readUTF()
                val state = input.readUTF()
                val errorCode = if (input.readBoolean()) input.readUTF() else null
                val started = input.readLong()
                val finished = input.readLong()
                val sideEffectRisk = input.readBoolean()
                val stepCount = input.readInt()
                require(stepCount in 0..MAX_STEPS) { "STATUS_JOURNAL_STEP_COUNT_INVALID" }
                val steps = List(stepCount) { input.readUTF() }
                entries += SahabAgentExecutionStatusStore.Entry(
                    executionId = id,
                    kind = kind,
                    state = state,
                    errorCode = errorCode,
                    startedAtMillis = started,
                    finishedAtMillis = finished,
                    stepStates = steps,
                    sideEffectRisk = sideEffectRisk
                )
            }
            require(input.available() == 0) { "STATUS_JOURNAL_TRAILING_DATA" }
            validateEntries(entries)
            entries
        }

    private fun validateEntries(entries: List<SahabAgentExecutionStatusStore.Entry>) {
        require(entries.size <= MAX_ENTRIES) { "STATUS_JOURNAL_ENTRY_COUNT_INVALID" }
        require(entries.map { it.executionId }.distinct().size == entries.size) {
            "STATUS_JOURNAL_DUPLICATE_ID"
        }
        entries.forEach { entry ->
            require(entry.executionId.matches(ID_PATTERN)) { "STATUS_JOURNAL_ID_INVALID" }
            require(entry.kind in ALLOWED_KINDS) { "STATUS_JOURNAL_KIND_INVALID" }
            require(entry.state in ALLOWED_STATES) { "STATUS_JOURNAL_STATE_INVALID" }
            require(entry.errorCode == null || entry.errorCode.matches(ERROR_PATTERN)) {
                "STATUS_JOURNAL_ERROR_CODE_INVALID"
            }
            require(entry.startedAtMillis >= 0L && entry.finishedAtMillis >= entry.startedAtMillis) {
                "STATUS_JOURNAL_TIMESTAMP_INVALID"
            }
            require(entry.stepStates.size <= MAX_STEPS && entry.stepStates.all {
                it.length <= 128 && it.matches(STEP_PATTERN)
            }) { "STATUS_JOURNAL_STEP_INVALID" }
        }
    }

    companion object {
        private const val FORMAT_VERSION = 1
        private const val MAX_ENTRIES = 12
        private const val MAX_STEPS = 5
        private const val MAX_ENCRYPTED_BYTES = 24_576L
        private val MAGIC = byteArrayOf(0x53, 0x41, 0x48, 0x41, 0x42, 0x53, 0x54, 0x31)
        private val ID_PATTERN = Regex("[a-fA-F0-9-]{36}")
        private val ERROR_PATTERN = Regex("[A-Z0-9_:-]{1,96}")
        private val STEP_PATTERN = Regex("(CREATED|QUEUED|PLANNED|WAITING_FOR_APPROVAL|SUCCEEDED|FAILED|REJECTED|EXPIRED|CANCELLED|BLOCKED|RUNNING|INTERRUPTED|OUTCOME_UNKNOWN|NEEDS_USER_INPUT)(:[A-Z0-9_:-]{1,96})?")
        private val ALLOWED_KINDS = setOf("TASK", "DEVICE_SEQUENCE")
        private val ALLOWED_STATES = setOf(
            "CREATED", "QUEUED", "PLANNED", "WAITING_FOR_APPROVAL",
            "RUNNING", "SUCCEEDED", "FAILED", "BLOCKED", "CANCELLED",
            "EXPIRED", "REJECTED", "NEEDS_USER_INPUT", "STOPPED",
            "INTERRUPTED", "OUTCOME_UNKNOWN"
        )

        internal fun recoverAbandonedEntries(
            entries: List<SahabAgentExecutionStatusStore.Entry>,
            nowMillis: Long
        ): List<SahabAgentExecutionStatusStore.Entry> = entries.map { entry ->
            if (entry.state != "RUNNING") entry else entry.copy(
                state = if (entry.sideEffectRisk) "OUTCOME_UNKNOWN" else "INTERRUPTED",
                errorCode = "PROCESS_DIED_DURING_EXECUTION",
                finishedAtMillis = maxOf(nowMillis, entry.startedAtMillis)
            )
        }
    }
}
