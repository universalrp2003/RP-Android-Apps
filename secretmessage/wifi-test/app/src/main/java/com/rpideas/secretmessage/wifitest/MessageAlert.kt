package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer

/**
 * A short sound for an arriving message, played directly rather than through a notification.
 *
 * A notification cannot make a sound on a device that has no notification shade or has
 * notifications switched off — and that is exactly the situation reported from an Android TV, where
 * a message arrived in complete silence. Not being able to *show* an alert is no reason to be
 * unable to *hear* one, so the tone is played by a media player on a stream the device actually has.
 *
 * One blast, not a loop: a message is not a call, and this must never be mistaken for one.
 */
internal object MessageAlert {
    /** Chosen to be brief; the connection tone already exists and is bundled with the app. */
    private const val SOUND = "stealth_double_tap"

    @Volatile
    private var player: MediaPlayer? = null

    @Synchronized
    fun play(context: Context) {
        val app = context.applicationContext
        // A frozen app is silent even when a message somehow arrives: the owner asked for "dead
        // until I turn it off", and a phone that beeps during that has not frozen anything.
        if (AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.RECEIVE_ALERT)) return
        // Never overlap with a call ringing: two sounds at once is how people miss both.
        if (RingPlayer.isRinging()) return
        runCatching { player?.release() }
        player = null
        val resource = app.resources.getIdentifier(SOUND, "raw", app.packageName)
        if (resource == 0) return
        val created = runCatching {
            MediaPlayer().apply {
                val descriptor = app.resources.openRawResourceFd(resource) ?: return@runCatching null
                descriptor.use { setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(if (alarmStreamIsTheOnlyOne(app)) AudioAttributes.USAGE_ALARM
                        else AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                isLooping = false
                prepare()
                start()
            }
        }.getOrNull() ?: return
        player = created
        // Release as soon as it has played, so a message does not hold an audio focus it no longer
        // needs. Polling once is enough for a sound this short.
        created.setOnCompletionListener { finished ->
            runCatching { finished.release() }
            if (player === finished) player = null
        }
    }

    private fun alarmStreamIsTheOnlyOne(app: Context): Boolean {
        val audio = app.getSystemService(AudioManager::class.java) ?: return true
        val notificationMax = audio.getStreamMaxVolume(AudioManager.STREAM_NOTIFICATION)
        val alarmMax = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
        // A television typically reports nothing usable for notifications but does have an alarm
        // stream. Prefer the notification stream whenever it is a real, audible choice.
        return notificationMax == 0 || (alarmMax > 0 && audio.getStreamVolume(AudioManager.STREAM_NOTIFICATION) == 0)
    }

    @Synchronized
    fun stop() {
        val current = player ?: return
        player = null
        runCatching { if (current.isPlaying) current.stop() }
        runCatching { current.release() }
    }
}
