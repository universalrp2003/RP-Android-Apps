package com.rpideas.secretmessage.preview.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Plays a synthesized tone, following the phone's notification volume where that makes sense.
 *
 * 1.2.0 added a second usage because of a report from an Android TV: the alert existed only on the
 * notification stream, which many televisions route nowhere, so a message arrived in silence. On a
 * device with no notification volume the tone is played on the alarm stream instead, which every
 * such device does have. A tone is optional feedback, so playback errors are still ignored.
 */
object TonePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * Which stream to use. Chosen from the device's own volumes rather than its model name, because
     * a TV stick and a projector do not advertise themselves consistently.
     */
    private fun usage(context: android.content.Context?): Int {
        val manager = context?.getSystemService(android.media.AudioManager::class.java)
            ?: return AudioAttributes.USAGE_NOTIFICATION
        val notification = manager.getStreamVolume(android.media.AudioManager.STREAM_NOTIFICATION)
        val max = manager.getStreamMaxVolume(android.media.AudioManager.STREAM_NOTIFICATION)
        // No notification stream, or one at zero that cannot be raised: use the alarm stream, which
        // is what a television actually has.
        return if (max == 0 || (notification == 0 && manager.getStreamVolume(android.media.AudioManager.STREAM_ALARM) > 0)) {
            AudioAttributes.USAGE_ALARM
        } else {
            AudioAttributes.USAGE_NOTIFICATION
        }
    }

    fun play(sound: BuiltInNotificationSound, context: android.content.Context? = null) {
        scope.launch {
            val samples = ToneSynthesizer.synthesize(sound)
            var track: AudioTrack? = null
            try {
                val created = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(usage(context))
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(ToneSynthesizer.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(samples.size * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track = created
                created.write(samples, 0, samples.size)
                created.play()
                delay(samples.size * 1_000L / ToneSynthesizer.SAMPLE_RATE + 150L)
            } catch (ignored: Exception) {
                // Some devices refuse a new AudioTrack (for example while audio focus is restricted).
            } finally {
                track?.release()
            }
        }
    }
}
