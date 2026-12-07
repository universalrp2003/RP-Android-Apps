package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * One notification surface for "something happened while you were not in the chat".
 *
 * The owner asked for two things that used to be conflated:
 *
 *  1. **Messages and voice notes announce themselves** without opening the chat, and disappear
 *     according to the selected lifetime.
 *  2. **A call is not a message.** A chat request must ring *continuously* until answered, declined
 *     or expired — a single notification chirp is not a ringing phone.
 *
 * So there are two channels with different behaviour, and the code keeps them apart on purpose:
 *
 *  - `messages` — one alert per arrival, then silence. Never repeats.
 *  - `chat_calls` — a call. Re-alerts on a loop for the length of the ring window, using a call
 *    ringtone, and keeps ringing while the phone is on the lock screen.
 *
 * Neither channel ever shows message text or a name on the lock screen; both respect the discreet
 * setting. The words are in the chat, not on the lock screen.
 */
internal object ChatNotification {
    /** Shared with [Rings] so a missed call lands on the same, already-created channel. */
    /**
     * The message channel, silent by design.
     *
     * Android remembers a channel's sound even after the code changes, so the id carries the
     * promise: a channel ending in `_silent` created with no sound is the only way an existing
     * install stops double-sounding. The old `chat_messages` channel is deleted on the next start
     * so the phone's notification settings do not show two message channels.
     */
    internal const val CHANNEL_MESSAGES = "chat_messages_silent"

    /**
     * The channel id used before 1.3.1. It is only ever *deleted* (see [LegacyChannels]), never
     * created: this file's rule is that it never deletes a channel of its own, because resetting a
     * channel would undo the sound a person chose.
     */
    internal const val CHANNEL_MESSAGES_LEGACY = "chat_messages"
    // Deliberately the id the old RingNotifier used: a call channel is a call channel, and keeping
    // the id means an existing user keeps the sound they already chose for calls instead of getting
    // a new, silent channel after an update.
    const val CHANNEL_CALLS = "chat_requests"
    private const val ID_MESSAGES = 43
    private const val ID_CALL = 44

    /** Announce arrived messages, with how long they will last. Replaces the previous message alert. */
    /**
     * @param alert false for a countdown refresh of an alert already posted. The sweeper updates the
     *   remaining time every second; without this, each update would re-alert and the sound would
     *   repeatedly alert for the lifetime of the message.
     */
    fun showMessages(context: Context, count: Int, remainingMillis: Long, from: String?, alert: Boolean = true) {
        if (count <= 0) { cancelMessages(context); return }
        // One sound, and it is the app's own chosen tone — played here, always, not only when the
        // phone cannot show a notification.
        //
        // Before, the tone played only on a device that could not post a notification, and the
        // notification channel made its own sound. So a normal phone heard Android's notification
        // sound for every message and the chosen tone almost never; on top of that the channel
        // also vibrated. The owner put it plainly: "Android already giving notification for
        // message so this one makes double notification sound". The channel is now silent
        // (CHANNEL_MESSAGES) and this is the single sound the person hears.
        if (alert) MessageAlert.play(context)
        if (!allowed(context)) return
        val app = context.applicationContext
        ensureChannel(app, CHANNEL_MESSAGES, call = false)
        val discreet = NotificationAppearance.discreet(app)
        val open = PendingIntent.getActivity(
            app, 3,
            Intent(app, WifiTestActivity::class.java)
                .setAction(ACTION_OPEN_INBOX)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val publicVersion = NotificationCompat.Builder(app, CHANNEL_MESSAGES)
            .setSmallIcon(NotificationAppearance.icon(app))
            .setContentTitle(NotificationAppearance.title(app))
            .setContentText(tr("New notification"))
            .build()
        val notification = NotificationCompat.Builder(app, CHANNEL_MESSAGES)
            .setSmallIcon(NotificationAppearance.icon(app))
            .setContentTitle(NotificationAppearance.title(app))
            .setContentText(AwayInbox.notificationText(count, remainingMillis, discreet, from))
            .setContentIntent(open)
            // Updates change the countdown every second, so only the first post may alert.
            .setOnlyAlertOnce(!alert)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
            .setTimeoutAfter(remainingMillis.coerceAtLeast(1_000L))
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(ID_MESSAGES, notification) }
    }

