package com.rpideas.secretmessage.wifitest

import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

/**
 * Private temporary attachment files. Use one owner per live session and clear stale files on app
 * startup. Not wired to the UI yet. Cleanup is best effort: deletion is not secure erasure, and a
 * process kill can leave files in app-private cache until the next startup cleanup. Never use a
 * peer-supplied filename as a path. Call all operations from a worker, not the UI thread.
 */
internal class AttachmentStorage(private val directory: File) : AutoCloseable {
    data class Prepared(val file: File, val offer: AttachmentSignalCodec.Frame.Offer)
    data class Incoming(val file: File, val output: OutputStream)
    private val owned = LinkedHashSet<File>()
    private var closed = false
    @Volatile var cleanupFailed = false
        private set

    /** Make a bounded immutable private snapshot before offering a file to the other phone. */
    @Synchronized fun prepare(input: InputStream, id: String, name: String, mime: String, voice: Boolean): Prepared {
        var target: File? = null
        try {
            return input.use { source ->
                check(!closed)
                val file = newFile().also { target = it }
                val hash = MessageDigest.getInstance("SHA-256")
                var total = 0L
                file.outputStream().use { out ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = source.read(buffer)
                        if (n < 0) break
                        if (n == 0) throw IllegalStateException("Input did not progress")
                        total += n
                        require(total <= AttachmentReceiveGuard.MAX_BYTES) { "Attachment exceeds limit" }
                        out.write(buffer, 0, n); hash.update(buffer, 0, n)
                    }
                }
                val offer = AttachmentSignalCodec.Frame.Offer(id, name, mime, total, hash.digest(), voice)
                AttachmentSignalCodec.encode(offer) // validate metadata before retaining a snapshot
                Prepared(file, offer)
            }
        } catch (failure: Exception) {
            target?.let { try { remove(it) } catch (cleanup: Exception) { failure.addSuppressed(cleanup) } }
            throw failure
        }
    }

    /** Call only after receiver consent; completion is checked separately by AttachmentInbound. */
    @Synchronized fun incoming(): Incoming {
        check(!closed)
        val file = newFile()
        return try { Incoming(file, file.outputStream()) } catch (failure: Exception) { remove(file); throw failure }
    }
    @Synchronized fun remove(file: File) {
        require(file in owned) { "Not a file owned by this session" }
        if (file.exists() && !file.delete()) throw IllegalStateException("Could not delete private temporary file")
        owned.remove(file)
    }
    /** Return false if cleanup failed; the owner must surface/retry instead of silently hiding it. */
    @Synchronized fun clear(): Boolean {
        var ok = true
        for (file in owned.toList()) {
            try { remove(file) } catch (_: Exception) { ok = false }
        }
        if (!ok) cleanupFailed = true
        return ok
    }
    @Synchronized override fun close() { closed = true; clear() }
    private fun newFile(): File {
        check(directory.isDirectory || directory.mkdirs()) { "Could not create private directory" }
        return File.createTempFile("attachment-", ".tmp", directory).also { owned.add(it) }
    }

    companion object {
        /** Only call on the app-owned attachment cache directory before opening a session. */
        fun clearStale(directory: File): Boolean {
            if (!directory.exists()) return true
            if (!directory.isDirectory) return false
            val files = directory.listFiles() ?: return false
            // Ignore anything except our own flat temporary-file names; never recurse into folders.
            var ok = true
            for (file in files) {
                if (file.isFile && file.name.startsWith("attachment-") && file.name.endsWith(".tmp")) {
                    if (!file.delete()) ok = false
                }
            }
            return ok
        }
    }
}
