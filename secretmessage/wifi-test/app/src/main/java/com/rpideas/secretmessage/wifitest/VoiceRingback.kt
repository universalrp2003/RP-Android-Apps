package com.rpideas.secretmessage.wifitest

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

/** Repeating local call-progress sound. Ring stream follows device ring volume/silent mode. */
internal class AndroidRingbackTone : VoiceRingback.Tone {
    private var generator: ToneGenerator? = null
    private var scheduler: ScheduledExecutorService? = null
    private var closed = false

    @Synchronized override fun start() {
        if (closed || scheduler != null) return
        val created = try { ToneGenerator(AudioManager.STREAM_RING, 65) } catch (_: RuntimeException) { return }
        generator = created
        val executor = Executors.newSingleThreadScheduledExecutor()
        scheduler = executor
        executor.scheduleAtFixedRate({
            synchronized(this) {
                if (!closed && scheduler === executor) runCatching { created.startTone(ToneGenerator.TONE_SUP_RINGTONE, 2_000) }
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
