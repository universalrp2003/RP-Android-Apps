package com.universalrp.smartfiles

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray

enum class SortKey { NAME, DATE, SIZE, TYPE }

/** The few settings the app keeps. Everything stays on the phone. */
class Store(context: Context) {
    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences("smartfiles", Context.MODE_PRIVATE)

    var showHidden: Boolean
        get() = prefs.getBoolean("hidden", false)
        set(v) = prefs.edit().putBoolean("hidden", v).apply()
    var sortKey: SortKey
        get() = SortKey.values().getOrElse(prefs.getInt("sort", 0)) { SortKey.NAME }
        set(v) = prefs.edit().putInt("sort", v.ordinal).apply()
    var sortDescending: Boolean
        get() = prefs.getBoolean("desc", false)
        set(v) = prefs.edit().putBoolean("desc", v).apply()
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

    var bookmarks: List<String>
        get() = try {
            val a = JSONArray(prefs.getString("bookmarks", "[]"))
            (0 until a.length()).map { a.getString(it) }
        } catch (e: Exception) { emptyList() }
        set(v) = prefs.edit().putString("bookmarks", JSONArray(v).toString()).apply()
}
