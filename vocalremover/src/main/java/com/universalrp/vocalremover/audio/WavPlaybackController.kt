package com.universalrp.vocalremover.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.pow

/** Playback stays in this app so the user always has a pause and stop control. */
enum class WavPlaybackStatus { STOPPED, PREPARING, PLAYING, PAUSED }

data class WavPlaybackState(
    val status: WavPlaybackStatus = WavPlaybackStatus.STOPPED,
    val errorMessage: String? = null,
    val volume: Float = 1f,
    val positionMs: Int = 0,
    val durationMs: Int = 0,
    val speed: Float = 1.0f,
    val pitchSemitones: Int = 0,
    val activeUri: String = "",
)

class WavPlaybackController(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(WavPlaybackState())
    val state = mutableState.asStateFlow()

    private var player: MediaPlayer? = null
    private var pollJob: Job? = null
    private var playbackVolume: Float = 1f
    private var playbackSpeed: Float = 1.0f
    private var playbackPitchSemitones: Int = 0

    fun setVolume(value: Float) {
        playbackVolume = value.coerceIn(0f, 1f)
        runCatching { player?.setVolume(playbackVolume, playbackVolume) }
        mutableState.value = mutableState.value.copy(volume = playbackVolume)
    }

    fun seekTo(ms: Int) {
        val current = player ?: return
        val status = mutableState.value.status
        if (status != WavPlaybackStatus.PLAYING && status != WavPlaybackStatus.PAUSED) return
        val duration = mutableState.value.durationMs.takeIf { it > 0 }
            ?: runCatching { current.duration }.getOrDefault(0).coerceAtLeast(0)
        val clamped = if (duration > 0) ms.coerceIn(0, duration) else ms.coerceAtLeast(0)
        runCatching { current.seekTo(clamped) }
        mutableState.value = mutableState.value.copy(positionMs = clamped, durationMs = duration)
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = clampSpeed(speed)
        mutableState.value = mutableState.value.copy(speed = playbackSpeed)
        val current = player ?: return
        // Applying PlaybackParams while PAUSED implicitly starts MediaPlayer on Android; apply now only when PLAYING.
        if (mutableState.value.status == WavPlaybackStatus.PLAYING) {
            applyPlaybackParams(current)
        }
    }

    fun setPitchSemitones(semitones: Int) {
        playbackPitchSemitones = clampPitchSemitones(semitones)
        mutableState.value = mutableState.value.copy(pitchSemitones = playbackPitchSemitones)
        val current = player ?: return
        // Applying PlaybackParams while PAUSED implicitly starts MediaPlayer on Android; apply now only when PLAYING.
        if (mutableState.value.status == WavPlaybackStatus.PLAYING) {
            applyPlaybackParams(current)
        }
    }

    fun play(uriString: String) {
        stop()
        if (uriString.isBlank()) {
            mutableState.value = stoppedState(errorMessage = "The saved audio location is missing.")
            return
        }

        val candidate = MediaPlayer()
        player = candidate
        mutableState.value = WavPlaybackState(
            status = WavPlaybackStatus.PREPARING,
            volume = playbackVolume,
            speed = playbackSpeed,
            pitchSemitones = playbackPitchSemitones,
            activeUri = uriString,
        )
        try {
            candidate.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            candidate.setOnPreparedListener { prepared ->
                if (player !== prepared) return@setOnPreparedListener
                try {
                    prepared.setVolume(playbackVolume, playbackVolume)
                    prepared.start()
                    applyPlaybackParams(prepared)
                    val durationMs = runCatching { prepared.duration }.getOrDefault(0).coerceAtLeast(0)
                    mutableState.value = WavPlaybackState(
                        status = WavPlaybackStatus.PLAYING,
                        volume = playbackVolume,
                        positionMs = 0,
                        durationMs = durationMs,
                        speed = playbackSpeed,
                        pitchSemitones = playbackPitchSemitones,
                        activeUri = uriString,
                    )
                    startPositionPolling()
                } catch (failure: RuntimeException) {
                    fail(prepared, failure)
                }
            }
            candidate.setOnCompletionListener { completed ->
                if (player === completed) {
                    releaseCurrentPlayer()
                    mutableState.value = stoppedState()
                }
            }
            candidate.setOnErrorListener { failedPlayer, what, extra ->
                if (player === failedPlayer) {
                    releaseCurrentPlayer()
                    mutableState.value = stoppedState(
                        errorMessage = "Android could not play this audio (player error $what/$extra).",
                    )
                }
                true
            }
            candidate.setDataSource(appContext, Uri.parse(uriString))
            candidate.prepareAsync()
        } catch (failure: Exception) {
            fail(candidate, failure)
        }
    }

    fun pause() {
        val current = player ?: return
        if (mutableState.value.status != WavPlaybackStatus.PLAYING) return
        try {
            pollJob?.cancel()
            pollJob = null
            val positionMs = runCatching { current.currentPosition }.getOrDefault(mutableState.value.positionMs).coerceAtLeast(0)
            current.pause()
            mutableState.value = mutableState.value.copy(
                status = WavPlaybackStatus.PAUSED,
                positionMs = positionMs,
            )
        } catch (failure: RuntimeException) {
            fail(current, failure)
        }
    }

    fun resume() {
        val current = player ?: return
        if (mutableState.value.status != WavPlaybackStatus.PAUSED) return
        try {
            current.start()
            applyPlaybackParams(current)
            val durationMs = mutableState.value.durationMs.takeIf { it > 0 }
                ?: runCatching { current.duration }.getOrDefault(0).coerceAtLeast(0)
            mutableState.value = mutableState.value.copy(
                status = WavPlaybackStatus.PLAYING,
                durationMs = durationMs,
            )
            startPositionPolling()
        } catch (failure: RuntimeException) {
            fail(current, failure)
        }
    }

    /** Stop playback immediately and release the decoder, including while it is preparing. */
    fun stop() {
        releaseCurrentPlayer()
        mutableState.value = stoppedState()
    }

    fun release() {
        stop()
        scope.cancel()
    }

    private fun startPositionPolling() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive) {
                val current = player ?: break
                if (mutableState.value.status != WavPlaybackStatus.PLAYING) break
                val duration = runCatching { current.duration }
                    .getOrDefault(mutableState.value.durationMs)
                    .coerceAtLeast(0)
                val position = runCatching { current.currentPosition }
                    .getOrDefault(mutableState.value.positionMs)
                    .let { if (duration > 0) it.coerceIn(0, duration) else it.coerceAtLeast(0) }
                mutableState.value = mutableState.value.copy(
                    positionMs = position,
                    durationMs = duration,
                )
                delay(POSITION_POLL_INTERVAL_MS)
            }
        }
    }

    private fun applyPlaybackParams(target: MediaPlayer) {
        val pitchRatio = semitonesToPitchRatio(playbackPitchSemitones)
        runCatching {
            val params = target.playbackParams
                .setSpeed(playbackSpeed)
                .setPitch(pitchRatio)
            target.playbackParams = params
        }
    }

    private fun stoppedState(errorMessage: String? = null) = WavPlaybackState(
        status = WavPlaybackStatus.STOPPED,
        errorMessage = errorMessage,
        volume = playbackVolume,
        positionMs = 0,
        durationMs = 0,
        speed = playbackSpeed,
        pitchSemitones = playbackPitchSemitones,
        activeUri = "",
    )

    private fun fail(candidate: MediaPlayer, failure: Throwable) {
        if (player !== candidate) return
        releaseCurrentPlayer()
        mutableState.value = stoppedState(
            errorMessage = failure.message?.take(160)?.let { "Could not play the audio: $it" }
                ?: "Could not play the saved audio.",
        )
    }

    private fun releaseCurrentPlayer() {
        pollJob?.cancel()
        pollJob = null
        val current = player
        player = null
        if (current != null) {
            runCatching { current.setOnPreparedListener(null) }
            runCatching { current.setOnCompletionListener(null) }
            runCatching { current.setOnErrorListener(null) }
            runCatching { current.stop() }
            runCatching { current.release() }
        }
    }

    companion object {
        const val MIN_SPEED = 0.75f
        const val MAX_SPEED = 1.25f
        const val MIN_PITCH_SEMITONES = -4
        const val MAX_PITCH_SEMITONES = 4
        private const val POSITION_POLL_INTERVAL_MS = 200L

        fun clampSpeed(speed: Float): Float =
            if (speed.isFinite()) speed.coerceIn(MIN_SPEED, MAX_SPEED) else 1.0f

        fun clampPitchSemitones(semitones: Int): Int =
            semitones.coerceIn(MIN_PITCH_SEMITONES, MAX_PITCH_SEMITONES)

        fun semitonesToPitchRatio(semitones: Int): Float =
            2.0.pow(clampPitchSemitones(semitones) / 12.0).toFloat()

        fun formatDurationMs(ms: Int): String {
            val totalSeconds = ms.coerceAtLeast(0) / 1000
            val minutes = totalSeconds / 60
            val seconds = totalSeconds % 60
            return String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }
}
