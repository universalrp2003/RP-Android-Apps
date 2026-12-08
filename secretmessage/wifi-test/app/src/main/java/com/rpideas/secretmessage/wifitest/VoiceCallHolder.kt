package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

/** One verified chat's call resources; no Activity or composable is retained. */
internal class VoiceCallHolder private constructor(
    context: Context,
    private val session: LanChatSession,
    val handle: VerifiedVoiceChannel.Handle,
) : AutoCloseable {
    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val visible = AtomicBoolean(false)
    private val resumed = AtomicBoolean(false)
    private val foregroundService = AtomicBoolean(false)
    private val closed = AtomicBoolean(false)
    private val audio = session.audioUseGate.newLease()
    private val sound = VoiceRingback(AndroidRingbackTone(app))
    private val incoming = VoiceIncomingAlert(AndroidIncomingVoiceAlert(app))
    private val route = VoiceSpeakerRoute(AndroidVoiceSpeakerRoute(app))
    private val mutableState = MutableStateFlow(VoiceCallCoordinator.State())
    val state: StateFlow<VoiceCallCoordinator.State> = mutableState.asStateFlow()
    private val mutableSpeaker = MutableStateFlow(false)
    val speaker: StateFlow<Boolean> = mutableSpeaker.asStateFlow()
    private val mutableNotice = MutableStateFlow<String?>(null)
    val notice: StateFlow<String?> = mutableNotice.asStateFlow()
    private val mutablePending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = mutablePending.asStateFlow()

    private val coordinator = VoiceCallCoordinator(session.voiceSignals, handle, SystemClock::elapsedRealtime,
        { microphoneAllowed() && (visible.get() || foregroundService.get()) && !closed.get() },
        WebRtcVoiceMediaFactory(app) { DirectVoiceIce.servers(DirectTurnSettings.configuration()) }, { next ->
            sound.update(next); incoming.update(next); mutableState.value = next
            session.report.noteCallState("voice", next.connected, next.connecting, next.error)
            session.report.callDiagnostics("voice", next.setup.media)
            if (!next.connected) main.post { if (!closed.get() && !state.value.connected) clearSpeaker() }
            main.post {
                if (session.voiceSignals.handle() != handle) close()
                else VoiceCallBackgroundService.check(this)
            }
        }, audio = audio, callsEnabled = { session.features.choices.value.calls })
    private val timer = object : Runnable {
        override fun run() {
            if (closed.get()) return
            coordinator.tick()
            VoiceCallBackgroundService.check(this@VoiceCallHolder)
            if (!closed.get()) main.postDelayed(this, 1_000)
        }
    }

    fun microphoneAllowed() = ContextCompat.checkSelfPermission(app, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun isVisible(): Boolean = visible.get() && !closed.get()
    fun isResumed(): Boolean = isVisible() && resumed.get()
    fun setResumed(value: Boolean) { resumed.set(value) }
    fun isCurrent(): Boolean = !closed.get() && session.voiceSignals.handle() == handle
    fun owns(candidate: LanChatSession): Boolean = session === candidate
    fun protectsChatFromTimeout(): Boolean = !closed.get() && (pending.value || hasAudioLease() ||
        state.value.handshake.phase !in setOf(VoiceHandshake.Phase.IDLE, VoiceHandshake.Phase.ENDED))
    fun hasAudioLease(): Boolean = audio.held()
    fun isForegroundService(): Boolean = foregroundService.get() && !closed.get()
    fun setVisible(value: Boolean) {
        visible.set(value)
        if (!value && !foregroundService.get()) {
            VoiceCallBackgroundService.cancelPending(this)
            close()
        }
    }
    fun setPending(value: Boolean) { mutablePending.value = value }
    fun setNotice(value: String?) { mutableNotice.value = value }

    /** Called only by the service after Android has accepted microphone foreground status. */
    fun serviceStarted(): Boolean {
        if (!isResumed() || !isCurrent() || !microphoneAllowed()) return false
        foregroundService.set(true)
        return true
    }
    fun serviceStopped() {
        if (!foregroundService.getAndSet(false)) return
        coordinator.hangup()
        clearSpeaker()
        if (!visible.get()) close()
    }
    fun execute(action: VoiceCallAction): Boolean {
        if (!isResumed() || !isCurrent() || !microphoneAllowed() || !session.features.choices.value.calls) return false
        return when (action) {
            VoiceCallAction.START -> coordinator.start(ByteArray(16).also { SecureRandom().nextBytes(it) }
                .joinToString("") { "%02x".format(it.toInt() and 255) })
            VoiceCallAction.ACCEPT -> coordinator.accept()
        }
    }
    fun decline() = coordinator.decline()
    fun hangup() = coordinator.hangup()
    fun mute(value: Boolean) = coordinator.mute(value)
    fun setSpeaker(value: Boolean): Boolean {
        if (!state.value.connected) return false
        val ok = route.setSpeaker(value)
        if (ok) { mutableSpeaker.value = value; coordinator.setLocalSpeaker(value) }
        return ok
    }
    private fun clearSpeaker() { route.close(); mutableSpeaker.value = false }
    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        visible.set(false); main.removeCallbacks(timer)
        VoiceCallBackgroundService.cancelPending(this)
        coordinator.hangup(); coordinator.shutdown()
        sound.close(); incoming.close(); clearSpeaker()
        VoiceCallBackgroundService.stop(this)
        VoiceCallHolders.remove(this)
    }

    companion object {
        fun create(context: Context, session: LanChatSession, handle: VerifiedVoiceChannel.Handle): VoiceCallHolder? {
            val holder = VoiceCallHolder(context, session, handle)
            if (!holder.coordinator.attach()) { holder.close(); return null }
            holder.main.postDelayed(holder.timer, 1_000)
            return holder
        }
    }
}

internal enum class VoiceCallAction { START, ACCEPT }

/** Registry survives Activity recreation, but only for the exact current verified chat. */
internal object VoiceCallHolders {
    @Volatile private var current: VoiceCallHolder? = null
    @Synchronized fun obtain(context: Context, session: LanChatSession, handle: VerifiedVoiceChannel.Handle): VoiceCallHolder? {
        current?.let { if (it.handle == handle && it.isCurrent()) return it else it.close() }
        return VoiceCallHolder.create(context, session, handle)?.also { current = it }
    }
    fun hasOngoingCall(session: LanChatSession): Boolean =
        current?.let { it.owns(session) && it.protectsChatFromTimeout() } == true
    fun disableCalls(session: LanChatSession) {
        current?.takeIf { it.owns(session) }?.let {
            VoiceCallBackgroundService.cancelPending(it)
            it.hangup()
        }
    }
    @Synchronized fun remove(holder: VoiceCallHolder) { if (current === holder) current = null }
}
