package com.universalrp.rpastrology.engine

import android.content.Context
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.SubLordTable
import com.universalrp.rpastrology.kp.Vimshottari
import java.time.LocalDateTime
import java.time.ZoneId

data class BirthInput(
    val name: String,
    val localDateTime: LocalDateTime,
    val zoneId: ZoneId,
    /** Degrees north (negative = south). */
    val latitudeDeg: Double,
    /** Degrees east (negative = west). */
    val longitudeDeg: Double,
    /** False = Mean Node (default, as in the reference charts), true = True Node. */
    val trueNode: Boolean = false
)

data class PlanetPosition(
    val graha: Graha,
    val siderealLon: Double,
    val speedLonDegPerDay: Double,
    val retrograde: Boolean,
    val signIndex: Int,
    val starIndex: Int,
    val pada: Int,
    val starLord: Graha,
    val subLord: Graha,
    val subSubLord: Graha,
    val subSubSubLord: Graha
) {
    /** Position inside its sign, 0°–30°. */
    val degreeInSign: Double get() = siderealLon % 30.0
}

data class ChartResult(
    val input: BirthInput,
    val jdUt: Double,
    val ayanamsaDeg: Double,
    /** Sun, Moon, Mars, Mercury, Jupiter, Venus, Saturn, Rahu, Ketu, Uranus, Neptune, Pluto. */
    val planets: List<PlanetPosition>,
    /** Sidereal ascendant (lagna). */
    val ascendantSidereal: Double,
    /** 12 Placidus cusps, sidereal; index 0 is the 1st cusp (= ascendant). */
    val cuspsSidereal: List<Double>,
    val dashaBalanceLord: Graha,
    val dashaBalanceDays: Double
) {
    fun planet(graha: Graha): PlanetPosition = planets.first { it.graha == graha }
    val moon: PlanetPosition get() = planet(Graha.MOON)
}

/**
 * One chart calculation: local birth data → Swiss Ephemeris (tropical,
 * geometric) → KP New ayanamsa → sidereal planets/cusps → KP lords.
 *
 * Verification (project verification notes): against the owner's five
 * reference charts, cusps/ascendant match to ≤1 arc-second and the
 * ayanamsa to ≤0.3 arc-seconds; planet longitudes use Swiss Ephemeris'
 * DE431 geometric positions and can differ from the reference package's
 * internal ephemeris by up to ~35 arc-seconds.
 */
object ChartEngine {

    private data class BodySpec(val graha: Graha, val planetId: Int)

    private val BODIES: List<BodySpec> = listOf(
        BodySpec(Graha.SUN, SwissEphBridge.SE_SUN),
        BodySpec(Graha.MOON, SwissEphBridge.SE_MOON),
        BodySpec(Graha.MARS, SwissEphBridge.SE_MARS),
        BodySpec(Graha.MERCURY, SwissEphBridge.SE_MERCURY),
        BodySpec(Graha.JUPITER, SwissEphBridge.SE_JUPITER),
        BodySpec(Graha.VENUS, SwissEphBridge.SE_VENUS),
        BodySpec(Graha.SATURN, SwissEphBridge.SE_SATURN),
        BodySpec(Graha.URANUS, SwissEphBridge.SE_URANUS),
        BodySpec(Graha.NEPTUNE, SwissEphBridge.SE_NEPTUNE),
        BodySpec(Graha.PLUTO, SwissEphBridge.SE_PLUTO)
    )

    fun calculate(
        context: Context,
        input: BirthInput,
        settings: AstrologySettings = AstrologySettings.DEFAULT
    ): ChartResult {
        SwissEphBridge.ensureEphemerisFiles(context)
        return calculateAtJd(input, AstroMath.juldayUt(input.localDateTime, input.zoneId), settings)
    }

