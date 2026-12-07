package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.media.AudioAttributes
import android.media.MediaDataSource
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** A bounded, recoverable view of saved attachments; no disk I/O runs on the UI thread. */
@Composable
internal fun AttachmentMailboxPanel(session: LanChatSession, mailbox: AttachmentMailbox, peerPin: String) {
    val snapshot by mailbox.state.collectAsState()
    val context = LocalContext.current
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.WRITE_EXTERNAL_STORAGE] == true &&
            grants[Manifest.permission.READ_EXTERNAL_STORAGE] == true) mailbox.retryDownloads(peerPin)
        else mailbox.notice(peerPin, "Storage permission is needed to save to Downloads on Android 8 or 9.")
    }
    var open by remember(peerPin) { mutableStateOf(false) }
    var message by remember(peerPin) { mutableStateOf<String?>(null) }
    var exporting by remember(peerPin) { mutableStateOf<AttachmentSignalCodec.Frame.Offer?>(null) }
    val handler = remember { Handler(Looper.getMainLooper()) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val item = exporting
        exporting = null
        if (uri != null && item != null) {
            if (!mailbox.export(peerPin, item, uri) { ok -> handler.post {
                    message = if (ok) "File saved." else "Could not save the file."
                } }) message = "Could not save the file."
        }
    }
    if (snapshot.peerPin != peerPin) return
    TextButton(onClick = { open = true; mailbox.refresh(peerPin) }) {
        Text(tr("Saved files") + " (${snapshot.waiting.size + snapshot.received.size})")
    }
    snapshot.notice?.let { Text(tr(it)) }
    if (PhoneDownloads.enabled(context)) {
        Text(tr("Downloaded files and voice messages are saved unencrypted in Downloads/Phone to Phone. They remain after chat deletion or expiry."), fontSize = 11.sp)
        snapshot.downloadIssue?.let { issue ->
            Text(tr(issue), fontSize = 11.sp)
            TextButton(onClick = {
                if (PhoneDownloads.needsPermission(context)) permission.launch(arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE))
                else mailbox.retryDownloads(peerPin)
            }) { Text(tr("Retry saving downloads")) }
        }
    }
    if (open) AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(tr("Saved files")) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text(tr("Waiting files require a compatible phone with file transfers enabled."))
                if (snapshot.loading) Text(tr("Checking saved files…"))
                snapshot.issue?.let { Text(tr(it)) }
                message?.let { Text(tr(it)) }
                if (!snapshot.loading && snapshot.issue == null && snapshot.waiting.isEmpty() && snapshot.received.isEmpty() && snapshot.offers.isEmpty()) {
                    Text(tr("No saved files in this chat."))
                }
                if (snapshot.waiting.isNotEmpty()) {
                    Text(tr("Waiting to send"))
                    TextButton(onClick = {
                        message = if (session.retrySavedFiles(peerPin))
                            "Retry requested. Waiting files stay here until the other phone confirms."
                        else "Could not retry. Connect to this phone and allow file transfers."
                    }) { Text(tr("Retry waiting files")) }
                    snapshot.waiting.forEach { item ->
                        Text(AttachmentUiController.safeName(item.name))
                    }
                }
                if (snapshot.received.isNotEmpty()) {
                    Text(tr("Received files"))
                    snapshot.received.forEach { item -> key(item.id) {
                        Text(AttachmentUiController.safeName(item.name))
                        Row {
                            TextButton(onClick = {
                                exporting = item
                                save.launch(AttachmentUiController.safeName(item.name))
                            }) { Text(tr("Save file")) }
                            if (item.voice) MailboxVoicePlayer(session, mailbox, peerPin, item)
                        }
                    } }
                }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text(tr("Close")) } },
    )
}

