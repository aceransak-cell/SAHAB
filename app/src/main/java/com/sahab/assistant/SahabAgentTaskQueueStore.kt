package com.sahab.assistant

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec

/**
 * Small encrypted durable queue. Both task payload and lifecycle metadata are
 * authenticated and encrypted with the existing Android Keystore AES-GCM key.
 * This class does not schedule background execution; callers must explicitly
 * claim and execute work while the app's execution policy is active.
 */
internal class SahabAgentTaskQueueStore(context: Context) {
    data class Record(
        val taskId: String,
        val correlationId: String,
        val idempotencyKey: String,
        val task: SahabAgentTask,
        val state: SahabAgentTaskState,
        val createdAtMillis: Long,
        val expiresAtMillis: Long,
        val attempts: Int
    )

    private val directory = File(context.applicationContext.filesDir, "agent-task-queue").apply { mkdirs() }

    @Synchronized
    fun enqueue(record: Record): Boolean = runCatching {
        require(validId(record.taskId) && validId(record.correlationId) && validId(record.idempotencyKey))
        require(record.task.objective.isNotBlank() && record.task.objective.length <= MAX_TEXT_CHARS)
        require(record.task.target == null || record.task.target.length <= MAX_TEXT_CHARS)
        require(record.expiresAtMillis > record.createdAtMillis)
        require(record.state == SahabAgentTaskState.QUEUED)
        pruneTerminalRecords()
        val current = listRecords()
        if (current.count { !SahabAgentTaskLifecycle.isTerminal(it.state) } >= MAX_ACTIVE_RECORDS) return false
        if (current.any { it.idempotencyKey == record.idempotencyKey }) return false
        val target = fileFor(record.taskId)
        if (target.exists()) return false
        writeEncrypted(target, encode(record))
        true
    }.getOrDefault(false)

    @Synchronized
    fun get(taskId: String): Record? {
        if (!validId(taskId)) return null
        val bytes = readEncrypted(fileFor(taskId)) ?: return null
        return try { decode(bytes) } finally { bytes.fill(0) }
    }

    @Synchronized
    fun listRecords(): List<Record> =
        directory.listFiles()?.asSequence()
            ?.filter { it.isFile && it.extension == "task" }
            ?.mapNotNull { file ->
                val bytes = readEncrypted(file) ?: return@mapNotNull null
                try { runCatching { decode(bytes) }.getOrNull() } finally { bytes.fill(0) }
            }
            ?.sortedBy { it.createdAtMillis }
            ?.take(MAX_ACTIVE_RECORDS + MAX_RETAINED_TERMINAL_RECORDS)
            ?.toList()
            .orEmpty()

    @Synchronized
    fun claimNext(nowMillis: Long = System.currentTimeMillis()): Record? {
        val queued = listRecords().filter { it.state == SahabAgentTaskState.QUEUED }
        queued.filter { nowMillis >= it.expiresAtMillis }.forEach {
            update(it.copy(state = SahabAgentTaskState.EXPIRED))
        }
        queued.filter { nowMillis < it.expiresAtMillis && it.attempts >= MAX_ATTEMPTS }.forEach {
            update(it.copy(state = SahabAgentTaskState.FAILED))
        }
        val next = queued.firstOrNull {
            nowMillis < it.expiresAtMillis &&
                it.attempts < MAX_ATTEMPTS &&
                SahabAgentOrchestrator.route(it.task)?.requiresUserApproval != true
        } ?: return null
        if (!SahabAgentTaskLifecycle.canTransition(next.state, SahabAgentTaskState.RUNNING)) return null
        val claimed = next.copy(state = SahabAgentTaskState.RUNNING, attempts = next.attempts + 1)
        return if (update(claimed)) claimed else null
    }

    @Synchronized
    fun update(record: Record): Boolean = runCatching {
        val current = get(record.taskId) ?: return false
        if (current.correlationId != record.correlationId ||
            current.idempotencyKey != record.idempotencyKey ||
            !SahabAgentTaskLifecycle.canTransition(current.state, record.state) &&
                current.state != record.state
        ) return false
        require(record.attempts in current.attempts..MAX_ATTEMPTS)
        writeEncrypted(fileFor(record.taskId), encode(record))
        true
    }.getOrDefault(false)

    @Synchronized
    fun recoverInterrupted(nowMillis: Long = System.currentTimeMillis()): Int {
        var recovered = 0
        listRecords().filter { it.state == SahabAgentTaskState.RUNNING }.forEach { record ->
            val nextState = if (nowMillis >= record.expiresAtMillis) {
                SahabAgentTaskState.EXPIRED
            } else {
                SahabAgentTaskState.FAILED
            }
            if (update(record.copy(state = nextState))) recovered++
        }
        return recovered
    }

    @Synchronized
    fun delete(taskId: String): Boolean =
        if (validId(taskId)) fileFor(taskId).delete() else false

