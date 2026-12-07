package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.rpideas.secretmessage.preview.chat.OutboundPurge
import com.rpideas.secretmessage.preview.model.DecryptedChatPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Keeps the away inbox honest: updates the notification's countdown, and when an item reaches
 * its selected lifetime removes it and attempts a peer-bound purge only after local persistence.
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
    private var alerted: Set<Pair<String, String>> = emptySet()
    /** Purges leave the main thread here; they suspend on the socket. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun start(context: Context) {
        app = context.applicationContext
        if (running) return
        running = true
        handler.postDelayed(tick, TICK_MILLIS)
    }

    fun stop() {
        running = false
        handler.removeCallbacks(tick)
        alerted = emptySet()
        app = null
    }

    private val tick = object : Runnable {
        override fun run() {
            val context = app ?: return
            val now = SystemClock.elapsedRealtime()
            val expired = AwayInbox.sweep(now)
            // Tell the sender to drop its copy, so an unread message does not linger on their phone.
            if (expired.isNotEmpty()) {
                // The dispatch suspends on the socket, so it runs off the sweep's main-thread tick;
                // the entries are already gone from the inbox either way.
                scope.launch {
                    expired.filter { it.persisted }.forEach { entry ->
                        runCatching { OutboundPurge.dispatch(entry.fromPeerPin, DecryptedChatPayload.PurgeNowSync(entry.id)) }
                    }
                }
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
            val ids = entries.map { it.fromPeerPin to it.id }.toSet()
            val hasNew = !alerted.containsAll(ids)
            alerted = ids
            ChatNotification.showMessages(
                context = context,
                count = entries.size,
                remainingMillis = soonest,
                from = if (entries.size == 1) label else null,
                alert = hasNew,
            )
            // Day-long lifetimes must not wake and rewrite the notification every second.
            handler.postDelayed(this, if (soonest > 60_000L) 60_000L else TICK_MILLIS)
        }
    }
}

