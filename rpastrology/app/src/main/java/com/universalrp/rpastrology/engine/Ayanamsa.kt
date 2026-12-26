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
/** Selectable ayanamsa systems (Settings screen, owner 0.7.0). */
enum class AyanamsaMode { KP_NEW, KP_OLD, LAHIRI, RAMAN, TRUE_CHITRA }

object Ayanamsa {

    fun kpNewDeg(jdUt: Double): Double =
        23.76657693 + 3.8219002102e-05 * (jdUt - 2451545.0)

    /**
     * The other ayanamsas are exact linear functions of JD (verified
     * against Swiss Ephemeris swe_get_ayanamsa_ut: KP Old / Lahiri /
     * Raman share the precession rate 3.82447e-5 °/day and differ only
     * by their J2000 constants; residual < 0.1 arc-second 1900–2100).
     */
    fun kpOldDeg(jdUt: Double): Double =
        23.76024004 + 3.82447113e-05 * (jdUt - 2451545.0)

    fun lahiriDeg(jdUt: Double): Double =
        23.85709235 + 3.82447080e-05 * (jdUt - 2451545.0)

    fun ramanDeg(jdUt: Double): Double =
        22.41079104 + 3.82447113e-05 * (jdUt - 2451545.0)

    /**
     * True Chitra (Spica fixed at sidereal 0°00'00"): quadratic fit to
     * Swiss Ephemeris SE_SIDM_TRUE_CITRA over 1900–2100 (max residual
     * ≈22 arc-seconds at the range edges, <5″ across 1950–2050).
     */
    fun trueChitraDeg(jdUt: Double): Double {
        val t = jdUt - 2451545.0
        return 23.84127323 + 3.8192076744e-05 * t + 4.830796e-13 * t * t
    }

    fun degFor(mode: AyanamsaMode, jdUt: Double): Double = when (mode) {
        AyanamsaMode.KP_NEW -> kpNewDeg(jdUt)
        AyanamsaMode.KP_OLD -> kpOldDeg(jdUt)
        AyanamsaMode.LAHIRI -> lahiriDeg(jdUt)
        AyanamsaMode.RAMAN -> ramanDeg(jdUt)
        AyanamsaMode.TRUE_CHITRA -> trueChitraDeg(jdUt)
    }
}
