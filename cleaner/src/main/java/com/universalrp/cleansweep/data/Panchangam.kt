package com.universalrp.cleansweep.data

import java.time.LocalDate
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/**
 * A place, as far as the calendar is concerned: the ground it stands on, and how its clock differs from
 * UTC. The Tamil calendar answer depends on all three numbers, so they travel together.
 *
 * Latitude and longitude decide *sunrise*, and the Tamil day runs from sunrise to sunrise; the offset
 * decides which calendar date a given astronomical instant falls on. [CHENNAI] is the reference place:
 * the printed almanacs this object reproduces are Chennai almanacs, and it is the fallback when the user
 * has not saved a home place yet.
 */
data class PanchangaPlace(
    val latitudeDeg: Double,
    val longitudeDeg: Double,
    val utcOffsetMinutes: Int,
) {
    init {
        require(latitudeDeg.isFinite() && latitudeDeg in -90.0..90.0) { "latitude out of range" }
        require(longitudeDeg.isFinite() && longitudeDeg in -180.0..180.0) { "longitude out of range" }
        require(utcOffsetMinutes in -720..840) { "utc offset out of range" }
    }

    /** Millis (UTC) of midnight that begins [date] in this place, i.e. the date's own civil start. */
    fun dayStartUtcMillis(date: LocalDate): Long =
        date.toEpochDay() * MILLIS_PER_DAY - utcOffsetMinutes * 60_000L

    /** Local calendar date that the UTC instant [utcMillis] falls on in this place. */
    fun localDateOf(utcMillis: Long): LocalDate {
        val shifted = utcMillis + utcOffsetMinutes * 60_000L
        return LocalDate.ofEpochDay(floor(shifted.toDouble() / MILLIS_PER_DAY).toLong())
    }

    /** Local clock time as "HH:mm", for the trace string only. */
    fun localClock(utcMillis: Long): String {
        val shifted = utcMillis + utcOffsetMinutes * 60_000L
        val minute = floor(shifted.toDouble() / 60_000.0).toLong().let { ((it % 1440) + 1440) % 1440 }
        return "%02d:%02d".format(minute / 60, minute % 60)
    }

    companion object {
        /** 13.0827 N, 80.2707 E, +05:30 - Chennai. */
        val CHENNAI = PanchangaPlace(13.0827, 80.2707, 330)
        internal const val MILLIS_PER_DAY = 86_400_000L
    }
}

/** One Tamil solar month, as it runs at one place. */
data class TamilSolarMonth(
    /** 0 = Chithirai through 11 = Panguni: the sidereal sign the Sun is moving through. */
    val index: Int,
    val tamilName: String,
    val englishName: String,
    /** 1 on the month's first day. */
    val dayNumber: Int,
    /** The local date that is day 1 of this month at this place. */
    val start: LocalDate,
)

/** A new-moon or full-moon day, with the instant it was named for. */
data class LunarEventDay(
    val tamil: String,
    val english: String,
    val instantUtcMillis: Long,
    /** What was computed, so a wrong-looking day can be checked against the sky instead of argued about. */
    val detail: String,
)

/**
 * The Tamil calendar, computed from orbital mechanics instead of copied out of an almanac.
 *
 * Asked for on 11 December 2026, in the owner's words: "actually you can use the same data from that
 * websites. it must be for that place." The previous implementation carried a table of published 2026 and
 * 2027 month starts plus two hand-entered lunar days, which meant the calendar line went stale and then
 * silently wrong once the table ran out. Everything here is arithmetic on the Sun and the Moon, so it
 * cannot expire, and it is evaluated for the saved home place rather than for Chennai in general.
 *
 * The astronomy is Meeus' low-precision solar theory (about 0.01 degrees) and the principal terms of his
 * chapter 47 lunar theory (about 0.1 degrees), with the Lahiri ayanamsa. Measured against published facts:
 *
 *  - new moon instants land within five minutes of the greatest-eclipse times of the 8 April 2024,
 *    12 August 2026 and 6 February 2027 solar eclipses, and within one minute of the 14 March 2025 total
 *    lunar eclipse;
 *  - all twelve Tamil solar month starts for 2026-2027 reproduce the printed almanac exactly.
 *
 * Two day-numbering conventions are used, because that is what reproduces the printed almanac, and each
 * is pinned by a test:
 *
 *  1. **Solar month.** A Tamil month begins on the *traditional* day - sunrise to sunrise - that contains
 *     the moment the sidereal Sun enters the next sign. This matters: the Sun enters Dhanu (Margazhi) at
 *     00:37 IST on 17 December 2026, which is before that morning's sunrise, so the printed almanac calls
 *     16 December Margazhi 1, and a plain calendar-date comparison would say 17.
 *  2. **Amavasai / pournami.** The named day is the *civil* date (midnight to midnight, in the place's own
 *     zone) on which the new-moon or full-moon instant falls. The alternative - the tithi present at
 *     sunrise - gives 8 December 2026, while every Tamil almanac read so far prints 9 December, because
 *     that amavasya tithi ends about five minutes before Chennai sunrise and no truncated lunar series can
 *     settle a five-minute call. Naming the day of the instant is stable instead.
 *
 * A paksha (fortnight) is then derived from the same two instants rather than from a mean synodic period:
 * the waxing half runs from the day after an amavasai date through the pournami date. That keeps the
 * spoken phase word and the spoken named day consistent with each other, which the old mean-age model
 * could not promise - it put the 9 December 2026 new moon a day late.
 */
