package com.rpideas.secretmessage.wifitest

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Caller-side feedback only, not proof the other phone is audibly ringing. */
internal class VoiceRingback(private val tone: Tone) : AutoCloseable {
    interface Tone : AutoCloseable {
        fun start()
        fun stop()
    }
    private var playing = false
    private var closed = false

    @Synchronized fun update(state: VoiceCallCoordinator.State) {
        if (closed) return
        val desired = state.handshake.phase in setOf(VoiceHandshake.Phase.PROBING, VoiceHandshake.Phase.RINGING_OUT) &&
            !state.connecting && !state.connected && state.error == null
        if (desired == playing) return
        playing = desired
        if (desired) tone.start() else tone.stop()
    }

    @Synchronized override fun close() {
        if (closed) return
        closed = true
        playing = false
        tone.close()
    }
}

internal object RingbackPolicy {
    fun allowed(normalRinger: Boolean, callVolume: Int, interruptionsAllowed: Boolean): Boolean =
        normalRinger && callVolume > 0 && interruptionsAllowed
}

/** Quiet call-progress sound on Android's call-audio route, not the notification speaker. */
internal class AndroidRingbackTone(context: Context) : VoiceRingback.Tone {
    private val app = context.applicationContext
    private var generator: ToneGenerator? = null
    private var scheduler: ScheduledExecutorService? = null
    private var closed = false

    @Synchronized override fun start() {
        if (closed || scheduler != null) return
        val created = try { ToneGenerator(AudioManager.STREAM_VOICE_CALL, 20) } catch (_: RuntimeException) { return }
        generator = created
        val executor = Executors.newSingleThreadScheduledExecutor()
        scheduler = executor
        executor.scheduleAtFixedRate({
            synchronized(this) {
                if (!closed && scheduler === executor) {
                    // Fail silent if the system's current interruption policy cannot be read.
                    val allowed = runCatching {
                        val audio = app.getSystemService(AudioManager::class.java)
                        val notifications = app.getSystemService(NotificationManager::class.java)
                        audio != null && notifications != null && RingbackPolicy.allowed(
                            audio.ringerMode == AudioManager.RINGER_MODE_NORMAL,
                            audio.getStreamVolume(AudioManager.STREAM_VOICE_CALL),
                            notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL,
                        )
                    }.getOrDefault(false)
                    runCatching {
                        if (allowed) created.startTone(ToneGenerator.TONE_SUP_RINGTONE, 2_000) else created.stopTone()
                    }
                }
            }
        }, 0, 4_000, TimeUnit.MILLISECONDS)
    }

    @Synchronized override fun stop() {
        scheduler?.shutdownNow()
        scheduler = null
        generator?.let { runCatching { it.stopTone() }; runCatching { it.release() } }
        generator = null
    }

    @Synchronized override fun close() {
        if (closed) return
        closed = true
        stop()
    }
}
