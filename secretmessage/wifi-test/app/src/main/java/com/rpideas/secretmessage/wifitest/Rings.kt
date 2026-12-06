package com.rpideas.secretmessage.wifitest

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** A chat request from a remembered phone, waiting for this person to answer. */
internal data class IncomingRing(val id: String, val invite: RingInvite, val receivedAtElapsed: Long) {
    fun expired(nowElapsed: Long = SystemClock.elapsedRealtime()): Boolean = nowElapsed - receivedAtElapsed > Rings.ANSWER_WINDOW_MILLIS
}

/**
 * Chat requests that arrived at this phone's doorbell. The notification never shows who is calling
 * (owner choice: the name only after unlocking); the app shows the name. Room and token stay in
 * this process: the notification refers to a request by a random ID, so another app cannot make
 * this app join a room of its choosing.
 */
internal object Rings {
    /** The caller waits three minutes; the request expires a little earlier. */
    const val ANSWER_WINDOW_MILLIS = 170_000L

    private val mutablePending = MutableStateFlow<IncomingRing?>(null)
    val pending: StateFlow<IncomingRing?> = mutablePending.asStateFlow()

    /** Counts for the copied report (no names, no content). */
    @Volatile
    var shownCount = 0
        private set

    @Volatile
    var answeredCount = 0
        private set

    @Volatile
    var bothCallingCount = 0
        private set

    @Volatile
    var busyCount = 0
        private set

    /** Requests the caller withdrew while this phone was still ringing. */
    @Volatile
    var cancelledCount = 0
        private set

    /** Handles a ring from the relay; returns false if it was not a valid ring from a remembered phone. */
    fun received(context: Context, ring: ByteArray): Boolean {
        val invite = Contacts.book(context).openRing(ring, System.currentTimeMillis()) ?: return false
        val session = WifiChat.session(context)
        val incoming = IncomingRing(IdentityStore.randomHex(8), invite, SystemClock.elapsedRealtime())
        if (invite.kind == RingKind.CANCEL) {
            // The caller gave up. Stop at once rather than waiting for this phone's own window.
            // Only a withdrawal for the ring actually showing is acted on, so a late or replayed
            // one cannot silence a request that has just arrived.
            val current = mutablePending.value
            if (current != null && current.invite.contact.deviceId == invite.contact.deviceId) {
                cancelledCount++
                dismiss(context)
            }
            return true
        }
        when (session.ringDecision(invite.contact.deviceId, invite.kind)) {
            RingPolicy.Decision.SHOW, RingPolicy.Decision.SHOW_WHILE_CONNECTED -> {
                shownCount++
                mutablePending.value = incoming
                // A phone can always be told by its notification; a television cannot, so the app
                // asks to be brought to the front whenever a ring arrives and it is already running.
                RingPresentation.request(context)
                // A genuinely new request alerts again; cosmetic notification refreshes do not.
                RingNotifier.cancel(context.applicationContext)
                if (incoming.invite.kind == RingKind.CALL) {
                    // A call rings continuously, and the sound must stop by itself: nothing else
                    // enforces the window when no screen is open, which is the case on a television
                    // and with the app closed.
                    RingNotifier.show(context.applicationContext, incoming)
                    RingDeadline.schedule(context.applicationContext, incoming.id, incoming.receivedAtElapsed)
                } else {
                    // A chat request is a message, not a telephone call. The owner's complaint was
                    // exactly this: "the chat is ringing like a call". It gets one short, quiet
                    // tone and no continuous ring, and no full-screen takeover.
                    RingNotifier.chatRequest(context.applicationContext, incoming)
                }
            }
            RingPolicy.Decision.ANSWER_NOW -> {
                bothCallingCount++
                session.answerRing(incoming)
            }
            RingPolicy.Decision.KEEP_CALLING -> bothCallingCount++
            // A chat still starting cannot safely be replaced automatically.
            RingPolicy.Decision.BUSY -> busyCount++
        }
        return true
    }

    fun countAnswer() {
        answeredCount++
    }

    /** The waiting request with [id] (or any, if [id] is null) if it has not expired; it is then cleared. */
    fun take(context: Context, id: String?): IncomingRing? {
        val current = mutablePending.value ?: return null
        if (id != null && current.id != id) return null
        dismiss(context)
        return current.takeIf { !it.expired() }
    }

    fun dismiss(context: Context) {
        mutablePending.value?.let { RingDeadline.cancel(context.applicationContext, it.id) }
        mutablePending.value = null
        RingNotifier.cancel(context.applicationContext)
        ChatNotification.stopRinging(context.applicationContext)
    }

    /**
     * The ring's own deadline fired. Only the ring it names is stopped, so a stale alarm cannot
     * silence a ring that has just arrived.
     */
    fun expire(context: Context, ringId: String, now: Long) {
        val current = mutablePending.value ?: return
        // Only the ring this alarm was armed for. A stale alarm must not silence a newer one.
        if (current.id != ringId) return
        // `expired()` is strict (>), and an alarm may fire a millisecond early after a Doze wake.
        // Treating "at or past the window" as expired is what makes this the last word: otherwise
        // the alarm could fire, decide the ring had not expired yet, and never be rescheduled —
        // which is the very bug this exists to fix.
        if (now - current.receivedAtElapsed < Rings.ANSWER_WINDOW_MILLIS) return
        dismiss(context)
        // A ring nobody answered is a missed call, and saying so is the honest end to it. The
        // wording is already used for the notification so the two agree.
        runCatching { RingNotifier.missed(context) }
    }
}