    /**
     * Chart for an already-solved Julian Day (owner 0.8.15): the annual
     * solar-return chart (Tajaka Varshaphala) needs a chart at an instant
     * that is not the birth instant, without re-extracting the ephemeris
     * files. [calculate] is exactly this function after
     * [SwissEphBridge.ensureEphemerisFiles].
     */
    fun calculateAtJd(
        input: BirthInput,
        jdUt: Double,
        settings: AstrologySettings = AstrologySettings.DEFAULT
    ): ChartResult {
        val ayanamsa = Ayanamsa.degFor(settings.ayanamsa, jdUt)
        val flags = SwissEphBridge.FLAGS_TRUEPOS_SPEED

        fun siderealOf(tropicalLon: Double): Double =
            AstroMath.normalize360(tropicalLon - ayanamsa)

        val planets = ArrayList<PlanetPosition>(12)
        for (spec in BODIES) {
            val xx = SwissEphBridge.calcUt(jdUt, spec.planetId, flags)
            planets.add(buildPosition(spec.graha, siderealOf(xx[0]), xx[3]))
        }

        // Rahu from the nodes; Ketu is always exactly opposite.
        val nodeId = if (input.trueNode || settings.trueNode) SwissEphBridge.SE_TRUE_NODE else SwissEphBridge.SE_MEAN_NODE
        val nodeXX = SwissEphBridge.calcUt(jdUt, nodeId, flags)
        val rahuLon = siderealOf(nodeXX[0])
        planets.add(6, buildPosition(Graha.RAHU, rahuLon, nodeXX[3]))
        planets.add(7, buildPosition(Graha.KETU, AstroMath.normalize360(rahuLon + 180.0), nodeXX[3]))

        val houses = SwissEphBridge.housesEx(
            jdUt, 0, input.latitudeDeg, input.longitudeDeg, 'P'
        )
        val ascSid = siderealOf(houses[0])
        val cusps: List<Double> = when (settings.houseSystem) {
            HouseSystem.PLACIDUS -> {
                // Owner 0.8.21: Placidus can return non-finite cusps at extreme
                // latitudes; fall back to Equal House rather than propagate NaN.
                val placidus = (1..12).map { siderealOf(houses[it]) }
                if (placidus.all { it.isFinite() }) placidus
                else (0..11).map { AstroMath.normalize360(ascSid + it * 30.0) }
            }
            HouseSystem.WHOLE_SIGN -> {
                val ascSignStart = kotlin.math.floor(ascSid / 30.0) * 30.0
                (0..11).map { AstroMath.normalize360(ascSignStart + it * 30.0) }
            }
            HouseSystem.EQUAL -> (0..11).map { AstroMath.normalize360(ascSid + it * 30.0) }
        }

        val moonLon = planets.first { it.graha == Graha.MOON }.siderealLon
        val (balanceLord, balanceDays) = Vimshottari.balanceAtBirth(moonLon, settings.yearDays)

        return ChartResult(
            input = input,
            jdUt = jdUt,
            ayanamsaDeg = ayanamsa,
            planets = planets,
            ascendantSidereal = ascSid,
            cuspsSidereal = cusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    /**
     * Builds one KP [PlanetPosition] from a sidereal longitude (owner
     * 0.8.15). Used for ephemeris-free snapshots such as the transit chart
     * the 5-Gate Convergence engine feeds to the cross-check systems.
     */
    fun positionOf(
        graha: Graha,
        siderealLon: Double,
        speedDegPerDay: Double = 0.0
    ): PlanetPosition = buildPosition(graha, AstroMath.normalize360(siderealLon), speedDegPerDay)

    private fun buildPosition(graha: Graha, siderealLon: Double, speedLon: Double): PlanetPosition {
        val star = Nakshatra.starIndexOf(siderealLon)
        return PlanetPosition(
            graha = graha,
            siderealLon = siderealLon,
            speedLonDegPerDay = speedLon,
            retrograde = speedLon < 0,
            signIndex = Nakshatra.signIndexOf(siderealLon),
            starIndex = star,
            pada = Nakshatra.padaOf(siderealLon),
            starLord = Nakshatra.lordOfStar(star),
            subLord = SubLordTable.subLordOf(siderealLon).lord,
            subSubLord = SubLordTable.subSubLordOf(siderealLon).lord,
            subSubSubLord = SubLordTable.subSubSubLordOf(siderealLon).lord
        )
    }
}
