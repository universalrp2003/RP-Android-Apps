package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.content.SharedPreferences
import com.rpideas.secretmessage.preview.BuildConfig

/**
 * The two switches that decided whether this app can act at all: Freeze, and Stop when the phone
 * stops answering.
 *
 * **Freeze** is the owner's "dead until I turn it back on": while it is on, nothing leaves the
 * phone, nothing is listened for, no microphone or camera is touched, and the app holds no
 * notification. That is a promise the app keeps in one place — [blocked] — rather than in each
 * screen remembering to check.
 *
 * **Stop when the phone stops answering** is the answer to the report "if chat not ended and one
 * phone presses Home, it goes silent with no call or message notified until the chat is opened
 * again". It defaults on in Phone to Phone, and remains off by default in Secret Message. When on, a chat whose other phone has stopped answering for [DEAD_AFTER_MILLIS]
 * is ended by *this* phone, which lifts the one-chat-at-a-time block so a new chat can start.
 *
 * Kept free of Android beyond the two preference reads so the rules themselves can be tested.
 */
internal object AppSwitches {
    const val FREEZE_ON = "freeze_on"
    const val STOP_ON_RESTART_ON = "stop_on_restart_on"

    /**
     * How long the other phone must have been unreachable before this phone ends the chat.
     *
     * Far longer than the 45-second presence poll, so one missed poll cannot end anything, and long
     * enough that a phone in a pocket with a sleeping radio is not judged dead by a single gap.
     */
    const val DEAD_AFTER_MILLIS = 3L * 60L * 1_000L

    /** Freeze is off unless the person turned it on; it must never start frozen. */
    fun frozen(prefs: SharedPreferences): Boolean = prefs.getBoolean(FREEZE_ON, false)

    /** Preserve an explicit saved choice; only Phone to Phone defaults this setting on. */
    internal fun defaultRestart(brand: String): Boolean = brand == "Phone to Phone"
    fun stopOnRestart(prefs: SharedPreferences): Boolean =
        prefs.getBoolean(STOP_ON_RESTART_ON, defaultRestart(BuildConfig.APP_BRAND))

    fun setFrozen(context: Context, frozen: Boolean) {
        preferences(context).edit().putBoolean(FREEZE_ON, frozen).apply()
    }

    fun setStopOnRestart(context: Context, enabled: Boolean) {
        preferences(context).edit().putBoolean(STOP_ON_RESTART_ON, enabled).apply()
    }

    fun frozen(context: Context): Boolean = frozen(preferences(context))

    fun stopOnRestart(context: Context): Boolean = stopOnRestart(preferences(context))

    /**
     * Stop-on-restart may only be switched on while Freeze is off.
     *
     * The owner asked for exactly this ordering: freeze off first, then the restart switch becomes
     * available. Two independent switches that each stop the app would otherwise fight each other
     * about which one is in charge.
     */
    fun stopOnRestartAvailable(frozen: Boolean): Boolean = !frozen

    /**
     * Whether [action] must be refused right now.
     *
     * One list of the things that quiet the app, so a new action cannot quietly bypass them. Ending
     * a chat is deliberately *not* blocked: while frozen, a person must still be able to get out.
     */
    fun blocked(frozen: Boolean, action: Action): Boolean = frozen && action.quietens

    /**
     * The things a person can make the app do, and whether freeze stops each one.
     *
     * The two RECEIVE_* actions are here because "dead until I turn it off" must include staying
     * silent. Refusing to send while still beeping for someone else's message would be the worst
     * of both worlds.
     */
    enum class Action(val quietens: Boolean) {
        SEND_MESSAGE(true),
        RING(true),
        START_CHAT(true),
        ANSWER_CHAT(true),
        RECORD_VOICE(true),
        START_CALL(true),
        ANSWER_CALL(true),
        RECEIVE_ALERT(true),
        RECEIVE_CALL_ALERT(true),

        /** Reading what is already on this phone, and leaving a chat, always work. */
        OPEN_CHAT(false),
        END_CHAT(false),
        TURN_FREEZE_OFF(false),
    }

    private fun preferences(context: Context): SharedPreferences =
        context.getSharedPreferences("app_switches", Context.MODE_PRIVATE)
}

/**
 * What "Start on restart" does to the app, as a rule rather than a tangle of calls.
 *
 * The owner's report was the whole reason for this: a chat left open goes quiet when the phone is
 * put away, and Android may then kill the app, so it never comes back at all. Starting on restart
 * makes the app present itself again after a reboot or after Android closes it, instead of waiting
 * to be opened by hand.
 */
internal object RestartPolicy {
    /**
     * Whether a restart should bring the app back in the foreground.
     *
     * Never while frozen: a frozen app that relaunches itself has broken the one promise freeze
     * makes. Never when the person has switched it off. Otherwise yes, because a chat that is still
     * running is the reason the app was started in the first place.
     */
    fun shouldRelaunch(frozen: Boolean, enabled: Boolean, chatOpen: Boolean): Boolean =
        enabled && !frozen && chatOpen

    /**
     * Whether the app should come back after the phone is restarted.
     *
     * This is deliberately the same answer as [shouldRelaunch]: one switch, one meaning. The owner
     * asked for one button, not two, so there is no separate reboot-only behaviour to disagree with.
     */
    fun shouldResumeAfterBoot(frozen: Boolean, enabled: Boolean): Boolean = enabled && !frozen
}
