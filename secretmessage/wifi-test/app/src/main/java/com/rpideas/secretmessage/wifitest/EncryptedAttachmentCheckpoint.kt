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
    private val nowMillis: () -> Long = System::currentTimeMillis,
    private val timelineMillis: Long? = null,
) {
    private val offer = offer.copy(sha256 = offer.sha256.copyOf())
    private val folder: File
    private val data: File
    private val storageKey: String
    private var position = 0L
    private var records = 0
    private var dataLength = 0L
    private var outputOpen = false
    private var tombstoned = false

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
                val records = folders.filter { it.isDirectory && ID.matches(it.name) }
                if (records.count { !File(it, TOMBSTONE).exists() } >= maxCheckpoints ||
                    records.count { File(it, TOMBSTONE).exists() } >= MAX_TOMBSTONES)
                    throw IOException("Checkpoint storage is full")
                create()
            }
            verifyMetadata()
            if (File(folder, TOMBSTONE).exists()) {
                verifyTombstone()
                tombstoned = true
                // A crash can happen after committing the tombstone but before deleting data.
                if (data.exists() && !data.delete()) throw IOException("Cannot remove expired attachment")
                position = offer.size
            } else recover()
        }
    }

    @Synchronized fun offset(): Long = position

    /** Snapshot of the exact durable prefix; no later appended bytes will be returned. */
    @Synchronized fun openPrefix(): InputStream {
        if (tombstoned) throw IOException("Attachment has expired")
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
            check(!tombstoned && !outputOpen && OPEN_APPENDERS.add(storageKey)) { "Checkpoint already open or expired" }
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
     * Durably record that the full file passed its digest. A retry after a lost receipt can reuse
     * the completed bytes. The marker does not prove that a chat item or notification was shown;
     * publication must be idempotent by transfer ID. No marker is made for a partial or damaged
     * file. Call on a worker after the appender has closed.
     */
    @Synchronized fun markComplete(): Boolean {
        return synchronized(STORAGE_LOCK) {
            if (tombstoned || storageKey in OPEN_APPENDERS || position != offer.size || !fullDigestMatches()) return@synchronized false
            val marker = File(folder, RECEIPT)
            if (marker.exists()) return@synchronized isComplete()
            val pending = File(folder, ".$RECEIPT.pending")
            try {
                FileOutputStream(pending).use { file ->
                    DataOutputStream(file).use { out ->
                        val timestamp = nowMillis()
                        if (timestamp < 0) throw IOException("Invalid completion time")
                        val payload = ByteArrayOutputStream().also { buffer ->
                            DataOutputStream(buffer).use { receipt ->
                                receipt.write(offer.sha256); receipt.writeLong(timestamp); receipt.writeLong(offer.lifetimeSeconds)
                            }
                        }.toByteArray()
                        writeRecord(out, "receipt", 0, payload)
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

    private data class Receipt(val completedAt: Long, val lifetimeSeconds: Long)

    /** Verify the authenticated receipt and bind its expiration to the original offer. */
    private fun receipt(): Receipt? = readReceipt(folder, key, offer)

    /** Re-check authenticated marker and file contents before publishing a completed item. */
    @Synchronized fun isComplete(): Boolean = synchronized(STORAGE_LOCK) {
        if (storageKey in OPEN_APPENDERS) throw IOException("Checkpoint is in use")
        if (receipt() == null) return@synchronized false
        if (tombstoned) { verifyTombstone(); return@synchronized true }
        position == offer.size && fullDigestMatches()
    }

    /** A tombstone proves prior receipt without retaining or reopening expired message bytes. */
    @Synchronized fun isTombstoned(): Boolean = synchronized(STORAGE_LOCK) {
        if (!tombstoned) return@synchronized false
        verifyTombstone()
        true
    }

    /** Expire only a verified completion; the peer-bound receipt remains for a lost-receipt retry. */
    @Synchronized fun expireIfDue(now: Long): Boolean = synchronized(STORAGE_LOCK) {
        if (tombstoned) return@synchronized true
        if (now < 0 || storageKey in OPEN_APPENDERS) return@synchronized false
        val record = receipt() ?: return@synchronized false
        val duration = record.lifetimeSeconds * 1_000L
        val end = if (record.completedAt > Long.MAX_VALUE - duration) Long.MAX_VALUE else record.completedAt + duration
        if (now < end) return@synchronized false
        if (position != offer.size || !fullDigestMatches()) throw IOException("Completed checkpoint failed verification")
        val target = File(folder, TOMBSTONE)
        val pending = File(folder, ".$TOMBSTONE.pending")
        try {
            FileOutputStream(pending).use { file ->
                DataOutputStream(file).use { out ->
                    writeRecord(out, "tombstone", 0, offer.sha256)
                    out.flush(); file.fd.sync()
                }
            }
            // Allow this small fixed-size marker even at quota: it must be committed before
            // deleting the much larger payload, or a lost receipt could resurrect expired data.
            if (!pending.renameTo(target)) throw IOException("Cannot commit expiry marker")
            tombstoned = true
            if (data.exists() && !data.delete()) throw IOException("Cannot remove expired attachment")
            true
        } catch (failure: Exception) {
            if (pending.exists() && !pending.delete()) failure.addSuppressed(IOException("Cannot remove incomplete expiry marker"))
            throw failure
        }
    }

    private fun verifyTombstone() {
        if (receipt() == null) throw IOException("Expired checkpoint lacks receipt")
        val marker = File(folder, TOMBSTONE)
        if (!marker.isFile || marker.length() !in 1..MAX_META_SEALED) throw IOException("Invalid expiry marker")
        val saved = RandomAccessFile(marker, "r").use { file ->
            val value = readRecord(file, "tombstone", 0, 32)
            if (file.filePointer != file.length()) throw IOException("Trailing expiry marker")
            value
        }
        if (!MessageDigest.isEqual(saved, offer.sha256)) throw IOException("Expiry marker does not match")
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
                    out.writeLong((timelineMillis ?: nowMillis()).coerceAtLeast(0L))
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
        val saved = readMetadata(folder, key, offer.id)
        val existing = saved.offer
        if (saved.peerId != peer.peerId || saved.peerKey != peer.peerKey ||
            existing.name != offer.name || existing.mime != offer.mime || existing.voice != offer.voice ||
            existing.size != offer.size || existing.lifetimeSeconds != offer.lifetimeSeconds ||
            !MessageDigest.isEqual(existing.sha256, offer.sha256)) {
            throw IOException("Checkpoint belongs to another peer or attachment")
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

    private fun readRecord(file: RandomAccessFile, kind: String, index: Int, maximum: Int): ByteArray =
        readRecord(file, key, offer.id, kind, index, maximum)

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

    companion object {
        private data class Metadata(val peerId: String, val peerKey: String, val offer: AttachmentSignalCodec.Frame.Offer, val timelineMillis: Long)
        data class TimedOffer(val offer: AttachmentSignalCodec.Frame.Offer, val timelineMillis: Long)

        /**
         * Discover durable completed receives for one full remembered pin, without relying on a
         * live session or an in-memory UI callback. Call off the UI thread. An authenticated
         * completion marker and full-file digest are checked before an item is returned. Partial
         * and currently active checkpoints are not completed inbox items. Corruption is surfaced;
         * it is never silently interpreted as an empty or successfully delivered item.
         */
        fun completed(root: File, key: () -> SecretKey, peerPin: String,
                      nowMillis: Long = System.currentTimeMillis()): List<AttachmentSignalCodec.Frame.Offer> =
            completedTimed(root, key, peerPin, nowMillis).map { it.offer }

        fun completedTimed(root: File, key: () -> SecretKey, peerPin: String,
                           nowMillis: Long = System.currentTimeMillis()): List<TimedOffer> =
            synchronized(STORAGE_LOCK) {
                val peer = peerHandle(peerPin)
                if (!root.exists()) return@synchronized emptyList()
                if (!root.isDirectory) throw IOException("Invalid checkpoint directory")
                val folders = root.listFiles() ?: throw IOException("Cannot inspect checkpoints")
                folders.filter { it.isDirectory && ID.matches(it.name) }.sortedBy { it.name }.mapNotNull { folder ->
                    if (folder.canonicalPath in OPEN_APPENDERS || !File(folder, RECEIPT).exists()) return@mapNotNull null
                    val metadata = readMetadata(folder, key, folder.name)
                    if (metadata.peerId != peer.peerId || metadata.peerKey != peer.peerKey) return@mapNotNull null
                    val checkpoint = EncryptedAttachmentCheckpoint(root, key, peer, metadata.offer)
                    if (!checkpoint.isComplete()) throw IOException("Completed checkpoint failed verification")
                    if (checkpoint.isTombstoned() || checkpoint.expireIfDue(nowMillis)) return@mapNotNull null
                    TimedOffer(metadata.offer.copy(sha256 = metadata.offer.sha256.copyOf()), metadata.timelineMillis)
                }
            }

        /** Discover peer pins for restart recovery; metadata is authenticated before use. */
        fun completedPeerPins(root: File, key: () -> SecretKey): Set<String> = synchronized(STORAGE_LOCK) {
            if (!root.exists()) return@synchronized emptySet()
            if (!root.isDirectory) throw IOException("Invalid checkpoint directory")
            val folders = root.listFiles() ?: throw IOException("Cannot inspect checkpoints")
            folders.filter { it.isDirectory && ID.matches(it.name) && File(it, RECEIPT).isFile && !File(it, TOMBSTONE).exists() }
                .map { readMetadata(it, key, it.name).let { metadata -> "${metadata.peerId} ${metadata.peerKey}" } }.toSet()
        }

        private fun readReceipt(folder: File, key: () -> SecretKey, offer: AttachmentSignalCodec.Frame.Offer): Receipt? {
        val marker = File(folder, RECEIPT)
        if (!marker.exists()) return null
        if (!marker.isFile || marker.length() !in 1..MAX_META_SEALED) throw IOException("Invalid checkpoint receipt")
        val saved = RandomAccessFile(marker, "r").use { file ->
            val value = readRecord(file, key, offer.id, "receipt", 0, 48)
            if (file.filePointer != file.length()) throw IOException("Trailing checkpoint receipt")
            value
        }
        if (saved.size !in setOf(32, 48) || !MessageDigest.isEqual(saved.copyOfRange(0, 32), offer.sha256))
            throw IOException("Checkpoint receipt does not match")
        val (timestamp, lifetime) = if (saved.size == 32) {
            // Development markers without an embedded clock: do not silently grant a fresh life.
            marker.lastModified().coerceAtLeast(0L) to offer.lifetimeSeconds
        } else {
            DataInputStream(ByteArrayInputStream(saved, 32, 16)).use { input -> input.readLong() to input.readLong() }
        }
        if (timestamp < 0 || lifetime != offer.lifetimeSeconds || lifetime !in setOf(10_080L, 86_400L, 604_800L))
            throw IOException("Invalid checkpoint lifetime")
        return Receipt(timestamp, lifetime)
    }


        /**
         * Sweep all completed peers on a worker, including chats not currently selected. The return
         * value is the number newly expired. Partials and active appenders are never touched.
         */
        fun sweepExpired(root: File, key: () -> SecretKey, nowMillis: Long): Int = synchronized(STORAGE_LOCK) {
            require(nowMillis >= 0)
            if (!root.exists()) return@synchronized 0
            if (!root.isDirectory) throw IOException("Invalid checkpoint directory")
            var expired = 0
            var failure: IOException? = null
            val folders = root.listFiles() ?: throw IOException("Cannot inspect checkpoints")
            for (folder in folders.filter { it.isDirectory && ID.matches(it.name) }) {
                if (folder.canonicalPath in OPEN_APPENDERS || !File(folder, RECEIPT).exists()) continue
                try {
                    val metadata = readMetadata(folder, key, folder.name)
                    val record = readReceipt(folder, key, metadata.offer) ?: continue
                    val duration = record.lifetimeSeconds * 1_000L
                    val deadline = if (record.completedAt > Long.MAX_VALUE - duration) Long.MAX_VALUE else record.completedAt + duration
                    // Opening a checkpoint recovers and verifies all its bytes, so avoid doing
                    // that work on every timer tick for files whose deadline has not arrived.
                    if (nowMillis < deadline && !File(folder, TOMBSTONE).exists()) continue
                    val peer = VerifiedAttachmentChannel.Handle(0, metadata.peerId, metadata.peerKey)
                    val checkpoint = EncryptedAttachmentCheckpoint(root, key, peer, metadata.offer)
                    if (!checkpoint.isTombstoned() && checkpoint.expireIfDue(nowMillis)) expired++
                } catch (problem: Exception) {
                    val wrapped = IOException("Could not expire a saved attachment", problem)
                    if (failure == null) failure = wrapped else failure.addSuppressed(wrapped)
                }
            }
            if (failure != null) throw failure
            expired
        }

        /** Delete one completed local copy only after verifying the full peer key and receipt. */
        fun deleteCompleted(root: File, key: () -> SecretKey, peerPin: String, id: String): Boolean = synchronized(STORAGE_LOCK) {
            val peer = peerHandle(peerPin)
            if (!ID.matches(id)) return@synchronized false
            val folder = File(root, id)
            if (!folder.isDirectory || !File(folder, RECEIPT).isFile || folder.canonicalPath in OPEN_APPENDERS)
                return@synchronized false
            val metadata = readMetadata(folder, key, id)
            if (metadata.peerId != peer.peerId || metadata.peerKey != peer.peerKey) return@synchronized false
            val checkpoint = EncryptedAttachmentCheckpoint(root, key, peer, metadata.offer)
            if (!checkpoint.isComplete()) return@synchronized false
            checkpoint.delete()
        }

        /** Delete this exact key's completed and partial checkpoints, never another peer's data.
         * Call only after the transfer worker has stopped. Authentication/listing errors fail
         * visibly; active appenders are never unlinked under a receiver. */
        fun deletePeer(root: File, key: () -> SecretKey, peerPin: String): Boolean = synchronized(STORAGE_LOCK) {
            val peer = peerHandle(peerPin)
            if (!root.exists()) return@synchronized true
            if (!root.isDirectory) throw IOException("Invalid checkpoint directory")
            val folders = root.listFiles() ?: throw IOException("Cannot inspect checkpoints")
            val matching = folders.filter { it.isDirectory && ID.matches(it.name) }.mapNotNull { folder ->
                val metadata = readMetadata(folder, key, folder.name)
                if (metadata.peerId == peer.peerId && metadata.peerKey == peer.peerKey) folder else null
            }
            if (matching.any { it.canonicalPath in OPEN_APPENDERS }) return@synchronized false
            var ok = true
            matching.forEach { if (!it.deleteRecursively() || it.exists()) ok = false }
            ok
        }

        /** Open an authenticated completed item for a matching remembered pin; never partial data. */
        fun openCompleted(root: File, key: () -> SecretKey, peerPin: String,
                          offer: AttachmentSignalCodec.Frame.Offer,
                          nowMillis: Long = System.currentTimeMillis()): InputStream = synchronized(STORAGE_LOCK) {
            val peer = peerHandle(peerPin)
            // Do not let an invalid or missing item create a new checkpoint on a read path.
            val folder = File(root, offer.id)
            if (!ID.matches(offer.id) || !folder.isDirectory || !File(folder, RECEIPT).isFile)
                throw IOException("Completed checkpoint not found")
            val checkpoint = EncryptedAttachmentCheckpoint(root, key, peer, offer)
            if (!checkpoint.isComplete()) throw IOException("Completed checkpoint failed verification")
            if (checkpoint.isTombstoned() || checkpoint.expireIfDue(nowMillis)) throw IOException("Attachment has expired")
            checkpoint.openPrefix()
        }

        private fun peerHandle(pin: String): VerifiedAttachmentChannel.Handle {
            val parts = pin.split(' ')
            require(parts.size == 2 && parts[0].matches(Regex("[0-9a-f]{16}")) &&
                parts[1].matches(Regex("[0-9a-f]{64}"))) { "Invalid target phone" }
            return VerifiedAttachmentChannel.Handle(0, parts[0], parts[1])
        }

        private fun readMetadata(folder: File, key: () -> SecretKey, id: String): Metadata {
            val metadata = File(folder, META)
            if (!metadata.isFile || metadata.length() !in 1..MAX_META_SEALED) throw IOException("Checkpoint metadata missing")
            val plain = RandomAccessFile(metadata, "r").use { input ->
                val value = readRecord(input, key, id, "meta", 0, MAX_META)
                if (input.filePointer != input.length()) throw IOException("Trailing checkpoint metadata")
                value
            }
            return DataInputStream(ByteArrayInputStream(plain)).use { input ->
                val peerId = input.readUTF()
                val peerKey = input.readUTF()
                val offer = AttachmentSignalCodec.decode(input.readUTF()) as? AttachmentSignalCodec.Frame.Offer
                    ?: throw IOException("Invalid checkpoint metadata")
                // Older metadata has no authenticated timeline field; use its creation-file date.
                val timeline = if (input.available() == 0) metadata.lastModified().coerceAtLeast(0L)
                    else if (input.available() == 8) input.readLong() else throw IOException("Invalid checkpoint timestamp")
                if (timeline < 0 || input.read() != -1 || offer.id != id || !peerId.matches(Regex("[0-9a-f]{16}")) ||
                    !peerKey.matches(Regex("[0-9a-f]{64}"))) throw IOException("Invalid checkpoint metadata")
                Metadata(peerId, peerKey, offer, timeline)
            }
        }

        private fun readRecord(file: RandomAccessFile, key: () -> SecretKey, id: String,
                               kind: String, index: Int, maximum: Int): ByteArray {
            try {
                val length = file.readInt()
                if (length !in 1..maximum) throw IOException("Invalid checkpoint record size")
                val nonce = ByteArray(NONCE); file.readFully(nonce)
                val sealed = ByteArray(length + TAG); file.readFully(sealed)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, nonce))
                cipher.updateAAD("phone-to-phone-checkpoint-v1:$id:$kind:$index".toByteArray(Charsets.UTF_8))
                return cipher.doFinal(sealed)
            } catch (failure: IOException) { throw failure }
            catch (failure: Exception) { throw IOException("Checkpoint authentication failed", failure) }
        }

        private const val DATA = "data"
        private const val META = "meta"
        private const val RECEIPT = "receipt"
        private const val TOMBSTONE = "expired"
        private const val MAGIC = 0x50544331
        private const val NONCE = 12
        private const val TAG = 16
        private const val MAX_META = 4096
        private const val MAX_META_SEALED = MAX_META + 4L + NONCE + TAG
        private const val DEFAULT_QUOTA = 512L * 1024 * 1024
        private const val DEFAULT_COUNT = 32
        private const val MAX_TOMBSTONES = 4096
        private val ID = Regex("[0-9a-f]{32}")
        private val STORAGE_LOCK = Any()
        // Process-local only. A stale instance must never delete another session's live appender.
        private val OPEN_APPENDERS = mutableSetOf<String>()
    }
}
