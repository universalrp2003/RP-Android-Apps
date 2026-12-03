package com.rpideas.secretmessage.wifitest

import java.io.OutputStream
import java.security.MessageDigest

/**
 * Experimental building block, NOT connected to the chat yet. Accepts ordered chunks for one
 * explicitly approved transfer from one authenticated peer. The caller owns that binding and must
 * write into a private temporary file, discard it on any failure/disconnect, and expose it only
 * after finish() returns true. This class never opens paths or interprets a sender's file name.
 */
internal class AttachmentReceiveGuard(
    private val expectedSize: Long,
    expectedSha256: ByteArray,
    private val output: OutputStream,
) {
    companion object {
        const val MAX_BYTES = 8L * 1024 * 1024
        const val MAX_CHUNK = 16 * 1024
    }
    private val expectedHash = expectedSha256.copyOf()
    private val digest = MessageDigest.getInstance("SHA-256")
    private var offset = 0L
    private var ended = false
    var failed = false
        private set

    init {
        require(expectedSize in 1..MAX_BYTES && expectedHash.size == 32)
    }

    /** Wrong order, overflow, oversized chunk, or write failure permanently aborts the transfer. */
    @Synchronized fun append(chunkOffset: Long, bytes: ByteArray): Boolean {
        if (ended || failed) return false
        if (chunkOffset != offset || bytes.isEmpty() || bytes.size > MAX_CHUNK ||
            bytes.size.toLong() > expectedSize - offset) {
            failed = true
            return false
        }
        return try {
            output.write(bytes)
            digest.update(bytes)
            offset += bytes.size
            true
        } catch (_: Exception) {
            failed = true
            false
        }
    }

    /** A complete hash match only; the owner must close and atomically commit its temporary file. */
    @Synchronized fun finish(): Boolean {
        if (ended || failed) return false
        ended = true
        if (offset != expectedSize || !MessageDigest.isEqual(expectedHash, digest.digest())) {
            failed = true
            return false
        }
        return try { output.flush(); true } catch (_: Exception) { failed = true; false }
    }

    @Synchronized fun cancel() { ended = true; failed = true }
}
