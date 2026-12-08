package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.pm.PackageManager
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FlipCameraAndroid
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow

private enum class VideoAction { START, ACCEPT }
private data class VideoPermissionRequest(val owner: VideoCallHolder, val action: VideoAction, val allowed: Boolean? = null)

/** Accepted video is visible-screen-only; an unanswered invitation may ring in the background. */
@Composable
internal fun VideoCallPanel(session: LanChatSession) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val handle = session.videoSignals.handle()
    val empty = remember { MutableStateFlow(VideoCallCoordinator.State()) }
    val emptyFront = remember { MutableStateFlow(true) }
    val emptyRemoteFrame = remember { MutableStateFlow(false) }
    val emptyAudio = remember { MutableStateFlow<VideoAudioDiagnostics?>(null) }
    val emptySpeaker = remember { MutableStateFlow(false) }
    val choices by session.features.choices.collectAsState()
    var holder by remember(handle) { mutableStateOf<VideoCallHolder?>(null) }
    val state by (holder?.state ?: empty).collectAsState()
    val front by (holder?.front ?: emptyFront).collectAsState()
    val remoteFrame by (holder?.remoteFrame ?: emptyRemoteFrame).collectAsState()
    val audioDiagnostics by (holder?.audioDiagnostics ?: emptyAudio).collectAsState()
    val speaker by (holder?.speaker ?: emptySpeaker).collectAsState()
    var pending by remember(handle) { mutableStateOf<VideoPermissionRequest?>(null) }
    var showConsent by remember(handle) { mutableStateOf(false) }
    var showCall by remember(handle) { mutableStateOf(false) }
    var showCallDetails by remember(handle) { mutableStateOf(false) }
    var expandedVideo by remember(handle) { mutableStateOf(false) }
    var notice by remember(handle) { mutableStateOf<String?>(null) }
    /**
     * The microphone is required; the camera is not.
     *
     * Demanding both is what made video calls impossible on a television: a TV has no camera, so
     * the check could never pass and the call never started. A device without a camera takes part
     * audio-only — it still receives the other side's picture.
     */
    fun hasCamera(): Boolean = context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)

    fun audioGranted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun cameraGranted(): Boolean = !hasCamera() ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

    /** The microphone is required; the camera is offered but can be declined. */
    fun wantedPermissions(): Array<String> =
        if (hasCamera()) arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
        else arrayOf(Manifest.permission.RECORD_AUDIO)
    fun complete() {
        val request = pending ?: return
        if (request.allowed == null || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) return
        pending = null
        request.owner.setPermissionPrompt(false)
        if (holder !== request.owner || !request.owner.isResumed() || !request.owner.isCurrent()) return
        if (request.allowed != true || !audioGranted()) {
            notice = tr("Microphone permission is required for calls.")
            return
        }
        val success = if (request.action == VideoAction.START) request.owner.start() else request.owner.accept()
        if (!success) notice = tr("Could not start video. Check permissions and end any other call or recording.")
        else {
            showCall = true
            notice = if (hasCamera() && !cameraGranted()) tr("Camera permission was not granted. The call can continue with audio and the other video.") else null
        }
    }
    val askPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Only microphone denial prevents joining; camera denial is an audio/receive-only call.
        pending = pending?.copy(allowed = audioGranted())
        complete()
    }
    fun request(action: VideoAction) {
        val current = holder ?: return
        if (!current.isResumed() || !lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) || pending != null) return
        val allRequestedGranted = audioGranted() && cameraGranted()
        current.setPermissionPrompt(!allRequestedGranted)
        pending = VideoPermissionRequest(current, action, if (allRequestedGranted) true else null)
        if (allRequestedGranted) complete() else askPermissions.launch(wantedPermissions())
    }
    DisposableEffect(lifecycle, handle) {
        fun attach() {
            if (holder == null && handle != null) holder = VideoCallHolders.obtain(context.applicationContext, session, handle)
        }
        fun stop() {
            pending = null
            holder?.let { it.setPermissionPrompt(false); it.setResumed(false) }
            holder = null
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> attach()
                Lifecycle.Event.ON_RESUME -> { holder?.setResumed(true); complete() }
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
    LaunchedEffect(state.invitation.phase) {
        if (state.invitation.phase == VideoInvitation.Phase.RINGING_IN) { showConsent = false; showCall = true }
    }
    IconButton(onClick = {
        if (state.invitation.phase in setOf(VideoInvitation.Phase.IDLE, VideoInvitation.Phase.ENDED)) showConsent = true
        else showCall = true
    }, enabled = holder != null && choices.calls) {
        Icon(Icons.Outlined.Videocam, contentDescription = tr("Video call"), tint = com.rpideas.secretmessage.preview.ui.Accent)
    }
    if (showConsent) AlertDialog(onDismissRequest = { showConsent = false },
        title = { Text(tr("Start video call?")) },
        text = { Text(tr("Both people must accept. After connection, your microphone and available camera turn on; a rear camera may be used if there is no front camera. Devices without cameras can still join. The other person may record; audio may play on the speaker. Video ends when you leave this screen. Direct calling may fail on some networks; Cloudflare and Google STUN may see IP addresses.")) },
        confirmButton = { TextButton(onClick = { showConsent = false; request(VideoAction.START) }) { Text(tr("Start")) } },
        dismissButton = { TextButton(onClick = { showConsent = false }) { Text(tr("Cancel")) } })
    if (showCall) {
        val phase = state.invitation.phase
        val active = phase !in setOf(VideoInvitation.Phase.IDLE, VideoInvitation.Phase.ENDED)
        val status = when {
            state.error != null -> tr("Video connection failed.")
            state.connected -> tr("Video connected")
            state.connecting -> tr("Connecting video…")
            phase == VideoInvitation.Phase.RINGING_IN -> tr("Incoming video call")
            phase == VideoInvitation.Phase.RINGING_OUT -> tr("Calling…")
            phase == VideoInvitation.Phase.PROBING || phase == VideoInvitation.Phase.AWAITING_INVITE -> tr("Checking video support…")
            state.invitation.failure == VideoInvitation.Failure.TIMEOUT -> tr("No answer or video is unavailable on the other phone.")
            state.invitation.failure == VideoInvitation.Failure.DECLINED -> tr("Video call declined")
            phase == VideoInvitation.Phase.ENDED -> tr("Video call ended")
            else -> tr("Video ready in this chat")
        }
        Dialog(onDismissRequest = { if (active) holder?.hangup(); showCall = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)) {
            KeepVideoScreenAwake(active)
            Surface(modifier = Modifier.fillMaxSize(), color = com.rpideas.secretmessage.preview.ui.Night) {
                Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(status, color = Color.White, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                        IconButton(onClick = { showCallDetails = true }) {
                            Icon(Icons.Default.Info, contentDescription = tr("Direct call details"), tint = Color.LightGray)
                        }
                    }
                    if (phase == VideoInvitation.Phase.RINGING_IN) {
                        Text(tr("Accepting shares your microphone and available camera when connected; a rear camera may be used if there is no front camera. Devices without cameras can still join. The other person may record; audio may play on the speaker. Video ends when you leave this screen."),
                            color = Color.LightGray, modifier = Modifier.padding(vertical = 12.dp))
                    }
                    if (state.connecting || state.connected) {
                        Box((if (expandedVideo) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(0.85f))
                            .background(Color.Black)) {
                            holder?.remoteRenderer?.let { renderer -> AndroidView(factory = { renderer }, modifier = Modifier.matchParentSize()) }
                            val remoteMessage = when (state.remoteCamera) {
                                VideoCallCoordinator.RemoteCamera.UNAVAILABLE -> "Other device has no camera."
                                VideoCallCoordinator.RemoteCamera.OFF -> "Other camera is off or unavailable."
                                VideoCallCoordinator.RemoteCamera.ON, null -> if (remoteFrame) null else "Waiting for other video…"
                            }
                            if (remoteMessage != null) Text(tr(remoteMessage), color = Color.White,
                                modifier = Modifier.align(Alignment.Center).padding(12.dp))
                            if (!hasCamera()) Text(tr("No camera on this device"), color = Color.White,
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp))
                            if (state.cameraOn) holder?.localRenderer?.let { renderer ->
                                AndroidView(factory = { renderer }, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).size(94.dp, 140.dp))
                            }
                        }
                    }
                    if (state.connected) Text(tr(if (speaker) "Audio: loudspeaker requested" else "Audio: system routing"),
                        color = Color.LightGray)
                    if (state.connected) audioDiagnostics?.let { audio ->
                        Text(tr("Audio check: mic {0}%, sent {1}, received {2}",
                            audio.microphonePercent?.toString() ?: "—", audio.sent?.toString() ?: "—", audio.received?.toString() ?: "—"),
                            color = Color.LightGray)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        if (phase == VideoInvitation.Phase.RINGING_IN) {
                            IconButton(onClick = { request(VideoAction.ACCEPT) }) { Icon(Icons.Default.Check, tr("Accept video call"), tint = Color.Green) }
                        }
                        if (state.connecting || state.connected) {
                            IconButton(onClick = { expandedVideo = !expandedVideo }) {
                                Icon(if (expandedVideo) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                    tr(if (expandedVideo) "Exit full-screen video" else "Full-screen video"), tint = Color.White)
                            }
                        }
                        if (state.connected) {
                            IconButton(onClick = { holder?.mute(!state.muted) }) {
                                Icon(if (state.muted) Icons.Default.MicOff else Icons.Default.Mic, tr(if (state.muted) "Unmute" else "Mute"), tint = Color.White)
                            }
                            IconButton(onClick = {
                                if (holder?.setSpeaker(!speaker) != true) notice = tr("Loudspeaker is unavailable on this phone.")
                                else notice = null
                            }) {
                                Icon(Icons.Default.VolumeUp,
                                    tr(if (speaker) "Loudspeaker requested · tap for automatic audio" else "Use loudspeaker"),
                                    tint = if (speaker) Color.Green else Color.White)
                            }
                            IconButton(onClick = { if (state.cameraOn) holder?.cameraOff() else if (!cameraGranted()) notice = tr("Allow camera access in Android settings before starting another call.") else if (holder?.cameraOn() != true) notice = tr("Could not turn on the camera.") }, enabled = hasCamera()) {
                                Icon(if (state.cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                    tr(if (state.cameraOn) "Turn camera off" else "Turn camera on"), tint = Color.White)
                            }
                            IconButton(onClick = { if (holder?.switchCamera() != true) notice = tr("The other camera is unavailable.") }, enabled = state.cameraOn) {
                                Icon(Icons.Default.FlipCameraAndroid, tr(if (front) "Switch to rear camera" else "Switch to front camera"), tint = Color.White)
                            }
                        }
                        IconButton(onClick = {
                            if (phase == VideoInvitation.Phase.RINGING_IN) holder?.decline() else if (active) holder?.hangup()
                            showCall = false
                        }) { Icon(Icons.Default.CallEnd, tr(if (phase == VideoInvitation.Phase.RINGING_IN) "Decline video call" else "End video call"), tint = Color.Red) }
                    }
                }
            }
        }
    }
    if (showCallDetails) {
        val summary = state.setup
        AlertDialog(
            onDismissRequest = { showCallDetails = false },
            title = { Text(tr("Direct call details")) },
            text = {
                Column {
                    Text(tr("Direct calls: Cloudflare and Google STUN may see IP addresses; your peer may see them too. Some networks cannot connect. Audio may use the speaker."))
                    if (summary.started || state.error != null) {
                        Text(tr("Local diagnostic code: {0}. A dash means no local failure was recorded; it does not mean the call worked.",
                            summary.failureCode ?: "—"))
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
    notice?.let { message -> AlertDialog(onDismissRequest = { notice = null }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { notice = null }) { Text(tr("OK")) } }) }
}

/** The dialog owns its window flag; never leave the display awake after pause or dismissal. */
@Composable
private fun KeepVideoScreenAwake(active: Boolean) {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(window, lifecycle, active) {
        val alreadySet = window != null && window.attributes.flags.and(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0
        fun update() {
            if (active && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
                window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else if (!alreadySet) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        val observer = LifecycleEventObserver { _, _ -> update() }
        lifecycle.addObserver(observer)
        update()
        onDispose {
            lifecycle.removeObserver(observer)
            if (!alreadySet) window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
}
