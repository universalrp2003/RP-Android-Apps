package com.universalrp.rpastrology.engine

import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * The tiny JVM counterpart of Android's context surface used by engine/kp.
 * It intentionally implements only assets, a files directory and preferences;
 * no astronomical or KP code depends on Android APIs.
 */
class RpContext(
    val filesDir: File,
    private val preferenceStores: MutableMap<String, RpPreferences> = mutableMapOf()
) {
    val assets: RpAssets = RpAssets()

    fun getSharedPreferences(name: String, mode: Int): RpPreferences =
        preferenceStores.getOrPut(name) { RpPreferences() }

    companion object {
        const val MODE_PRIVATE: Int = 0
    }
}

/** Classpath-backed assets, including resources packed inside the runnable jar. */
class RpAssets {
    fun open(name: String): InputStream =
        javaClass.classLoader.getResourceAsStream(name)
            ?: throw FileNotFoundException("Missing desktop resource: $name")

    fun list(path: String): Array<String> = when (path.trim('/')) {
        // Classpath directories are not listable once resources are inside a
        // jar. These are the two files shipped in app/src/main/assets/ephe.
        "ephe" -> arrayOf("semo_18.se1", "sepl_18.se1")
        else -> emptyArray()
    }
}

/** A small in-memory preference store with the SharedPreferences calls used by the core. */
class RpPreferences internal constructor(
    private val values: MutableMap<String, Any?> = mutableMapOf()
) {
    val all: Map<String, *> get() = values.toMap()

    fun getString(key: String, defaultValue: String?): String? =
        values[key] as? String ?: defaultValue

    fun getBoolean(key: String, defaultValue: Boolean): Boolean =
        values[key] as? Boolean ?: defaultValue

    fun getLong(key: String, defaultValue: Long): Long =
        values[key] as? Long ?: defaultValue

    fun getInt(key: String, defaultValue: Int): Int =
        values[key] as? Int ?: defaultValue

    fun contains(key: String): Boolean = values.containsKey(key)

    fun edit(): RpPreferencesEditor = RpPreferencesEditor(this)

    internal fun put(key: String, value: Any?) {
        values[key] = value
    }

    internal fun remove(key: String) {
        values.remove(key)
    }
}

class RpPreferencesEditor internal constructor(
    private val preferences: RpPreferences
) {
    private val updates = mutableMapOf<String, Any?>()
    private val removals = mutableSetOf<String>()

    private fun put(key: String, value: Any?): RpPreferencesEditor {
        updates[key] = value
        removals.remove(key)
        return this
    }

    fun putString(key: String, value: String?): RpPreferencesEditor = put(key, value)

    fun putBoolean(key: String, value: Boolean): RpPreferencesEditor = put(key, value)

    fun putLong(key: String, value: Long): RpPreferencesEditor = put(key, value)

    fun putInt(key: String, value: Int): RpPreferencesEditor = put(key, value)

    fun remove(key: String): RpPreferencesEditor {
        removals += key
        updates.remove(key)
        return this
    }

    fun apply() {
        for (key in removals) preferences.remove(key)
        for ((key, value) in updates) preferences.put(key, value)
    }
}