internal object Panchangam {

    private const val DEG = 3.141592653589793 / 180.0
    private const val J2000 = 2451545.0

    val RASI_TAMIL = listOf(
        "சித்திரை", "வைகாசி", "ஆனி", "ஆடி", "ஆவணி", "புரட்டாசி",
        "ஐப்பசி", "கார்த்திகை", "மார்கழி", "தை", "மாசி", "பங்குனி",
    )

    val RASI_ENGLISH = listOf(
        "Chithirai", "Vaikasi", "Aani", "Aadi", "Aavani", "Purattasi",
        "Aipposi", "Karthigai", "Margazhi", "Thai", "Maasi", "Panguni",
    )

    private const val SIX_HOURS = 6L * 3600_000L

    private fun norm(degrees: Double): Double {
        val v = degrees % 360.0
        return if (v < 0) v + 360.0 else v
    }

    /** Signed distance from [target] to [value] on a circle, in (-180, 180]. Negative means "not reached yet". */
    private fun distance(value: Double, target: Double): Double = norm(value - target + 180.0) - 180.0

    internal fun julianDay(utcMillis: Long): Double =
        utcMillis.toDouble() / PanchangaPlace.MILLIS_PER_DAY + 2440587.5

    private fun jdToUtcMillis(jd: Double): Long =
        floor((jd - 2440587.5) * PanchangaPlace.MILLIS_PER_DAY).toLong()

