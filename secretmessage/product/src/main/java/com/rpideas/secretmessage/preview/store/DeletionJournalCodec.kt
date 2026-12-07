package com.rpideas.secretmessage.preview.store

import com.rpideas.secretmessage.preview.chat.PendingDeletion
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException

/**
 * Encodes the pending-deletion queue for the encrypted store.
 *
 * Same rules as every other format here: an explicit version, every length bounded before it is
 * trusted, and a decode that returns null rather than a partial queue. A half-read journal would
 * be worse than an empty one — it could forget a deletion that had already happened locally, and
 * the other phone would keep a message this person believes is gone.
 */
object DeletionJournalCodec {
    private const val FORMAT = 2
    private const val LEGACY_FORMAT = 1

    private const val MAX_ID_BYTES = 128
    private const val MAX_KEYS = 64
    private const val MAX_ENTRIES = 1_000

    fun encode(entries: List<PendingDeletion>): ByteArray {
        require(entries.size <= MAX_ENTRIES)
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use { out ->
            out.writeByte(FORMAT)
            out.writeInt(entries.size)
            for (entry in entries) {
                writeString(out, entry.peerDeviceId)
                writeString(out, entry.messageId)
                require(entry.assetKeys.size <= MAX_KEYS)
                val keys = entry.assetKeys
                out.writeInt(keys.size)
                for (key in keys) writeString(out, key)
                out.writeLong(entry.requestedAtMillis)
                out.writeInt(entry.attempts)
                writeString(out, entry.peerPin.orEmpty())
            }
        }
        return bytes.toByteArray()
    }

    fun decode(bytes: ByteArray): List<PendingDeletion>? {
        if (bytes.isEmpty()) return null
        return try {
            val input = DataInputStream(ByteArrayInputStream(bytes))
            val version = input.readUnsignedByte()
            if (version != FORMAT && version != LEGACY_FORMAT) return null
            val count = input.readInt()
            if (count < 0 || count > MAX_ENTRIES) return null
            val entries = ArrayList<PendingDeletion>(count)
            repeat(count) {
                val peer = readString(input) ?: return null
                val messageId = readString(input) ?: return null
                val keyCount = input.readInt()
                if (keyCount !in 0..MAX_KEYS) return null
                val keys = ArrayList<String>(keyCount)
                repeat(keyCount) { keys.add(readString(input) ?: return null) }
                val requestedAt = input.readLong()
                val attempts = input.readInt()
                val peerPin = if (version == FORMAT) (readString(input) ?: return null).ifEmpty { null } else null
                if (peer.isEmpty() || messageId.isEmpty() ||
                    (peerPin != null && (peerPin.substringBefore(' ') != peer ||
                        peerPin.count { it == ' ' } != 1 || peerPin.substringAfter(' ').isEmpty()))) return null
                entries.add(PendingDeletion(peer, messageId, keys, requestedAt, attempts.coerceAtLeast(0), peerPin))
            }
            if (input.available() != 0) null else entries
        } catch (malformed: IllegalArgumentException) {
            null
        } catch (truncated: EOFException) {
            null
        } catch (unreadable: IOException) {
            null
        }
    }

    private fun writeString(out: DataOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_ID_BYTES)
        out.writeInt(bytes.size)
        out.write(bytes)
    }

    private fun readString(input: DataInputStream): String? {
        val length = input.readInt()
        if (length < 0 || length > MAX_ID_BYTES) return null
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return String(bytes, Charsets.UTF_8)
    }
}