/** Durable attachment bubbles are part of the conversation, not hidden behind Saved files. */
@Composable
internal fun AttachmentChatItems(session: LanChatSession, mailbox: AttachmentMailbox, peerPin: String, itemKey: String? = null) {
    val snapshot by mailbox.state.collectAsState()
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handler = remember { Handler(Looper.getMainLooper()) }
    DisposableEffect(lifecycle, mailbox) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) mailbox.clearViewFilesAsync() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var exporting by remember(peerPin) { mutableStateOf<Pair<AttachmentSignalCodec.Frame.Offer, Boolean>?>(null) }
    var notice by remember(peerPin) { mutableStateOf<String?>(null) }
    var opening by remember(peerPin) { mutableStateOf(false) }
    var cancelItem by remember(peerPin) { mutableStateOf<AttachmentSignalCodec.Frame.Offer?>(null) }
    var deleteItem by remember(peerPin) { mutableStateOf<Pair<AttachmentSignalCodec.Frame.Offer, Boolean>?>(null) }
    // An external export belongs to Android's document provider; do not silently create a public copy.
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val selected = exporting
        exporting = null
        if (uri != null && selected != null && mailbox.state.value.peerPin == peerPin) {
            val (offer, outgoing) = selected
            if (!mailbox.export(peerPin, offer, uri, outgoing) { ok -> handler.post {
                if (ok) notice = "File saved."
                else notice = "Could not save the file."
            } }) notice = "Could not save the file."
        }
    }
    if (snapshot.peerPin != peerPin) return
    cancelItem?.let { item ->
        AlertDialog(onDismissRequest = { cancelItem = null }, title = { Text(tr("Cancel waiting file?")) },
            text = { Text(tr("Remove this file from this phone's waiting queue? A copy already received by the other person cannot be recalled.")) },
            confirmButton = { TextButton(onClick = {
                cancelItem = null
                if (!session.cancelSavedFile(peerPin, item.id) { ok -> handler.post {
                    notice = if (ok) "Waiting file removed. A delivered copy cannot be recalled." else "Could not remove the waiting file. It may already be delivered."
                } }) notice = "Could not remove the waiting file. It may already be delivered."
            }) { Text(tr("Remove waiting file")) } },
            dismissButton = { TextButton(onClick = { cancelItem = null }) { Text(tr("Keep")) } })
    }
    deleteItem?.let { (item, outgoing) ->
        AlertDialog(onDismissRequest = { deleteItem = null }, title = { Text(tr("Delete this file here?")) },
            text = { Text(tr("Remove this phone's encrypted copy? Copies on the other phone or exported to another app are not deleted. The other phone may offer it again.")) },
            confirmButton = { TextButton(onClick = {
                deleteItem = null
                if (!mailbox.deleteSaved(peerPin, item.id, outgoing) { ok ->
                    mailbox.notice(peerPin, if (ok) "Encrypted file removed here. Other copies may remain." else "Could not delete this file. Check storage and retry.")
                }) notice = "Could not delete this file. Check storage and retry."
            }) { Text(tr("Delete here")) } },
            dismissButton = { TextButton(onClick = { deleteItem = null }) { Text(tr("Keep")) } })
    }
    val rows = snapshot.waiting.map { Triple(it, true, false) } +
        snapshot.sent.map { Triple(it, true, true) } + snapshot.received.map { Triple(it, false, true) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        notice?.let { Text(tr(it)) }
        snapshot.offers.filter { itemKey == null || itemKey == "in:" + it.offer.id }.forEach { entry -> key("offer:" + entry.offer.id) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
                Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp))
                    .background(com.rpideas.secretmessage.preview.ui.Panel).padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(AttachmentUiController.safeName(entry.offer.name))
                    Text(tr(if (entry.requested) "Download requested" else "Ready to request"))
                    Text(tr("Sender must be online and keep the file. Both phones may need an update."), fontSize = 11.sp)
                    if (!entry.requested) TextButton(onClick = {
                        if (!mailbox.requestDownload(peerPin, entry.offer.id) { ok -> handler.post {
                            notice = if (ok) "Download requested. Waiting for the sender." else "Could not request this file."
                        } }) notice = "Could not request this file."
                    }) { Text(tr("Download")) }
                    if (!entry.requested) TextButton(onClick = {
                        if (!mailbox.dismissOffer(peerPin, entry.offer.id) { ok -> handler.post {
                            notice = if (ok) "Notice removed. The sender may offer it again." else "Could not remove the notice."
                        } }) notice = "Could not remove the notice."
                    }) { Text(tr("Remove notice")) }
                }
            }
        } }
        rows.filter { (item, outgoing, _) -> itemKey == null || itemKey == (if (outgoing) "out:" else "in:") + item.id }
            .forEach { (item, outgoing, delivered) -> key((if (outgoing) "out:" else "in:") + item.id) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (outgoing) Arrangement.End else Arrangement.Start) {
                Column(Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (outgoing) com.rpideas.secretmessage.preview.ui.PanelRaised else com.rpideas.secretmessage.preview.ui.Panel)
                    .padding(horizontal = 10.dp, vertical = 6.dp)) {
                    Text(AttachmentUiController.safeName(item.name))
                    Text(tr(if (!outgoing) "Received" else if (delivered) "Delivered" else "Waiting to send"))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = {
                            exporting = item to outgoing
                            create.launch(AttachmentUiController.safeName(item.name))
                        }) { Text(tr("Save file")) }
                        TextButton(enabled = !opening, onClick = {
                            opening = true; notice = "Opening file…"
                            if (!mailbox.materializeForView(peerPin, item, outgoing) { file -> handler.post {
                                opening = false
                                if (file == null) notice = "Could not open this file."
                                else if (mailbox.state.value.peerPin != peerPin || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                    file.delete(); notice = "Could not open this file."
                                } else {
                                    notice = when (val result = MediaOpener.open(context, file, "${context.packageName}.files", AttachmentUiController.safeMime(item.mime))) {
                                        MediaOpener.Result.Opened -> null
                                        MediaOpener.Result.NoViewer -> { file.delete(); "No app could open this file." }
                                        is MediaOpener.Result.Unavailable -> { file.delete(); result.why }
                                    }
                                }
                            } }) { opening = false; notice = "Could not open this file." }
                        }) { Text(tr("Open")) }
                    }
                    if (delivered) TextButton(onClick = { deleteItem = item to outgoing }) { Text(tr("Delete here")) }
                    if ((outgoing && !delivered) || item.voice) Row(verticalAlignment = Alignment.CenterVertically) {
                        if (outgoing && !delivered) TextButton(onClick = { cancelItem = item }) { Text(tr("Cancel")) }
                        if (item.voice) MailboxVoicePlayer(session, mailbox, peerPin, item, outgoing)
                    }
                    Text(tr("Opening shares a temporary copy with another app, which may keep it."), fontSize = 11.sp)
                }
            }
        } }
    }
}

