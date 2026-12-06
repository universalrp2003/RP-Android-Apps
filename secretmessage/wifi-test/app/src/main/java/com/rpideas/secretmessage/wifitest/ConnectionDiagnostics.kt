package com.rpideas.secretmessage.wifitest

import android.content.Context
import kotlin.concurrent.thread

/**
 * What the doorbell says about the other phone right now.
 *
 * Top-level, and free of Android, because it is an input to the connection diagram — and the
 * diagram's rules are unit-tested without a device.
 */
internal enum class Reach { CHECKING, ONLINE, OFFLINE, UNKNOWN }

/**
 * The "check the connection" button. It answers the two questions the owner actually asked:
 *
 *  1. **Is the other phone reachable right now?** — asked by ringing that phone's doorbell and
 *     reading the relay's answer. It repeats on its own (auto ping) so a phone that goes offline
 *     is noticed without the owner pressing anything.
 *  2. **How are the two phones actually connected?** — which path the chat took, how long the
 *     relay took, and whether voice or video ever found a media path. Messages arriving proves
 *     nothing about calls, which is the mistake this screen exists to stop.
 *
 * Nothing here is logged or stored. The reachability probe sends only the already-published
 * doorbell presence request, from this phone, the same as the app does when it rings a phone.
 */
internal class ConnectionDiagnostics(private val context: Context) {
    private val app = context.applicationContext

    data class Snapshot(
        val reach: Reach = Reach.UNKNOWN,
        val facts: ConnectionFacts = ConnectionFacts(),
        val lastCheckedAtMillis: Long = 0L,
        val autoPing: Boolean = true,
    )

    /**
     * Ask the relay whether [inboxId]'s phone is ready. Blocking; call it from a worker.
     * Returns [Reach.UNKNOWN] when this phone cannot reach the relay at all, which is a different
     * problem from the other phone being offline and must not be reported as "offline".
     */
    fun check(inboxId: String?): Reach {
        if (inboxId.isNullOrBlank()) return Reach.UNKNOWN
        if (Doorbell.link.value == Doorbell.Link.OFF) return Reach.UNKNOWN
        return when (Doorbell.presence(inboxId)) {
            Doorbell.Presence.ONLINE -> Reach.ONLINE
            Doorbell.Presence.OFFLINE -> Reach.OFFLINE
            Doorbell.Presence.UNKNOWN -> Reach.UNKNOWN
        }
    }

    /** One automatic pass while the screen is open: refresh reachability, keep the rest as known. */
    fun autoCheck(inboxId: String?, onResult: (Reach) -> Unit) {
        thread(name = "connection-diag", isDaemon = true) {
            val reach = runCatching { check(inboxId) }.getOrDefault(Reach.UNKNOWN)
            runCatching { onResult(reach) }
        }
    }

    /** Whether the diagnostics screen can say anything meaningful about reachability yet. */
    fun ready(inboxId: String?): Boolean = !inboxId.isNullOrBlank() && Doorbell.link.value != Doorbell.Link.OFF

    companion object {
        /** How often the reachability line refreshes itself while the screen is open. */
        const val AUTO_PING_MILLIS = 20_000L

        /**
         * The chat path, as plain words. Kept here rather than in the composable so a test can
         * assert the same text the owner will read.
         */
        fun pathLabel(facts: ConnectionFacts): String = when {
            facts.sameWifi -> tr("Same Wi-Fi (direct, no relay)")
            facts.verifiedRelayChat || facts.relayPairedMillis != null -> tr("Internet relay (encrypted end to end)")
            facts.relayConnectedMillis != null -> tr("Internet relay, waiting for the other phone")
            facts.relayEnded != null -> tr("Internet relay, did not connect")
            else -> tr("No confirmed chat path on this phone")
        }

        /** What to do about it, in one line. Empty when there is nothing to fix. */
        fun headline(reach: Reach, facts: ConnectionFacts): String = when (reach) {
            Reach.ONLINE -> tr("The other phone is reachable now.")
            Reach.OFFLINE -> tr("The other phone is not reachable now. It will get your request when it reconnects.")
            Reach.CHECKING -> tr("Checking…")
            Reach.UNKNOWN -> tr("Reachability unknown: this phone may be offline.")
        }

        fun mediaLabel(outcome: ConnectionFacts.MediaOutcome): String = when (outcome) {
            ConnectionFacts.MediaOutcome.NOT_TRIED -> tr("not tried")
            ConnectionFacts.MediaOutcome.CONNECTED -> tr("connected")
            ConnectionFacts.MediaOutcome.FAILED_NO_PATH -> tr("no media path (STUN only, no TURN)")
            ConnectionFacts.MediaOutcome.FAILED_TIMEOUT -> tr("timed out")
            ConnectionFacts.MediaOutcome.FAILED_PERMISSION -> tr("Android permission refused")
            ConnectionFacts.MediaOutcome.FAILED_OTHER -> tr("failed, cause not confirmed")
        }
    }
}
