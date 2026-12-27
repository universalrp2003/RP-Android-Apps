package com.universalrp.rpastrology.engine

import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Names
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/**
 * Pure-Kotlin live-sky mathematics (no native code, JVM-testable): sidereal
 * time, ecliptic → equatorial → horizontal conversion for an observer at
 * (lat, lonEast), the geometric ascendant, the 3D dome mapping and the
 * Navagraha sky snapshot used by the live 3D sky opening screen.
 *
 * Planet longitudes/latitudes/speeds come from the Swiss Ephemeris bridge
 * (see SkyLiveProvider); this object only converts them. Formulas follow
 * Meeus, Astronomical Algorithms (GMST polynomial, obliquity), and produce
 * altitudes/azimuths (0° = N, 90° = E) accurate to arc-seconds for the
 * visual sky — the ascendant computed here is the ecliptic/horizon
 * intersection, identical in definition to the Placidus 1st cusp used for
 * charts.
 */
object SkyProjectionEngine {

    /** Unit direction on the sky dome: x = East, y = Zenith, z = North. */
    data class Vec3(val x: Double, val y: Double, val z: Double)

    /** Day/twilight/night bands by the Sun's altitude (spec thresholds). */
    enum class SkyState { DAY, CIVIL_TWILIGHT, NAUTICAL_TWILIGHT, NIGHT }

    /** One body's geocentric ecliptic position as fed into [buildSnapshot]. */
    data class BodyInput(
        val graha: Graha,
        /** Sidereal longitude (active ayanamsa), degrees 0–360. */
        val siderealLonDeg: Double,
        /** Ecliptic latitude β, degrees (0 for Sun/nodes when unknown). */
        val eclipticLatDeg: Double,
        /** dλ/dt in degrees/day (negative = retrograde). */
        val speedDegPerDay: Double
    )

    /** A Navagraha placed on the observer's sky at one instant. */
    data class SkyPlanet(
        val graha: Graha,
        val siderealLonDeg: Double,
        val tropicalLonDeg: Double,
        val eclipticLatDeg: Double,
        val speedDegPerDay: Double,
        val retrograde: Boolean,
        val combust: Boolean,
        /** Local horizontal coordinates, degrees. */
        val altitudeDeg: Double,
        val azimuthDeg: Double,
        /** Unit dome direction (see [domeUnit]). */
        val dome: Vec3
    ) {
        val aboveHorizon: Boolean get() = altitudeDeg >= 0.0
    }

    /** Everything the live sky screen draws for one instant/observer. */
    data class SkySnapshot(
        val jdUt: Double,
        val ayanamsaDeg: Double,
        val latitudeDeg: Double,
        val longitudeDeg: Double,
        val lstDeg: Double,
        /** Exactly the 9 Navagrahas, in [Names.GRAHAS_9] order. */
        val planets: List<SkyPlanet>,
        /** Sidereal ascendant (rising ecliptic degree) and its horizon coords. */
        val ascendantSiderealDeg: Double,
        val ascendantAltitudeDeg: Double,
        val ascendantAzimuthDeg: Double,
        val sunAltitudeDeg: Double,
        val sunAzimuthDeg: Double,
        /** (Moon − Sun) longitude difference, 0–360 (0 = new, 180 = full). */
        val moonPhaseDeg: Double,
        val state: SkyState
    ) {
        fun planet(graha: Graha): SkyPlanet = planets.first { it.graha == graha }
        val sun: SkyPlanet get() = planet(Graha.SUN)
        val moon: SkyPlanet get() = planet(Graha.MOON)
    }

    /**
     * Traditional combust (asta) limits: a graha within this many degrees
     * of the Sun is "burnt". Moon and the nodes are never marked combust.
     */
    private val COMBUST_LIMIT_DEG: Map<Graha, Double> = mapOf(
        Graha.MERCURY to 14.0,
        Graha.VENUS to 10.0,
        Graha.MARS to 17.0,
        Graha.JUPITER to 11.0,
        Graha.SATURN to 15.0
    )

    /** GMST in degrees (Meeus polynomial, UT). */
    fun gmstDeg(jdUt: Double): Double {
        val t = (jdUt - 2451545.0) / 36525.0
        return AstroMath.normalize360(
            280.46061837 + 360.98564736629 * (jdUt - 2451545.0) +
                0.000387933 * t * t - t * t * t / 38710000.0
        )
    }

    /** Local sidereal time in degrees for longitude [lonDeg] east. */
    fun lstDeg(jdUt: Double, lonDeg: Double): Double =
        AstroMath.normalize360(gmstDeg(jdUt) + lonDeg)

