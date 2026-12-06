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
/**
 * How long the release waits for the recorder to finish writing, and how often it looks.
 *
 * Ten tries at 120 ms is 1.2 seconds: long enough for a file to be closed on a busy phone, short
 * enough that a release which genuinely recorded nothing does not sit there looking stuck.
 */
/** What the panel says while the app is frozen. Short, because it replaces the recording row. */
private const val FROZEN_NOTE = "Freeze is on"

private const val READY_ATTEMPTS = 10
private const val READY_POLL_MILLIS = 120L

@Composable
internal fun VoiceNotePanel(session: LanChatSession, controller: AttachmentUiController) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handler = remember { Handler(Looper.getMainLooper()) }
    val lease = remember(controller) { session.audioUseGate.newLease() }
    val phase = remember(controller) { mutableStateOf(VoiceNoteCapture.Phase.IDLE) }
    var notice by remember(controller) { mutableStateOf<String?>(null) }
    // One send per hold. Without it a fast double release queued the same draft twice.
    var sending by remember(controller) { mutableStateOf(false) }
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
        val now = SystemClock.elapsedRealtime()
        // Measured before stopping, because stopping discards the start time.
        val tooShort = startedAt > 0 && now - startedAt < VoiceNoteCapture.MIN_DURATION_MS
        val ok = capture.stop(now)
        if (!capture.cleanupFailed) lease.release(); phase.value = capture.phase
        if (!ok) notice = when {
            capture.cleanupFailed -> "Could not remove a temporary voice message."
            // "It did nothing" and "it failed" are different things, and the owner reported the
            // first as a fault. A very quick press is a press, not a broken recorder.
            tooShort -> "Hold to record, then release to send"
            else -> "Recording stopped or failed."
        }
    }
    fun permitted() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        // Never begin capture from a delayed permission result. The user taps again while resumed.
        notice = if (granted) "Microphone allowed. Tap Record again to start." else "Microphone permission is required for voice messages."
    }
    /** Starts capture. Returns true only if recording is genuinely running now. */
    fun record(): Boolean {
        // Freeze outranks every other precondition: while it is on, the microphone is not touched.
        if (AppSwitches.blocked(AppSwitches.frozen(context), AppSwitches.Action.RECORD_VOICE)) {
            notice = FROZEN_NOTE
            return false
        }
        // Every silent `return false` here used to look identical to the owner: the button simply
        // did nothing, so "voice is not working" was impossible to act on. Each refusal now says
        // which one it is, in one short line.
        if (!session.features.choices.value.files) { notice = "⚠︎ transfers are off"; return false }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) { notice = "⚠︎ app in background"; return false }
        if (session.sessionStatus.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED) { notice = "⚠︎ chat not verified"; return false }
        if (session.attachments.value !== controller) { notice = "⚠︎ chat changed"; return false }
        if (transfer.phase != AttachmentTransferEngine.Phase.IDLE || preparing) { notice = "⚠︎ another transfer is running"; return false }
        if (!VoiceNoteCache.ensureCleared(context)) { notice = "⚠︎ temp"; return false }
        if (!permitted()) { permission.launch(Manifest.permission.RECORD_AUDIO); notice = "⚠︎ allow microphone, then press again"; return false }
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
        // Never send twice for the same hold: a double release is common with a physical button.
        if (sending) return
        val draft = capture.draft() ?: run { notice = "⚠︎ nothing recorded"; return }
        if (!features.files || preparing || transfer.phase != AttachmentTransferEngine.Phase.IDLE) {
            notice = "⚠︎ send failed"
            return
        }
        sending = true
        val queued = controller.sendVoice(draft) { offered -> handler.post {
            sending = false
            // The callback runs after the capture may have been cleared, so it must not compare
            // draft objects: a successful send used to be ignored for exactly that reason.
            if (offered) { cancel(); notice = null }
            // The note is still recorded; one more hold retries rather than losing the words.
            else notice = "⚠︎ send failed"
        } }
        if (!queued) {
            sending = false
            notice = "⚠︎ send failed"
        }
    }

    /**
     * Stop, then send. Used by the release half of the hold-to-record gesture.
     *
     * The owner reported that a note sometimes sends and then disappears on both phones, and that
     * the gesture sometimes does nothing at all. Two causes, both here:
     *
     *  - The old version only sent when the phase was already READY. The recorder finalises its
     *    file on its own thread, so a quick press-and-release could release while the phase was
     *    still RECORDING, and the recording was then simply dropped. It now retries until the
     *    recorder is ready or the attempt stops being sensible.
     *  - The send callback compared the draft object to the one held when sending. Once the capture
     *    cleared, that comparison was false, so a *successful* send left the panel showing the
     *    ready state and the note was never acknowledged. The callback now always finishes the
     *    gesture: a sent note is cleared, a failed one stays and says so.
     */
    fun stopAndSend() {
        stop()
        // The waiting lives in an object so it can call itself. A local `fun` cannot be declared
        // before it is used inside a composable body, which is why the first version of this
        // retry did not compile.
        val waiter = object {
            fun awaitReadyAndSend(attemptsLeft: Int) {
                when (capture.phase) {
                    VoiceNoteCapture.Phase.READY -> sendReady()
                    VoiceNoteCapture.Phase.RECORDING -> {
                        // The file is still being written. Give it a moment rather than losing it.
                        if (attemptsLeft <= 0) {
                            notice = "⚠︎ not saved"
                            cancel()
                            return
                        }
                        handler.postDelayed({ awaitReadyAndSend(attemptsLeft - 1) }, READY_POLL_MILLIS)
                    }
                    // IDLE: stop() has already set a notice, and there is nothing to send.
                    else -> Unit
                }
            }
        }
        waiter.awaitReadyAndSend(READY_ATTEMPTS)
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
