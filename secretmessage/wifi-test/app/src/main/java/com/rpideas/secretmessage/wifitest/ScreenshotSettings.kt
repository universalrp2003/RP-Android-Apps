package com.rpideas.secretmessage.wifitest

import android.content.Context

/** Screenshots are blocked by default. This is a local, user-controlled privacy tradeoff. */
internal object ScreenshotSettings {
    private const val PREFS = "screen_capture_preferences"
    private const val ALLOW = "allow_screenshots"
    fun allowed(context: Context): Boolean = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        .getBoolean(ALLOW, false)
    fun setAllowed(context: Context, allowed: Boolean): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ALLOW, allowed).commit()
}

/** Recents/background and both lock screens stay protected even if screenshots were allowed. */
internal object ScreenshotPolicy {
    fun secure(allowed: Boolean, foreground: Boolean, locked: Boolean, syntheticEmulator: Boolean): Boolean =
        !foreground || locked || (!allowed && !syntheticEmulator)
}
