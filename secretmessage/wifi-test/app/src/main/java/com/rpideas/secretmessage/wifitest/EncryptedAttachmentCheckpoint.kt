package com.rpideas.secretmessage.wifitest

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * One receiver-side durable prefix for one authenticated MLS peer and transfer ID. Each appended
 * chunk is encrypted and fsynced before write() returns, so a protocol progress acknowledgement
 * cannot get ahead of disk. Reopening discards only a physically incomplete trailing record; an
 * authentication failure is reported instead of silently accepting or deleting corrupted data.
 *
 * This stores no completed public file and performs no network operation. The caller still checks
 * the full SHA-256 before presenting a received file and controls consent, cancellation and quota.
 */
internal class EncryptedAttachmentCheckpoint(
    private val root: File,
    private val key: () -> SecretKey,
    private val peer: VerifiedAttachmentChannel.Handle,
    offer: AttachmentSignalCodec.Frame.Offer,
    private val maxStoredBytes: Long = DEFAULT_QUOTA,
    private val maxCheckpoints: Int = DEFAULT_COUNT,
) {
    private val offer = offer.copy(sha256 = offer.sha256.copyOf())
    private val folder: File
    private val data: File
    private val storageKey: String
    private var position = 0L
    private var records = 0
    private var dataLength = 0L
    private var outputOpen = false

    init {
        require(peer.peerId.matches(Regex("[0-9a-f]{16}")) && peer.peerKey.matches(Regex("[0-9a-f]{64}")))
        require(maxStoredBytes > 0 && maxCheckpoints > 0)
        AttachmentSignalCodec.encode(offer)
        folder = File(root, offer.id)
        data = File(folder, DATA)
        storageKey = folder.canonicalPath
        synchronized(STORAGE_LOCK) {
            check(root.isDirectory || root.mkdirs()) { "Cannot create checkpoint directory" }
            if (!folder.exists()) {
                val folders = root.listFiles() ?: throw IOException("Cannot inspect checkpoints")
                if (folders.count { it.isDirectory && ID.matches(it.name) } >= maxCheckpoints) throw IOException("Checkpoint storage is full")
                create()
            }
            verifyMetadata()
            recover()
        }
    }

    @Synchronized fun offset(): Long = position

    /** Snapshot of the exact durable prefix; no later appended bytes will be returned. */
    @Synchronized fun openPrefix(): InputStream {
        val count = records
        val size = position
        val input = RandomAccessFile(data, "r")
        try {
            if (input.readInt() != MAGIC) throw IOException("Invalid checkpoint")
            return PrefixInput(input, count, size)
        } catch (failure: Exception) { input.close(); throw failure }
    }

    /** The receive guard writes one chunk at a time. Only one appender may exist. */
    @Synchronized fun openAppender(): OutputStream {
        synchronized(STORAGE_LOCK) {
            check(!outputOpen && OPEN_APPENDERS.add(storageKey)) { "Checkpoint already open" }
            outputOpen = true
        }
        return object : OutputStream() {
            private var closed = false
            override fun write(value: Int) = write(byteArrayOf(value.toByte()), 0, 1)
            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                if (closed) throw IOException("Checkpoint closed")
                if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
                if (length == 0) return
                if (length > AttachmentReceiveGuard.MAX_CHUNK) throw IOException("Checkpoint chunk too large")
                append(buffer.copyOfRange(offset, offset + length))
            }
            override fun close() = synchronized(this@EncryptedAttachmentCheckpoint) {
                if (!closed) {
                    closed = true
                    synchronized(STORAGE_LOCK) { outputOpen = false; OPEN_APPENDERS.remove(storageKey) }
                }
            }
        }
    }

    /**
     * Durably record that the full file passed its digest. This permits a repeated offer after a
     * lost receipt to be acknowledged without showing the user a second copy. No marker is made
     * for a partial or damaged file. Call on a worker after the appender has closed.
     */
    @Synchronized fun markComplete(): Boolean {
        return synchronized(STORAGE_LOCK) {
            if (storageKey in OPEN_APPENDERS || position != offer.size || !fullDigestMatches()) return@synchronized false
            val marker = File(folder, RECEIPT)
            if (marker.exists()) return@synchronized isComplete()
            val pending = File(folder, ".$RECEIPT.pending")
            try {
                FileOutputStream(pending).use { file ->
                    DataOutputStream(file).use { out ->
                        writeRecord(out, "receipt", 0, offer.sha256)
                        out.flush(); file.fd.sync()
                    }
                }
                if (storedBytes() > maxStoredBytes) throw IOException("Checkpoint storage is full")
                if (!pending.renameTo(marker)) throw IOException("Cannot commit checkpoint receipt")
                true
            } catch (failure: Exception) {
                if (pending.exists() && !pending.delete()) failure.addSuppressed(IOException("Cannot remove incomplete receipt"))
                throw failure
            }
        }
    }

    /** Re-check both the authenticated marker and file content before suppressing a duplicate. */
    @Synchronized fun isComplete(): Boolean = synchronized(STORAGE_LOCK) {
        if (storageKey in OPEN_APPENDERS) throw IOException("Checkpoint is in use")
        val marker = File(folder, RECEIPT)
        if (!marker.exists()) return@synchronized false
        if (!marker.isFile || marker.length() !in 1..MAX_META_SEALED) throw IOException("Invalid checkpoint receipt")
        val saved = RandomAccessFile(marker, "r").use { file ->
            val value = readRecord(file, "receipt", 0, 32)
            if (file.filePointer != file.length()) throw IOException("Trailing checkpoint receipt")
            value
        }
        position == offer.size && MessageDigest.isEqual(saved, offer.sha256) && fullDigestMatches()
    }

    private fun fullDigestMatches(): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        openPrefix().use { input ->
            val buffer = ByteArray(AttachmentReceiveGuard.MAX_CHUNK)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                if (n == 0) throw IOException("Checkpoint did not progress")
                digest.update(buffer, 0, n)
            }
        }
        return MessageDigest.isEqual(digest.digest(), offer.sha256)
    }

    /** Remove only after explicit cancellation or after the caller has safely retained the result. */
    @Synchronized fun delete(): Boolean {
        return synchronized(STORAGE_LOCK) {
            if (storageKey in OPEN_APPENDERS) false else folder.deleteRecursively() && !folder.exists()
        }
    }

    private fun create() {
        val stage = File(root, ".${offer.id}.checkpoint-pending")
        if (stage.exists() && !stage.deleteRecursively()) throw IOException("Cannot remove incomplete checkpoint")
        if (!stage.mkdir()) throw IOException("Cannot create checkpoint")
        try {
            val plain = ByteArrayOutputStream().also { bytes ->
                DataOutputStream(bytes).use { out ->
                    out.writeUTF(peer.peerId); out.writeUTF(peer.peerKey)
                    out.writeUTF(AttachmentSignalCodec.encode(offer))
                }
            }.toByteArray()
            FileOutputStream(File(stage, META)).use { file ->
                DataOutputStream(file).use { out -> writeRecord(out, "meta", 0, plain); out.flush(); file.fd.sync() }
            }
            FileOutputStream(File(stage, DATA)).use { file ->
                DataOutputStream(file).use { out -> out.writeInt(MAGIC); out.flush(); file.fd.sync() }
            }
            if (storedBytes() > maxStoredBytes) throw IOException("Checkpoint storage is full")
            if (!stage.renameTo(folder)) throw IOException("Cannot commit checkpoint")
        } catch (failure: Exception) {
            if (!stage.deleteRecursively() && stage.exists()) failure.addSuppressed(IOException("Cannot remove incomplete checkpoint"))
            throw failure
        }
    }

    private fun verifyMetadata() {
        val metadata = File(folder, META)
        if (!metadata.isFile || metadata.length() !in 1..MAX_META_SEALED) throw IOException("Checkpoint metadata missing")
        val plain = RandomAccessFile(metadata, "r").use { input ->
            val value = readRecord(input, "meta", 0, MAX_META)
            if (input.filePointer != input.length()) throw IOException("Trailing checkpoint metadata")
            value
        }
        DataInputStream(ByteArrayInputStream(plain)).use { input ->
            val id = input.readUTF()
            val pin = input.readUTF()
            val existing = AttachmentSignalCodec.decode(input.readUTF()) as? AttachmentSignalCodec.Frame.Offer
                ?: throw IOException("Invalid checkpoint metadata")
            if (input.read() != -1 || id != peer.peerId || pin != peer.peerKey || existing.id != offer.id ||
                existing.name != offer.name || existing.mime != offer.mime || existing.voice != offer.voice ||
                existing.size != offer.size || !MessageDigest.isEqual(existing.sha256, offer.sha256)) {
                throw IOException("Checkpoint belongs to another peer or attachment")
            }
        }
    }

    private fun recover() {
        if (!data.isFile) throw IOException("Checkpoint data missing")
        RandomAccessFile(data, "rw").use { input ->
            if (input.readInt() != MAGIC) throw IOException("Invalid checkpoint")
            var count = 0
            var total = 0L
            while (input.filePointer < input.length()) {
                val start = input.filePointer
                if (input.length() - start < 4) { truncate(input, start); break }
                val length = input.readInt()
                if (length !in 1..AttachmentReceiveGuard.MAX_CHUNK) throw IOException("Invalid checkpoint record")
                if (input.length() - input.filePointer < NONCE + length + TAG) { truncate(input, start); break }
                input.seek(start)
                val plain = readRecord(input, "data", count, AttachmentReceiveGuard.MAX_CHUNK)
                if (plain.size.toLong() > offer.size - total) throw IOException("Checkpoint exceeds offered size")
                total += plain.size; count++
            }
            records = count; position = total; dataLength = input.length()
        }
    }

    private fun truncate(file: RandomAccessFile, length: Long) { file.setLength(length); file.fd.sync() }

    @Synchronized private fun append(bytes: ByteArray) {
        if (!outputOpen || bytes.isEmpty() || bytes.size > AttachmentReceiveGuard.MAX_CHUNK ||
            bytes.size.toLong() > offer.size - position) throw IOException("Invalid checkpoint append")
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).use { writeRecord(it, "data", records, bytes) }
        synchronized(STORAGE_LOCK) {
            RandomAccessFile(data, "rw").use { file ->
                val before = file.length()
                if (before != dataLength) throw IOException("Checkpoint changed in another session")
                if (storedBytes() + buffer.size() > maxStoredBytes) throw IOException("Checkpoint storage is full")
                try {
                    file.seek(before); file.write(buffer.toByteArray()); file.fd.sync()
                } catch (failure: Exception) {
                    runCatching { truncate(file, before) }.onFailure { failure.addSuppressed(it) }
                    throw failure
                }
                dataLength = file.length()
            }
            position += bytes.size; records++
        }
    }

    private fun storedBytes(): Long {
        val folders = root.listFiles() ?: throw IOException("Cannot inspect checkpoints")
        return folders.filter { it.isDirectory }.sumOf { folder ->
            (folder.listFiles() ?: throw IOException("Cannot inspect checkpoints")).filter { it.isFile }.sumOf { it.length() }
        }
    }

    private fun aad(kind: String, index: Int) =
        "phone-to-phone-checkpoint-v1:${offer.id}:$kind:$index".toByteArray(Charsets.UTF_8)

    private fun writeRecord(out: DataOutputStream, kind: String, index: Int, plain: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        if (cipher.iv.size != NONCE) throw IOException("Unexpected encryption nonce")
        cipher.updateAAD(aad(kind, index))
        val sealed = cipher.doFinal(plain)
        out.writeInt(plain.size); out.write(cipher.iv); out.write(sealed)
    }

    private fun readRecord(file: RandomAccessFile, kind: String, index: Int, maximum: Int): ByteArray {
        try {
            val length = file.readInt()
            if (length !in 1..maximum) throw IOException("Invalid checkpoint record size")
            val nonce = ByteArray(NONCE); file.readFully(nonce)
            val sealed = ByteArray(length + TAG); file.readFully(sealed)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, nonce))
            cipher.updateAAD(aad(kind, index))
            return cipher.doFinal(sealed)
        } catch (failure: IOException) { throw failure }
        catch (failure: Exception) { throw IOException("Checkpoint authentication failed", failure) }
    }

    private inner class PrefixInput(private val file: RandomAccessFile, private val count: Int, private val size: Long) : InputStream() {
        private var index = 0
        private var current = ByteArray(0)
        private var cursor = 0
        private var read = 0L
        private var closed = false
        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (closed) throw IOException("Checkpoint closed")
            if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
            if (length == 0) return 0
            if (cursor == current.size) {
                if (index == count) {
                    if (read != size) throw IOException("Checkpoint size changed")
                    return -1
                }
                current = readRecord(file, "data", index++, AttachmentReceiveGuard.MAX_CHUNK)
                cursor = 0
            }
            val n = minOf(length, current.size - cursor)
            current.copyInto(buffer, offset, cursor, cursor + n)
            cursor += n; read += n
            if (read > size) throw IOException("Checkpoint size changed")
            return n
        }
        override fun close() { if (!closed) { closed = true; file.close() } }
    }

    private companion object {
        const val DATA = "data"
        const val META = "meta"
        const val RECEIPT = "receipt"
        const val MAGIC = 0x50544331
        const val NONCE = 12
        const val TAG = 16
        const val MAX_META = 4096
        const val MAX_META_SEALED = MAX_META + 4L + NONCE + TAG
        const val DEFAULT_QUOTA = 512L * 1024 * 1024
        const val DEFAULT_COUNT = 32
        val ID = Regex("[0-9a-f]{32}")
        val STORAGE_LOCK = Any()
        // Process-local only. A stale instance must never delete another session's live appender.
        val OPEN_APPENDERS = mutableSetOf<String>()
    }
}
