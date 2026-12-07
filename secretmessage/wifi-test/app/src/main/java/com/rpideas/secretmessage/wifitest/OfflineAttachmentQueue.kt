package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Copies picker and voice drafts into a peer-pinned encrypted outbox on a private worker. The
 * caller must capture the remembered full pin when the person selects the conversation and keep
 * the URI grant or private voice draft available until [finished] runs. A true return means only
 * that the job was accepted; [Result.Saved] is emitted only after the snapshot is committed.
 *
 * Closing stops new submissions but drains accepted work. Callbacks run on this worker; UI owners
 * must marshal them to the main thread and check which conversation is currently selected. This
 * adapter does not send, delete a draft, or claim that a peer supports durable receives.
 */
internal class OfflineAttachmentQueue(
    context: Context,
    private val outboxFactory: (() -> EncryptedAttachmentOutbox)? = null,
) : AutoCloseable {
    sealed interface Result {
        data class Saved(val peerPin: String, val transferId: String) : Result
        data class Failed(val peerPin: String, val reason: String) : Result
    }
    private val app = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val lock = Any()
    private var closed = false
    private val pausedPeers = mutableSetOf<String>()

    /** Snapshot a provider URI; name, type, size and data are all resolved off the UI thread. */
    fun enqueueDocument(peerPin: String, uri: Uri, finished: (Result) -> Unit): Boolean =
        enqueueDocument(peerPin, uri, 10_080L, finished)

    fun enqueueDocument(peerPin: String, uri: Uri, lifetimeSeconds: Long, finished: (Result) -> Unit): Boolean {
        if (!validPin(peerPin) || lifetimeSeconds !in setOf(10_080L, 86_400L, 604_800L) || uri.scheme != "content") return false
        return submit(peerPin, finished) {
            val resolver = app.contentResolver
            val info = runCatching { resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (!cursor.moveToFirst()) null else {
                        val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        val sizeColumn = cursor.getColumnIndex(OpenableColumns.SIZE)
                        val name = if (nameColumn >= 0 && !cursor.isNull(nameColumn)) cursor.getString(nameColumn) else null
                        val size = if (sizeColumn >= 0 && !cursor.isNull(sizeColumn)) cursor.getLong(sizeColumn) else null
                        name to size
                    }
                } }.getOrNull()
            if ((info?.second ?: 0L) > AttachmentReceiveGuard.MAX_BYTES) throw IOException("File exceeds size limit")
            val name = AttachmentUiController.safeName(info?.first)
            val mime = AttachmentUiController.safeMime(runCatching { resolver.getType(uri) }.getOrNull())
            // Open storage first, so a missing Keystore key cannot leak an already opened URI.
            val outbox = outbox()
            val source = resolver.openInputStream(uri) ?: throw IOException("Document unavailable")
            outbox.enqueue(peerPin, name, mime, false, source, lifetimeSeconds)
        }
    }

    /** Snapshot a finished foreground recording; the caller retains its draft until success. */
    fun enqueueVoice(peerPin: String, file: File, finished: (Result) -> Unit): Boolean =
        enqueueVoice(peerPin, file, 10_080L, finished)

    fun enqueueVoice(peerPin: String, file: File, lifetimeSeconds: Long, finished: (Result) -> Unit): Boolean {
        if (!validPin(peerPin) || lifetimeSeconds !in setOf(10_080L, 86_400L, 604_800L)) return false
        return submit(peerPin, finished) {
            val allowed = File(app.cacheDir, "secret-voice-notes").canonicalFile
            if (file.canonicalFile.parentFile != allowed || !file.name.startsWith("voice-note-") ||
                !file.name.endsWith(".m4a") || !file.isFile || file.length() !in 1..VoiceNoteCapture.MAX_BYTES) {
                throw IOException("Voice draft unavailable")
            }
            outbox().enqueue(peerPin, "voice-note.m4a", "audio/mp4", true,
                BoundedAttachmentInput(file.inputStream(), VoiceNoteCapture.MAX_BYTES), lifetimeSeconds)
        }
    }

    private fun outbox(): EncryptedAttachmentOutbox =
        outboxFactory?.invoke() ?: AndroidAttachmentQueueStorage.open(app).outbox()

    private fun submit(peerPin: String, finished: (Result) -> Unit,
                       action: () -> EncryptedAttachmentOutbox.Item): Boolean = synchronized(lock) {
        if (closed || peerPin in pausedPeers) return@synchronized false
        try {
            executor.execute {
                val result = try {
                    val item = action()
                    Result.Saved(peerPin, item.offer.id)
                } catch (_: Exception) {
                    Result.Failed(peerPin, "Could not save the attachment. Check its size and available storage, then retry.")
                }
                // A UI callback failure must never undo a successfully committed queued item.
                runCatching { finished(result) }
            }
            true
        } catch (_: RejectedExecutionException) { false }
    }

    /** Stop new captures for this exact key, then fence every previously accepted capture. */
    fun pauseAndDrain(peerPin: String, finished: () -> Unit): Boolean = synchronized(lock) {
        if (closed || !validPin(peerPin) || !pausedPeers.add(peerPin)) return@synchronized false
        try {
            executor.execute { runCatching { finished() } }
            true
        } catch (_: RejectedExecutionException) {
            pausedPeers.remove(peerPin)
            false
        }
    }
    fun resume(peerPin: String) = synchronized(lock) { pausedPeers.remove(peerPin); Unit }

    override fun close() = synchronized(lock) {
        if (!closed) { closed = true; executor.shutdown() }
    }

    private fun validPin(value: String): Boolean = value.matches(Regex("[0-9a-f]{16} [0-9a-f]{64}"))
}
