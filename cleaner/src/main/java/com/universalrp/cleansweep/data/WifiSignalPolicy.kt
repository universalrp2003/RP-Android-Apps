package com.universalrp.cleansweep.data

/**
 * Wi-Fi RSSI (dBm) → a 0–100 position, using the same continuous scale and the same colours as
 * [SimSignalPolicy].
 *
 * 3.14 — the owner asked for the Wi-Fi reading to work "like same as mobile signal % calculations
 * from dbm": one number, measured from the connected router's dBm, coloured red/amber/green.
 *
 * This is the 0…100 position of the measurement in Android's own Wi-Fi window, every -1 dBm worth
 * two points. It is **not** internet speed, reliability or reception quality, and it is not the
 * Wi-Fi icon's four steps. Like the SIM percentage it never invents a value: no reading, a positive
 * value, or the `-127` "unknown" placeholder stays unknown instead of becoming 0%.
 */
object WifiSignalPolicy {
    /** Strongest reading Android reports for a connected link; above this stays at 100. */
    const val BEST_DBM = -50

    /** Weakest usable reading; below this stays at 0. */
    const val WORST_DBM = -100

    fun percent(dbm: Int?): Int? {
        // A Wi-Fi RSSI is always negative. 0, a positive value or the -127 placeholder means
        // "not reported" on several OEMs, so it must never turn into a percentage.
        val value = dbm?.takeIf { it < 0 && it != NO_READING_DBM } ?: return null
        return (2 * (value + 100)).coerceIn(0, 100)
    }

    /** Same red 0–24 / amber 25–59 / green 60–100 thresholds as the SIM reading. */
    fun tone(percent: Int?): Int = SimSignalPolicy.tone(percent)

    /** The value several vendors return when the radio has no reading at all. */
    private const val NO_READING_DBM = -127
}

/** What the phone's current link is, so a Wi-Fi reading is never shown over mobile data. */
data class WifiLink(
    val connected: Boolean,
    val dbm: Int?,
) {
    val percent: Int? get() = if (connected) WifiSignalPolicy.percent(dbm) else null
}
