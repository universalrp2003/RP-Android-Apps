package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.content.Intent
import android.app.PendingIntent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/**
 * A voice note or file that finished arriving while the chat was closed.
 *
 * Voice notes are the case the owner called out: a WhatsApp voice message shows up as a
 * notification and can be played without hunting for the chat first. Adding a *play* action here
 * would mean opening the audio from a screen the person is not looking at, so this notification
 * opens the chat with the voice note already presented there, which is the honest version of the
 * same behaviour. The file name is never shown: "Voice message" or "File received" is all a lock
 * screen may say.
 *
 * Like the chat message alert this is one notice, not a ring, and it is silent about content.
 */
internal object ArrivedAttachment {
    private const val ID = 45
    private const val OFFER_ID = 46

    /** Generic, private alert only; accepting still requires the chat's explicit Receive button. */
    fun request(context: Context) {
        val app = context.applicationContext
        if (!ChatNotification.allowed(app) || AppSwitches.blocked(AppSwitches.frozen(app), AppSwitches.Action.RECEIVE_ALERT)) return
        ChatNotification.ensureMessageChannel(app)
        val open = PendingIntent.getActivity(app, 8,
            Intent(app, WifiTestActivity::class.java).setAction(ChatNotification.ACTION_OPEN_INBOX)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = NotificationCompat.Builder(app, ChatNotification.CHANNEL_MESSAGES)
            .setSmallIcon(NotificationAppearance.icon(app))
            .setContentTitle(NotificationAppearance.title(app))
            .setContentText(tr("A file is waiting for your approval."))
            .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE).setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setTimeoutAfter(600_000L).build()
        runCatching { NotificationManagerCompat.from(app).notify(OFFER_ID, notification) }
    }

    fun cancelRequest(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(OFFER_ID) }
    }

    fun announce(context: Context, voice: Boolean, name: String) {
        val app = context.applicationContext
        if (!ChatNotification.allowed(app)) return
        val open = PendingIntent.getActivity(
            app, 6,
            Intent(app, WifiTestActivity::class.java)
                .setAction(ChatNotification.ACTION_OPEN_INBOX)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val discreet = NotificationAppearance.discreet(app)
        val text = when {
            discreet -> tr("New item received")
            voice -> tr("Voice message received")
            else -> tr("File received")
        }
        // One tone for one arrival, and the channel itself is silent: the same rule as a message.
        MessageAlert.play(app)
        val notification = NotificationCompat.Builder(app, ChatNotification.CHANNEL_MESSAGES)
            .setSmallIcon(NotificationAppearance.icon(app))
            .setContentTitle(NotificationAppearance.title(app))
            .setContentText(text)
            // A file name can carry a person's name or a document title, so it is not put here.
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(false)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setTimeoutAfter(300_000L)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(ID, notification) }
    }

    fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(ID) }
    }
}
