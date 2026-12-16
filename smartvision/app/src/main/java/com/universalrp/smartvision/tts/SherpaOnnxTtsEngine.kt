package com.universalrp.smartvision.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.concurrent.atomic.AtomicReference

/**
 * Small wrapper around sherpa-onnx OfflineTts for one installed voice pack.
 *
 * Not thread-safe for concurrent synthesis; callers should serialize (SmsVoiceAnnouncer does).
 */
class SherpaOnnxTtsEngine(
    private val pack: SherpaVoicePack,
    private val modelFile: File,
    private val tokensFile: File,
    private val dataDir: File,
    private val voicesFile: File?,
) {
    private val tts: OfflineTts
    private val activeTrack = AtomicReference<AudioTrack?>(null)

    @Volatile
    private var released = false

    init {
        val modelCfg = when (pack.modelType) {
            SherpaModelType.VITS_PIPER -> OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = modelFile.absolutePath,
                    lexicon = "",
                    tokens = tokensFile.absolutePath,
                    dataDir = dataDir.absolutePath,
                ),
                numThreads = 2,
                debug = false,
                provider = "cpu",
            )

            SherpaModelType.KOKORO -> OfflineTtsModelConfig(
                kokoro = OfflineTtsKokoroModelConfig(
                    model = modelFile.absolutePath,
                    voices = voicesFile?.absolutePath ?: "",
                    tokens = tokensFile.absolutePath,
                    dataDir = dataDir.absolutePath,
                    lexicon = "",
                    lang = pack.kokoroLang,
                ),
                numThreads = 4,
                debug = false,
                provider = "cpu",
            )
        }

        val config = OfflineTtsConfig(
            model = modelCfg,
            ruleFsts = "",
            ruleFars = "",
            maxNumSentences = 2,
        )
        tts = OfflineTts(config = config)
    }

    fun sampleRate(): Int = tts.sampleRate()

    /**
     * Synthesize and play [text]. Returns true when playback completed (or was interrupted cleanly).
     *
     * [isCancelled] is asked after the voice has been prepared and while it plays. Preparing a
     * sentence takes seconds on a phone, so "stop" very often arrives before there is anything
     * to stop; without this check the audio was played anyway once it was ready.
     */
    fun speak(
        text: String,
        speed: Float,
        volume: Float,
        sid: Int = pack.speakerId,
        isCancelled: () -> Boolean = { false },
    ): Boolean {
        if (released || text.isBlank()) return false
        if (isCancelled()) return true
        val audio = tts.generate(text = text, sid = sid, speed = speed)
        if (released) return false
        if (isCancelled()) return true
        return playPcm(audio.samples, audio.sampleRate, volume, isCancelled)
    }

    private fun playPcm(
        samples: FloatArray,
        sampleRate: Int,
        volume: Float,
        isCancelled: () -> Boolean,
    ): Boolean {
        if (samples.isEmpty()) return true
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()
        val minBuf = AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val bufBytes = maxOf(minBuf, samples.size * 4)
        val track = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(bufBytes)
            .build()
        activeTrack.set(track)
        try {
            val gain = volume.coerceIn(0f, 1f)
            runCatching { track.setVolume(gain) }
            val written = track.write(samples, 0, samples.size, AudioTrack.WRITE_BLOCKING)
            if (written <= 0 || released) return false
            track.notificationMarkerPosition = written
            track.play()
            // Wait for playback to complete. Poll because stop() may interrupt, and never wait
            // longer than the audio itself lasts: a track whose position stops advancing must
            // not hold up every later announcement.
            val deadlineNs = System.nanoTime() +
                PlaybackWaitPolicy.maxWaitMillis(written, sampleRate) * 1_000_000L
            while (!released && !isCancelled() && activeTrack.get() === track && System.nanoTime() < deadlineNs) {
                val finished = runCatching {
                    track.playState != AudioTrack.PLAYSTATE_PLAYING || track.playbackHeadPosition >= written
                }.getOrDefault(true)
                if (finished) break
                try {
                    Thread.sleep(40)
                } catch (_: InterruptedException) {
                    break
                }
            }
            return true
        } finally {
            activeTrack.compareAndSet(track, null)
            runCatching { track.stop() }
            runCatching { track.release() }
        }
    }

    fun stop() {
        val track = activeTrack.getAndSet(null) ?: return
        runCatching { track.pause() }
        runCatching { track.flush() }
        runCatching { track.stop() }
        runCatching { track.release() }
    }

    fun release() {
        released = true
        stop()
        runCatching { tts.release() }
    }

    companion object {
        fun create(context: Context, pack: SherpaVoicePack): SherpaOnnxTtsEngine {
            val appCtx = context.applicationContext
            // Repair older/broken installs (missing tokens.txt or missing sherpa-onnx ONNX metadata).
            SherpaVoiceManager.ensureReady(appCtx, pack)
            val model = SherpaVoiceManager.resolveModelFile(appCtx, pack)
                ?: throw IllegalStateException("Model file missing for ${pack.titleEn}")
            val tokens = SherpaVoiceManager.resolveTokensFile(appCtx, pack)
                ?: throw IllegalStateException("tokens.txt missing for ${pack.titleEn}")
            val dataDir = SherpaVoiceManager.resolveDataDir(appCtx, pack)
                ?: throw IllegalStateException("espeak-ng-data missing for ${pack.titleEn}")
            val voices = if (pack.modelType == SherpaModelType.KOKORO) {
                SherpaVoiceManager.resolveVoicesFile(appCtx, pack)
                    ?: throw IllegalStateException("voices.bin missing for ${pack.titleEn}")
            } else null
            return SherpaOnnxTtsEngine(pack, model, tokens, dataDir, voices)
        }
    }
}
object PlaybackWaitPolicy {
    const val SLACK_MS = 3_000L

    fun maxWaitMillis(sampleCount: Int, sampleRate: Int): Long {
        if (sampleCount <= 0 || sampleRate <= 0) return SLACK_MS
        return sampleCount.toLong() * 1000L / sampleRate.toLong() + SLACK_MS
    }
}
