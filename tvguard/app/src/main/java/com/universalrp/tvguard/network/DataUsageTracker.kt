package com.universalrp.tvguard.network

import android.content.Context
import android.net.TrafficStats
import android.os.SystemClock
import android.provider.Settings
import java.time.ZoneId

/** What the pill and the Tools screen show. [available] is false when the TV reports no counters. */
data class DataUsageSnapshot(
    val available: Boolean,
    val today: DataBytes,
    val month: DataBytes,
)

/** The saved totals: one small private preferences file, never sent anywhere. */
class DataUsageStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(): DataUsageState = try {
        DataUsageState(
            dayKey = prefs.getString(KEY_DAY, "") ?: "",
            monthKey = prefs.getString(KEY_MONTH, "") ?: "",
            today = DataBytes(
                prefs.getLong(KEY_TODAY_DOWN, 0L).coerceAtLeast(0L),
                prefs.getLong(KEY_TODAY_UP, 0L).coerceAtLeast(0L),
            ),
            month = DataBytes(
                prefs.getLong(KEY_MONTH_DOWN, 0L).coerceAtLeast(0L),
                prefs.getLong(KEY_MONTH_UP, 0L).coerceAtLeast(0L),
            ),
            counter = if (prefs.contains(KEY_COUNTER_DOWN) && prefs.contains(KEY_COUNTER_UP)) {
                DataBytes(prefs.getLong(KEY_COUNTER_DOWN, 0L), prefs.getLong(KEY_COUNTER_UP, 0L))
            } else {
                null
            },
            counterAtMs = prefs.getLong(KEY_COUNTER_AT, 0L),
            counterElapsedMs = prefs.getLong(KEY_COUNTER_ELAPSED, 0L),
            bootCount = if (prefs.contains(KEY_BOOT_COUNT)) prefs.getInt(KEY_BOOT_COUNT, 0) else null,
        )
    } catch (_: Exception) {
        // A damaged file starts the totals again rather than stopping the app.
        DataUsageState()
    }

    /** [now] writes before returning; it is used when the TV is about to sleep or shut down. */
    fun save(state: DataUsageState, now: Boolean = false) {
        val editor = prefs.edit()
            .putString(KEY_DAY, state.dayKey)
            .putString(KEY_MONTH, state.monthKey)
            .putLong(KEY_TODAY_DOWN, state.today.down)
            .putLong(KEY_TODAY_UP, state.today.up)
            .putLong(KEY_MONTH_DOWN, state.month.down)
            .putLong(KEY_MONTH_UP, state.month.up)
            .putLong(KEY_COUNTER_AT, state.counterAtMs)
            .putLong(KEY_COUNTER_ELAPSED, state.counterElapsedMs)
        val counter = state.counter
        if (counter == null) {
            editor.remove(KEY_COUNTER_DOWN).remove(KEY_COUNTER_UP)
        } else {
            editor.putLong(KEY_COUNTER_DOWN, counter.down).putLong(KEY_COUNTER_UP, counter.up)
        }
        val bootCount = state.bootCount
        if (bootCount == null) editor.remove(KEY_BOOT_COUNT) else editor.putInt(KEY_BOOT_COUNT, bootCount)
        if (now) {
            // Written before returning; if that fails it is queued like any other save.
            if (!editor.commit()) editor.apply()
        } else {
            editor.apply()
        }
    }

    private companion object {
        const val PREFS = "tvguard_data_usage"
        const val KEY_DAY = "day"
        const val KEY_MONTH = "month"
        const val KEY_TODAY_DOWN = "today_down"
        const val KEY_TODAY_UP = "today_up"
        const val KEY_MONTH_DOWN = "month_down"
        const val KEY_MONTH_UP = "month_up"
        const val KEY_COUNTER_DOWN = "counter_down"
        const val KEY_COUNTER_UP = "counter_up"
        const val KEY_COUNTER_AT = "counter_at_ms"
        const val KEY_COUNTER_ELAPSED = "counter_elapsed_ms"
        const val KEY_BOOT_COUNT = "boot_count"
    }
}

/**
 * Reads Android's whole-TV byte counters and keeps today's and this month's totals.
 *
 * The source is [TrafficStats]: bytes received and sent on every network interface since the TV
 * started. It needs no permission and no "usage access" page, which many TV boxes do not have.
 * It is the TV's own count, so it includes local-network traffic (a file copied from a phone, a
 * video cast from a NAS) and can differ from what an internet provider bills.
 *
 * Reading happens only when something asks: the status pill while it is running, and the Tools
 * screen while it is open. Nothing here starts a timer or a service of its own.
 */
object DataUsageTracker {

    /**
     * How often the totals are written while they change. A TV unplugged at the wall loses at
     * most this much traffic from the totals; everything after the next start is counted again.
     */
    private const val SAVE_INTERVAL_MS = 30_000L

    private var state: DataUsageState? = null
    private var saved: DataUsageState? = null
    private var savedAtElapsedMs = 0L

    /** Takes a reading, updates the totals and returns them. Safe to call from any thread. */
    @Synchronized
    fun sample(context: Context): DataUsageSnapshot = try {
        val store = DataUsageStore(context)
        val current = state ?: store.load().also { saved = it }
        val reading = read(context)
        val next = DataUsageRules.advance(current, reading, ZoneId.systemDefault())
        state = next
        val last = saved
        val due = last == null || last.dayKey != next.dayKey ||
            reading.elapsedMs - savedAtElapsedMs >= SAVE_INTERVAL_MS
        if (due && next != last) {
            store.save(next)
            saved = next
            savedAtElapsedMs = reading.elapsedMs
        }
        DataUsageSnapshot(reading.counter != null, next.today, next.month)
    } catch (_: Exception) {
        DataUsageSnapshot(false, DataBytes.ZERO, DataBytes.ZERO)
    }

    /** Takes a last reading and writes it at once: the TV is going to sleep or the pill is closing. */
    @Synchronized
    fun saveNow(context: Context) {
        sample(context)
        val current = state ?: return
        if (current == saved) return
        try {
            DataUsageStore(context).save(current, now = true)
            saved = current
            savedAtElapsedMs = SystemClock.elapsedRealtime()
        } catch (_: Exception) {
            // The next reading saves again.
        }
    }

    private fun read(context: Context): DataReading {
        val down = TrafficStats.getTotalRxBytes()
        val up = TrafficStats.getTotalTxBytes()
        // TrafficStats.UNSUPPORTED is -1: the TV does not keep these counters.
        val counter = if (down < 0L || up < 0L) null else DataBytes(down, up)
        val bootCount = try {
            Settings.Global.getInt(context.applicationContext.contentResolver, Settings.Global.BOOT_COUNT)
        } catch (_: Exception) {
            null
        }
        return DataReading(counter, System.currentTimeMillis(), SystemClock.elapsedRealtime(), bootCount)
    }
}
