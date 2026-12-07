package com.rpideas.secretmessage.wifitest

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Durable sender snapshots, encrypted in independently authenticated chunks. All I/O belongs on a
 * background worker. A completed directory is published only after both files have been flushed;
 * a crash while copying leaves only a staging directory, never a half-committed queue item.
 *
 * The ID and chunk index are authenticated as associated data, so chunks cannot be moved between
 * items or reordered. Metadata, including the target device, its verified public key and filename, is encrypted as well.
 * Nothing here sends a file or chooses a peer; callers must use the remembered device ID and key
 * as a pin and match both against the authenticated MLS session before sending. A verified
 * receipt retires the queue entry but keeps an encrypted sent copy until its chosen lifetime ends.
 * A changed key does not inherit the old key's queue or history.
 */
internal class EncryptedAttachmentOutbox(
    private val directory: File,
    private val key: () -> SecretKey,
    private val maxStoredBytes: Long = DEFAULT_QUOTA,
    private val maxItems: Int = DEFAULT_ITEMS,
    private val random: SecureRandom = SecureRandom(),
    private val now: () -> Long = System::currentTimeMillis,
) {
    data class Item(val peer: String, val offer: AttachmentSignalCodec.Frame.Offer, val createdAt: Long)

    /** Copies and closes [source]. [peer] is the remembered device ID and public-key pin.
     * Throws on an unavailable source, invalid metadata or full disk. */
    @Synchronized fun enqueue(peer: String, name: String, mime: String, voice: Boolean, source: InputStream,
                              lifetimeSeconds: Long = 10_080L): Item {
        var failure: Throwable? = null
        try {
            return synchronized(STORAGE_LOCK) { enqueueOpen(peer, name, mime, voice, source, lifetimeSeconds) }
        } catch (problem: Throwable) {
            failure = problem
            throw problem
        } finally {
            // A provider can fail during close after the snapshot was already committed. Never
            // report that committed item as unsaved: the user could retry and create a duplicate.
            runCatching { source.close() }.onFailure { closeFailure -> failure?.addSuppressed(closeFailure) }
        }
    }

    private fun enqueueOpen(peer: String, name: String, mime: String, voice: Boolean, input: InputStream,
                            lifetimeSeconds: Long): Item {
        require(PEER.matches(peer)) { "Invalid target phone" }
        require(maxItems > 0 && maxStoredBytes > 0)
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create attachment outbox" }
        val files = directory.listFiles() ?: throw IOException("Cannot list attachment outbox")
        if (files.count { it.isDirectory && ID.matches(it.name) } >= maxItems) throw IOException("Attachment outbox is full")
        val used = files.filter { it.isDirectory }.sumOf { folder ->
            (folder.listFiles() ?: throw IOException("Cannot inspect attachment outbox")).filter { it.isFile }.sumOf { it.length() }
        }
        val id = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it.toInt() and 0xff) }
        val stage = File(directory, ".$id.pending")
        val target = File(directory, id)
        check(!target.exists() && stage.mkdir()) { "Cannot create attachment snapshot" }
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            var index = 0
            run {
                FileOutputStream(File(stage, DATA)).use { stream ->
                    val output = DataOutputStream(stream)
                    output.writeInt(MAGIC)
                    val buffer = ByteArray(CHUNK)
                    while (true) {
                        var length = 0
                        while (length < buffer.size) {
                            val n = input.read(buffer, length, buffer.size - length)
                            if (n < 0) break
                            if (n == 0) throw IOException("Source did not progress")
                            length += n
                        }
                        if (length == 0) break
                        total += length
                        if (total > AttachmentReceiveGuard.MAX_BYTES) throw IOException("Attachment exceeds size limit")
                        digest.update(buffer, 0, length)
                        writeRecord(output, id, "data", index++, buffer.copyOf(length))
                        if (used + stream.channel.position() > maxStoredBytes) throw IOException("Attachment outbox is full")
                    }
                    output.flush()
                    stream.fd.sync()
                }
            }
            val offer = AttachmentSignalCodec.Frame.Offer(id, name, mime, total, digest.digest(), voice,
                durable = true, lifetimeSeconds = lifetimeSeconds)
            val encoded = AttachmentSignalCodec.encode(offer) // validates all metadata, including size
            val createdAt = now().coerceAtLeast(0L)
            val meta = java.io.ByteArrayOutputStream().also { bytes ->
                DataOutputStream(bytes).use { out -> out.writeUTF(peer); out.writeUTF(encoded); out.writeLong(createdAt) }
            }.toByteArray()
            FileOutputStream(File(stage, META)).use { stream ->
                val out = DataOutputStream(stream)
                writeRecord(out, id, "meta", 0, meta)
                out.flush(); stream.fd.sync()
            }
            val size = (stage.listFiles() ?: throw IOException("Cannot inspect snapshot")).sumOf { it.length() }
            if (used + size > maxStoredBytes) throw IOException("Attachment outbox is full")
            if (!stage.renameTo(target)) throw IOException("Cannot commit attachment snapshot")
            return Item(peer, offer, createdAt)
        } catch (failure: Exception) {
            if (!stage.deleteRecursively() && stage.exists()) failure.addSuppressed(IOException("Cannot remove incomplete snapshot"))
            throw failure
        }
    }

    /** Pending snapshots exclude authenticated delivery markers, never just an untrusted filename. */
    @Synchronized fun list(peer: String): List<Item> = synchronized(STORAGE_LOCK) {
        itemsFor(peer).filter { deliveryTime(it) == null }
    }

    /** Retained outgoing chat attachments, until their selected lifetime expires. */
    @Synchronized fun sent(peer: String): List<Item> = synchronized(STORAGE_LOCK) {
        itemsFor(peer).filter { item -> deliveryTime(item)?.let { !expired(item, it, now()) } == true }
    }

    /** Include expired delivered records too when explicitly clearing a peer. */
    @Synchronized fun allForPeer(peer: String): List<Item> = synchronized(STORAGE_LOCK) { itemsFor(peer) }

    private fun itemsFor(peer: String): List<Item> {
        require(PEER.matches(peer)) { "Invalid target phone" }
        if (!directory.exists()) return emptyList()
        val folders = directory.listFiles() ?: throw IOException("Cannot list attachment outbox")
        return folders.filter { it.isDirectory && ID.matches(it.name) }.map { readItem(it.name) }
            .filter { it.peer == peer }.sortedWith(compareBy<Item> { it.createdAt }.thenBy { it.offer.id })
    }

    /** Commit a durable, authenticated delivery marker before retiring the item from the queue. */
    @Synchronized fun markDelivered(peer: String, id: String): Boolean = synchronized(STORAGE_LOCK) {
        val item = readItem(id)
        require(item.peer == peer) { "Attachment belongs to another phone" }
        if (deliveryTime(item) != null) return@synchronized true
        val folder = File(directory, id)
        val marker = File(folder, DELIVERED)
        val stage = File(folder, ".$DELIVERED.pending")
        val timestamp = now().coerceAtLeast(0L)
        val plain = java.io.ByteArrayOutputStream().also { bytes ->
            DataOutputStream(bytes).use { it.write(item.offer.sha256); it.writeLong(timestamp); it.writeLong(item.offer.lifetimeSeconds) }
        }.toByteArray()
        try {
            FileOutputStream(stage).use { stream ->
                val output = DataOutputStream(stream)
                writeRecord(output, id, "delivered", 0, plain)
                output.flush(); stream.fd.sync()
            }
            if (!stage.renameTo(marker)) throw IOException("Cannot commit delivery marker")
            true
        } finally { if (stage.exists()) stage.delete() }
    }

    private fun deliveryTime(item: Item): Long? {
        val marker = File(File(directory, item.offer.id), DELIVERED)
        if (!marker.exists()) return null
        if (!marker.isFile || marker.length() !in 1..MAX_META_SEALED) throw IOException("Invalid delivery marker")
        val plain = DataInputStream(FileInputStream(marker)).use { input ->
            val value = readRecord(input, item.offer.id, "delivered", 0, 48)
            if (input.read() != -1) throw IOException("Trailing delivery marker")
            value
        }
        if (plain.size != 48 || !MessageDigest.isEqual(item.offer.sha256, plain.copyOfRange(0, 32)))
            throw IOException("Invalid delivery marker")
        return DataInputStream(plain.inputStream()).use { input ->
            input.skipBytes(32)
            val timestamp = input.readLong()
            val lifetime = input.readLong()
            if (timestamp < 0 || lifetime != item.offer.lifetimeSeconds) throw IOException("Invalid delivery lifetime")
            timestamp
        }
    }

    private fun expired(item: Item, deliveredAt: Long, at: Long): Boolean {
        val duration = item.offer.lifetimeSeconds * 1_000L
        val deadline = if (deliveredAt > Long.MAX_VALUE - duration) Long.MAX_VALUE else deliveredAt + duration
        return at >= deadline
    }

    /** Expire only authenticated delivered snapshots; waiting items are never purged here. */
    @Synchronized fun sweepSent(at: Long): Int = synchronized(STORAGE_LOCK) {
        if (!directory.exists()) return@synchronized 0
        val folders = directory.listFiles() ?: throw IOException("Cannot list attachment outbox")
        var removed = 0
        for (folder in folders.filter { it.isDirectory && ID.matches(it.name) }) {
            val item = readItem(folder.name)
            val delivered = deliveryTime(item) ?: continue
            if (expired(item, delivered, at)) {
                if (!folder.deleteRecursively() || folder.exists()) throw IOException("Cannot remove expired sent file")
                removed++
            }
        }
        removed
    }

    /** Open only with the full pin from the authenticated peer, never a device ID alone. */
    @Synchronized fun open(peer: String, id: String): InputStream = synchronized(STORAGE_LOCK) {
        val item = readItem(id)
        require(item.peer == peer) { "Attachment belongs to another phone" }
        if (deliveryTime(item)?.let { expired(item, it, now()) } == true) throw IOException("Sent attachment has expired")
        val input = DataInputStream(FileInputStream(File(File(directory, id), DATA)))
        try {
            if (input.readInt() != MAGIC) throw IOException("Invalid attachment snapshot")
            SnapshotInput(input, item)
        } catch (failure: Exception) { input.close(); throw failure }
    }

    /** Delete only on explicit cancellation/deletion; receipts use markDelivered instead. */
    @Synchronized fun delete(peer: String, id: String): Boolean = synchronized(STORAGE_LOCK) {
        val item = readItem(id)
        require(item.peer == peer) { "Attachment belongs to another phone" }
        val folder = File(directory, id)
        folder.deleteRecursively() && !folder.exists()
    }

    /** Delete a delivered local snapshot, never one that is still in the send queue. */
    @Synchronized fun deleteDelivered(peer: String, id: String): Boolean = synchronized(STORAGE_LOCK) {
        val item = readItem(id)
        require(item.peer == peer) { "Attachment belongs to another phone" }
        if (deliveryTime(item) == null) return@synchronized false
        val folder = File(directory, id)
        folder.deleteRecursively() && !folder.exists()
    }

    /** Cancel only an undelivered snapshot; a racing receipt must never delete sent history. */
    @Synchronized fun deletePending(peer: String, id: String): Boolean = synchronized(STORAGE_LOCK) {
        val item = readItem(id)
        require(item.peer == peer) { "Attachment belongs to another phone" }
        if (deliveryTime(item) != null) return@synchronized false
        val folder = File(directory, id)
        folder.deleteRecursively() && !folder.exists()
    }

    /** Remove only abandoned staging directories, not committed queue items. */
    @Synchronized fun removeIncomplete(): Boolean = synchronized(STORAGE_LOCK) {
        if (!directory.exists()) return@synchronized true
        val folders = directory.listFiles() ?: return@synchronized false
        var ok = true
        for (folder in folders) {
            if (folder.isDirectory && STAGING.matches(folder.name) && !folder.deleteRecursively()) ok = false
        }
        ok
    }

    private fun readItem(id: String): Item {
        require(ID.matches(id)) { "Invalid attachment ID" }
        val file = File(File(directory, id), META)
        if (!file.isFile || file.length() !in 1..MAX_META_SEALED) throw IOException("Attachment metadata missing or too large")
        val plain = DataInputStream(FileInputStream(file)).use { input ->
            val value = readRecord(input, id, "meta", 0, MAX_META)
            if (input.read() != -1) throw IOException("Trailing attachment metadata")
            value
        }
        return DataInputStream(plain.inputStream()).use { input ->
            val peer = input.readUTF()
            val frame = AttachmentSignalCodec.decode(input.readUTF()) as? AttachmentSignalCodec.Frame.Offer
                ?: throw IOException("Invalid attachment metadata")
            val created = input.readLong()
            if (!PEER.matches(peer) || frame.id != id || created < 0 || input.read() != -1) throw IOException("Invalid attachment metadata")
            Item(peer, frame, created)
        }
    }

    private fun aad(id: String, kind: String, index: Int): ByteArray =
        "phone-to-phone-outbox-v1:$id:$kind:$index".toByteArray(Charsets.UTF_8)

    private fun writeRecord(out: DataOutputStream, id: String, kind: String, index: Int, plain: ByteArray) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val nonce = cipher.iv
        if (nonce.size != NONCE) throw IOException("Unexpected encryption nonce")
        cipher.updateAAD(aad(id, kind, index))
        val sealed = cipher.doFinal(plain)
        out.writeInt(plain.size); out.write(nonce); out.write(sealed)
    }

    private fun readRecord(input: DataInputStream, id: String, kind: String, index: Int, max: Int): ByteArray {
        try {
            val length = input.readInt()
            if (length !in 1..max) throw IOException("Invalid encrypted record size")
            val nonce = ByteArray(NONCE); input.readFully(nonce)
            val sealed = ByteArray(length + TAG); input.readFully(sealed)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, nonce))
            cipher.updateAAD(aad(id, kind, index))
            return cipher.doFinal(sealed)
        } catch (failure: IOException) { throw failure }
        catch (failure: Exception) { throw IOException("Attachment authentication failed", failure) }
    }

    private inner class SnapshotInput(private val input: DataInputStream, private val item: Item) : InputStream() {
        private var index = 0
        private var current = ByteArray(0)
        private var position = 0
        private var total = 0L
        private val digest = MessageDigest.getInstance("SHA-256")
        private var verified = false
        private var closed = false

        override fun read(): Int {
            val one = ByteArray(1)
            return if (read(one, 0, 1) < 0) -1 else one[0].toInt() and 0xff
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (closed) throw IOException("Snapshot closed")
            if (offset < 0 || length < 0 || offset > buffer.size - length) throw IndexOutOfBoundsException()
            if (length == 0) return 0
            if (position == current.size) {
                if (total == item.offer.size) {
                    if (!verified) {
                        if (input.read() != -1 || !MessageDigest.isEqual(digest.digest(), item.offer.sha256)) {
                            throw IOException("Attachment snapshot failed verification")
                        }
                        verified = true
                    }
                    return -1
                }
                current = readRecord(input, item.offer.id, "data", index++, CHUNK)
                if (current.size.toLong() > item.offer.size - total) throw IOException("Attachment snapshot exceeds expected size")
                position = 0
            }
            val count = minOf(length, current.size - position)
            current.copyInto(buffer, offset, position, position + count)
            digest.update(current, position, count)
            position += count; total += count
            return count
        }
        override fun close() { if (!closed) { closed = true; input.close() } }
    }

    private companion object {
        const val DATA = "data"
        const val META = "meta"
        const val DELIVERED = "delivered"
        const val MAGIC = 0x50544f31
        const val CHUNK = 16 * 1024
        const val NONCE = 12
        const val TAG = 16
        const val MAX_META = 4096
        const val MAX_META_SEALED = MAX_META + 4L + NONCE + TAG
        const val DEFAULT_QUOTA = 512L * 1024 * 1024
        const val DEFAULT_ITEMS = 32
        val ID = Regex("[0-9a-f]{32}")
        val PEER = Regex("[0-9a-f]{16} [0-9a-f]{64}")
        val STAGING = Regex("\\.[0-9a-f]{32}\\.pending")
        val STORAGE_LOCK = Any()
    }
}