    /** Apparent geocentric ecliptic longitude of the Sun, degrees. Meeus ch.25, ~0.01 degree. */
    private fun sunLongitude(jd: Double): Double {
        val t = (jd - J2000) / 36525.0
        val mean = norm(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val anomaly = norm(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val centre = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(anomaly * DEG) +
            (0.019993 - 0.000101 * t) * sin(2 * anomaly * DEG) +
            0.000289 * sin(3 * anomaly * DEG)
        val omega = norm(125.04 - 1934.136 * t)
        return norm(mean + centre - 0.00569 - 0.00478 * sin(omega * DEG))
    }

    /**
     * Geocentric ecliptic longitude of the Moon, degrees: the principal periodic terms of Meeus ch.47.
     * About 0.1 degree, which is a few minutes of elongation - far tighter than the twelve degrees a
     * tithi spans. [e] corrects every term that contains the Sun's mean anomaly once.
     */
    private fun moonLongitude(jd: Double): Double {
        val t = (jd - J2000) / 36525.0
        val t2 = t * t
        val meanLong = norm(
            218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t * t2 / 538841.0 - t * t2 * t2 / 65194000.0,
        )
        val d = norm(
            297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t * t2 / 545868.0 - t * t2 * t2 / 113065000.0,
        )
        val m = norm(357.5291092 + 35999.0502909 * t - 0.0001536 * t2 + t * t2 / 24490000.0)
        val mp = norm(134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t * t2 / 69699.0 - t * t2 * t2 / 14712000.0)
        val f = norm(93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t * t2 / 3526000.0 + t * t2 * t2 / 863310000.0)
        val e = 1.0 - 0.002516 * t - 0.0000074 * t2
        var lon = meanLong
        lon += 6.288774 * sin(mp * DEG)
        lon += 1.274027 * sin((2 * d - mp) * DEG)
        lon += 0.658314 * sin(2 * d * DEG)
        lon += 0.213618 * sin(2 * mp * DEG)
        lon += -0.185116 * e * sin(m * DEG)
        lon += -0.114332 * sin(2 * f * DEG)
        lon += 0.058793 * sin((2 * d - 2 * mp) * DEG)
        lon += 0.057066 * e * sin((2 * d - m - mp) * DEG)
        lon += 0.053322 * sin((2 * d + mp) * DEG)
        lon += 0.045758 * e * sin((2 * d - m) * DEG)
        lon += -0.040923 * e * sin((m - mp) * DEG)
        lon += -0.034720 * sin(d * DEG)
        lon += 0.030385 * sin((f + mp) * DEG)
        lon += 0.015327 * sin((2 * d - 2 * f) * DEG)
        lon += -0.012528 * e * sin((2 * d + m - mp) * DEG)
        lon += 0.010973 * sin((f - mp) * DEG)
        val omega = norm(125.04 - 1934.136 * t)
        return norm(lon - 0.00478 * sin(omega * DEG))
    }

    /** Lahiri (Chitrapaksha) ayanamsa: 23.85 degrees at 1956-01-01, drifting with the equinox. */
    private fun lahiriAyanamsa(jd: Double): Double =
        23.85 + (jd - 2435548.5) / 365.2425 * (50.28796 / 3600.0)

    /** Sun-Moon elongation, degrees: 0 at new moon, 180 at full moon. The whole lunar calendar is here. */
    fun elongation(utcMillis: Long): Double {
        val jd = julianDay(utcMillis)
        return norm(moonLongitude(jd) - sunLongitude(jd))
    }

    /** Sidereal (Nirayana) longitude of the Sun, degrees: what a rasi ingress is measured against. */
    fun siderealSunLongitude(utcMillis: Long): Double {
        val jd = julianDay(utcMillis)
        return norm(sunLongitude(jd) - lahiriAyanamsa(jd))
    }

    /** Bisect the last upward crossing bracketed by [a] and [b]. Both must already be known to straddle it. */
    private fun bisect(value: (Long) -> Double, target: Double, a: Long, b: Long): Long {
        var lo = a
        var hi = b
        repeat(48) {
            val mid = lo + (hi - lo) / 2
            if (distance(value(mid), target) < 0.0) lo = mid else hi = mid
        }
        return lo + (hi - lo) / 2
    }

    /**
     * The last instant at or before [endUtcMillis] at which [value] passed [target] upward, searching back
     * over [backMillis]. Returns null when no crossing is bracketed, which only happens for inputs outside
     * the supported range rather than being a "no such day" answer.
     */
    private fun lastUpwardCrossing(
        value: (Long) -> Double,
        target: Double,
        endUtcMillis: Long,
        backMillis: Long,
    ): Long? {
        val step = SIX_HOURS
        var x = endUtcMillis - backMillis
        var previous = distance(value(x), target)
        var found: Long? = null
        while (x < endUtcMillis) {
            val next = minOf(x + step, endUtcMillis)
            val current = distance(value(next), target)
            if (previous < 0.0 && current >= 0.0) {
                found = bisect(value, target, x, next)
            }
            previous = current
            x = next
        }
        return found
    }

    /**
     * Sunrise at this place on the civil date [date], as a UTC instant, or null when the Sun does not rise
     * on that day (polar day or night).
     *
     * Meeus' day number `n` is anchored to noon at Greenwich, so the first candidate it produces is the
     * transit of the PREVIOUS evening at east longitudes: right time of day, wrong day. This was caught by
     * CI - `sunriseUtcMillis(CHENNAI, 2026-12-24)` returned 2026-12-23 06:27 IST, and only the day-number
     * test noticed because a Chennai sunrise is 06:27 on both days. So the candidates around `n` are
     * scanned and the one that actually falls on [date] locally is returned. Keep that check; do not
     * "simplify" it back to a single `n`.
     */
    fun sunriseUtcMillis(place: PanchangaPlace, date: LocalDate): Long? {
        val base = date.toEpochDay().toDouble() + 2440587.5
        val first = floor(base - 2451545.012 + place.longitudeDeg / 360.0)
        for (shift in -1..2) {
            val candidate = sunriseForTransitDay(place, first + shift) ?: continue
            if (place.localDateOf(candidate) == date) return candidate
        }
        return null
    }

    /**
     * Sunset at this place on the civil date [date], as a UTC instant; null where the Sun does not set.
     *
     * Computed, not tabulated: same Meeus transit day number as the sunrise but with the hour angle added
     * rather than subtracted, and the same search for the candidate that actually falls on [date]. If an
     * earlier version of this file ever looks tempting to "simplify", the sunrise comment above is the
     * reason the search exists - a right clock time on the wrong day already shipped once.
     */
    fun sunsetUtcMillis(place: PanchangaPlace, date: LocalDate): Long? {
        val base = date.toEpochDay().toDouble() + 2440587.5
        val first = floor(base - 2451545.012 + place.longitudeDeg / 360.0)
        for (shift in -1..2) {
            val candidate = sunsetForTransitDay(place, first + shift) ?: continue
            if (place.localDateOf(candidate) == date) return candidate
        }
        return null
    }

    /** Altitude -0.833 degrees, the same limb as the sunrise, for one of Meeus' transit day numbers. */
    private fun sunsetForTransitDay(place: PanchangaPlace, n: Double): Long? {
        val star = n - place.longitudeDeg / 360.0
        val m = norm(357.5291 + 0.98560028 * star)
        val c = 1.9148 * sin(m * DEG) + 0.02 * sin(2 * m * DEG) + 0.0003 * sin(3 * m * DEG)
        val lambda = norm(m + c + 180.0 + 102.9372)
        val transit = J2000 + star + 0.0053 * sin(m * DEG) - 0.0069 * sin(2 * lambda * DEG)
        val sinDecl = sin(lambda * DEG) * sin(23.4397 * DEG)
        val cosDecl = kotlin.math.sqrt(1.0 - sinDecl * sinDecl)
        val cosAngle =
            (sin(-0.833 * DEG) - sin(place.latitudeDeg * DEG) * sinDecl) / (cos(place.latitudeDeg * DEG) * cosDecl)
        if (cosAngle !in -1.0..1.0) return null
        return jdToUtcMillis(transit + acos(cosAngle) / DEG / 360.0)
    }

    /** Altitude -0.833 degrees: the standard refracted solar limb, for one of Meeus' transit day numbers. */
    private fun sunriseForTransitDay(place: PanchangaPlace, n: Double): Long? {
        val star = n - place.longitudeDeg / 360.0
        val m = norm(357.5291 + 0.98560028 * star)
        val c = 1.9148 * sin(m * DEG) + 0.02 * sin(2 * m * DEG) + 0.0003 * sin(3 * m * DEG)
        val lambda = norm(m + c + 180.0 + 102.9372)
        val transit = J2000 + star + 0.0053 * sin(m * DEG) - 0.0069 * sin(2 * lambda * DEG)
        val sinDecl = sin(lambda * DEG) * sin(23.4397 * DEG)
        val cosDecl = kotlin.math.sqrt(1.0 - sinDecl * sinDecl)
        val cosAngle =
            (sin(-0.833 * DEG) - sin(place.latitudeDeg * DEG) * sinDecl) / (cos(place.latitudeDeg * DEG) * cosDecl)
        if (cosAngle !in -1.0..1.0) return null
        return jdToUtcMillis(transit - acos(cosAngle) / DEG / 360.0)
    }

    /**
     * Day 1 of the Tamil month whose sign [index] is: the traditional day, at [place], that contains the
     * last moment the Sun entered that sign at or before the end of [date].
     */
    private fun monthStart(place: PanchangaPlace, index: Int, date: LocalDate): LocalDate? {
        val end = place.dayStartUtcMillis(date) + 2 * PanchangaPlace.MILLIS_PER_DAY
        val ingress = lastUpwardCrossing(::siderealSunLongitude, index * 30.0, end, 45 * PanchangaPlace.MILLIS_PER_DAY)
            ?: return null
        // Take the last sunrise at or before the ingress: that sunrise opened the day the almanac names.
        // An ingress in the small hours (Margazhi 2026 falls at 00:37 IST) belongs to the day that began at
        // the PREVIOUS sunrise, so the scan has to start a day back, not on the ingress's own date.
        var best: Long? = null
        var day = place.localDateOf(ingress).minusDays(1)
        repeat(4) {
            val sunrise = sunriseUtcMillis(place, day)
            if (sunrise != null && sunrise <= ingress) best = sunrise
            day = day.plusDays(1)
        }
        // No usable sunrise (a polar place, where every Tamil day boundary there is a convention anyway):
        // fall back to the ingress's own civil date rather than refusing to answer.
        // `best` is assigned inside a lambda, so it cannot be smart-cast: copy it to a val first.
        val sunrise = best
        val start = place.localDateOf(sunrise ?: ingress)
        return if (start.isAfter(date)) null else start
    }

    /**
     * Which Tamil month [date] falls in at [place], and its day number; null only when the Sun's position
     * cannot be evaluated (never for a real place or a plausible date).
     */
    fun tamilMonth(place: PanchangaPlace, date: LocalDate): TamilSolarMonth? {
        val localNoon = place.dayStartUtcMillis(date) + 12 * 3600_000L
        val sign = floor(siderealSunLongitude(localNoon) / 30.0).toInt()
        var bestIndex = -1
        var bestStart: LocalDate? = null
        for (candidate in intArrayOf(sign, (sign + 1) % 12, (sign + 11) % 12)) {
            val start = monthStart(place, candidate, date) ?: continue
            if (bestStart == null || start.isAfter(bestStart)) {
                bestStart = start
                bestIndex = candidate
            }
        }
        val start = bestStart ?: return null
        val dayNumber = (date.toEpochDay() - start.toEpochDay()).toInt() + 1
        if (dayNumber < 1 || dayNumber > 33) return null
        return TamilSolarMonth(bestIndex, RASI_TAMIL[bestIndex], RASI_ENGLISH[bestIndex], dayNumber, start)
    }

    /** The new-moon instant at or before [endUtcMillis]. */
    fun previousNewMoon(endUtcMillis: Long): Long? =
        lastUpwardCrossing(::elongation, 0.0, endUtcMillis, 45 * PanchangaPlace.MILLIS_PER_DAY)

    /** The full-moon instant at or before [endUtcMillis]. */
    fun previousFullMoon(endUtcMillis: Long): Long? =
        lastUpwardCrossing(::elongation, 180.0, endUtcMillis, 45 * PanchangaPlace.MILLIS_PER_DAY)

    /**
     * அமாவாசை or பௌர்ணமி when [date] is the civil day, at [place], on which the Moon
     * actually changes phase; null on every other day, which means "say nothing".
     */
    fun lunarEvent(place: PanchangaPlace, date: LocalDate): LunarEventDay? {
        val endOfDay = place.dayStartUtcMillis(date) + PanchangaPlace.MILLIS_PER_DAY
        previousNewMoon(endOfDay)?.let { instant ->
            if (place.localDateOf(instant) == date) {
                return LunarEventDay(
                    tamil = "அமாவாசை",
                    english = "amavasai",
                    instantUtcMillis = instant,
                    detail = "new moon at ${place.localClock(instant)} local time on $date",
                )
            }
        }
        previousFullMoon(endOfDay)?.let { instant ->
            if (place.localDateOf(instant) == date) {
                return LunarEventDay(
                    tamil = "பௌர்ணமி",
                    english = "pournami",
                    instantUtcMillis = instant,
                    detail = "full moon at ${place.localClock(instant)} local time on $date",
                )
            }
        }
        return null
    }

    /**
     * Moon age in days at this place's midnight: 0 at new moon, about 14.77 at full moon, from the real
     * syzygy rather than a mean period. Negative ages and gaps beyond one month mean the search failed.
     */
    fun moonAgeDays(place: PanchangaPlace, date: LocalDate): Double {
        val midnight = place.dayStartUtcMillis(date)
        val newMoon = previousNewMoon(midnight) ?: return -1.0
        return (midnight - newMoon).toDouble() / PanchangaPlace.MILLIS_PER_DAY
    }

    /**
     * True in the waxing half (வளர்பிறை), false in the waning half (தேய்பிறை).
     *
     * Amanta reckoning, resolved with the owner on 10 December 2026: a fortnight begins the day
     * AFTER the amavasai day and ends on the pournami day, so 10 December 2026 - the day after the
     * 9 December amavasai - is வளர்பிறை even though 24 November's full moon was only sixteen
     * days earlier. Comparing the two newest syzygies instead of reading a moon age keeps this answer
     * identical to the day [lunarEvent] names, so the sentence can never call a day both amavasai and
     * waxing. Do not "correct" this to the sample sentence in the owner's request, which illustrated the
     * vocabulary rather than asserting that day's paksha.
     */
    fun isWaxing(place: PanchangaPlace, date: LocalDate): Boolean {
        val midnight = place.dayStartUtcMillis(date)
        val newMoon = previousNewMoon(midnight) ?: return false
        val fullMoon = previousFullMoon(midnight) ?: return false
        return place.localDateOf(newMoon).isAfter(place.localDateOf(fullMoon))
    }
}
