package com.universalrp.tvguard.overlay

import android.content.Context

/** Explicitly selected appearance; original look remains the default. */
class OverlayAppearance(context: Context) {
    private val prefs = context.getSharedPreferences("overlay_appearance", Context.MODE_PRIVATE)
    var labels: Boolean
        get() = prefs.getBoolean("labels", false)
        set(value) { prefs.edit().putBoolean("labels", value).apply() }
    var size: Int
        get() = prefs.getInt("size", 1).coerceIn(0, 2)
        set(value) { prefs.edit().putInt("size", value.coerceIn(0, 2)).apply() }
    var colour: Int
        get() = prefs.getInt("colour", 0).coerceIn(0, 2)
        set(value) { prefs.edit().putInt("colour", value.coerceIn(0, 2)).apply() }
}
