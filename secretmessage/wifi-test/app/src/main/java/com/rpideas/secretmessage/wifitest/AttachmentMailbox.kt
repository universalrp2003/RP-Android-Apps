package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.net.Uri
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-owned view of the encrypted attachment outbox and completed inbox. A completed
 * checkpoint is itself the durable inbox record: its authenticated metadata and completion marker
 * are rediscovered after restart, so publishing the same transfer twice cannot create a duplicate
 * row. Phone to Phone also exports completed receives to public Downloads.
 *
 * A selection is a full remembered device-and-key pin, not just a display name or device ID.
 * All storage/provider I/O runs off the UI thread. A delayed scan may never replace the view for a
 * newer selection, and errors are shown instead of being interpreted as an empty mailbox.
 */
internal class AttachmentMailbox(
    context: Context,
    private val wake: (String) -> Unit,
    private val storageFactory: () -> AndroidAttachmentQueueStorage = { AndroidAttachmentQueueStorage.open(context) },
    private val capture: OfflineAttachmentQueue = OfflineAttachmentQueue(context),
) : AutoCloseable {
    data class Snapshot(
        val peerPin: String? = null,
        val loading: Boolean = false,
        val waiting: List<AttachmentSignalCodec.Frame.Offer> = emptyList(),
        val received: List<AttachmentSignalCodec.Frame.Offer> = emptyList(),
        val sent: List<AttachmentSignalCodec.Frame.Offer> = emptyList(),
        val issue: String? = null,
        val notice: String? = null,
        val offers: List<EncryptedAttachmentOffers.Entry> = emptyList(),
        val timeline: Map<String, Long> = emptyMap(),
        val downloadIssue: String? = null,
    )
    private val app = context.applicationContext
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val lock = Any()
    private var generation = 0L
    private val notices = mutableMapOf<String, String>()
    private val downloadIssues = mutableMapOf<String, String>()
    private val mutable = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = mutable.asStateFlow()

    init {
        // Leftovers from a previous process can never be opened as saved files.
        submit { clearViewFiles() }
        // Best effort while this process is alive; discovery also expires on each inbox read.
        // Startup does not create a queue key when the app has never used attachments.
        worker.scheduleWithFixedDelay({
            if (AndroidAttachmentQueueStorage.exists(app)) {
                val result = runCatching {
                    val storage = storageFactory()
                    if (PhoneDownloads.enabled(app)) storage.completedPeerPins().forEach { pin ->
                        runCatching { exportCompleted(storage, pin) }.onFailure {
                            setDownloadIssue(pin, "Could not check Downloads. The encrypted files were kept; retry.")
                        }
                    }
                    storage.sweepExpired(System.currentTimeMillis())
                }
                // Some peers may have expired even when another checkpoint was corrupt.
                if (result.isFailure || result.getOrDefault(0) > 0) mutable.value.peerPin?.let(::refresh)
                if (result.isFailure) synchronized(lock) {
                    if (mutable.value.peerPin != null)
                        mutable.value = mutable.value.copy(issue = "Could not read saved files. They were not removed.")
                }
            }
        }, 0, 60, TimeUnit.SECONDS)
    }

    fun select(peerPin: String?) {
        require(peerPin == null || validPin(peerPin))
        synchronized(lock) {
            if (mutable.value.peerPin == peerPin) return
            generation++
            mutable.value = Snapshot(peerPin = peerPin, loading = peerPin != null, notice = peerPin?.let { notices[it] },
                downloadIssue = peerPin?.let { downloadIssues[it] })
        }
        if (peerPin != null) refresh(peerPin)
    }

    /** Ask for a fresh view only if it is still the selected conversation. */
    fun refresh(peerPin: String) {
        val request = synchronized(lock) {
            if (mutable.value.peerPin != peerPin) return
            generation++
            mutable.value = mutable.value.copy(loading = true)
            generation
        }
        val accepted = submit {
            val result = runCatching {
                val store = storageFactory()
                val waiting = store.outbox().list(peerPin)
                val received = store.completedTimed(peerPin)
                val sent = store.outbox().sent(peerPin)
                val offers = store.offers().list(peerPin).filter { entry -> received.none { it.offer.id == entry.offer.id } }
                val times = (waiting + sent).associate { "out:" + it.offer.id to it.createdAt } +
                    received.associate { "in:" + it.offer.id to it.timelineMillis } +
                    offers.associate { "in:" + it.offer.id to it.createdAt }
                Snapshot(peerPin, false, waiting.map { it.offer }, received.map { it.offer }, sent.map { it.offer },
                    offers = offers, timeline = times)
            }
            synchronized(lock) {
                if (generation != request || mutable.value.peerPin != peerPin) return@synchronized
                mutable.value = result.fold(
                    onSuccess = { snapshot -> snapshot.copy(notice = notices[peerPin], downloadIssue = downloadIssues[peerPin]) },
                    onFailure = { mutable.value.copy(loading = false, issue = "Could not read saved files. They were not removed.") },
                )
            }
        }
        if (!accepted) synchronized(lock) {
            if (generation == request && mutable.value.peerPin == peerPin)
                mutable.value = mutable.value.copy(loading = false, issue = "Could not read saved files. They were not removed.")
        }
    }

    /** Retry pending exports for this peer, also when its chat is not currently selected. */
    fun retryDownloads(peerPin: String): Boolean {
        if (!validPin(peerPin) || !PhoneDownloads.enabled(app)) return false
        return submit {
            val result = runCatching { exportCompleted(storageFactory(), peerPin) }
            if (result.isFailure) setDownloadIssue(peerPin, "Could not check Downloads. The encrypted files were kept; retry.")
            refresh(peerPin)
        }
    }

    private fun exportCompleted(storage: AndroidAttachmentQueueStorage, peerPin: String) {
        var failed = false
        for (offer in storage.completed(peerPin)) {
            val success = runCatching {
                PhoneDownloads.export(app, offer) { storage.openCompleted(peerPin, offer) }
            }.isSuccess
            if (!success) failed = true
        }
        setDownloadIssue(peerPin, if (!failed) null else if (PhoneDownloads.needsPermission(app))
            "Allow storage access to save downloads on Android 8 or 9, then retry." else
            "Could not save to Downloads/Phone to Phone. Check storage and retry before the file expires.")
    }

    private fun setDownloadIssue(peerPin: String, issue: String?) = synchronized(lock) {
        if (issue == null) downloadIssues.remove(peerPin) else downloadIssues[peerPin] = issue
        if (mutable.value.peerPin == peerPin) mutable.value = mutable.value.copy(downloadIssue = issue)
    }

    /** Keep operation feedback with its intended conversation across screen changes. */
    fun notice(peerPin: String, text: String) = synchronized(lock) {
        if (!validPin(peerPin)) return@synchronized
        notices[peerPin] = text
        if (mutable.value.peerPin == peerPin) mutable.value = mutable.value.copy(notice = text)
    }

    /** A true return means accepted for copying, not yet saved. The callback reports the commit. */
    fun enqueueDocument(peerPin: String, uri: Uri, finished: (OfflineAttachmentQueue.Result) -> Unit): Boolean =
        enqueueDocument(peerPin, uri, 10_080L, finished)
    fun enqueueDocument(peerPin: String, uri: Uri, lifetimeSeconds: Long, finished: (OfflineAttachmentQueue.Result) -> Unit): Boolean =
        capture.enqueueDocument(peerPin, uri, lifetimeSeconds) { result -> afterCapture(result, finished) }

    /** The caller keeps this exact draft alive until the callback reports a committed snapshot. */
    fun enqueueVoice(peerPin: String, file: java.io.File, finished: (OfflineAttachmentQueue.Result) -> Unit): Boolean =
        enqueueVoice(peerPin, file, 10_080L, finished)
    fun enqueueVoice(peerPin: String, file: java.io.File, lifetimeSeconds: Long, finished: (OfflineAttachmentQueue.Result) -> Unit): Boolean =
        capture.enqueueVoice(peerPin, file, lifetimeSeconds) { result -> afterCapture(result, finished) }

    private fun afterCapture(result: OfflineAttachmentQueue.Result, finished: (OfflineAttachmentQueue.Result) -> Unit) {
        if (result is OfflineAttachmentQueue.Result.Saved) {
            runCatching { wake(result.peerPin) }
            refresh(result.peerPin)
        }
        runCatching { finished(result) }
    }

    /** Save the local choice before sending any request; it survives reconnect and process death. */
    fun requestDownload(peerPin: String, id: String, finished: (Boolean) -> Unit): Boolean {
        if (!validPin(peerPin)) return false
        return submit {
            val ok = runCatching { storageFactory().offers().request(peerPin, id) }.getOrDefault(false)
            if (ok) { runCatching { wake(peerPin) }; refresh(peerPin) }
            runCatching { finished(ok) }
        }
    }

    /** Remove only local announcement metadata; a still-available sender may announce it again. */
    fun dismissOffer(peerPin: String, id: String, finished: (Boolean) -> Unit): Boolean {
        if (!validPin(peerPin)) return false
        return submit {
            val ok = runCatching { storageFactory().offers().remove(peerPin, id) }.getOrDefault(false)
            if (ok) refresh(peerPin)
            runCatching { finished(ok) }
        }
    }

    /** Offline only: the live worker serializes cancellation if this peer is connected. */
    fun cancelWaiting(peerPin: String, id: String, finished: (Boolean) -> Unit): Boolean {
        if (!validPin(peerPin)) return false
        return submit {
            val ok = runCatching {
                val outbox = storageFactory().outbox()
                outbox.deletePending(peerPin, id)
            }.getOrDefault(false)
            if (ok) refresh(peerPin)
            runCatching { finished(ok) }
        }
    }

    /** A delivered file can be removed here; it does not recall exported or remote copies. */
    fun deleteSaved(peerPin: String, id: String, outgoing: Boolean, finished: (Boolean) -> Unit): Boolean {
        if (!validPin(peerPin)) return false
        return submit {
            val removed = runCatching {
                val storage = storageFactory()
                if (outgoing) storage.outbox().deleteDelivered(peerPin, id) else storage.deleteCompleted(peerPin, id)
            }.getOrDefault(false)
            refresh(peerPin)
            runCatching { finished(removed) }
        }
    }

    /** Prevent new peer captures and wait for older accepted captures to finish. */
    fun pauseCaptures(peerPin: String, finished: () -> Unit): Boolean = capture.pauseAndDrain(peerPin, finished)
    fun resumeCaptures(peerPin: String) = capture.resume(peerPin)

    /** Caller has paused captures and stopped the transfer worker. Runs behind pending mailbox I/O. */
    fun clearPeer(peerPin: String, finished: (Boolean) -> Unit): Boolean {
        if (!validPin(peerPin)) return false
        return submit {
            val removed = runCatching { storageFactory().deletePeer(peerPin) && clearViewFiles() }.getOrDefault(false)
            refresh(peerPin)
            runCatching { finished(removed) }
        }
    }

    /** Export only a completed authenticated receive, and only after the person chooses a URI. */
    fun export(peerPin: String, offer: AttachmentSignalCodec.Frame.Offer, uri: Uri,
               outgoing: Boolean = false, finished: (Boolean) -> Unit): Boolean {
        if (!validPin(peerPin) || uri.scheme != "content") return false
        return submit {
            val saved = runCatching {
                val storage = storageFactory()
                val input = if (outgoing) storage.outbox().open(peerPin, offer.id) else storage.openCompleted(peerPin, offer)
                input.use { source ->
                    val output = app.contentResolver.openOutputStream(uri, "wt") ?: error("Destination unavailable")
                    output.use { source.copyTo(it) }
                }
            }.isSuccess
            runCatching { finished(saved) }
        }
    }

    /** A private temporary plaintext copy exists only after an explicit Open tap. */
    fun materializeForView(peerPin: String, offer: AttachmentSignalCodec.Frame.Offer, outgoing: Boolean,
                           finished: (java.io.File?) -> Unit): Boolean {
        if (!validPin(peerPin)) return false
        return submit {
            var file: java.io.File? = null
            val result = runCatching {
                val storage = storageFactory()
                val source = if (outgoing) storage.outbox().open(peerPin, offer.id) else storage.openCompleted(peerPin, offer)
                source.use { input ->
                    val directory = java.io.File(app.cacheDir, "secret-view-attachments")
                    if (!directory.isDirectory && !directory.mkdirs()) error("Cannot create view cache")
                    val extension = offer.name.substringAfterLast('.', "").lowercase().takeIf {
                        it.length in 1..12 && it.all { c -> c in 'a'..'z' || c in '0'..'9' }
                    } ?: "bin"
                    val target = java.io.File.createTempFile("view-", ".$extension", directory).also { file = it }
                    target.outputStream().use { output ->
                        val copied = input.copyTo(output)
                        check(copied == offer.size && copied in 1..AttachmentReceiveGuard.MAX_BYTES)
                    }
                    target
                }
            }.getOrNull()
            if (result == null) file?.delete()
            if (runCatching { finished(result) }.isFailure) result?.delete()
        }
    }
    /** Return from a viewer or a new process removes private viewing copies; exported files are separate. */
    fun clearViewFiles(): Boolean {
        val directory = java.io.File(app.cacheDir, "secret-view-attachments")
        return !directory.exists() || (directory.deleteRecursively() && !directory.exists())
    }
    fun clearViewFilesAsync(): Boolean = submit { clearViewFiles() }

    /** Voice playback uses a bounded in-memory copy, never a persistent plaintext export. */
    fun loadVoice(peerPin: String, offer: AttachmentSignalCodec.Frame.Offer, outgoing: Boolean = false, finished: (ByteArray?) -> Unit): Boolean {
        if (!validPin(peerPin) || !offer.voice || offer.size !in 1..VoiceNoteCapture.MAX_BYTES) return false
        return submit {
            val bytes = runCatching {
                val storage = storageFactory()
                val source = if (outgoing) storage.outbox().open(peerPin, offer.id) else storage.openCompleted(peerPin, offer)
                source.use { input ->
                    val result = input.readBytes()
                    check(result.size.toLong() == offer.size)
                    result
                }
            }.getOrNull()
            if (runCatching { finished(bytes) }.isFailure) bytes?.fill(0)
        }
    }

    private fun submit(action: () -> Unit): Boolean = try {
        worker.execute(action)
        true
    } catch (_: RejectedExecutionException) { false }

    override fun close() {
        capture.close() // previously accepted snapshot jobs still finish
        worker.shutdown()
    }

    private fun validPin(pin: String) = pin.matches(Regex("[0-9a-f]{16} [0-9a-f]{64}"))
}
