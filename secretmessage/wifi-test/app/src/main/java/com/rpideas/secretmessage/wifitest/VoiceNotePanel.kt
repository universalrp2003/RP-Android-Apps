package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Muted
import com.rpideas.secretmessage.preview.ui.Night
import com.rpideas.secretmessage.preview.ui.PanelRaised
import com.rpideas.secretmessage.preview.ui.Warm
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
    /** Starts capture. Returns true only if recording is genuinely running now. */
    fun record(): Boolean {
        if (!session.features.choices.value.files || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            session.sessionStatus.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || session.attachments.value !== controller ||
            transfer.phase != AttachmentTransferEngine.Phase.IDLE || preparing) return false
        if (!VoiceNoteCache.ensureCleared(context)) { notice = "⚠︎ temp"; return false }
        if (!permitted()) { permission.launch(Manifest.permission.RECORD_AUDIO); return false }
        if (!lease.acquire()) { notice = "⚠︎ call busy"; return false }
        startedAt = SystemClock.elapsedRealtime()
        val id = capture.start(startedAt, foreground = true, permission = permitted(), verifiedChat = true, callActive = false)
        if (id == null) {
            if (!capture.cleanupFailed) lease.release()
            notice = if (capture.cleanupFailed) "⚠︎ temp" else "⚠︎ mic"
        } else notice = null
        phase.value = capture.phase
        return id != null
    }
    fun sendReady() {
        val draft = capture.draft() ?: return
        if (!features.files || preparing || transfer.phase != AttachmentTransferEngine.Phase.IDLE) return
        val queued = controller.sendVoice(draft) { offered -> handler.post {
            if (capture.draft() == draft) {
                if (offered) { cancel(); notice = null }
                // The note is still recorded; one more hold retries rather than losing the words.
                else notice = "⚠︎ send failed"
            }
        } }
        if (!queued) notice = "⚠︎ send failed"
    }

    /** Stop, then send at once: releasing the microphone is the whole of the send gesture. */
    fun stopAndSend() {
        stop()
        if (capture.phase == VoiceNoteCapture.Phase.READY) sendReady()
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
    // The clock has to tick on its own: nothing else recomposes while a finger is held down.
    // Declared before the effect that writes it: a Kotlin local must exist before it is used.
    var tick by remember(capture) { mutableStateOf(0L) }
    LaunchedEffect(phase.value, startedAt) {
        if (phase.value != VoiceNoteCapture.Phase.RECORDING) return@LaunchedEffect
        while (capture.phase == VoiceNoteCapture.Phase.RECORDING) {
            delay(250)
            tick = SystemClock.elapsedRealtime() - startedAt
            // Stop before the platform hard limit; its limit callback discards incomplete output.
            // The limit lives in one place now, so the clock and the stop agree.
            if (VoiceHold.reachedLimit(SystemClock.elapsedRealtime() - startedAt)) { stopAndSend(); break }
        }
    }
    // One microphone button. Hold it to speak, let go to send; slide away to cancel; slide up to
    // keep recording without holding. That is the gesture the owner asked for and the one everyone
    // already knows, and it replaces four taps and three lines of instructions.
    var drag by remember(capture) { mutableStateOf(Offset.Zero) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val recording = phase.value == VoiceNoteCapture.Phase.RECORDING
        val ready = phase.value == VoiceNoteCapture.Phase.READY
        val canRecord = features.files && transfer.phase == AttachmentTransferEngine.Phase.IDLE &&
            !preparing && !capture.cleanupFailed
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(if (recording) Warm else PanelRaised)
                // Keyed on `canRecord` only. Keying this on `recording` would restart the gesture
                // the instant recording began, cancelling the very press that started it — the
                // button would flash and stop. The phase is read live inside the gesture instead.
                .pointerInput(canRecord) {
                    if (!canRecord) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val down = awaitPointerEvent()
                            val press = down.changes.firstOrNull { it.pressed } ?: continue
                            // A tap on a locked, hands-free recording finishes and sends it.
                            if (phase.value == VoiceNoteCapture.Phase.RECORDING) {
                                press.consume()
                                stopAndSend()
                                return@awaitPointerEventScope
                            }
                            // A finished note is waiting: this tap sends it rather than re-recording.
                            if (phase.value == VoiceNoteCapture.Phase.READY) {
                                press.consume()
                                sendReady()
                                return@awaitPointerEventScope
                            }
                            if (!record()) return@awaitPointerEventScope
                            drag = Offset.Zero
                            // Read the centre of the button once, before the drag loop.
                            val centre = Offset(size.width / 2f, size.height / 2f)
                            var outcome = VoiceHold.Outcome.KEEP_RECORDING
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == press.id }
                                    ?: event.changes.firstOrNull() ?: break
                                drag = change.position - centre
                                if (!change.pressed) {
                                    outcome = VoiceHold.release(
                                        SystemClock.elapsedRealtime() - startedAt, drag.x, drag.y, locked = false,
                                    )
                                    break
                                }
                            }
                            // SEND and DISCARD act on release. LOCKED keeps recording without a
                            // finger, and KEEP_RECORDING means the release was not a decision at
                            // all, so the recording carries on and the next press sends it.
                            when (outcome) {
                                VoiceHold.Outcome.SEND -> stopAndSend()
                                VoiceHold.Outcome.DISCARD -> cancel()
                                VoiceHold.Outcome.LOCKED, VoiceHold.Outcome.KEEP_RECORDING -> Unit
                            }
                            return@awaitPointerEventScope
                        }
                    }
                }
                .semantics { contentDescription = if (recording) "Stop and send" else "Hold to record" },
            contentAlignment = Alignment.Center,
        ) {
            Text(tr(if (recording) "■" else if (ready) "▸" else "🎤"),
                color = if (recording) Night else Ink, fontSize = 20.sp)
        }
        if (recording) {
            Text(VoiceLabels.clock(tick), color = Ink, fontSize = 12.sp,
                modifier = Modifier.padding(start = 8.dp))
            // Sliding away cancels: say so while the finger is still down.
            if (drag.x <= -VoiceHold.CANCEL_DISTANCE_PX) {
                Text(tr(VoiceLabels.CANCELLED), color = Warm, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
            if (drag.y <= -VoiceHold.LOCK_DISTANCE_PX) {
                Text(tr(VoiceLabels.LOCKED), color = Accent, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            }
        }
        if (ready) {
            TextButton(onClick = { sendReady() }) { Text(tr(VoiceLabels.READY), color = Accent, fontSize = 16.sp) }
            TextButton(onClick = { cancel() }) { Text(tr("✕"), color = Muted, fontSize = 16.sp) }
        }
        notice?.let { Text(tr(it), color = Warm, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp)) }
    }
}
