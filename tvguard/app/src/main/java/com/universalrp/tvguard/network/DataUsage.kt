package com.universalrp.tvguard.network

import java.time.Instant
import java.time.ZoneId

/** Bytes received by the TV (down) and sent by it (up). */
data class DataBytes(val down: Long, val up: Long) {
    operator fun plus(other: DataBytes): DataBytes = DataBytes(down + other.down, up + other.up)

    /** Download and upload together, which is what an internet plan's allowance counts. */
    val total: Long get() = down + up

    companion object {
        val ZERO = DataBytes(0L, 0L)
    }
}

/**
 * Everything the data-use totals need to survive a restart of the app or of the TV.
 *
 * [today] and [month] are the two totals. [dayKey] ("2026-12-13") and [monthKey] ("2026-12") say
 * which day and month they belong to, in the TV's own time zone. The remaining fields describe the
 * last reading of Android's counters, which is what the next reading is compared with.
 */
data class DataUsageState(
    val dayKey: String = "",
    val monthKey: String = "",
    val today: DataBytes = DataBytes.ZERO,
    val month: DataBytes = DataBytes.ZERO,
    /** Android's "since the TV started" counters at the last reading; null before the first one. */
    val counter: DataBytes? = null,
    /** Wall-clock time of the last reading. */
    val counterAtMs: Long = 0L,
    /** Time since the TV started, at the last reading. It goes backwards only across a restart. */
    val counterElapsedMs: Long = 0L,
    /** Android's count of how many times the TV has started, when the TV provides it. */
    val bootCount: Int? = null,
)

/** One reading of Android's counters. [counter] is null when the TV does not report them. */
data class DataReading(
    val counter: DataBytes?,
    val nowMs: Long,
    val elapsedMs: Long,
    val bootCount: Int?,
)

/**
 * How a reading turns into "today" and "this month".
 *
 * Android only offers two numbers: bytes received and bytes sent by the whole TV since it was
 * switched on. They restart from zero at every restart and know nothing about days. So the totals
 * are built from the difference between two readings, and each difference is given to the day it
 * can be shown to belong to. Nothing is estimated: when a difference cannot be placed, it is left
 * out, so a total can be lower than the truth but is never made up.
 *
 * Kept free of Android classes so every rule below is checked by plain unit tests.
 */
object DataUsageRules {

    /**
     * 1 December 2026, 00:00 UTC - the month this feature was written.
     *
     * Many TV boxes have no battery-backed clock and start up believing it is 1970 or the day the
     * firmware was built, until the network corrects them. Acting on such a date would look like
     * a new month and wipe the totals at every power-on, so a reading with an earlier date is
     * ignored. The bytes are not lost: the counters keep running and are picked up by the first
     * reading with a real date.
     */
    const val EARLIEST_PLAUSIBLE_MS = 1_796_083_200_000L

    /**
     * Two readings this close together are treated as one moment. Without it, the few seconds of
     * traffic that straddle midnight would belong to neither day.
     */
    const val SHORT_GAP_MS = 120_000L

    /** The local calendar day of a moment, as "2026-12-13". */
    fun dayKey(ms: Long, zone: ZoneId): String =
        Instant.ofEpochMilli(ms).atZone(zone).toLocalDate().toString()

    /** "2026-12-13" -> "2026-12". */
    fun monthKey(dayKey: String): String = dayKey.take(7)

    fun clockIsSet(nowMs: Long): Boolean = nowMs >= EARLIEST_PLAUSIBLE_MS

    /**
     * True only on positive evidence that the TV restarted since the saved reading: Android's
     * start count changed or, where the TV does not provide one, its uptime went backwards.
     *
     * A counter that merely got smaller is deliberately not evidence. Some TVs drop a network
     * interface's bytes from the total when Wi-Fi or a VPN reconnects; treating that as a restart
     * would add everything since power-on a second time.
     */
    fun restarted(state: DataUsageState, reading: DataReading): Boolean {
        if (state.counter == null) return false
        val before = state.bootCount
        val now = reading.bootCount
        if (before != null && now != null) return before != now
        return reading.elapsedMs < state.counterElapsedMs
    }

    /** Applies one reading and returns the totals to show and save. */
    fun advance(state: DataUsageState, reading: DataReading, zone: ZoneId): DataUsageState {
        val counter = reading.counter ?: return state
        if (counter.down < 0L || counter.up < 0L) return state
        if (!clockIsSet(reading.nowMs)) return state

        val today = dayKey(reading.nowMs, zone)
        val month = monthKey(today)
        var next = state
        // A different month empties the month total; a different day empties the day total.
        if (next.monthKey != month) next = next.copy(monthKey = month, month = DataBytes.ZERO)
        if (next.dayKey != today) next = next.copy(dayKey = today, today = DataBytes.ZERO)

        val previous = state.counter
        // What was used since the last reading, and the moment that stretch began.
        val (added, since) = when {
            // The very first reading only marks the starting point.
            previous == null -> DataBytes.ZERO to reading.nowMs
            // After a restart the counters began again at zero, so all of it is new.
            restarted(state, reading) -> counter to (reading.nowMs - reading.elapsedMs)
            // Smaller without a restart: the TV rearranged its counters. Start again from here.
            counter.down < previous.down || counter.up < previous.up -> DataBytes.ZERO to reading.nowMs
            else -> DataBytes(counter.down - previous.down, counter.up - previous.up) to state.counterAtMs
        }

        val sinceDay = dayKey(since, zone)
        val gap = reading.nowMs - since
        next = when {
            // Wholly inside today, or so short that it is today for all practical purposes.
            sinceDay == today || gap in 0L..SHORT_GAP_MS ->
                next.copy(today = next.today + added, month = next.month + added)
            // Began on an earlier day of this month: it is this month's, but which day is unknown.
            monthKey(sinceDay) == month -> next.copy(month = next.month + added)
            // Began in another month: how much belongs to this one cannot be known.
            else -> next
        }
        return next.copy(
            counter = counter,
            counterAtMs = reading.nowMs,
            counterElapsedMs = reading.elapsedMs,
            bootCount = reading.bootCount,
        )
    }
}

/** The short text for an amount, the same in every language: "640 KB", "500 MB", "1.25 GB". */
object DataUsageFormat {

    /**
     * 1 MB is 1,000,000 bytes and 1 GB is 1,000 MB, as on Android's own data-usage screen.
     * Values are cut, never rounded up, so the display never shows more than was counted.
     */
    fun amount(bytes: Long): String = when {
        bytes < 0L -> "--"
        bytes < 1_000_000L -> "${bytes / 1_000L} KB"
        bytes < 1_000_000_000L -> "${bytes / 1_000_000L} MB"
        bytes < 10_000_000_000L -> {
            val hundredths = bytes / 10_000_000L
            "${hundredths / 100L}.${(hundredths % 100L).toString().padStart(2, '0')} GB"
        }
        bytes < 100_000_000_000L -> {
            val tenths = bytes / 100_000_000L
            "${tenths / 10L}.${tenths % 10L} GB"
        }
        else -> "${bytes / 1_000_000_000L} GB"
    }

    /** "500 MB ↓ 345 MB ↑": download first, then upload. Null means the TV reports no counters. */
    fun pair(bytes: DataBytes?): String =
        if (bytes == null) "-- ↓ -- ↑" else "${amount(bytes.down)} ↓ ${amount(bytes.up)} ↑"
}
