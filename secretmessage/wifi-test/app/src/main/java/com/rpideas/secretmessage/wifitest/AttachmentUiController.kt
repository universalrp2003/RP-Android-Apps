package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.OpenableColumns
import java.io.File

/** Owns one verified chat's temporary files and transfer worker, independently of screen recreation. */
internal class AttachmentUiController(
    context: Context,
    channel: VerifiedAttachmentChannel,
    handle: VerifiedAttachmentChannel.Handle,
    private val saveDownload: (Context, File, String) -> Uri = AttachmentDownloads::save,
    private val enabled: () -> Boolean = { true },
) : AutoCloseable {
    private val app = context.applicationContext
    private val directory = File(app.cacheDir, "secret-attachments")
    private val storage: AttachmentStorage
    @Volatile private var receivedFile: File? = null
    @Volatile internal var lastDownload: Uri? = null
        private set
    val worker: AttachmentTransferWorker

    init {
        check(AttachmentCache.ensureCleared(directory)) { "Private cache cleanup failed" }
        storage = AttachmentStorage(directory)
        worker = AttachmentTransferWorker(channel, handle, afterClose = {
            storage.close()
            if (storage.cleanupFailed) throw IllegalStateException("Private cache cleanup failed")
        }, onCompleted = { snapshot ->
            val file = receivedFile
            if (file != null && !snapshot.voice) {
                lastDownload = saveDownload(app, file, snapshot.name)
                "File saved to Downloads."
            } else null
        }, enabled = enabled, now = SystemClock::elapsedRealtime)
        if (!worker.start()) {
            worker.close()
            error("Attachment channel unavailable")
        }
    }

    /** Android's document picker grants a URI; file data is copied only on the transfer worker. */
    fun send(uri: Uri): Boolean {
        if (!enabled() || uri.scheme != "content") return false
        return worker.prepareAndOffer(prepare = {
            val name = safeName(fileName(uri))
            val mime = safeMime(runCatching { app.contentResolver.getType(uri) }.getOrNull())
            val input = app.contentResolver.openInputStream(uri) ?: error("Document unavailable")
            storage.prepare(input, IdentityStore.randomHex(16), name, mime, voice = false)
        }, discard = { storage.remove(it.file) })
    }
    /** Snapshot a locally recorded private draft, then offer it only on this verified channel. */
    fun sendVoice(file: File, finished: (Boolean) -> Unit): Boolean {
        if (!enabled()) return false
        val allowedDirectory = File(app.cacheDir, "secret-voice-notes")
        if (runCatching { file.canonicalFile.parentFile != allowedDirectory.canonicalFile }.getOrDefault(true) ||
            !file.name.startsWith("voice-note-") || !file.name.endsWith(".m4a") ||
            !file.isFile || file.length() !in 1..VoiceNoteCapture.MAX_BYTES) return false
        return worker.prepareAndOffer(prepare = {
            storage.prepare(file.inputStream(), IdentityStore.randomHex(16), "voice-note.m4a", "audio/mp4", voice = true)
        }, discard = { storage.remove(it.file) }, finished = finished)
    }

    /** Only completed, hash-verified received voice files are eligible for explicit playback. */
    fun playableVoice(): File? {
        val state = worker.state.value
        val file = receivedFile ?: return null
        return file.takeIf { state.phase == AttachmentTransferEngine.Phase.COMPLETE && state.voice &&
            it.isFile && it.length() in 1..VoiceNoteCapture.MAX_BYTES }
    }

    fun accept(): Boolean = worker.accept {
        lastDownload = null
        val created = storage.incoming()
        receivedFile = created.file
        AttachmentTransferWorker.ReceiveTarget(created.output) {
            receivedFile = null
            storage.remove(created.file)
        }
    }
    fun decline(): Boolean = worker.decline()
    fun cancel(): Boolean = worker.cancel()
    fun canSave(): Boolean = receivedFile != null
    fun save(uri: Uri): Boolean {
        if (uri.scheme != "content") return false
        return worker.saveCompleted {
            val file = receivedFile ?: error("No received file")
            val output = app.contentResolver.openOutputStream(uri, "wt") ?: error("Destination unavailable")
            file.inputStream().use { input -> output.use { input.copyTo(it) } }
        }
    }
    fun done(): Boolean = worker.resetAndCleanup { receivedFile = null; storage.clear() }
    override fun close() = worker.close()

    private fun fileName(uri: Uri): String? = runCatching {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()
    internal companion object {
        fun safeName(value: String?): String {
            val text = value.orEmpty().take(512).map { c ->
                if (c == '/' || c == '\\' || Character.isISOControl(c) || Character.isSurrogate(c) ||
                    Character.getType(c) == Character.FORMAT.toInt()) '_' else c
            }.joinToString("").trim().let { if (it.isEmpty() || it == "." || it == "..") "attachment.bin" else it }
            var bounded = text
            while (bounded.toByteArray(Charsets.UTF_8).size > 160) bounded = bounded.dropLast(1)
            return bounded.ifBlank { "attachment.bin" }
        }
        fun safeMime(value: String?): String {
            val type = value.orEmpty()
            return type.takeIf { it.length in 1..127 && it.matches(Regex("[a-zA-Z0-9!#&^_.+\\-]+/[a-zA-Z0-9!#&^_.+\\-]+")) }
                ?: "application/octet-stream"
        }
    }
}

/** Cleanup once per process, not on every Activity recreation while a transfer is active. */
internal object AttachmentCache {
    private var cleared: Boolean? = null
    @Synchronized fun ensureCleared(directory: File): Boolean {
        cleared?.let { return it }
        return AttachmentStorage.clearStale(directory).also { cleared = it }
    }
}
