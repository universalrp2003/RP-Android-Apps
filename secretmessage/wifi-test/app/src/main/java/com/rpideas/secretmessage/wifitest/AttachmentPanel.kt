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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.core.content.ContextCompat
import androidx.compose.ui.unit.sp

/** One transfer at a time; voice notes use the same consent and verified-session channel. */
@Composable
internal fun AttachmentPanel(session: LanChatSession, controller: AttachmentUiController, onChoose: () -> Unit, onSave: (String) -> Unit) {
    val snapshot by controller.worker.state.collectAsState()
    val issue by controller.worker.issue.collectAsState()
    val preparing by controller.worker.preparing.collectAsState()
    val features by session.features.choices.collectAsState()
    val context = LocalContext.current
    var storageNotice by remember(controller) { mutableStateOf<String?>(null) }
    val storagePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // A delayed permission result must never accept an offer on the user's behalf.
        storageNotice = if (granted) "Storage allowed. Tap Receive again." else "Storage permission is needed to save to Downloads on this Android version."
    }
    var expanded by remember(controller) { mutableStateOf(false) }
    LaunchedEffect(snapshot.phase) {
        if (snapshot.phase == AttachmentTransferEngine.Phase.OFFER_RECEIVED) expanded = true
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        IconButton(onClick = { expanded = !expanded }) {
            Icon(if (expanded) Icons.Default.Close else Icons.Default.Add,
                contentDescription = tr(if (expanded) "Hide files" else "Files"),
                tint = com.rpideas.secretmessage.preview.ui.Accent)
        }
        if (expanded) {
            val name = AttachmentUiController.safeName(snapshot.name)
            when (snapshot.phase) {
                AttachmentTransferEngine.Phase.IDLE -> Button(onClick = onChoose, enabled = !preparing && features.files) {
                    Text(tr(if (preparing) "Preparing file…" else "Choose file"))
                }
                AttachmentTransferEngine.Phase.OFFER_RECEIVED -> {
                    Text(if (snapshot.voice) tr("Incoming voice message") else tr("Incoming file: {0}", name), fontSize = 12.sp)
                    Text(tr("Receive only if you trust the sender and file."), fontSize = 11.sp)
                    if (!snapshot.voice) {
                        Text(tr("Accepted files are saved to Downloads and remain after the chat. Other apps may access them."), fontSize = 11.sp)
                        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) Text(tr("Android 8–9 require shared-storage permission."), fontSize = 11.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(enabled = features.files, onClick = {
                            if (!snapshot.voice && Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                                storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            } else { storageNotice = null; controller.accept() }
                        }) { Text(tr("Receive")) }
                        TextButton(onClick = { controller.decline() }) { Text(tr("Decline")) }
                    }
                }
                AttachmentTransferEngine.Phase.OFFER_SENT, AttachmentTransferEngine.Phase.SENDING,
                AttachmentTransferEngine.Phase.RECEIVING -> {
                    Text(tr("File transfer: {0} / {1} bytes", snapshot.transferred, snapshot.size), fontSize = 12.sp)
                    TextButton(onClick = { controller.cancel() }) { Text(tr("Cancel")) }
                }
                AttachmentTransferEngine.Phase.COMPLETE -> {
                    if (!snapshot.voice) {
                        Text(tr(if (controller.canSave()) "File received." else "File sent."), fontSize = 12.sp)
                        if (controller.canSave() && controller.lastDownload == null) {
                            Text(tr("Saving creates a copy outside this app; it will remain after the chat ends."), fontSize = 11.sp)
                            TextButton(onClick = { onSave(name) }) { Text(tr("Save file")) }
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
            VoiceNotePanel(session, controller)
            storageNotice?.let { Text(tr(it), fontSize = 11.sp) }
            if (issue != null) Text(tr(issue!!), fontSize = 11.sp)
        }
    }
}
