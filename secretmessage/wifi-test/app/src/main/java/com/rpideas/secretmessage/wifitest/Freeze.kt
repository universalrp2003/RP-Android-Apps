package com.rpideas.secretmessage.wifitest

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper

/**
 * The thing that actually happens when Freeze is switched: this phone lets go of everything.
 *
 * [AppSwitches] decides whether an action is allowed; this class performs the letting-go that
 * turning the switch on requires. Keeping the two apart means the rule can be tested and the
 * side effects stay in one short list, which is the only way "it is dead until I turn it off" can
 * be checked by reading.
 *
 * What freezing does, in order of what would otherwise keep talking to the network:
 *  1. Any open chat is ended, which releases the relay socket and the one-chat-at-a-time block.
 *  2. Ready mode is turned off, so the doorbell stops advertising and the foreground notification
 *     is removed by the service's own check.
 *
 * What it deliberately does not do: delete anything. Message history, remembered phones and the
 * identity key all stay, so turning Freeze off restores the app exactly as it was. Deleting on a
 * switch would be a trap — the owner asked for quiet, not for a wipe.
 */
internal object Freeze {
    /**
     * What was given up, so switching Freeze off can put it back.
     *
     * In memory only: process death forgets it, which is correct. A frozen app that comes back after
     * Android kills it must not silently un-freeze itself, so the switches in [AppSwitches] stay the
     * only truth.
     */
    private var wasReady = false
    private var endedChat = false

    /** Applies the freeze now. Safe to call when already frozen. */
    fun apply(context: Context) {
        val app = context.applicationContext
        // Freeze stops the chat, calls and background work, but it does not erase the person's
        // persisted TURN choice. New calls remain blocked until Freeze is lifted.
        wasReady = wasReady || ReadyMode.enabled(app)
        val session = WifiChat.existing()
        endedChat = session?.isOpen() == true
        runCatching {
            // End the chat first: the relay socket, any in-flight ring and the microphone all hang
            // off it, so releasing it is most of the freeze.
            if (endedChat) session?.endChat()
        }
        // Ready mode off is what stops the doorbell and the notification. It is a separate switch
        // from Freeze so that turning Freeze off can put the person's own choice back.
        runCatching { ReadyMode.setEnabled(app, false) }
        runCatching { ChatConnectionService.stop(app) }
        // Anything already sounding stops now. Without this a ring or a message tone that started
        // a second before the switch was touched would keep going, and "dead" would be audible.
        runCatching { ChatNotification.stopRinging(app) }
        runCatching { AndroidIncomingVoiceAlert.silenceAll() }
        // The held-message notification too: freeze must leave the shade as empty as the app.
        runCatching { ChatNotification.cancelMessages(app) }
    }

    /** Puts back what [apply] gave up, and nothing it did not. */
    fun lift(context: Context) {
        val app = context.applicationContext
        runCatching {
            if (wasReady) ReadyMode.setEnabled(app, true)
        }
        wasReady = false
        endedChat = false
    }

    /**
     * Leaves the app's screens, so a half-drawn chat cannot look alive while frozen.
     *
     * Called from the activity, which is the only place that can move a task. Home is used rather
     * than finish(), so the app is left the way the person would leave it themselves and can be
     * come back to.
     */
    fun leaveScreen(activity: Activity) {
        runCatching { activity.moveTaskToBack(true) }
    }

    /**
     * The screen this context belongs to, if any.
     *
     * Compose hands out a context that may be wrapped, so a plain cast to the activity can quietly
     * return null and the "leave the screen" step would never run. Unwrapping is the difference
     * between a working behaviour and a silently missing one.
     */
    fun activityOf(context: Context): Activity? {
        var current: Context? = context
        while (current is ContextWrapper) {
            if (current is Activity) return current
            current = current.baseContext
        }
        return current as? Activity
    }

    /** True while the app is frozen, for the callers that need a cheap check. */
    fun isFrozen(context: Context): Boolean = AppSwitches.frozen(context)
}