/**
 * What a phone does with a call that arrives, from its own state. In the 1.1.0 phone test both
 * phones tapped Chat at about the same time, and each waited for the other while ignoring the
 * other's call. Now the phone with the lower device ID joins the other's call and the other keeps
 * waiting for it, so the two phones decide the same way without talking to each other.
 */
internal object RingPolicy {
    enum class Decision {
        /** Show the request: dialog, banner and notification. */
        SHOW,

        /** Notify even while busy; answering explicitly replaces the connected chat. */
        SHOW_WHILE_CONNECTED,

        /** Both phones are calling each other and this one has the lower device ID: join the other's call. */
        ANSWER_NOW,

        /** Both phones are calling each other and this one has the higher device ID: the other phone joins. */
        KEEP_CALLING,

        /** A chat is starting or open: the caller hears no answer. */
        BUSY,
    }

    fun decide(state: ConnectionState, running: Boolean, calling: String?, caller: String, own: String?,
               kind: RingKind = RingKind.CALL): Decision =
        when (state) {
            is ConnectionState.Idle -> when {
                running -> Decision.BUSY
                // A chat request to a phone that is doing nothing is a chat waiting to happen, and
                // the owner asked for both phones online to open it straight away. Asking "may I
                // chat?" first is a step WhatsApp does not have and the owner does not want. A call
                // is different: it takes over the screen and plays a ring, so it still asks.
                kind == RingKind.CHAT -> Decision.ANSWER_NOW
                else -> Decision.SHOW
            }
            is ConnectionState.Hosting -> when {
                // Someone already joined this phone's room; the chat is starting.
                state.link == RelayText.PAIRED -> Decision.BUSY
                state.stopping -> Decision.SHOW
                calling == caller && own != null -> if (own < caller) Decision.ANSWER_NOW else Decision.KEEP_CALLING
                else -> Decision.SHOW
            }
            is ConnectionState.Connected -> Decision.SHOW_WHILE_CONNECTED
            else -> Decision.BUSY
        }
}

internal object RingNotifier {
    const val ACTION_ANSWER = "com.rpideas.secretmessage.ANSWER_RING"
    const val EXTRA_RING_ID = "ring_id"
    private val CHANNEL_ID get() = ChatNotification.CHANNEL_CALLS
    private const val NOTIFICATION_ID = 42

    /**
     * One incoming request, one notification.
     *
     * This used to build its own notification on its own channel, which meant a call produced two
     * alerts with two different sounds. The owner asked for chat and call alerts to look the same
     * and for a call to ring continuously, so the drawing and the ringing now live in one place
     * ([ChatNotification]) and this only forwards. [CHANNEL_ID] is kept for the settings link and
     * for upgrade, so an existing user is not sent back to a fresh, silent channel.
     */
    fun show(context: Context, ring: IncomingRing) {
        Tr.init(context)
        ChatNotification.showCall(context, ring)
    }

    /**
     * The channel is owned by [ChatNotification] now. It used to be built here with a different
     * sound from the call alert, so a call could play two different tones or none. One channel, one
     * owner, one sound.
     */
    private fun updateChannel(context: Context) {
        ChatNotification.ensureCallChannel(context)
    }

    /**
     * A chat request: one soft, short tone and a message notification.
     *
     * Deliberately not the call path. A call and a chat request arrive through the same doorbell, so
     * both used to produce the continuous ring and the full-screen answer screen — for a text chat.
     * This uses the message category, so it never rings, never takes over the screen, and looks like
     * what it is: someone wants to talk.
     */
    fun chatRequest(context: Context, ring: IncomingRing) {
        runCatching {
            Tr.init(context)
            ChatNotification.ensureMessageChannel(context.applicationContext)
            if (allowed(context)) {
                // Tapping opens the app; the request is answered there, not from the shade.
                val open = PendingIntent.getActivity(
                    context.applicationContext,
                    7,
                    IncomingCallSurface.intent(context.applicationContext, ring.id),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val notification = NotificationCompat.Builder(context, ChatNotification.CHANNEL_MESSAGES)
                    .setSmallIcon(NotificationAppearance.icon(context))
                    .setContentTitle(NotificationAppearance.title(context))
                    .setContentText(tr("Chat request"))
                    .setContentIntent(open)
                    .setCategory(NotificationCompat.CATEGORY_MESSAGE)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .build()
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }
    }

    /** The quiet end of a ring nobody answered. No sound: the ringing already stopped. */
    fun missed(context: Context) {
        runCatching {
            // No ring to open: a missed call opens the app, not a stale answer screen.
            val open = Intent(context.applicationContext, WifiTestActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val notification = NotificationCompat.Builder(context, ChatNotification.CHANNEL_MESSAGES)
                .setSmallIcon(NotificationAppearance.icon(context))
                .setContentTitle(NotificationAppearance.title(context))
                .setContentText(tr("Missed call"))
                .setContentIntent(PendingIntent.getActivity(
                    context.applicationContext, 6, open,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ))
                .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .build()
            if (allowed(context)) {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            }
        }
    }

    fun openSettings(context: Context) {
        updateChannel(context)
        val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }
    }

    fun refreshAppearance(context: Context) {
        updateChannel(context)
        Rings.pending.value?.takeIf { !it.expired() }?.let { show(context, it) }
    }

    fun cancel(context: Context) {
        ChatNotification.stopRinging(context)
        // 42 is the id older builds used for this notification. Cancelling it too means an update
        // cannot leave a stale, unanswerable call notification on the lock screen.
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
