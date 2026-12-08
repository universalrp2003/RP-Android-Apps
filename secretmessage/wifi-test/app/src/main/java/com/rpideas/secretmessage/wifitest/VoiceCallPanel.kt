package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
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
    val callFeatures by session.features.choices.collectAsState()
    var pending by remember(handle) { mutableStateOf<PendingPermission?>(null) }
    var notice by remember(handle) { mutableStateOf<String?>(null) }
    var showCallDetails by remember(handle) { mutableStateOf(false) }
    var showCall by remember(handle) { mutableStateOf(false) }
    var dismissedIssue by remember(handle) { mutableStateOf<String?>(null) }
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
    IconButton(onClick = {
        showCall = true
        // A tap on the chat's call icon is the explicit start action; opening an active or
        // incoming call never starts a second call or answers it without consent.
        if (state.handshake.phase in setOf(VoiceHandshake.Phase.IDLE, VoiceHandshake.Phase.ENDED)) {
            notice = null
            request(Request.START)
        }
    }, enabled = holder != null && callFeatures.calls) {
        Icon(Icons.Outlined.Call, contentDescription = tr("Voice call"),
            tint = com.rpideas.secretmessage.preview.ui.Accent)
    }
    val issue = if (starting || pending != null) null else notice ?: backgroundNotice?.let { tr(it) } ?: when (state.error) {
        "Connection timed out", "Voice connection failed" -> tr("Voice could not connect. The network or the app may be responsible. Try Wi-Fi.")
        "Network changed. Start a new voice call." -> tr("Network changed. Start a new voice call.")
        null -> null
        else -> tr("Voice connection failed.")
    }
    LaunchedEffect(issue) { if (issue == null) dismissedIssue = null }
    if (showCall) {
        val phase = state.handshake.phase
        val status = when {
            starting -> tr("Starting call service…")
            state.error != null -> tr("Voice connection failed.")
            state.connected && state.muted -> tr("Voice connected — muted")
            state.connected -> tr("Voice connected")
            state.connecting -> tr("Connecting voice…")
            phase == VoiceHandshake.Phase.RINGING_IN -> tr("Incoming voice call")
            phase == VoiceHandshake.Phase.RINGING_OUT -> tr("Calling…")
            phase == VoiceHandshake.Phase.PROBING -> tr("Checking voice support…")
            state.handshake.failure == VoiceHandshake.Failure.UNSUPPORTED_OR_TIMEOUT -> tr("No answer or voice is unavailable on the other phone.")
            state.handshake.failure == VoiceHandshake.Failure.DECLINED -> tr("Voice call declined")
            phase == VoiceHandshake.Phase.ENDED -> tr("Voice call ended")
            else -> tr("Voice ready in this chat")
        }
        Dialog(onDismissRequest = { showCall = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Surface(modifier = Modifier.fillMaxSize(), color = com.rpideas.secretmessage.preview.ui.Night) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        IconButton(onClick = { showCallDetails = true }) {
                            Icon(Icons.Default.Info, contentDescription = tr("Direct call details"), tint = Color.LightGray)
                        }
                        IconButton(onClick = { showCall = false }) {
                            Icon(Icons.Default.Close, contentDescription = tr("Close"), tint = Color.LightGray)
                        }
                    }
                    Box(Modifier.size(76.dp), contentAlignment = Alignment.Center) {
                        if (starting || state.connecting || phase == VoiceHandshake.Phase.PROBING || phase == VoiceHandshake.Phase.RINGING_OUT) {
                            CircularProgressIndicator(Modifier.size(64.dp), color = com.rpideas.secretmessage.preview.ui.Accent,
                                strokeWidth = 3.dp)
                        }
                        Icon(when {
                            state.error != null || phase == VoiceHandshake.Phase.ENDED -> Icons.Default.ErrorOutline
                            state.connected -> Icons.Default.CheckCircle
                            else -> Icons.Outlined.Call
                        }, contentDescription = status, modifier = Modifier.size(32.dp), tint = com.rpideas.secretmessage.preview.ui.Accent)
                    }
                    if (state.connected && state.peerSpeaker == true) {
                        Text(tr("The other phone has requested loudspeaker."), color = Color(0xFFFFCC80))
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically) {
                        when {
                            starting -> CallSymbol(Icons.Default.CallEnd, tr("Cancel"), Color(0xFFD53B40)) {
                                holder?.let { VoiceCallBackgroundService.cancelPending(it); it.hangup() }
                            }
                            phase == VoiceHandshake.Phase.RINGING_IN -> {
                                CallSymbol(Icons.Default.CallEnd, tr("Decline"), Color(0xFFD53B40)) { holder?.decline() }
                                CallSymbol(Icons.Outlined.Call, tr("Answer"), Color(0xFF168F68)) { request(Request.ACCEPT) }
                            }
                            // To redial after an ended call, close the panel and tap the chat's
                            // call icon. Do not show a second call button in the window.
                            phase == VoiceHandshake.Phase.IDLE || phase == VoiceHandshake.Phase.ENDED -> Unit
                            else -> {
                                CallSymbol(if (state.muted) Icons.Default.MicOff else Icons.Default.Mic,
                                    tr(if (state.muted) "Unmute" else "Mute"), if (state.muted) Color(0xFF168F68) else Color(0xFF344149), state.connected) {
                                    holder?.mute(!state.muted)
                                }
                                CallSymbol(Icons.Default.CallEnd, tr("End voice"), Color(0xFFD53B40)) { holder?.hangup() }
                                CallSymbol(Icons.Default.VolumeUp,
                                    tr(if (speakerRequested) "Loudspeaker requested · tap for automatic audio" else "Use loudspeaker"),
                                    if (speakerRequested) Color(0xFF168F68) else Color(0xFF344149), state.connected) {
                                    val next = !speakerRequested
                                    if (holder?.setSpeaker(next) == true) notice = null
                                    else notice = tr("Loudspeaker is unavailable on this phone.")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (showCallDetails) {
        AlertDialog(
            onDismissRequest = { showCallDetails = false },
            title = { Text(tr("Direct call details")) },
            text = {
                val summary = state.setup
                val transportDetail = when (summary.failureCode) {
                    "M08" -> tr("The connection stayed disconnected during setup. The cause is not known.")
                    "M09" -> tr("WebRTC reported a transport failure. The cause is not known.")
                    "M10" -> tr("WebRTC reported that the transport closed. The cause is not known.")
                    else -> ""
                }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(tr("Direct calls: Cloudflare and Google STUN may see IP addresses; your peer may see them too. Some networks cannot connect. Audio may use the speaker.") + "\n\n" +
                        tr("An ongoing call may use the microphone in the background. Use the call notification to end it."))
                    if (summary.started || state.error != null) {
                        Text(tr("Local diagnostic code: {0}. A dash means no local failure was recorded; it does not mean the call worked.",
                            summary.failureCode ?: "—") + (if (transportDetail.isEmpty()) "" else "\n" + transportDetail))
                        Text(tr("Setup counts (queued / received): descriptions {0} / {1}, candidates {2} / {3}, STUN candidates {4} / {5}. No addresses or audio are shown.",
                            summary.descriptionsSent, summary.descriptionsReceived, summary.candidatesSent, summary.candidatesReceived,
                            summary.reflexiveSent, summary.reflexiveReceived))
                        DirectMediaDiagnosticsText(summary.media)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showCallDetails = false }) { Text(tr("Close")) } },
        )
    }
    if (showCall && issue != null && issue != dismissedIssue) {
        AlertDialog(onDismissRequest = { dismissedIssue = issue },
            text = { Text(issue) },
            confirmButton = { TextButton(onClick = { dismissedIssue = issue }) { Text(tr("Close")) } })
    }

}

/** Icon-only controls keep accessibility labels even though the call screen has no visible text. */
@Composable
private fun CallSymbol(icon: ImageVector, label: String, color: Color, enabled: Boolean = true, onClick: () -> Unit) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(56.dp).background(color.copy(alpha = if (enabled) 1f else .4f), CircleShape)) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(28.dp))
    }
}
