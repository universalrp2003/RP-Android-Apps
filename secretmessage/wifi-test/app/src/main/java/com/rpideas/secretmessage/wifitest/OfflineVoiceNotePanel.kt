package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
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
import com.rpideas.secretmessage.preview.ui.Accent
import com.rpideas.secretmessage.preview.ui.Ink
import com.rpideas.secretmessage.preview.ui.Muted
import com.rpideas.secretmessage.preview.ui.Night
import com.rpideas.secretmessage.preview.ui.PanelRaised
import com.rpideas.secretmessage.preview.ui.Warm
import kotlinx.coroutines.delay

/** Foreground-only microphone, with the finished draft owned independently of a live connection. */
@Composable
internal fun OfflineVoiceNotePanel(session: LanChatSession, peerPin: String) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val owner = remember(session, peerPin) { session.offlineVoiceDrafts.forPeer(peerPin) }
    val state by owner.state.collectAsState()
    val features by session.features.choices.collectAsState()
    var notice by remember(peerPin) { mutableStateOf<String?>(null) }
    var tick by remember(peerPin) { mutableStateOf(0L) }
    var drag by remember(peerPin) { mutableStateOf(Offset.Zero) }
    fun permitted() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notice = if (granted) "Microphone allowed. Tap Record again to start." else "Microphone permission is required for voice messages."
    }
    fun record(): Boolean {
        if (AppSwitches.blocked(AppSwitches.frozen(context), AppSwitches.Action.RECORD_VOICE)) { notice = "Freeze is on"; return false }
        if (!session.features.choices.value.files) { notice = "⚠︎ transfers are off"; return false }
        if (!session.isSelectedAttachmentPin(peerPin)) { notice = "⚠︎ chat changed"; return false }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) { notice = "⚠︎ app in background"; return false }
        if (!VoiceNoteCache.ensureCleared(context)) { notice = "⚠︎ temp"; return false }
        if (!permitted()) { permission.launch(Manifest.permission.RECORD_AUDIO); notice = "⚠︎ allow microphone, then press again"; return false }
        val started = owner.start(SystemClock.elapsedRealtime(), true, true, session.isSelectedAttachmentPin(peerPin))
        notice = if (started) null else "⚠︎ call busy"
        return started
    }
    fun sendReady() {
        if (AppSwitches.blocked(AppSwitches.frozen(context), AppSwitches.Action.SEND_MESSAGE)) { notice = "Freeze is on"; return }
        if (!session.features.choices.value.files || !session.isSelectedAttachmentPin(peerPin)) { notice = "⚠︎ chat changed"; return }
        if (!owner.send()) notice = "Could not save the voice message. Tap Send to retry."
        else notice = null
    }
    fun stopAndSend() {
        if (owner.finish(SystemClock.elapsedRealtime())) sendReady()
    }
    DisposableEffect(lifecycle, owner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) owner.interruptRecording() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); owner.interruptRecording() }
    }
    LaunchedEffect(features.files) { if (!features.files) owner.interruptRecording() }
    LaunchedEffect(state.phase, state.startedAt) {
        if (state.phase != VoiceNoteCapture.Phase.RECORDING) return@LaunchedEffect
        while (owner.state.value.phase == VoiceNoteCapture.Phase.RECORDING) {
            delay(250)
            tick = SystemClock.elapsedRealtime() - state.startedAt
            if (VoiceHold.reachedLimit(tick)) { stopAndSend(); break }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val recording = state.phase == VoiceNoteCapture.Phase.RECORDING
        val ready = state.phase == VoiceNoteCapture.Phase.READY
        val enabled = features.files && !state.sending
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape).background(if (recording) Warm else PanelRaised)
                .pointerInput(enabled) {
                    if (!enabled) return@pointerInput
                    awaitPointerEventScope {
                        while (true) {
                            val press = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
                            when (owner.state.value.phase) {
                                VoiceNoteCapture.Phase.RECORDING -> { press.consume(); stopAndSend(); return@awaitPointerEventScope }
                                VoiceNoteCapture.Phase.READY -> { press.consume(); sendReady(); return@awaitPointerEventScope }
                                else -> Unit
                            }
                            if (!record()) return@awaitPointerEventScope
                            drag = Offset.Zero
                            val centre = Offset(size.width / 2f, size.height / 2f)
                            var outcome = VoiceHold.Outcome.KEEP_RECORDING
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == press.id } ?: event.changes.firstOrNull() ?: break
                                drag = change.position - centre
                                if (!change.pressed) {
                                    outcome = VoiceHold.release(SystemClock.elapsedRealtime() - owner.state.value.startedAt,
                                        drag.x, drag.y, locked = false)
                                    break
                                }
                            }
                            when (outcome) {
                                VoiceHold.Outcome.SEND -> stopAndSend()
                                VoiceHold.Outcome.DISCARD -> owner.cancel()
                                VoiceHold.Outcome.LOCKED, VoiceHold.Outcome.KEEP_RECORDING -> Unit
                            }
                            return@awaitPointerEventScope
                        }
                    }
                }.semantics { contentDescription = if (recording) "Stop and send" else "Hold to record" },
            contentAlignment = Alignment.Center,
        ) { Text(tr(if (recording) "■" else if (ready) "▸" else "🎤"), color = if (recording) Night else Ink, fontSize = 20.sp) }
        if (recording) {
            Text(VoiceLabels.clock(tick), color = Ink, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp))
            if (drag.x <= -VoiceHold.CANCEL_DISTANCE_PX) Text(tr(VoiceLabels.CANCELLED), color = Warm, fontSize = 12.sp)
            if (drag.y <= -VoiceHold.LOCK_DISTANCE_PX) Text(tr(VoiceLabels.LOCKED), color = Accent, fontSize = 12.sp)
        }
        if (ready && !state.sending) {
            TextButton(onClick = { sendReady() }) { Text(tr(VoiceLabels.READY), color = Accent, fontSize = 16.sp) }
            TextButton(onClick = { owner.cancel() }) { Text(tr("✕"), color = Muted, fontSize = 16.sp) }
        }
        (notice ?: state.notice)?.let { Text(tr(it), color = Warm, fontSize = 11.sp, modifier = Modifier.padding(start = 8.dp)) }
    }
}
