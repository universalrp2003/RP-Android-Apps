package com.rpideas.secretmessage.wifitest

import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.rpideas.secretmessage.preview.transport.MlsSessionStatus

/** Play only on a deliberate tap after consent, transfer completion and digest verification. */
@Composable
internal fun VoiceNotePlayer(session: LanChatSession, controller: AttachmentUiController, expectedFile: java.io.File) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val lease = remember(controller, expectedFile) { session.audioUseGate.newLease() }
    var player by remember(controller, expectedFile) { mutableStateOf<MediaPlayer?>(null) }
    var notice by remember(controller, expectedFile) { mutableStateOf<String?>(null) }
    fun stop() {
        val old = player; player = null
        if (old != null) {
            runCatching { old.setOnPreparedListener(null); old.setOnCompletionListener(null); old.setOnErrorListener(null) }
            if (runCatching { old.release() }.isSuccess) lease.release()
            else notice = "Could not stop voice playback."
        }
    }
    DisposableEffect(lifecycle, controller, expectedFile) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_PAUSE) stop() }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer); stop() }
    }
    TextButton(onClick = {
        if (player != null) { stop(); return@TextButton }
        if (!lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) ||
            session.sessionStatus.value != MlsSessionStatus.CONNECTED_MLS_VERIFIED || session.attachments.value !== controller) return@TextButton
        val file = controller.playableVoice()?.takeIf { it == expectedFile }
            ?: run { notice = "Voice message is unavailable."; return@TextButton }
        if (!lease.acquire()) { notice = "End the call or stop recording before playback."; return@TextButton }
        val p = runCatching { MediaPlayer() }.getOrNull() ?: run {
            lease.release(); notice = "Could not play the voice message."; return@TextButton
        }
        player = p
        val ok = runCatching {
            p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            file.inputStream().use { p.setDataSource(it.fd) }
            p.setOnPreparedListener {
                if (player === p && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                    session.sessionStatus.value == MlsSessionStatus.CONNECTED_MLS_VERIFIED &&
                    session.attachments.value === controller && controller.playableVoice() == expectedFile) {
                    runCatching { p.start() }.onFailure { stop(); notice = "Could not play the voice message." }
                } else if (player === p) stop()
            }
            p.setOnCompletionListener { if (player === p) stop() }
            p.setOnErrorListener { _, _, _ ->
                if (player === p) { stop(); notice = "Could not play the voice message." }
                true
            }
            p.prepareAsync()
        }.isSuccess
        if (!ok) { stop(); notice = "Could not play the voice message." } else notice = null
    }) { Text(tr(if (player == null) "Play voice message" else "Stop playback")) }
    notice?.let { Text(tr(it), fontSize = 11.sp) }
}
