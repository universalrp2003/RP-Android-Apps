package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.rpideas.secretmessage.preview.model.DecryptedChatPayload

/**
 * Keeps the away inbox honest: updates the notification's countdown, and when an item reaches
 * 300 seconds removes it and asks the sender to purge their copy too.
 *
 * Runs only while there is something to sweep, on the main thread, in memory. It is not a service
 * and does not wake the phone; if the process dies the entries are gone, which is the correct
 * outcome for a message that was never read.
 */
internal object AwayInboxSweeper {
    private const val TICK_MILLIS = 1_000L

    private val handler = Handler(Looper.getMainLooper())
    private var running = false
    private var app: Context? = null
    /** Which items have already made a sound, so a countdown tick is silent and an arrival is not. */
    private var alerted: Set<String> = emptySet()

    fun start(context: Context) {
        app = context.applicationContext
        if (running) return
        running = true
        handler.postDelayed(tick, TICK_MILLIS)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
        app = null
    }

    private val tick = object : Runnable {
        override fun run() {
            val context = app ?: return
            val now = SystemClock.elapsedRealtime()
            val expired = AwayInbox.sweep(now)
            // Tell the sender to drop its copy, so an unread message does not linger on their phone.
            for (entry in expired) {
                runCatching { AwayInboxPurge.dispatch(DecryptedChatPayload.PurgeNowSync(entry.id)) }
            }
            val entries = AwayInbox.entries.value
            if (entries.isEmpty()) {
                ChatNotification.cancelMessages(context)
                alerted = emptySet()
                running = false
                app = null
                return
            }
            // The nearest deadline drives both the countdown and the next expiry.
            val soonest = entries.minOf { it.remainingMillis(now) }
            val label = entries.lastOrNull()?.fromLabel
            // Alert only when something new has actually arrived; the per-second countdown update
            // must never re-sound, or the phone would chirp for the whole lifetime.
            val ids = entries.map { it.id }.toSet()
            val hasNew = !ids.containsAll(alerted)
            alerted = ids
            ChatNotification.showMessages(
                context = context,
                count = entries.size,
                remainingMillis = soonest,
                from = if (entries.size == 1) label else null,
                alert = hasNew,
            )
            handler.postDelayed(this, TICK_MILLIS.coerceAtMost(soonest.coerceAtLeast(1_000L)))
        }
    }
}

/**
 * How an expiry reaches the sender. Kept as its own object so the sweeper does not need a session
 * reference, and so a test can install a probe without starting Android.
 *
 * Without a connected dispatch, an expired item is removed from this phone only. That is a
 * deliberate safe default: failing to purge is better than crashing the sweep and leaving the
 * countdown stuck.
 */
internal object AwayInboxPurge {
    private var send: ((DecryptedChatPayload) -> Boolean)? = null

    fun connect(dispatch: (DecryptedChatPayload) -> Boolean) {
        send = dispatch
    }

    fun dispatch(payload: DecryptedChatPayload): Boolean = send?.invoke(payload) ?: false

    /** Tests only: forget the connected transport. */
    fun reset() {
        send = null
    }
}