    /** Mean obliquity of the ecliptic in degrees. */
    fun obliquityDeg(jdUt: Double): Double {
        val t = (jdUt - 2451545.0) / 36525.0
        return 23.4392911 - 0.013004167 * t
    }

    /** Ecliptic (λ, β) → equatorial (α, δ), degrees; α normalized 0–360. */
    fun eclipticToEquatorial(lonDeg: Double, latDeg: Double, jdUt: Double): Pair<Double, Double> {
        val eps = Math.toRadians(obliquityDeg(jdUt))
        val lam = Math.toRadians(lonDeg)
        val beta = Math.toRadians(latDeg)
        val sinDelta = sin(beta) * cos(eps) + cos(beta) * sin(eps) * sin(lam)
        val delta = Math.asin(sinDelta.coerceIn(-1.0, 1.0))
        val alpha = atan2(
            sin(lam) * cos(eps) - tan(beta) * sin(eps),
            cos(lam)
        )
        return AstroMath.normalize360(Math.toDegrees(alpha)) to Math.toDegrees(delta)
    }

    /**
     * Equatorial (α, δ) → horizontal (Alt, Az) for observer latitude
     * [latDeg] at instant [jdUt]; Az measured from North through East.
     */
    fun equatorialToHorizontal(
        alphaDeg: Double,
        deltaDeg: Double,
        jdUt: Double,
        latDeg: Double,
        lonDeg: Double
    ): Pair<Double, Double> {
        val lst = Math.toRadians(lstDeg(jdUt, lonDeg))
        val delta = Math.toRadians(deltaDeg)
        val phi = Math.toRadians(latDeg)
        val h = lst - Math.toRadians(alphaDeg)
        val sinAlt = sin(phi) * sin(delta) + cos(phi) * cos(delta) * cos(h)
        val alt = Math.asin(sinAlt.coerceIn(-1.0, 1.0))
        val az = atan2(
            -sin(h),
            tan(delta) * cos(phi) - sin(phi) * cos(h)
        )
        return Math.toDegrees(alt) to AstroMath.normalize360(Math.toDegrees(az))
    }

    /** Ecliptic (λ_trop, β) → horizontal (Alt, Az) in one step. */
    fun eclipticToHorizontal(
        tropicalLonDeg: Double,
        eclipticLatDeg: Double,
        jdUt: Double,
        latDeg: Double,
        lonDeg: Double
    ): Pair<Double, Double> {
        val (alpha, delta) = eclipticToEquatorial(tropicalLonDeg, eclipticLatDeg, jdUt)
        return equatorialToHorizontal(alpha, delta, jdUt, latDeg, lonDeg)
    }

    /**
     * Tropical longitude of the ascendant: the ecliptic point on the
     * eastern horizon (Alt = 0). Closed form via the intersection of the
     * ecliptic and horizon planes; the western root is discarded by
     * choosing the azimuth in the eastern half (sin Az > 0).
     */
    fun ascendantTropicalDeg(jdUt: Double, latDeg: Double, lonDeg: Double): Double {
        val lst = Math.toRadians(lstDeg(jdUt, lonDeg))
        val eps = Math.toRadians(obliquityDeg(jdUt))
        val phi = Math.toRadians(latDeg)
        val y = cos(phi) * cos(lst)
        val x = -(sin(eps) * sin(phi) + cos(eps) * cos(phi) * sin(lst))
        var lam = AstroMath.normalize360(Math.toDegrees(atan2(y, x)))
        val az = eclipticToHorizontal(lam, 0.0, jdUt, latDeg, lonDeg).second
        if (az > 180.0) lam = AstroMath.normalize360(lam + 180.0)
        return lam
    }

    /** (Alt, Az) → unit dome vector (East +X, Zenith +Y, North +Z). */
    fun domeUnit(altitudeDeg: Double, azimuthDeg: Double): Vec3 {
        val alt = Math.toRadians(altitudeDeg)
        val az = Math.toRadians(azimuthDeg)
        val cosAlt = cos(alt)
        return Vec3(cosAlt * sin(az), sin(alt), cosAlt * cos(az))
    }

