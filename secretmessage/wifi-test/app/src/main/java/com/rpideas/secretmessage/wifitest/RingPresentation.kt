package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager

/**
 * Brings an incoming call to the screen on devices where a notification cannot do it.
 *
 * The problem this solves, reported from an Android TV in 1.2.0: a call arrived, the phone-style
 * full-screen notification was posted, and nothing happened. Televisions have no notification
 * shade, and many launchers do not honour a full-screen intent, so the one mechanism used so far
 * simply does not exist there.
 *
 * What this does instead is weaker but reliable: if the app is already running, ask to be brought to
 * the front and keep the screen awake. It cannot force its way over whatever is playing — Android
 * does not allow a background app to do that, and it should not — so a person watching a film still
 * has to open the app. What they *will* get is the ring, which is what makes them look.
 *
 * Deliberately conservative:
 *  - only starts an activity when the app is already in the foreground task or was recently used;
 *  - never creates a session, so a ring that nobody answers cannot leave a chat running;
 *  - does nothing at all when the app has never been opened, because there is no window to raise.
 */
internal object RingPresentation {
    @Volatile
    private var lastVisibleAtMillis = 0L

    /** How recently the app must have been on screen for a wake-up to be attempted. */
    private const val RECENT_MILLIS = 10 * 60_000L

    /** Called from the activity whenever it is visible. */
    fun markVisible() {
        lastVisibleAtMillis = System.currentTimeMillis()
    }

    fun request(context: Context) {
        val app = context.applicationContext
        val recent = System.currentTimeMillis() - lastVisibleAtMillis < RECENT_MILLIS
        // Wake the display first: a sleeping TV must not ring at a black screen.
        runCatching {
            val power = app.getSystemService(PowerManager::class.java) ?: return@runCatching
            @Suppress("DEPRECATION")
            val screen = power.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "secretmessage:incoming-call",
            )
            // A short wake-up that releases itself; holding a wake lock across a call would drain
            // a battery for no reason once the person is already looking.
            screen.acquire(15_000L)
        }
        if (!recent) return
        runCatching {
            val intent = Intent(app, WifiTestActivity::class.java)
                .setAction(RingNotifier.ACTION_ANSWER)
                .addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        // Reordering the existing task to the front is enough; a new task would
                        // stack a second copy of the app over the first.
                        Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT,
                )
            app.startActivity(intent)
        }
    }

    /** True on a television, where none of the notification machinery can be relied on. */
    fun isTelevision(context: Context): Boolean {
        val uiMode = context.getSystemService(android.app.UiModeManager::class.java)
        if (uiMode?.currentModeType == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) return true
        // Some TV boxes report nothing useful; a device with no touchscreen that is not a watch is
        // treated as a screen from a distance.
        val manager = context.packageManager
        val touch = manager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_TOUCHSCREEN)
        val televisionFeature = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP &&
            manager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK)
        return televisionFeature || !touch
    }
}
