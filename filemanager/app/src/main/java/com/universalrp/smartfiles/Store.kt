package com.universalrp.smartfiles

import android.content.Context
import android.content.SharedPreferences

enum class SortKey { NAME, DATE, SIZE, TYPE }

/** The colours of the screens. The names are kept in the settings file; do not rename them. */
enum class ThemeChoice {
    /** White by day, dark from seven in the evening to six in the morning. */
    DAY_NIGHT,
    /** Whatever the phone itself is set to. */
    PHONE,
    LIGHT,
    DARK,
}

/** The few settings the app keeps. Everything stays on the phone. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences("smartfiles", Context.MODE_PRIVATE)

    var builtInViewers: Boolean
        get() = prefs.getBoolean("builtInViewers", true)
        set(value) = prefs.edit().putBoolean("builtInViewers", value).apply()

    var showHidden: Boolean
        get() = prefs.getBoolean("hidden", false)
        set(v) = prefs.edit().putBoolean("hidden", v).apply()
    var sortKey: SortKey
        get() = SortKey.values().getOrElse(prefs.getInt("sort", 0)) { SortKey.NAME }
        set(v) = prefs.edit().putInt("sort", v.ordinal).apply()
    var sortDescending: Boolean
        get() = prefs.getBoolean("desc", false)
        set(v) = prefs.edit().putBoolean("desc", v).apply()
    var theme: ThemeChoice
        get() = try { ThemeChoice.valueOf(prefs.getString("theme", null) ?: "DAY_NIGHT") } catch (e: IllegalArgumentException) { ThemeChoice.DAY_NIGHT }
        set(v) = prefs.edit().putString("theme", v.name).apply()
    /** Days an item stays in the recycle bin; 0 keeps it until the person empties the bin. */
    var binDays: Int
        get() = prefs.getInt("binDays", 30)
        set(v) = prefs.edit().putInt("binDays", v).apply()
    var lastPurge: Long
        get() = prefs.getLong("lastPurge", 0)
        set(v) = prefs.edit().putLong("lastPurge", v).apply()
    var wifiUpload: Boolean
        get() = prefs.getBoolean("wifiUpload", true)
        set(v) = prefs.edit().putBoolean("wifiUpload", v).apply()
    var wifiChange: Boolean
        get() = prefs.getBoolean("wifiChange", false)
        set(v) = prefs.edit().putBoolean("wifiChange", v).apply()
    var notificationsAsked: Boolean
        get() = prefs.getBoolean("notifAsked", false)
        set(v) = prefs.edit().putBoolean("notifAsked", v).apply()

    var lockSeconds: Int
        get() = prefs.getInt("lockSeconds", 0)
        set(value) = prefs.edit().putInt("lockSeconds", value).apply()

    var biometricLock: Boolean
        get() = prefs.getBoolean("biometricLock", false)
        set(value) = prefs.edit().putBoolean("biometricLock", value).apply()
}