    /** Cross product in component space (device-frame helper). */
    fun cross(a: Vec3, b: Vec3): Vec3 = Vec3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )

    /**
     * Camera basis (screen-right, screen-up, forward) in dome
     * coordinates for yaw/pitch manual control. yaw = -(centre
     * azimuth): yaw 0 / pitch 0 faces North; south at the centre
     * puts East screen-left and West screen-right (clockwise).
     */
    fun yawPitchBasis(yawRad: Double, pitchRad: Double): Triple<Vec3, Vec3, Vec3> {
        val cy = cos(yawRad); val sy = sin(yawRad)
        val cp = cos(pitchRad); val sp = sin(pitchRad)
        return Triple(
            Vec3(cy, 0.0, sy),
            Vec3(sy * sp, cp, -cy * sp),
            Vec3(-sy * cp, sp, cy * cp)
        )
    }

    /**
     * Camera basis (right, up, forward) in dome coordinates from the
     * device-frame unit up vector [upD] (accelerometer) and the
     * horizontal magnetic-north vector [northD], both expressed in
     * device coordinates (X right, Y to top edge, Z out of screen).
     * eastD = northD x upD (device frame is right-handed); screen
     * right/up/forward are the device +X/+Y/-Z axes in world
     * components, so the view is faithful in every pose and azimuth
     * runs clockwise N->E->S->W on the ground disc (owner 0.7.7).
     */
    fun basisFromDeviceVectors(upD: Vec3, northD: Vec3): Triple<Vec3, Vec3, Vec3> {
        val eastD = cross(northD, upD)
        return Triple(
            Vec3(eastD.x, upD.x, northD.x),
            Vec3(eastD.y, upD.y, northD.y),
            Vec3(-eastD.z, -upD.z, -northD.z)
        )
    }

    /**
     * Shortest signed delta from [currentDeg] to [targetDeg] on the
     * degree circle, in (-180, 180]: ((t - c + 540) % 360) - 180.
     */
    fun shortestDeltaDeg(targetDeg: Double, currentDeg: Double): Double =
        ((targetDeg - currentDeg + 540.0) % 360.0) - 180.0

    /**
     * Flat/upright azimuth-source hysteresis (owner 0.7.9): while
     * the phone is clearly upright (screen-normal tilt from vertical
     * > 55 deg) the forward azimuth is used; clearly flat (< 45 deg)
     * the top-edge azimuth is used; in between the previous source
     * is kept so the view never flips at the boundary.
     */
    fun isFlatForAzimuth(tiltDeg: Double, currentlyFlat: Boolean): Boolean = when {
        tiltDeg > 55.0 -> false
        tiltDeg < 45.0 -> true
        else -> currentlyFlat
    }

    /**
     * Circular compass-azimuth stabilizer (owner 0.7.9): a 5-sample
     * circular-mean buffer (atan2 of summed sin/cos, rejecting
     * magnetic spikes), then a stationary deadband with adaptive
     * smoothing — |delta| < 1.8 deg: no update (zero shaking when
     * still); 1.8..8 deg: alpha 0.08; > 8 deg: alpha 0.25.
     * Returns the filtered azimuth normalized to [0, 360).
     */
    class CompassAzimuthFilter {
        private val buffer = DoubleArray(5)
        private var count = 0
        private var index = 0
        private var filtered: Double? = null

        fun update(rawAzimuthDeg: Double): Double {
            val raw = AstroMath.normalize360(rawAzimuthDeg)
            buffer[index] = raw
            index = (index + 1) % buffer.size
            if (count < buffer.size) count++
            var sinSum = 0.0
            var cosSum = 0.0
            for (i in 0 until count) {
                val r = Math.toRadians(buffer[i])
                sinSum += sin(r)
                cosSum += cos(r)
            }
            val buffered = AstroMath.normalize360(Math.toDegrees(atan2(sinSum, cosSum)))
            val f = filtered
            if (f == null) {
                filtered = buffered
                return buffered
            }
            val delta = shortestDeltaDeg(buffered, f)
            val ad = abs(delta)
            val alpha = when {
                ad < 1.8 -> 0.0
                ad <= 8.0 -> 0.08
                else -> 0.25
            }
            val nf = AstroMath.normalize360(f + delta * alpha)
            filtered = nf
            return nf
        }
    }

    /** Moon phase angle: (Moon − Sun) sidereal longitudes, 0–360. */
    fun moonPhaseDeg(sunSiderealLonDeg: Double, moonSiderealLonDeg: Double): Double =
        AstroMath.normalize360(moonSiderealLonDeg - sunSiderealLonDeg)

    /** Fraction of the Moon's disc lit: 0 at new, 1 at full. */
    /** Ground-shadow azimuth: directly opposite the Sun (owner 0.7.5). */
    fun shadowAzimuthDeg(sunAzimuthDeg: Double): Double =
        (sunAzimuthDeg + 180.0) % 360.0

    /**
     * Shadow length factor for a standing observer: `1 / tan(alt)`
     * with the altitude clamped to the readable band (owner 0.7.5).
     */
    fun shadowLengthScale(sunAltitudeDeg: Double): Double {
        val altRad = Math.toRadians(sunAltitudeDeg.coerceIn(6.0, 82.0))
        return (1.0 / tan(altRad)).coerceIn(0.35, 3.2)
    }

    /**
     * Shadow opacity: hidden at/below 0.5° altitude, faint near the
     * horizon, crisp translucent charcoal at midday (owner 0.7.5).
     */
    fun shadowAlpha(sunAltitudeDeg: Double): Float {
        if (sunAltitudeDeg <= 0.5) return 0f
        val t = ((sunAltitudeDeg - 0.5) / 40.0).coerceIn(0.0, 1.0)
        return (0.14 + 0.28 * t).toFloat() // max 0.42 at midday
    }

    fun moonIllumination(phaseDeg: Double): Double =
        (1.0 - cos(Math.toRadians(phaseDeg))) / 2.0

    /** Day/twilight band from the Sun's altitude (spec thresholds). */
    fun skyState(sunAltitudeDeg: Double): SkyState = when {
        sunAltitudeDeg > 6.0 -> SkyState.DAY
        sunAltitudeDeg >= -6.0 -> SkyState.CIVIL_TWILIGHT
        sunAltitudeDeg >= -18.0 -> SkyState.NAUTICAL_TWILIGHT
        else -> SkyState.NIGHT
    }

    fun isCombust(graha: Graha, siderealLonDeg: Double, sunSiderealLonDeg: Double): Boolean {
        val limit = COMBUST_LIMIT_DEG[graha] ?: return false
        return abs(AstroMath.angularDiffDeg(siderealLonDeg, sunSiderealLonDeg)) <= limit
    }

    /**
     * Assembles the 9-graha sky snapshot. Bodies outside [Names.GRAHAS_9]
     * (Uranus/Neptune/Pluto) are dropped, missing grahas are omitted, and
     * the survivors are emitted in Navagraha order.
     */
    fun buildSnapshot(
        jdUt: Double,
        ayanamsaDeg: Double,
        latitudeDeg: Double,
        longitudeDeg: Double,
        bodies: List<BodyInput>
    ): SkySnapshot {
        val byGraha = bodies.associateBy { it.graha }
        val sunSid = byGraha.getValue(Graha.SUN).siderealLonDeg
        val planets = Names.GRAHAS_9.mapNotNull { graha ->
            val b = byGraha[graha] ?: return@mapNotNull null
            val tropicalLon = AstroMath.normalize360(b.siderealLonDeg + ayanamsaDeg)
            val (alt, az) = eclipticToHorizontal(
                tropicalLon, b.eclipticLatDeg, jdUt, latitudeDeg, longitudeDeg
            )
            SkyPlanet(
                graha = graha,
                siderealLonDeg = AstroMath.normalize360(b.siderealLonDeg),
                tropicalLonDeg = tropicalLon,
                eclipticLatDeg = b.eclipticLatDeg,
                speedDegPerDay = b.speedDegPerDay,
                retrograde = b.speedDegPerDay < 0.0,
                combust = isCombust(graha, b.siderealLonDeg, sunSid),
                altitudeDeg = alt,
                azimuthDeg = az,
                dome = domeUnit(alt, az)
            )
        }
        val ascTropical = ascendantTropicalDeg(jdUt, latitudeDeg, longitudeDeg)
        val (ascAlt, ascAz) = eclipticToHorizontal(
            ascTropical, 0.0, jdUt, latitudeDeg, longitudeDeg
        )
        val sun = planets.firstOrNull { it.graha == Graha.SUN }
        val moon = planets.firstOrNull { it.graha == Graha.MOON }
        return SkySnapshot(
            jdUt = jdUt,
            ayanamsaDeg = ayanamsaDeg,
            latitudeDeg = latitudeDeg,
            longitudeDeg = longitudeDeg,
            lstDeg = lstDeg(jdUt, longitudeDeg),
            planets = planets,
            ascendantSiderealDeg = AstroMath.normalize360(ascTropical - ayanamsaDeg),
            ascendantAltitudeDeg = ascAlt,
            ascendantAzimuthDeg = ascAz,
            sunAltitudeDeg = sun?.altitudeDeg ?: 0.0,
            sunAzimuthDeg = sun?.azimuthDeg ?: 0.0,
            moonPhaseDeg = if (sun != null && moon != null) {
                moonPhaseDeg(sun.siderealLonDeg, moon.siderealLonDeg)
            } else {
                0.0
            },
            state = skyState(sun?.altitudeDeg ?: 0.0)
        )
    }
}