    private fun pruneTerminalRecords() {
        val terminal = listRecords()
            .filter { SahabAgentTaskLifecycle.isTerminal(it.state) }
            .sortedByDescending { it.createdAtMillis }
        terminal.drop(MAX_RETAINED_TERMINAL_RECORDS).forEach { delete(it.taskId) }
    }

    private fun encode(record: Record): ByteArray = ByteArrayOutputStream().use { buffer ->
        DataOutputStream(buffer).use { out ->
            out.writeInt(FORMAT_VERSION)
            out.writeUTF(record.taskId)
            out.writeUTF(record.correlationId)
            out.writeUTF(record.idempotencyKey)
            out.writeUTF(record.task.kind.name)
            out.writeUTF(record.task.objective)
            out.writeBoolean(record.task.target != null)
            record.task.target?.let(out::writeUTF)
            out.writeLong(record.task.requestedAtMillis)
            out.writeUTF(record.state.name)
            out.writeLong(record.createdAtMillis)
            out.writeLong(record.expiresAtMillis)
            out.writeInt(record.attempts)
        }
        buffer.toByteArray()
    }

    private fun decode(bytes: ByteArray): Record = DataInputStream(ByteArrayInputStream(bytes)).use { input ->
        require(input.readInt() == FORMAT_VERSION)
        val taskId = input.readUTF()
        val correlationId = input.readUTF()
        val idempotencyKey = input.readUTF()
        val kind = SahabAgentTaskKind.valueOf(input.readUTF())
        val objective = input.readUTF()
        val target = if (input.readBoolean()) input.readUTF() else null
        val requestedAt = input.readLong()
        val state = SahabAgentTaskState.valueOf(input.readUTF())
        val createdAt = input.readLong()
        val expiresAt = input.readLong()
        val attempts = input.readInt()
        require(input.available() == 0)
        require(validId(taskId) && validId(correlationId) && validId(idempotencyKey))
        require(objective.isNotBlank() && objective.length <= MAX_TEXT_CHARS)
        require(target == null || target.length <= MAX_TEXT_CHARS)
        require(attempts in 0..MAX_ATTEMPTS && expiresAt > createdAt)
        Record(taskId, correlationId, idempotencyKey,
            SahabAgentTask(kind, objective, target, requestedAt), state, createdAt, expiresAt, attempts)
    }

    private fun writeEncrypted(target: File, plain: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, KnowledgeNotebookCrypto.getBinaryKey())
        val encrypted = cipher.doFinal(plain)
        val temp = File(directory, target.name + ".tmp")
        try {
            temp.outputStream().use { output ->
                output.write(MAGIC)
                output.write(cipher.iv.size)
                output.write(cipher.iv)
                output.write(encrypted)
                output.fd.sync()
            }
            check(temp.renameTo(target)) { "QUEUE_ATOMIC_RENAME_FAILED" }
        } finally {
            temp.delete()
            plain.fill(0)
            encrypted.fill(0)
        }
    }

    private fun readEncrypted(source: File): ByteArray? = runCatching {
        require(source.isFile && source.length() in (MAGIC.size + 13L)..MAX_ENCRYPTED_BYTES)
        source.inputStream().use { input ->
            val magic = ByteArray(MAGIC.size)
            var magicOffset = 0
            while (magicOffset < magic.size) {
                val count = input.read(magic, magicOffset, magic.size - magicOffset)
                require(count > 0)
                magicOffset += count
            }
            require(magic.contentEquals(MAGIC))
            val ivLength = input.read()
            require(ivLength in 12..16)
            val iv = ByteArray(ivLength)
            var offset = 0
            while (offset < iv.size) {
                val count = input.read(iv, offset, iv.size - offset)
                require(count > 0)
                offset += count
            }
            val encrypted = input.readBytes()
            require(encrypted.size in 17..MAX_ENCRYPTED_BYTES.toInt())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, KnowledgeNotebookCrypto.getBinaryKey(), GCMParameterSpec(128, iv))
            cipher.doFinal(encrypted)
        }
    }.getOrNull()

    private fun fileFor(taskId: String) = File(directory, "$taskId.task")
    private fun validId(value: String) = value.matches(ID_PATTERN)

    companion object {
        private const val FORMAT_VERSION = 1
        private const val MAX_ACTIVE_RECORDS = 48
        private const val MAX_RETAINED_TERMINAL_RECORDS = 16
        private const val MAX_TEXT_CHARS = 2_000
        private const val MAX_ATTEMPTS = 5
        private const val MAX_ENCRYPTED_BYTES = 16_384L
        private val MAGIC = byteArrayOf(0x53, 0x41, 0x48, 0x41, 0x42, 0x51, 0x31)
        private val ID_PATTERN = Regex("[a-fA-F0-9-]{36}")
    }
}
