package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.ChartResult
import java.time.Instant
import java.time.ZoneId

/** The five KP levels of a point: sign lord, star lord, sub lord, sub-sub, sub-sub-sub. */
data class FiveLevels(
    val signLord: Graha,
    val starLord: Graha,
    val subLord: Graha,
    val subSubLord: Graha,
    val subSubSubLord: Graha
)

/**
 * Ruling planets and special points (spec §4.1/§4.3 tabs 3).
 *
 * For any chart (birth, "now" ruling-planets check, or transit), the
 * ruling sequence of the Lagna and of the Moon is read off their five
 * levels; the Day Lord is the weekday lord of the relevant date.
 * Fortuna Point = Ascendant + Moon − Sun (normalised), as specified.
 */
object RulingPlanets {

    fun levelsOf(siderealLon: Double): FiveLevels {
        val sign = Nakshatra.signIndexOf(siderealLon)
        val star = Nakshatra.starIndexOf(siderealLon)
        return FiveLevels(
            signLord = Names.SIGN_LORDS[sign],
            starLord = Nakshatra.lordOfStar(star),
            subLord = SubLordTable.subLordOf(siderealLon).lord,
            subSubLord = SubLordTable.subSubLordOf(siderealLon).lord,
            subSubSubLord = SubLordTable.subSubSubLordOf(siderealLon).lord
        )
    }

    fun lagnaLevels(result: ChartResult): FiveLevels = levelsOf(result.ascendantSidereal)

    fun moonLevels(result: ChartResult): FiveLevels = levelsOf(result.moon.siderealLon)

    fun fortunaLon(result: ChartResult): Double = AstroMath.normalize360(
        result.ascendantSidereal + result.moon.siderealLon - result.planet(Graha.SUN).siderealLon
    )

    /** Weekday lord (Sunday = Sun, Monday = Moon, …) of the local date at [instant]. */
    fun dayLordAt(instant: Instant, zone: ZoneId): Graha =
        PanchangamEngine.weekdayLord(instant.atZone(zone).dayOfWeek)
}
