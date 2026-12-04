package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import kotlinx.coroutines.delay

/** Foreground recording only; nothing is sent until the user taps Send and the peer accepts. */
@Composable
internal fun VoiceNotePanel(session: LanChatSession, controller: AttachmentUiController) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handler = remember { Handler(Looper.getMainLooper()) }
    val lease = remember(controller) { session.audioUseGate.newLease() }
    val phase = remember(controller) { mutableStateOf(VoiceNoteCapture.Phase.IDLE) }
    var notice by remember(controller) { mutableStateOf<String?>(null) }
    var startedAt by remember(controller) { mutableStateOf(0L) }
    val preparing by controller.worker.preparing.collectAsState()
    val transfer by controller.worker.state.collectAsState()
    val features by session.features.choices.collectAsState()
    val verifiedStatus by session.sessionStatus.collectAsState()
    val capture = remember(controller) {
        lateinit var owner: VoiceNoteCapture
        owner = VoiceNoteCapture { id ->
            AndroidVoiceNoteRecorder(context.applicationContext) {
                handler.post {
                    owner.failed(id)
                    if (owner.phase != VoiceNoteCapture.Phase.RECORDING && !owner.cleanupFailed) lease.release()
                    phase.value = owner.phase
                    if (owner.cleanupFailed) notice = "Could not remove a temporary voice message."
                    else if (owner.phase == VoiceNoteCapture.Phase.IDLE) notice = "Recording stopped or failed."
                }
            }
        }
        owner
    }
    fun cancel() {
        capture.cancel(); if (!capture.cleanupFailed) lease.release(); phase.value = capture.phase
        if (capture.cleanupFailed) notice = "Could not remove a temporary voice message."
    }
    fun stop() {
        val ok = capture.stop(SystemClock.elapsedRealtime())
        if (!capture.cleanupFailed) lease.release(); phase.value = capture.phase
        if (!ok) notice = if (capture.cleanupFailed) "Could not remove a temporary voice message." else "Recording stopped or failed."
    }
    fun permitted() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Never begin capture from a delayed permission result. The user taps again while resumed.
        notice = if (granted) "Microphone allowed. Tap Record again to start." else "Microphone permission is required for voice messages."
    }
    fun record() {
        if (!session.features.choices.value.files || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            session.sessionStatus.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || session.attachments.value !== controller ||
            transfer.phase != AttachmentTransferEngine.Phase.IDLE || preparing) return
        if (!VoiceNoteCache.ensureCleared(context)) { notice = "Could not remove a temporary voice message."; return }
        if (!permitted()) { permission.launch(Manifest.permission.RECORD_AUDIO); return }
        if (!lease.acquire()) { notice = "End the call or stop playback before recording."; return }
        startedAt = SystemClock.elapsedRealtime()
        val id = capture.start(startedAt, foreground = true, permission = permitted(), verifiedChat = true, callActive = false)
        if (id == null) {
            if (!capture.cleanupFailed) lease.release()
            notice = if (capture.cleanupFailed) "Could not remove a temporary voice message." else "Could not start recording."
        }
        else notice = null
        phase.value = capture.phase
    }
    DisposableEffect(lifecycle, capture) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) cancel() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer); capture.close()
            if (!capture.cleanupFailed) lease.release()
        }
    }
    LaunchedEffect(features.files) { if (!features.files) cancel() }
    LaunchedEffect(verifiedStatus) {
        if (verifiedStatus != MlsSessionStatus.CONNECTED_MLS_VERIFIED) cancel()
    }
    LaunchedEffect(phase.value, startedAt) {
        if (phase.value != VoiceNoteCapture.Phase.RECORDING) return@LaunchedEffect
        while (capture.phase == VoiceNoteCapture.Phase.RECORDING) {
            delay(250)
            // Stop before the platform hard limit; its limit callback discards incomplete output.
            if (SystemClock.elapsedRealtime() - startedAt >= 58_000L) { stop(); break }
        }
    }
    Column {
        when (phase.value) {
            VoiceNoteCapture.Phase.IDLE -> TextButton(onClick = { record() }, enabled =
                features.files && transfer.phase == AttachmentTransferEngine.Phase.IDLE && !preparing && !capture.cleanupFailed) {
                Text(tr("Record voice message"))
            }
            VoiceNoteCapture.Phase.RECORDING -> {
                Text(tr("Recording · up to 60 seconds"), fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(onClick = { stop() }) { Text(tr("Stop recording")) }
                    TextButton(onClick = { cancel() }) { Text(tr("Discard")) }
                }
            }
            VoiceNoteCapture.Phase.READY -> {
                Text(tr("Voice message ready. Both phones must stay online."), fontSize = 11.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Button(enabled = features.files && !preparing && transfer.phase == AttachmentTransferEngine.Phase.IDLE, onClick = {
                        val draft = capture.draft() ?: return@Button
                        val queued = controller.sendVoice(draft) { offered -> handler.post {
                            if (capture.draft() == draft) {
                                if (offered) { cancel(); notice = null }
                                else notice = "Could not send the voice message. Try again."
                            }
                        } }
                        if (!queued) notice = "Could not send the voice message. Try again."
                    }) { Text(tr("Send voice message")) }
                    TextButton(enabled = !preparing, onClick = { cancel() }) { Text(tr("Discard")) }
                }
            }
        }
        notice?.let { Text(tr(it), fontSize = 11.sp) }
    }
}
