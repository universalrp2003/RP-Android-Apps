package com.rpideas.secretmessage.wifitest

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Bounded, encrypted peer-bound announcements and durable local download requests. */
internal class EncryptedAttachmentOffers(private val root: File, private val key: () -> SecretKey,
                                         private val maxItems: Int = 32, private val now: () -> Long = System::currentTimeMillis) {
    data class Entry(val peer: String, val offer: AttachmentSignalCodec.Frame.Offer, val requested: Boolean, val createdAt: Long = 0L)

    fun remember(peer: String, offer: AttachmentSignalCodec.Frame.Offer, request: Boolean = false): Entry = synchronized(LOCK) {
        require(PEER.matches(peer) && offer.durable && !offer.manifest && maxItems > 0)
        val encoded = AttachmentSignalCodec.encode(offer)
        if (!root.isDirectory && !root.mkdirs()) throw IOException("Cannot create offer store")
        val file = File(root, offer.id)
        if (file.exists()) {
            val old = read(file)
            if (old.peer != peer || AttachmentSignalCodec.encode(old.offer) != encoded)
                throw IOException("Offer ID belongs to a different file or phone")
            if (request && !old.requested) write(file, old.copy(requested = true))
            return@synchronized if (request) old.copy(requested = true) else old
        }
        val files = root.listFiles() ?: throw IOException("Cannot list offers")
        if (files.count { it.isFile && ID.matches(it.name) } >= maxItems) throw IOException("Offer store is full")
        val entry = Entry(peer, offer.copy(sha256 = offer.sha256.copyOf()), request, now().coerceAtLeast(0L))
        write(file, entry)
        entry
    }
    fun list(peer: String): List<Entry> = synchronized(LOCK) {
        require(PEER.matches(peer))
        if (!root.exists()) return@synchronized emptyList()
        val files = root.listFiles() ?: throw IOException("Cannot list offers")
        files.filter { it.isFile && ID.matches(it.name) }.sortedBy { it.name }.map(::read).filter { it.peer == peer }
    }
    fun contains(peer: String, id: String): Boolean = synchronized(LOCK) {
        require(PEER.matches(peer) && ID.matches(id))
        val file = File(root, id)
        file.exists() && read(file).peer == peer
    }
    fun request(peer: String, id: String): Boolean = synchronized(LOCK) {
        require(PEER.matches(peer) && ID.matches(id))
        val file = File(root, id)
        if (!file.exists()) return@synchronized false
        val entry = read(file)
        require(entry.peer == peer) { "Offer belongs to another phone" }
        if (!entry.requested) write(file, entry.copy(requested = true))
        true
    }
    fun remove(peer: String, id: String): Boolean = synchronized(LOCK) {
        require(PEER.matches(peer) && ID.matches(id))
        val file = File(root, id)
        if (!file.exists()) return@synchronized true
        require(read(file).peer == peer) { "Offer belongs to another phone" }
        file.delete() && !file.exists()
    }
    private fun write(file: File, entry: Entry) {
        val plain = ByteArrayOutputStream().also { buffer ->
            DataOutputStream(buffer).use { out ->
                out.writeUTF(entry.peer); out.writeUTF(AttachmentSignalCodec.encode(entry.offer)); out.writeBoolean(entry.requested)
                out.writeLong(entry.createdAt)
            }
        }.toByteArray()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        if (cipher.iv.size != NONCE) throw IOException("Invalid offer nonce")
        cipher.updateAAD(aad(file.name))
        val encrypted = cipher.doFinal(plain)
        val stage = File(root, ".${file.name}.pending")
        try {
            FileOutputStream(stage).use { output ->
                output.write(cipher.iv); output.write(encrypted); output.flush(); output.fd.sync()
            }
            if (!stage.renameTo(file)) throw IOException("Cannot commit offer")
        } finally { if (stage.exists()) stage.delete() }
    }
    private fun read(file: File): Entry {
        if (!file.isFile || !ID.matches(file.name) || file.length() !in (NONCE + TAG + 1L)..MAX_BYTES)
            throw IOException("Invalid offer record")
        try {
            val sealed = FileInputStream(file).use { it.readBytes() }
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, sealed.copyOfRange(0, NONCE)))
            cipher.updateAAD(aad(file.name))
            val plain = cipher.doFinal(sealed.copyOfRange(NONCE, sealed.size))
            return DataInputStream(ByteArrayInputStream(plain)).use { input ->
                val peer = input.readUTF()
                val offer = AttachmentSignalCodec.decode(input.readUTF()) as? AttachmentSignalCodec.Frame.Offer
                    ?: throw IOException("Invalid offer metadata")
                val requested = input.readBoolean()
                // Older authenticated records have no timestamp; their file date is best effort.
                val createdAt = if (input.available() == 0) file.lastModified().coerceAtLeast(0L)
                    else if (input.available() == 8) input.readLong() else throw IOException("Invalid offer timestamp")
                if (createdAt < 0 || !PEER.matches(peer) || offer.id != file.name || !offer.durable || offer.manifest || input.read() != -1)
                    throw IOException("Invalid offer metadata")
                Entry(peer, offer, requested, createdAt)
            }
        } catch (failure: IOException) { throw failure }
        catch (failure: Exception) { throw IOException("Offer authentication failed", failure) }
    }
    private fun aad(id: String) = "phone-to-phone-offer-v1:$id".toByteArray(Charsets.UTF_8)
    private companion object {
        const val NONCE = 12
        const val TAG = 16
        const val MAX_BYTES = 8_192L
        val ID = Regex("[0-9a-f]{32}")
        val PEER = Regex("[0-9a-f]{16} [0-9a-f]{64}")
        val LOCK = Any()
    }
}
