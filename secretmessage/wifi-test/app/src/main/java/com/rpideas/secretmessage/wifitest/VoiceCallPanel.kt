package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

private enum class Request { START, ACCEPT }
private data class PendingPermission(val owner: VoiceCallCoordinator, val action: Request, val allowed: Boolean? = null)

/** Foreground-only direct-call candidate. No TURN or paid voice relay is configured. */
@Composable
internal fun VoiceCallPanel(session: LanChatSession, autoStart: Boolean = false, onAutoStartConsumed: () -> Unit = {}) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handle = session.voiceSignals.handle()
    val screenActive = remember(handle) { AtomicBoolean(false) }
    val updates = remember(handle) { MutableStateFlow(VoiceCallCoordinator.State()) }
    val state by updates.collectAsState()
    var controller by remember(handle) { mutableStateOf<VoiceCallCoordinator?>(null) }
    var pending by remember(handle) { mutableStateOf<PendingPermission?>(null) }
    var notice by remember(handle) { mutableStateOf<String?>(null) }
    var showCallDetails by remember(handle) { mutableStateOf(false) }
    var showCall by remember(handle) { mutableStateOf(false) }
    val speakerRoute = remember(handle) { VoiceSpeakerRoute(AndroidVoiceSpeakerRoute(context)) }
    var speakerRequested by remember(handle) { mutableStateOf(false) }
    fun permission() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun completePermission() {
        val request = pending ?: return
        if (request.allowed == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        pending = null
        if (request.owner !== controller || !screenActive.get()) return
        if (request.allowed != true || !permission()) { notice = tr("Microphone permission is required for voice calls."); return }
        val ok = when (request.action) {
            Request.START -> {
                val bytes = ByteArray(16); SecureRandom().nextBytes(bytes)
                request.owner.start(bytes.joinToString("") { "%02x".format(it.toInt() and 255) })
            }
            Request.ACCEPT -> request.owner.accept()
        }
        if (!ok) notice = tr("The call could not start. Try again.") else notice = null
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending = pending?.copy(allowed = granted)
        completePermission()
    }
    fun request(action: Request) {
        val current = controller ?: return
        if (!screenActive.get() || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || pending != null) return
        pending = PendingPermission(current, action, if (permission()) true else null)
        if (permission()) completePermission() else permissionRequest.launch(Manifest.permission.RECORD_AUDIO)
    }
    DisposableEffect(lifecycle, handle) {
        var ringback: VoiceRingback? = null
        var incoming: VoiceIncomingAlert? = null
        fun attach() {
            if (controller != null || handle == null) return
            screenActive.set(true)
            val sound = VoiceRingback(AndroidRingbackTone())
            val incomingAlert = VoiceIncomingAlert(AndroidIncomingVoiceAlert(context.applicationContext))
            ringback = sound
            incoming = incomingAlert
            // Only free STUN for discovering direct paths; never supply a TURN relay.
            val ice = DirectVoiceIce.servers()
            val c = VoiceCallCoordinator(session.voiceSignals, handle, SystemClock::elapsedRealtime,
                { screenActive.get() && permission() }, WebRtcVoiceMediaFactory(context.applicationContext, ice), {
                    sound.update(it)
                    incomingAlert.update(it)
                    updates.value = it
                }, audio = session.audioUseGate.newLease())
            if (c.attach()) controller = c else {
                screenActive.set(false)
                sound.close()
                incomingAlert.close()
                ringback = null
                incoming = null
            }
        }
        fun stop() {
            screenActive.set(false)
            pending = null
            speakerRoute.close()
            speakerRequested = false
            ringback?.close()
            incoming?.close()
            ringback = null
            incoming = null
            controller?.let { it.hangup(); it.shutdown() }
            controller = null
            updates.value = VoiceCallCoordinator.State()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> attach()
                Lifecycle.Event.ON_RESUME -> completePermission()
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) attach()
        onDispose { lifecycle.removeObserver(observer); stop() }
    }
    LaunchedEffect(autoStart, controller) {
        if (autoStart && controller != null && screenActive.get() && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            // The recent Calls-tab tap authorizes a single attempt only after peer verification.
            onAutoStartConsumed()
            showCall = true
            request(Request.START)
        }
    }
    LaunchedEffect(controller) {
        val c = controller ?: return@LaunchedEffect
        while (true) { delay(1000); c.tick() }
    }
    LaunchedEffect(state.connected) {
        if (!state.connected) { speakerRoute.close(); speakerRequested = false }
    }
    LaunchedEffect(state.handshake.phase) {
        if (state.handshake.phase == VoiceHandshake.Phase.RINGING_IN) showCall = true
    }
    IconButton(onClick = { showCall = true }) {
        Icon(Icons.Outlined.Call, contentDescription = tr("Voice call"),
            tint = com.rpideas.secretmessage.preview.ui.Accent)
    }
    if (showCallDetails) {
        AlertDialog(
            onDismissRequest = { showCallDetails = false },
            title = { Text(tr("Direct call details")) },
            text = { Text(tr("Direct calls: free Cloudflare STUN sees IP addresses; your peer may see them too. Some networks cannot connect. Audio may use the speaker.")) },
            confirmButton = { TextButton(onClick = { showCallDetails = false }) { Text(tr("Close")) } },
        )
    }
    if (showCall) AlertDialog(
        onDismissRequest = { showCall = false },
        title = { Text(tr("Voice call")) },
        text = { Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text(tr("Direct call · Some networks may not connect"), modifier = Modifier.weight(1f), fontSize = 11.sp)
            TextButton(onClick = { showCallDetails = true }) { Text(tr("Details"), fontSize = 11.sp) }
        }
        Text(when {
            notice != null -> notice!!
            state.error != null -> tr("Voice connection failed.")
            state.connected && state.muted -> tr("Voice connected — muted")
            state.connected -> tr("Voice connected")
            state.connecting -> tr("Connecting voice…")
            state.handshake.phase == VoiceHandshake.Phase.RINGING_IN -> tr("Incoming voice call")
            state.handshake.phase == VoiceHandshake.Phase.RINGING_OUT -> tr("Calling…")
            state.handshake.phase == VoiceHandshake.Phase.PROBING -> tr("Checking voice support…")
            state.handshake.failure == VoiceHandshake.Failure.UNSUPPORTED_OR_TIMEOUT -> tr("No answer or voice is unavailable on the other phone.")
            state.handshake.failure == VoiceHandshake.Failure.DECLINED -> tr("Voice call declined")
            state.handshake.phase == VoiceHandshake.Phase.ENDED -> tr("Voice call ended")
            else -> tr("Voice ready in this chat")
        }, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                state.handshake.phase == VoiceHandshake.Phase.RINGING_IN -> {
                    Button(onClick = { request(Request.ACCEPT) }) { Text(tr("Answer")) }
                    TextButton(onClick = { controller?.decline() }) { Text(tr("Decline")) }
                }
                state.handshake.phase == VoiceHandshake.Phase.IDLE || state.handshake.phase == VoiceHandshake.Phase.ENDED ->
                    Button(onClick = { request(Request.START) }, enabled = controller != null && pending == null) { Text(tr("Voice call")) }
                else -> {
                    TextButton(onClick = { controller?.hangup() }) { Text(tr("End voice")) }
                    if (state.connected) TextButton(onClick = { controller?.mute(!state.muted) }) {
                        Text(tr(if (state.muted) "Unmute" else "Mute"))
                    }
                }
            }
        }
        if (state.connected) {
            TextButton(onClick = {
                val next = !speakerRequested
                if (speakerRoute.setSpeaker(next)) {
                    speakerRequested = next
                    notice = null
                } else notice = tr("Loudspeaker is unavailable on this phone.")
            }) { Text(tr(if (speakerRequested) "Loudspeaker requested · tap for automatic audio" else "Use loudspeaker")) }
        }
        } },
        confirmButton = { TextButton(onClick = { showCall = false }) { Text(tr("Close")) } },
    )
}