    fun cancelMessages(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID_MESSAGES) }
    }

    /**
     * Start or refresh a *call* alert. Unlike a message this repeats: [startRinging] schedules a
     * re-alert every few seconds and plays a ringtone until [stopRinging] or the ring window ends.
     */
    fun showCall(context: Context, ring: IncomingRing) {
        val app = context.applicationContext
        // A frozen phone neither rings nor notifies. Refusing here covers the case a ring somehow
        // arrives at a frozen app: the invitation stays pending and appears when freeze is lifted.
        if (AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.RECEIVE_CALL_ALERT)) return
        // Ringing and notifying are two different abilities. A television cannot show a notification
        // at all, and a phone can have notifications switched off — neither should make a call
        // silent. The sound is started below regardless; only the notification is skipped.
        val canNotify = allowed(app)
        if (canNotify) ensureChannel(app, CHANNEL_CALLS, call = true)
        val open = IncomingCallSurface.intent(app, ring.id)
        val fullScreen = PendingIntent.getActivity(
            app, 4, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(app, CHANNEL_CALLS)
            .setSmallIcon(NotificationAppearance.icon(app))
            .setContentTitle(NotificationAppearance.title(app))
            .setContentText(tr("Incoming chat call"))
            .setContentIntent(fullScreen)
            .setFullScreenIntent(fullScreen, true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(Rings.ANSWER_WINDOW_MILLIS)
            .addAction(0, tr("Answer"), fullScreen)
        builder.addAction(0, tr("Decline"), PendingIntent.getActivity(
            app, 5,
            Intent(app, WifiTestActivity::class.java).setAction(ACTION_DECLINE_CALL)
                .putExtra(RingNotifier.EXTRA_RING_ID, ring.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        ))
        if (canNotify) {
            runCatching { NotificationManagerCompat.from(app).notify(ID_CALL, builder.build()) }
        }
        // A TV has no shade and some phones refuse notifications; both must still hear the call.
        startRinging(app)
    }

    /**
     * Continuous ring. Delegated to [RingPlayer], which uses a media player on the alarm stream so a
     * television with no ringtone and no notification shade still makes a sound.
     */
    private fun startRinging(context: Context) {
        RingPlayer.start(context)
    }

    fun isRinging(): Boolean = RingPlayer.isRinging()

    /**
     * Silence the phone. Called on decline, on answer, and when a request expires, so a call can
     * never leave a ringtone running with nothing on screen to answer.
     */
    fun stopRinging(context: Context) {
        RingPlayer.stop()
        runCatching { NotificationManagerCompat.from(context).cancel(ID_CALL) }
    }

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    /** Creates the call channel if it does not exist. Safe to call repeatedly; never resets sound. */
    fun ensureCallChannel(context: Context) = ensureChannel(context.applicationContext, CHANNEL_CALLS, call = true)

    /**
     * The ordinary message channel. A chat request uses it so it sounds like a message and not like
     * a telephone, without duplicating the channel that text messages already use.
     */
    fun ensureMessageChannel(context: Context) = ensureChannel(context.applicationContext, CHANNEL_MESSAGES, call = false)

    private fun ensureChannel(context: Context, id: String, call: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val discreet = NotificationAppearance.discreet(context)
        val channel = NotificationChannel(
            id,
            when {
                call -> if (discreet) "Call alerts" else tr("Chat calls")
                discreet -> "Message alerts"
                else -> tr("Chat messages")
            },
            if (call) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = when {
                call -> tr("Rings continuously while someone is trying to reach you.")
                else -> tr("Says a message arrived and how long it will last. Never shows the words.")
            }
            if (call) {
                // A silent call channel would defeat the purpose, so this channel asks for sound.
                // It uses the app's own ring tone, the same one the voice-call alert already plays,
                // so the chat call and the voice call do not sound like two different products.
                // Android keeps a user's chosen sound, so this only decides the first default.
                setSound(
                    Uri.parse("android.resource://${context.packageName}/raw/secret_message_ring"),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                enableVibration(true)
            } else {
                // A message must make exactly one sound, and that sound is the app's chosen tone,
                // played by MessageAlert. A sounding channel made Android play its own notification
                // sound on top of it — the owner's "Android already gives a notification for the
                // message, so this makes a double sound". Android keeps a user's earlier choice for
                // an existing channel id, so the channel is created under a new id rather than
                // edited: see MESSAGE_CHANNEL_SILENT.
                setSound(null, null)
            }
        }
        runCatching { manager.createNotificationChannel(channel) }
    }

    const val ACTION_OPEN_INBOX = "com.rpideas.secretmessage.OPEN_INBOX"
    const val ACTION_DECLINE_CALL = "com.rpideas.secretmessage.DECLINE_CALL"
}
