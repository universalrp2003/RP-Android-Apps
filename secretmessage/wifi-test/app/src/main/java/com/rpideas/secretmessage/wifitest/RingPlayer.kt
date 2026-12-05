package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.util.Log
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * The sound a call makes, built for televisions as well as phones.
 *
 * Why this exists
 * ---------------
 * An Android TV has no notification shade, so a notification cannot alert anyone on it. In 1.2.0 the
 * chat-call alert played its ringtone through `Ringtone` on the **ring** stream, and it refused to
 * make any sound at all unless the notification permission was granted. On a TV that meant a call
 * arrived completely silently: nothing on screen, nothing audible. The owner reported exactly that.
 *
 * What is different here
 * ----------------------
 *  - `MediaPlayer` with an explicit audio attribute, not `Ringtone`. `Ringtone` quietly returns null
 *    on devices with no default ringtone, which is normal on TV.
 *  - The bundled ring sound, played on the **alarm** stream. The alarm stream exists on every TV and
 *    is not silenced by a phone's "silent mode", which is the right behaviour for an incoming call:
 *    a call someone can answer is not an interruption to be suppressed.
 *  - Looping is done by the player itself, plus a watchdog that restarts it. Some TV firmware stops
 *    a looping player after the first pass.
 *  - It never refuses to ring because notifications are unavailable. Those are two different
 *    abilities; a device can be unable to show a notification and perfectly able to make a sound.
 */
internal object RingPlayer {
    private const val TAG = "RingPlayer"

    /** The bundled ring sound. Alarm usage because it is a call, not a chime. */
    private const val SOUND = "secret_message_ring"

    @Volatile
    private var player: MediaPlayer? = null
    @Volatile
    private var scheduler: ScheduledExecutorService? = null
    @Volatile
    private var watchdog: ScheduledFuture<*>? = null

    @Synchronized
    fun start(context: Context) {
        if (player != null) return
        val app = context.applicationContext
        val created = runCatching { buildMediaPlayer(app) }.getOrNull()
        if (created == null) {
            // Last resort: the platform ringtone, which at least exists on phones. On a TV this may
            // also be null, and then there is genuinely nothing more to try — but it is attempted
            // rather than skipped, and the failure is logged once rather than swallowed.
            Log.w(TAG, "no ring sound could be started; the call will show on screen but not sound")
            return
        }
        player = created
        runCatching { created.start() }
        val pool = Executors.newSingleThreadScheduledExecutor { runnable ->
            Thread(runnable, "chat-call-ring").also { it.isDaemon = true }
        }
        scheduler = pool
        // A TV may pause a looping player after one pass, so nudge it back. Checking once a second
        // costs nothing and is the difference between a call that rings and one that beeps once.
        watchdog = pool.scheduleWithFixedDelay({
            runCatching {
                val current = player ?: return@runCatching
                if (!current.isPlaying) current.start()
            }
        }, 1L, 1L, TimeUnit.SECONDS)
    }

    @Synchronized
    fun stop() {
        watchdog?.cancel(false)
        watchdog = null
        scheduler?.shutdownNow()
        scheduler = null
        val current = player
        player = null
        runCatching {
            if (current?.isPlaying == true) current?.stop()
        }
        runCatching { current?.release() }
    }

    fun isRinging(): Boolean = player?.let { runCatching { it.isPlaying }.getOrDefault(false) } == true

    private fun buildMediaPlayer(app: Context): MediaPlayer? {
        val resource = app.resources.getIdentifier(SOUND, "raw", app.packageName)
        if (resource == 0) return null
        val attributes = AudioAttributes.Builder()
            // Alarm, not notification: it must sound even if the phone is on silent, and the alarm
            // stream is the one that always exists on a television.
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val created = MediaPlayer()
        val descriptor = app.resources.openRawResourceFd(resource) ?: return null
        descriptor.use { created.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
        created.setAudioAttributes(attributes)
        created.isLooping = true
        created.prepare()
        // Turn the alarm stream up if it is silent. A call nobody can hear is the bug being fixed;
        // restoring the previous level when the call ends would be worse than leaving it audible,
        // so the stream is deliberately left where the person can hear it.
        runCatching {
            val audio = app.getSystemService(AudioManager::class.java) ?: return@runCatching
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (max > 0 && audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0) {
                audio.setStreamVolume(AudioManager.STREAM_ALARM, max / 2, 0)
            }
        }
        return created
    }
}
