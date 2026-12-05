package com.rpideas.secretmessage.wifitest

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock

/**
 * The ring has to end by itself.
 *
 * Before this existed, `Rings.ANSWER_WINDOW_MILLIS` was enforced only by two places that happened to
 * call `expired()`: the chat screen's Compose effect, which runs only while that screen is on, and
 * the answer/decline path. With the app on another screen, on a television, or closed, nothing ever
 * asked — so `RingPlayer` looped on the alarm stream forever. The owner reported exactly that: a
 * call that was never picked up rang and rang.
 *
 * An alarm is used rather than a Handler because the process may be killed and restarted between
 * the ring and its deadline; a handler dies with the process and the sound would stop with it while
 * the notification stayed. `setAndAllowWhileIdle` keeps it working after Doze.
 */
internal object RingDeadline {
    private const val REQUEST_CODE = 63

    private fun pending(context: Context, ringId: String): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_CODE,
        Intent(context, RingDeadlineReceiver::class.java)
            .setAction(ACTION_EXPIRE)
            .putExtra(EXTRA_RING_ID, ringId),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Stop ringing [ringId] at its deadline, even if no screen ever opens. */
    fun schedule(context: Context, ringId: String, receivedAtElapsed: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        // A small margin past the window, so the receiver always sees "at or past" rather than a
        // hair early after a Doze wake.
        val remaining = (receivedAtElapsed + Rings.ANSWER_WINDOW_MILLIS + 250L - SystemClock.elapsedRealtime())
            .coerceAtLeast(0L)
        val deadline = if (SystemClock.elapsedRealtime() > Long.MAX_VALUE - remaining) Long.MAX_VALUE
        else SystemClock.elapsedRealtime() + remaining
        runCatching {
            alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, deadline, pending(context, ringId))
        }
    }

    fun cancel(context: Context, ringId: String) {
        runCatching {
            context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, ringId))
        }
    }

    const val ACTION_EXPIRE = "com.rpideas.secretmessage.RING_DEADLINE"
    const val EXTRA_RING_ID = "ring_id"
}

/**
 * A stale alarm must never silence a *newer* ring, so the id is checked before anything is stopped.
 */
class RingDeadlineReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != RingDeadline.ACTION_EXPIRE) return
        val ringId = intent.getStringExtra(RingDeadline.EXTRA_RING_ID) ?: return
        Rings.expire(context.applicationContext, ringId, SystemClock.elapsedRealtime())
    }
}
