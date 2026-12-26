package com.universalrp.rpastrology.engine

/**
 * Sidereal ayanamsas.
 *
 * [kpNewDeg] is the "Krishnamurti (KP New)" ayanamsa exactly as printed by
 * the reference charts this app is verified against (KP Stellar printouts
 * held by the project owner). It is NOT Swiss Ephemeris' built-in
 * SE_SIDM_KRISHNAMURTI_VP291 (about 49 arc-seconds higher) nor
 * SE_SIDM_KRISHNAMURTI / KP Old (about 23 arc-seconds lower): a straight
 * line fitted through the five printed values reproduces every one of
 * them to within 0.3 arc-seconds over 1957-2015:
 *
 *   1957-05-12  23°10'17.01"    2009-07-02  23°53'57.40"
 *   1981-08-13  23°30'35.63"    2015-12-27  23°59'23.08"
 *   1985-09-28  23°34'02.86"
 *
 * Fitted: ayanamsa(JD) = 23.76657693° + 3.8219002102e-5 °/day × (JD − 2451545),
 * i.e. 23°45'59.7" at J2000, rate 50.255 arc-seconds/year. All arithmetic is
 * in tropical-longitude minus ayanamsa, which is exactly how the reference
 * cusps were verified (within 1 arc-second, all 12 cusps, both full charts).
 */
object Ayanamsa {

    fun kpNewDeg(jdUt: Double): Double =
        23.76657693 + 3.8219002102e-05 * (jdUt - 2451545.0)
}