/**
 * Playback of a completed voice message remains possible offline. Its decrypted bytes are bounded,
 * exist only in memory and are zeroed on release; closing the screen or backgrounding stops audio.
 */
@Composable
private fun MailboxVoicePlayer(session: LanChatSession, mailbox: AttachmentMailbox, peerPin: String,
                               item: AttachmentSignalCodec.Frame.Offer, outgoing: Boolean = false) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handler = remember { Handler(Looper.getMainLooper()) }
    val lease = remember(peerPin, item.id) { session.audioUseGate.newLease() }
    var player by remember(peerPin, item.id) { mutableStateOf<MediaPlayer?>(null) }
    var dataSource by remember(peerPin, item.id) { mutableStateOf<PrivateVoiceData?>(null) }
    var loading by remember(peerPin, item.id) { mutableStateOf(false) }
    var generation by remember(peerPin, item.id) { mutableStateOf(0L) }
    var notice by remember(peerPin, item.id) { mutableStateOf<String?>(null) }
    fun stop() {
        generation++
        loading = false
        val old = player
        player = null
        val source = dataSource
        dataSource = null
        if (old != null) {
            runCatching { old.setOnPreparedListener(null); old.setOnCompletionListener(null); old.setOnErrorListener(null) }
            if (runCatching { old.release() }.isSuccess) lease.release()
            else notice = "Could not stop voice playback."
        }
        source?.close()
    }
    DisposableEffect(lifecycle, peerPin, item.id) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) stop() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); stop() }
    }
    TextButton(onClick = {
        if (loading || player != null) { stop(); return@TextButton }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return@TextButton
        loading = true
        val request = ++generation
        val accepted = mailbox.loadVoice(peerPin, item, outgoing) { bytes ->
            if (!handler.post {
                if (request != generation || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    bytes?.fill(0)
                    return@post
                }
                loading = false
                if (bytes == null) { notice = "Voice message is unavailable."; return@post }
                if (!lease.acquire()) { bytes.fill(0); notice = "End the call or stop recording before playback."; return@post }
                val source = PrivateVoiceData(bytes)
                val p = runCatching { MediaPlayer() }.getOrNull()
                if (p == null) { source.close(); lease.release(); notice = "Could not play the voice message."; return@post }
                player = p
                dataSource = source
                val ok = runCatching {
                    p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    p.setDataSource(source)
                    p.setOnPreparedListener {
                        if (player === p && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            runCatching { p.start() }.onFailure { stop(); notice = "Could not play the voice message." }
                        } else if (player === p) stop()
                    }
                    p.setOnCompletionListener { if (player === p) stop() }
                    p.setOnErrorListener { _, _, _ ->
                        if (player === p) { stop(); notice = "Could not play the voice message." }
                        true
                    }
                    p.prepareAsync()
                }.isSuccess
                if (!ok) { stop(); notice = "Could not play the voice message." } else notice = null
            }) bytes?.fill(0)
        }
        if (!accepted) { loading = false; notice = "Voice message is unavailable." }
    }) { Text(tr(if (loading || player != null) "Stop playback" else "Play voice message")) }
    notice?.let { Text(tr(it)) }
}

internal class PrivateVoiceData(private val bytes: ByteArray) : MediaDataSource() {
    private var closed = false
    @Synchronized override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || position < 0 || offset < 0 || size < 0 || offset > buffer.size - size) return -1
        if (size == 0) return 0
        if (position >= bytes.size) return -1
        val count = minOf(size, bytes.size - position.toInt())
        bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
        return count
    }
    @Synchronized override fun getSize(): Long = if (closed) 0L else bytes.size.toLong()
    @Synchronized override fun close() { if (!closed) { closed = true; bytes.fill(0) } }
}
