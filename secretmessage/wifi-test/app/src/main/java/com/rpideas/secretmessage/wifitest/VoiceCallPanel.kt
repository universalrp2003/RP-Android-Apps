package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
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
import kotlinx.coroutines.flow.MutableStateFlow

private enum class Request { START, ACCEPT }
private data class PendingPermission(val owner: VoiceCallHolder, val action: Request, val allowed: Boolean? = null)

/** Verified direct call; an active microphone foreground service can outlive this screen. */
@Composable
internal fun VoiceCallPanel(session: LanChatSession, autoStart: Boolean = false, onAutoStartConsumed: () -> Unit = {}) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handle = session.voiceSignals.handle()
    val emptyState = remember { MutableStateFlow(VoiceCallCoordinator.State()) }
    val emptyNotice = remember { MutableStateFlow<String?>(null) }
    val emptyFlag = remember { MutableStateFlow(false) }
    var holder by remember(handle) { mutableStateOf<VoiceCallHolder?>(null) }
    val state by (holder?.state ?: emptyState).collectAsState()
    val backgroundNotice by (holder?.notice ?: emptyNotice).collectAsState()
    val starting by (holder?.pending ?: emptyFlag).collectAsState()
    val speakerRequested by (holder?.speaker ?: emptyFlag).collectAsState()
    var pending by remember(handle) { mutableStateOf<PendingPermission?>(null) }
    var notice by remember(handle) { mutableStateOf<String?>(null) }
    var showCallDetails by remember(handle) { mutableStateOf(false) }
    var showCall by remember(handle) { mutableStateOf(false) }
    fun permission() = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun completePermission() {
        val request = pending ?: return
        if (request.allowed == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        pending = null
        val current = holder
        if (request.owner !== current || current == null || !current.isResumed()) return
        if (request.allowed != true || !permission()) { notice = tr("Microphone permission is required for voice calls."); return }
        current.setNotice(null)
        val action = if (request.action == Request.START) VoiceCallAction.START else VoiceCallAction.ACCEPT
        val ok = VoiceCallBackgroundService.request(context.applicationContext, current, action)
        if (!ok) notice = tr("The call could not start. Try again.") else notice = null
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pending = pending?.copy(allowed = granted)
        completePermission()
    }
    fun request(action: Request) {
        val current = holder ?: return
        if (!current.isResumed() || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || pending != null || starting) return
        pending = PendingPermission(current, action, if (permission()) true else null)
        if (permission()) completePermission() else permissionRequest.launch(Manifest.permission.RECORD_AUDIO)
    }
    DisposableEffect(lifecycle, handle) {
        fun attach() {
            if (holder != null || handle == null) return
            holder = VoiceCallHolders.obtain(context.applicationContext, session, handle)?.also { it.setVisible(true) }
        }
        fun stop() {
            pending = null
            holder?.let { it.setResumed(false); it.setVisible(false) }
            holder = null
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> attach()
                Lifecycle.Event.ON_RESUME -> { holder?.setResumed(true); completePermission() }
                Lifecycle.Event.ON_PAUSE -> holder?.setResumed(false)
                Lifecycle.Event.ON_STOP -> stop()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) attach()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) holder?.setResumed(true)
        onDispose { lifecycle.removeObserver(observer); stop() }
    }
    LaunchedEffect(autoStart, holder) {
        if (autoStart && holder?.isResumed() == true && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
            onAutoStartConsumed()
            showCall = true
            request(Request.START)
        }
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
        Text(tr("An ongoing call may use the microphone in the background. Use the call notification to end it."), fontSize = 11.sp)
        Text(when {
            notice != null -> notice!!
            backgroundNotice != null -> tr(backgroundNotice!!)
            state.error == "Connection timed out" || state.error == "Voice connection failed" ->
                tr("Voice could not connect. Some mobile networks block direct calls. Try Wi-Fi; messages can still work.")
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
        if (starting) {
            Text(tr("Starting call service…"), fontSize = 11.sp)
            TextButton(onClick = { holder?.let { VoiceCallBackgroundService.cancelPending(it) } }) { Text(tr("Cancel")) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                state.handshake.phase == VoiceHandshake.Phase.RINGING_IN -> {
                    Button(onClick = { request(Request.ACCEPT) }) { Text(tr("Answer")) }
                    TextButton(onClick = { holder?.decline() }) { Text(tr("Decline")) }
                }
                state.handshake.phase == VoiceHandshake.Phase.IDLE || state.handshake.phase == VoiceHandshake.Phase.ENDED ->
                    Button(onClick = { request(Request.START) }, enabled = holder != null && pending == null && !starting) { Text(tr("Voice call")) }
                else -> {
                    TextButton(onClick = { holder?.hangup() }) { Text(tr("End voice")) }
                    if (state.connected) TextButton(onClick = { holder?.mute(!state.muted) }) {
                        Text(tr(if (state.muted) "Unmute" else "Mute"))
                    }
                }
            }
        }
        if (state.connected) {
            TextButton(onClick = {
                val next = !speakerRequested
                if (holder?.setSpeaker(next) == true) {
                    notice = null
                } else notice = tr("Loudspeaker is unavailable on this phone.")
            }) { Text(tr(if (speakerRequested) "Loudspeaker requested · tap for automatic audio" else "Use loudspeaker")) }
        }
        } },
        confirmButton = { TextButton(onClick = { showCall = false }) { Text(tr("Close")) } },
    )
}
