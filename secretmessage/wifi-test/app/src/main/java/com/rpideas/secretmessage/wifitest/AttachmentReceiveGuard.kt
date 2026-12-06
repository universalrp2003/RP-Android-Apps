package com.rpideas.secretmessage.wifitest

import java.io.OutputStream
import java.io.InputStream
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
        /**
         * The largest file either phone will accept: 128 MB.
         *
         * 64 MB was chosen when a 1 MiB window did not exist and a transfer crawled, so the cap also
         * bounded how long the app could be stuck. With the window fixed a 78 MB file now takes a
         * fraction of the time, and 64 MB refused the owner's own APK — the first thing he tried to
         * send. 128 MB covers an app package, a long video and a photo burst, while still bounding
         * what one unsolicited transfer can occupy on the receiving phone.
         *
         * The receiver streams to a private cache file rather than buffering it in memory, so this
         * number costs no RAM. Change this one constant; the codec, storage guard and UI all read it.
         */
        const val MAX_BYTES = 128L * 1024 * 1024

        /**
         * Bytes per signal frame. The chat engine carries these inside the MLS session, so a chunk
         * cannot be larger than one transport message after encryption and base64 expansion.
         * 16 KiB keeps every frame well under the engine's limit and is what the tests pin.
         */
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

    /** Rebuild the digest from a previously authenticated, durable prefix without writing it again. */
    @Synchronized fun restorePrefix(prefix: InputStream, checkpoint: Long): Boolean {
        if (ended || failed || offset != 0L || checkpoint !in 0..expectedSize) {
            runCatching { prefix.close() }
            return false
        }
        return try {
            prefix.use { input ->
                var left = checkpoint
                val buffer = ByteArray(MAX_CHUNK)
                while (left > 0) {
                    val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
                    if (n <= 0) throw IllegalStateException("Incomplete checkpoint")
                    digest.update(buffer, 0, n); left -= n
                }
                if (input.read() != -1) throw IllegalStateException("Checkpoint has extra bytes")
            }
            offset = checkpoint
            true
        } catch (_: Exception) { failed = true; false }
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
