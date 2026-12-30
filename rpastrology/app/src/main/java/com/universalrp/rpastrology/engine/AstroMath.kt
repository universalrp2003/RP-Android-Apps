package com.universalrp.rpastrology.engine

import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.floor

/** Pure-Kotlin date/longitude helpers (no native code, JVM-testable). */
object AstroMath {

    fun normalize360(deg: Double): Double {
        var d = deg % 360.0
        if (d < 0) d += 360.0
        return d
    }

    /** Smallest signed difference a−b in (−180, 180]. */
    fun angularDiffDeg(a: Double, b: Double): Double {
        var d = (a - b) % 360.0
        if (d > 180.0) d -= 360.0
        if (d < -180.0) d += 360.0
        return d
    }

    /**
     * Smallest absolute separation between two longitudes, 0..180.
     * Used for conjunction agency (0.8.15 4-step engine, 3.33° orb).
     */
    fun angularDistance(a: Double, b: Double): Double = kotlin.math.abs(angularDiffDeg(a, b))

    /**
     * Julian Day (UT) for a Gregorian calendar date with fractional UT hour.
     * Meeus' algorithm; exact for all modern civil dates.
     */
    fun julday(year: Int, month: Int, day: Int, hourUt: Double): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0).toInt()
        val b = 2 - a + floor(a / 4.0).toInt()
        return floor(365.25 * (y + 4716)) +
            floor(30.6001 * (m + 1)) +
            day + b - 1524.5 + hourUt / 24.0
    }

    /** Julian Day (UT) of a local civil date-time in [zone]. */
    fun juldayUt(local: LocalDateTime, zone: ZoneId): Double {
        val offset = local.atZone(zone).offset
        val utc = local.minusSeconds(offset.totalSeconds.toLong())
        val hourUt = utc.hour + utc.minute / 60.0 + utc.second / 3600.0
        return julday(utc.year, utc.monthValue, utc.dayOfMonth, hourUt)
    }

    /** "28°55'43\"" for the position inside its sign (0°–30°). */
    fun formatInSign(siderealLon: Double): String {
        val inSign = normalize360(siderealLon) % 30.0
        return formatDms(inSign)
    }

    /** "208°55'43\"" for an absolute longitude. */
    fun formatDms(deg: Double): String {
        val totalSec = Math.round(normalize360(deg) * 3600.0).toInt() % (360 * 3600)
        val d = totalSec / 3600
        val m = (totalSec % 3600) / 60
        val s = totalSec % 60
        return "%d°%02d'%02d\"".format(d, m, s)
    }

    /** Short "28°55'" form for chart cells. */
    fun formatShortInSign(siderealLon: Double): String {
        val inSign = normalize360(siderealLon) % 30.0
        val totalSec = Math.round(inSign * 3600.0).toInt()
        return "%d°%02d'".format(totalSec / 3600, (totalSec % 3600) / 60)
    }
}
