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
    /** Null retains legacy receive behaviour and never advertises durable support. */
    private val durableReceiverFactory: (() -> DurableAttachmentReceiver)? = null,
    private val onDurableArrived: (AttachmentTransferEngine.Snapshot, Boolean) -> Unit = { _, _ -> },
    private val onQueueDelivered: () -> Unit = {},
    private val automaticDownload: () -> Boolean = { false },
    private val onOffersChanged: () -> Unit = {},
    private val manualStorageFactory: (() -> AndroidAttachmentQueueStorage)? = null,
) : AutoCloseable {
    private val app = context.applicationContext
    private val directory = File(app.cacheDir, "secret-attachments")
    private val storage: AttachmentStorage
    // These fields are owned only by the transfer worker.
    private var durableReceiver: DurableAttachmentReceiver? = null
    private var durableId: String? = null
    private var suppressLegacyArrival = false
    @Volatile private var receivedFile: File? = null
    @Volatile internal var lastDownload: Uri? = null
        private set

    /**
     * Where a completed receive is kept so it survives the chat ending. Set by the session to the
     * encrypted store; null keeps the 1.1.0 behaviour of discarding the file with the cache.
     *
     * The encrypted copy is what makes "play this voice note tomorrow" possible. The cache copy is
     * still used for playback in this session, so nothing changes while the chat is open.
     */
    @Volatile var encryptedStore: EncryptedMessageStore? = null

    /** The store key for the last completed receive, so Save and Delete can find it later. */
    @Volatile var storedAssetKey: String? = null
        private set
    val worker: AttachmentTransferWorker

    init {
        check(AttachmentCache.ensureCleared(directory)) { "Private cache cleanup failed" }
        storage = AttachmentStorage(directory)
        val manualStorage = manualStorageFactory ?: { AndroidAttachmentQueueStorage.open(app) }
        worker = AttachmentTransferWorker(channel, handle, afterClose = {
            storage.close()
            if (storage.cleanupFailed) throw IllegalStateException("Private cache cleanup failed")
        }, onCompleted = { snapshot ->
            suppressLegacyArrival = snapshot.transferId == durableId
            if (suppressLegacyArrival) {
                val owner = checkNotNull(durableReceiver)
                val result = checkNotNull(owner.completed(snapshot))
                // The verified checkpoint itself is the inbox row; it is discoverable even if
                // this callback or the process fails after the receipt was committed.
                onDurableArrived(snapshot, result.hadCompletionMarker)
                owner.release(snapshot)
                durableId = null
                null
            } else if (PhoneDownloads.enabled(app)) {
                // Older senders cannot resume. Once their receive is verified, copy it into the
                // same authenticated inbox so a denied permission or process death can be retried.
                try {
                    val file = checkNotNull(receivedFile)
                    val hash = java.security.MessageDigest.getInstance("SHA-256")
                    file.inputStream().use { input ->
                        val buffer = ByteArray(32 * 1024)
                        while (true) { val n = input.read(buffer); if (n < 0) break; hash.update(buffer, 0, n) }
                    }
                    val offer = AttachmentSignalCodec.Frame.Offer(snapshot.transferId, safeName(snapshot.name),
                        "application/octet-stream", snapshot.size, hash.digest(), snapshot.voice)
                    val checkpoint = manualStorage().checkpoint(handle, offer)
                    val already = checkpoint.isComplete()
                    if (!already) {
                        file.inputStream().use { input -> checkpoint.openAppender().use { output ->
                            val buffer = ByteArray(AttachmentReceiveGuard.MAX_CHUNK)
                            var skip = checkpoint.offset()
                            while (skip > 0) {
                                val n = input.read(buffer, 0, minOf(skip, buffer.size.toLong()).toInt())
                                check(n > 0); skip -= n
                            }
                            while (true) { val n = input.read(buffer); if (n < 0) break; if (n > 0) output.write(buffer, 0, n) }
                        } }
                        check(checkpoint.markComplete())
                    }
                    onDurableArrived(snapshot, already)
                    null
                } catch (_: Exception) {
                    keepEncryptedCopy()
                    "Could not prepare the download. Use Save file while this transfer is open."
                }
            } else {
                // Secret Message retains its explicit-save policy.
                null
            }
        }, beforeReceipt = if (durableReceiverFactory == null) null else { snapshot ->
            if (snapshot.transferId == durableId) durableReceiver?.commitBeforeReceipt(snapshot) == true else true
        }, autoDurableTarget = if (durableReceiverFactory == null) null else { offer ->
            val owner = durableReceiver ?: durableReceiverFactory.invoke().also { durableReceiver = it }
            owner.openTarget(offer).also { durableId = offer.id }
        }, autoDurableReceipt = if (durableReceiverFactory == null) null else { offer ->
            val owner = durableReceiver ?: durableReceiverFactory.invoke().also { durableReceiver = it }
            owner.alreadyReceived(offer)
        }, releasePaused = if (durableReceiverFactory == null) null else { snapshot ->
            val released = durableReceiver?.release(snapshot) == true
            if (released) durableId = null
            released
        }, onTerminal = { snapshot ->
            if (snapshot.transferId == durableId) {
                durableReceiver?.release(snapshot)
                durableId = null
            }
        }, retireDurableIncoming = durableReceiverFactory != null,
            queuedOutbox = { AndroidAttachmentQueueStorage.open(app).outbox() },
            enabled = enabled, now = SystemClock::elapsedRealtime, autoAcceptDurable = true,
            onQueueDelivered = onQueueDelivered,
            manualOffers = { manualStorage().offers() },
            automaticDownload = automaticDownload,
            alreadyComplete = { manualStorage().hasCompleted(handle, it) },
            onOffersChanged = onOffersChanged)
        // Relay completions to the session, which decides whether the chat was actually on screen.
        worker.onCompletedWhileAway = { voice, name ->
            if (!suppressLegacyArrival) {
                // Keep an encrypted copy first: the cache file disappears when the chat ends.
                keepEncryptedCopy()
                onArrivedWhileAway?.invoke(voice, name)
            }
        }
        if (!worker.start()) {
            worker.close()
            error("Attachment channel unavailable")
        }
    }

    /** Android's document picker grants a URI; file data is copied only on the transfer worker. */
    fun send(uri: Uri): Boolean {
        if (!enabled() || uri.scheme != "content") return false
        // Check the size the picker already knows before copying anything. Reading 78 MB into the
        // private cache only to discover it is over the limit wastes the person's time and storage,
        // and the old message ("Check its size") asked them to guess the number the app knows.
        val declared = declaredSize(uri)
        if (declared != null && declared > AttachmentReceiveGuard.MAX_BYTES) {
            worker.reportIssue(
                "⚠\uFE0E " + megabytes(declared) + " MB · limit " + megabytes(AttachmentReceiveGuard.MAX_BYTES) + " MB",
            )
            return false
        }
        return worker.prepareAndOffer(prepare = {
            val name = safeName(fileName(uri))
            val mime = safeMime(runCatching { app.contentResolver.getType(uri) }.getOrNull())
            val input = app.contentResolver.openInputStream(uri) ?: error("Document unavailable")
            storage.prepare(input, IdentityStore.randomHex(16), name, mime, voice = false)
        }, discard = { storage.remove(it.file) })
    }
    /** Snapshot a locally recorded private draft, then offer it only on this verified channel. */
    /**
     * The document's size from its provider, without opening it. Null when the provider does not
     * declare one; the streaming check inside AttachmentStorage still protects that case.
     */
    private fun declaredSize(uri: Uri): Long? = runCatching {
        app.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
            }
    }.getOrNull()?.takeIf { it > 0 }

    private fun megabytes(bytes: Long): Long = Math.round(bytes / (1024.0 * 1024.0))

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

    /**
     * The received file, for opening in the phone's own viewer.
     *
     * The owner asked for WhatsApp's behaviour by name: *"if clicked open default image viewer,
     * video for video player other files to"*. Only a completed, hash-verified receive is offered,
     * so a half-arrived file can never be handed to a viewer that will show it as broken.
     */
    fun openableFile(): File? = receivedFile?.takeIf { it.isFile && it.length() in 1L..AttachmentReceiveGuard.MAX_BYTES }

    /** The sender's own file name for the last receive, so the viewer's title is readable. */
    @Volatile var receivedName: String? = null

    /** Only completed, hash-verified received voice files are eligible for explicit playback. */
    fun playableVoice(): File? =
        receivedFile?.takeIf { it.isFile && it.length() in 1..VoiceNoteCapture.MAX_BYTES }

    /**
     * Called once when an inbound transfer completes while the chat is not on screen, so a voice
     * note or file announces itself instead of waiting to be discovered. Set by the session; null
     * while the chat is visible, because then the panel already shows it.
     */
    @Volatile
    var onArrivedWhileAway: ((voice: Boolean, name: String) -> Unit)? = null

    /**
     * Copy the verified receive into the encrypted store. Best-effort by design: a full or broken
     * store must not fail the transfer that already succeeded, so the file stays playable from the
     * cache for this session and only the long-term copy is missing.
     */
    private fun keepEncryptedCopy() {
        val store = encryptedStore ?: return
        val file = receivedFile ?: return
        if (!file.isFile || file.length() !in 1..AttachmentReceiveGuard.MAX_BYTES) return
        val key = storedAssetKey ?: EncryptedMessageStore.randomAssetKey()
        val bytes = runCatching { file.readBytes() }.getOrNull() ?: return
        if (store.writeAsset(key, bytes)) storedAssetKey = key
    }

    /** The stored copy of the last receive, for playback after the cache is gone. */
    fun storedAsset(): ByteArray? = storedAssetKey?.let { encryptedStore?.readAsset(it) }

    /** Delete the encrypted copy, so "delete" is not only cosmetic. */
    fun deleteStoredAsset(): Boolean {
        val key = storedAssetKey ?: return true
        val removed = encryptedStore?.deleteAsset(key) == true
        if (removed) storedAssetKey = null
        return removed
    }

    /** An offer is not opened or accepted until this explicit user action. */
    fun acceptDurable(transferId: String): Boolean = worker.acceptDurable(transferId)

    fun accept(): Boolean = worker.accept {
        lastDownload = null
        // The sender's own name, kept so the phone's viewer titles the file the way the other
        // person named it — the cache name is an internal detail.
        receivedName = safeName(worker.state.value.name)
        val created = storage.incoming()
        receivedFile = created.file
        AttachmentTransferWorker.ReceiveTarget(created.output) {
            receivedFile = null
            storage.remove(created.file)
        }
    }
    /** Runs on the transfer worker after it stops, not while a file is being read or written. */
    fun quiesceForClear(finished: (Boolean) -> Unit): Boolean = worker.quiesceForClear(cleanup = {
        val assetRemoved = deleteStoredAsset()
        val cacheRemoved = storage.clear()
        if (cacheRemoved) receivedFile = null
        assetRemoved && cacheRemoved
    }, finished = finished)

    fun decline(): Boolean = worker.decline()
    fun cancel(): Boolean = worker.cancel()
    /**
     * Saving is possible while the cache copy exists, and afterwards from the encrypted copy.
     * That is the point of keeping it: a voice note from yesterday can still be exported when the
     * person decides they want it in Downloads.
     */
    fun canSave(): Boolean = receivedFile != null || storedAssetKey != null

    fun save(uri: Uri): Boolean {
        if (uri.scheme != "content") return false
        // From the encrypted store, when the cache copy is already gone.
        if (receivedFile == null) {
            val bytes = storedAsset() ?: return false
            return runCatching {
                val output = app.contentResolver.openOutputStream(uri, "wt") ?: error("Destination unavailable")
                output.use { it.write(bytes) }
                true
            }.getOrDefault(false)
        }
        return worker.saveCompleted {
            val file = receivedFile ?: error("No received file")
            val output = app.contentResolver.openOutputStream(uri, "wt") ?: error("Destination unavailable")
            file.inputStream().use { input -> output.use { input.copyTo(it) } }
        }
    }
    /**
     * The stored copy as a readable file, so it can be opened or shared after the cache is gone.
     *
     * The encrypted copy is the reason a file received yesterday can still be opened today. A
     * decrypted temporary is written only for the length of one viewer's request and deleted by
     * [discardTemporary] straight after — it exists so the phone's own viewer can read it, nothing
     * more.
     */
    fun materialiseStored(): File? {
        val bytes = storedAsset() ?: return null
        // Through the session's own storage, so the temporary is owned, bounded and deleted like
        // every other file this chat handles rather than written loose into the cache directory.
        val prepared = runCatching {
            storage.prepare(
                bytes.inputStream(),
                IdentityStore.randomHex(16),
                safeName(receivedName ?: "received-file"),
                // The same validation every other attachment goes through.
                safeMime(runCatching { android.webkit.MimeTypeMap.getSingleton()
                    .getMimeTypeFromExtension((receivedName ?: "").substringAfterLast('.', "").lowercase()) }
                    .getOrNull()),
                voice = false,
            )
        }.getOrNull() ?: return null
        return prepared.file
    }

    /** Deletes a temporary made by [materialiseStored] once the viewer has had its answer. */
    fun discardTemporary(file: File?) {
        if (file == null) return
        runCatching { storage.remove(file) }
    }

    fun done(): Boolean = worker.resetAndCleanup { receivedFile = null; storage.clear() }

    /**
     * Whether the current transfer has finished in a way that needs no acknowledgement.
     *
     * The owner's report: after one message was sent, "Done" had to be tapped before anything else
     * could be sent. Nothing should stand between a person and their next message. A transfer that
     * ended is finished; the panel retires it by itself and the next one may start at once.
     */
    fun finishedOnItsOwn(): Boolean = worker.state.value.phase in setOf(
        AttachmentTransferEngine.Phase.COMPLETE,
        AttachmentTransferEngine.Phase.DECLINED,
        AttachmentTransferEngine.Phase.CANCELLED,
        AttachmentTransferEngine.Phase.FAILED,
    ) && !worker.preparing.value

    /**
     * Frees the engine for the next message without destroying what is on screen.
     *
     * This must not delete a received voice note: the bubble that is showing still has to be
     * playable and savable for as long as its countdown runs, and deleting the file underneath it
     * is exactly how a played voice message used to vanish. The file is removed by [releaseVoice]
     * when the bubble expires, and by [done] when the person explicitly finishes with it.
     */
    fun retire(): Boolean {
        // Read this before resetting: reset clears the snapshot this would otherwise consult.
        val keep = worker.state.value.voice && receivedFile != null
        return worker.resetAndCleanup {
            if (!keep) { receivedFile = null; storage.clear() }
            true
        }
    }

    /** Expire only the exact received voice shown by this bubble, never a newer transfer. */
    fun releaseVoice(expected: File?) {
        if (expected == null) return
        worker.cleanupTemporary {
            if (receivedFile == expected) {
                storage.remove(expected)
                receivedFile = null
            }
        }
    }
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
