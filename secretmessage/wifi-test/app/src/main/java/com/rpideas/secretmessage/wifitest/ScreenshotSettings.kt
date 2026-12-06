package com.rpideas.secretmessage.wifitest

import android.content.Context
import android.content.SharedPreferences
import com.rpideas.secretmessage.preview.BuildConfig

/** Phone to Phone defaults to capture allowed; Secret Message retains its protected default. */
internal object ScreenshotSettings {
    private const val PREFS = "screen_capture_preferences"
    private const val ALLOW = "allow_screenshots"
    internal fun defaultAllowed(brand: String): Boolean = brand == "Phone to Phone"
    internal fun allowed(prefs: SharedPreferences): Boolean = prefs.getBoolean(ALLOW, defaultAllowed(BuildConfig.APP_BRAND))
    fun allowed(context: Context): Boolean = allowed(context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE))
    fun setAllowed(context: Context, allowed: Boolean): Boolean =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ALLOW, allowed).commit()
}

/** Recents/background and both lock screens stay protected even if screenshots were allowed. */
internal object ScreenshotPolicy {
    fun secure(allowed: Boolean, foreground: Boolean, locked: Boolean, syntheticEmulator: Boolean): Boolean =
        !foreground || locked || (!allowed && !syntheticEmulator)
}
