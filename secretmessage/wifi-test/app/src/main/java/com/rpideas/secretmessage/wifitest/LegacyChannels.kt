package com.rpideas.secretmessage.wifitest

import android.app.NotificationManager
import android.content.Context

/**
 * One-time cleanup of notification channels this app no longer uses.
 *
 * Android does not let an app change a channel's sound once the channel exists: a person's own
 * choice wins, which is right. So the only way to stop the message channel double-sounding with
 * the app's own tone was to create it under a new id ([ChatNotification.CHANNEL_MESSAGES]) and
 * delete the old, sounding one here.
 *
 * This deliberately lives outside [ChatNotification]: that file must never delete a channel, so a
 * future change cannot quietly reset everybody's sound choice. All this file may do is remove a
 * channel id that is no longer used anywhere.
 */
internal object LegacyChannels {
    /** Ids that older versions created and this one does not. Deleting one loses nothing. */
    private val obsolete = listOf(ChatNotification.CHANNEL_MESSAGES_LEGACY)

    fun drop(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        obsolete.forEach { id -> runCatching { manager.deleteNotificationChannel(id) } }
    }
}
