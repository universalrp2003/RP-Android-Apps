package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

/**
 * Transfer status for the open chat: what is being sent or received, and what to do about it.
 *
 * It used to own a "+" toggle above the messages, which is where the owner kept circling it. The
 * button moved into the composer's bottom-right corner ([ComposerPlus]), so this panel no longer
 * opens or closes anything: it appears when there is a transfer to talk about and goes away when
 * there is not. Nothing here decides what is sent — that is the corner menu's job.
 */
@Composable
internal fun AttachmentPanel(
    session: LanChatSession,
    controller: AttachmentUiController,
    onSave: (String) -> Unit,
    onOpen: () -> Unit = {},
    onShare: () -> Unit = {},
) {
    val snapshot by controller.worker.state.collectAsState()
    val issue by controller.worker.issue.collectAsState()
    val preparing by controller.worker.preparing.collectAsState()
    val features by session.features.choices.collectAsState()
    val context = LocalContext.current
    var storageNotice by remember(controller) { mutableStateOf<String?>(null) }
    // Since 1.1.0 a transfer is received automatically, so the Android 8-9 shared-storage
    // permission is now requested at the only moment it is actually needed: an explicit Save.
    // A delayed result must never accept an offer, and never export silently either.
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        storageNotice = if (granted) "Storage allowed. Tap Save file again."
        else "Storage permission is needed to save to Downloads on this Android version."
    }
    // Nothing to say before a transfer starts and after it is retired.
    val quiet = snapshot.phase == AttachmentTransferEngine.Phase.IDLE && !preparing &&
        issue == null && storageNotice == null
    if (quiet) return
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        if (preparing) Text(tr("Preparing file…"), fontSize = 12.sp)
        val name = AttachmentUiController.safeName(snapshot.name)
        when (snapshot.phase) {
            AttachmentTransferEngine.Phase.IDLE -> Unit
            AttachmentTransferEngine.Phase.OFFER_RECEIVED -> {
                // Owner request, 1.1.0: no per-message "accept?" tap, the same as WhatsApp.
                // The switch above the chat ("File and voice message transfers") is the
                // standing permission: while it is on, an offer from the verified, remembered
                // phone in this open chat is accepted automatically. Turning that switch off is
                // what declines. Nothing is saved to Downloads unless the person taps Save.
                Text(if (snapshot.voice) tr("Incoming voice message") else tr("Incoming file: {0}", name), fontSize = 12.sp)
                if (!snapshot.durable) Text(
                    tr("Receiving automatically because transfers are on. Files stay inside " +
                        "this chat until you tap Save."),
                    fontSize = 11.sp,
                )
                if (!snapshot.voice && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
                    Text(tr("Android 8–9 require shared-storage permission to save."), fontSize = 11.sp)
                }
                if (snapshot.durable) {
                    Text(tr("Receive this saved file? It is encrypted and subject to its chosen lifetime; exported copies can remain."), fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(onClick = { storageNotice = null; controller.acceptDurable(snapshot.transferId) }, enabled = features.files) {
                            Text(tr("Receive"))
                        }
                        TextButton(onClick = { controller.decline() }) { Text(tr("Decline")) }
                    }
                } else {
                    // Legacy transfers retain the user's existing transfer-switch behavior.
                    LaunchedEffect(snapshot.phase, snapshot.name, snapshot.size) {
                        if (features.files) { storageNotice = null; controller.accept() } else controller.decline()
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (!features.files) {
                            Button(onClick = { storageNotice = null; controller.accept() }) { Text(tr("Receive once")) }
                        }
                        TextButton(onClick = { controller.decline() }) { Text(tr("Decline")) }
                    }
                }
            }
            AttachmentTransferEngine.Phase.OFFER_SENT, AttachmentTransferEngine.Phase.SENDING,
            AttachmentTransferEngine.Phase.RECEIVING -> {
                Text(tr("File transfer: {0} / {1} bytes", snapshot.transferred, snapshot.size), fontSize = 12.sp)
                TextButton(onClick = { controller.cancel() }) { Text(tr("Cancel")) }
            }
            AttachmentTransferEngine.Phase.PAUSED -> {
                Text(tr("Waiting for the other phone"), fontSize = 12.sp)
                TextButton(onClick = { controller.cancel() }) { Text(tr("Cancel")) }
            }
            AttachmentTransferEngine.Phase.COMPLETE -> {
                // A completed transfer no longer waits for "Done": the owner reported that one
                // message had to be acknowledged before the next could be sent. The panel
                // retires it by itself, so this branch is only drawn when there is something
                // left to say or do — so the tap-to-open row survives on its own.
                if (!snapshot.voice) {
                    Text(tr(if (controller.canSave()) "File received." else "File sent."), fontSize = 12.sp)
                    // Tapping the name opens it in whatever this phone already uses — the
                    // gallery for a picture, the video player for a video, a reader for a PDF.
                    // The owner asked for exactly that: "if clicked open default image viewer,
                    // video for video player other files to".
                    if (controller.canSave() && controller.openableFile() != null) {
                        TextButton(onClick = { onOpen() }) {
                            Text(tr("Tap to open in this phone's own viewer"))
                        }
                    }
                    if (controller.canSave() && controller.lastDownload == null) {
                        Text(tr("Saving creates a copy outside this app; it will remain after the chat ends."), fontSize = 11.sp)
                        TextButton(onClick = {
                            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else { storageNotice = null; onSave(name) }
                        }) { Text(tr("Save file")) }
                    }
                    // The same two actions WhatsApp offers on a file: open it, or send it on.
                    if (controller.openableFile() != null) {
                        TextButton(onClick = onOpen) { Text(tr("Open")) }
                        TextButton(onClick = { onShare(); controller.done() }) { Text(tr("Share")) }
                    }
                    TextButton(onClick = { controller.done() }) { Text(tr("Done")) }
                }
            }
            AttachmentTransferEngine.Phase.DECLINED, AttachmentTransferEngine.Phase.CANCELLED,
            AttachmentTransferEngine.Phase.FAILED -> {
                Text(tr(when (snapshot.phase) {
                    AttachmentTransferEngine.Phase.DECLINED -> "File request declined."
                    AttachmentTransferEngine.Phase.CANCELLED -> "File transfer cancelled."
                    else -> "File transfer failed or timed out."
                }), fontSize = 12.sp)
                TextButton(onClick = { controller.done() }) { Text(tr("Done")) }
            }
        }
        storageNotice?.let { Text(tr(it), fontSize = 11.sp) }
        issue?.let { Text(tr(it), fontSize = 11.sp) }
    }
}
