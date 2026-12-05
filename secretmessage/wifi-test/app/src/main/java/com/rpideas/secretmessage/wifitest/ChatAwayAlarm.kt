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

    /**
     * The repeating tick that asks the liveness question while "Start on restart" is on.
     *
     * Reuses the same receiver, so there is one alarm class to reason about and no new broadcast.
     * The interval is the presence poll's own 45 seconds: asking more often costs battery and
     * asking less often makes the three-minute limit approximate.
     */
    fun scheduleLiveness(context: Context) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        runCatching {
            alarms.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + LIVENESS_INTERVAL_MILLIS,
                pending(context),
            )
        }
    }

    private const val LIVENESS_INTERVAL_MILLIS = 45_000L
}

/**
 * A stale alarm can only trigger a fresh policy check; it can never end a new session directly.
 *
 * Both questions are asked here, and both are rules rather than timers: the away check ends a chat
 * the person has left (only when they asked for that), and the liveness check ends a chat whose
 * other phone has stopped answering (also only when they asked for that).
 */
class ChatAwayReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val session = WifiChat.existing() ?: return
        val now = SystemClock.elapsedRealtime()
        session.checkChatAway(now)
        session.checkPeerLiveness(now)
        // Keep asking while there is a chat to ask about and the switch is still on.
        if (session.isOpen() && AppSwitches.stopOnRestart(context)) ChatAwayAlarm.scheduleLiveness(context)
    }
}
