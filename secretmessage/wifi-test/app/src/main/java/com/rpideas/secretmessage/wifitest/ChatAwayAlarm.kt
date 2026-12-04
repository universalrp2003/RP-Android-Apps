package com.rpideas.secretmessage.wifitest

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/** Best-effort wake during sleep. No chat ID or other private data is placed in the alarm. */
internal object ChatAwayAlarm {
    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 57, Intent(context, ChatAwayReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun schedule(context: Context, since: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val deadline = if (since > Long.MAX_VALUE - ChatAwayPolicy.AWAY_LIMIT_MS) Long.MAX_VALUE else since + ChatAwayPolicy.AWAY_LIMIT_MS
        // Inexact and subject to Doze/OEM scheduling; the in-process poll and resume also check.
        runCatching { alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, pending(context)) }
    }
    fun cancel(context: Context) {
        runCatching { context.getSystemService(AlarmManager::class.java)?.cancel(pending(context)) }
    }
}

/** A stale alarm can only trigger a fresh policy check; it can never end a new session directly. */
class ChatAwayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        WifiChat.existing()?.checkChatAway(SystemClock.elapsedRealtime())
    }
}
