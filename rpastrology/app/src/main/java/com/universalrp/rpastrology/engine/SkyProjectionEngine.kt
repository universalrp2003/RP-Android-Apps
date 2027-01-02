package com.universalrp.rpastrology.engine

import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Names
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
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
     * Adaptive circular low-pass compass filter (owner 0.8.5):
     * shortest-arc delta across the 359<->0 boundary, a 1.2 deg
     * hold deadband (zero shake when resting), and alpha scaled
     * with turn speed — never clamped or frozen, so continuous
     * 360 deg rotation tracks smoothly through north. The old
     * 5-sample circular-mean buffer (0.7.9) lagged behind steady
     * rotation and broke full-circle turns; replaced wholesale.
     */
    class CompassAzimuthFilter {
        private var filteredDeg: Float? = null

        fun update(rawAzimuthDeg: Float): Float {
            val raw = ((rawAzimuthDeg % 360f) + 360f) % 360f
            val f = filteredDeg
            if (f == null) {
                filteredDeg = raw
                return raw
            }
            val diff = ((raw - f + 540f) % 360f) - 180f
            if (abs(diff) < 1.2f) return f
            val alpha = ((abs(diff) - 1.2f) / 15f).coerceIn(0.08f, 0.35f)
            val nf = (f + alpha * diff + 360f) % 360f
            filteredDeg = nf
            return nf
        }

        fun reset() {
            filteredDeg = null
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

    /** Pairwise sidereal separation, wrap-safe (359° vs 1° is 2°). */
    fun siderealSeparationDeg(a: SkyPlanet, b: SkyPlanet): Double =
        abs(AstroMath.angularDiffDeg(a.siderealLonDeg, b.siderealLonDeg))

    /**
     * Graha pairs whose sidereal longitudes lie within [orbDeg] of each
     * other (owner 0.8.20). Each unordered pair appears once; the Rahu–Ketu
     * axis is always 180° apart and is excluded explicitly.
     */
    fun conjunctions(planets: List<SkyPlanet>, orbDeg: Double = 5.0): List<Triple<Graha, Graha, Double>> {
        val out = ArrayList<Triple<Graha, Graha, Double>>()
        for (i in planets.indices) {
            for (j in i + 1 until planets.size) {
                val a = planets[i]
                val b = planets[j]
                if (isNodePair(a.graha, b.graha)) continue
                val sep = siderealSeparationDeg(a, b)
                if (sep <= orbDeg) out.add(Triple(a.graha, b.graha, sep))
            }
        }
        return out.sortedBy { it.third }
    }

    /**
     * Nearest Sun or Moon within [orbDeg] of Rahu or Ketu, as
     * (luminary, node, separation). Null when neither luminary is close to
     * a node (owner 0.8.20).
     */
    fun eclipseHit(planets: List<SkyPlanet>, orbDeg: Double = 12.0): Triple<Graha, Graha, Double>? {
        val nodes = planets.filter { it.graha == Graha.RAHU || it.graha == Graha.KETU }
        val lights = planets.filter { it.graha == Graha.SUN || it.graha == Graha.MOON }
        var best: Triple<Graha, Graha, Double>? = null
        for (light in lights) {
            for (node in nodes) {
                val sep = siderealSeparationDeg(light, node)
                if (sep <= orbDeg && (best == null || sep < best.third)) {
                    best = Triple(light.graha, node.graha, sep)
                }
            }
        }
        return best
    }

    /** English summary such as "Sun–Rahu 3.2°", or null outside the orb. */
    fun eclipseProximity(planets: List<SkyPlanet>, orbDeg: Double = 12.0): String? =
        eclipseHit(planets, orbDeg)?.let { (light, node, sep) ->
            String.format(java.util.Locale.US, "%s–%s %.1f°", light.name.lowercase().replaceFirstChar { it.uppercase() },
                node.name.lowercase().replaceFirstChar { it.uppercase() }, sep)
        }

    private fun isNodePair(a: Graha, b: Graha): Boolean =
        (a == Graha.RAHU && b == Graha.KETU) || (a == Graha.KETU && b == Graha.RAHU)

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

    // ------------------------------------------------------------------
    // Unobstructed sky window (owner 0.8.17)
    // ------------------------------------------------------------------

    /**
     * Vertical band the dome is drawn in: everything between the slim top
     * header and the bottom dock is "the sky". The dome centre is the middle
     * of that band — not 48 % of the raw screen height — so a planet at the
     * zenith (Mars/Moon at high altitude) is never hidden behind the header,
     * and one at the horizon rim is never hidden behind the dock.
     */
    data class SkyViewport(
        val topPx: Float,
        val bottomPx: Float,
        val centerYPx: Float,
        val heightPx: Float
    ) {
        /** True when a screen y is inside the unobstructed band. */
        fun contains(y: Float, margin: Float = 0f): Boolean =
            y >= topPx - margin && y <= bottomPx + margin
    }

    /**
     * Sky window for a canvas of [heightPx] with a header of [topInsetPx] and a
     * bottom dock of [bottomInsetPx]. Insets are clamped to the canvas, and an
     * impossible pair (huge insets, split-screen hairline) collapses to a
     * single mid-screen line instead of producing a negative window.
     */
    fun skyViewport(heightPx: Float, topInsetPx: Float, bottomInsetPx: Float): SkyViewport {
        val h = if (heightPx.isFinite() && heightPx > 0f) heightPx else 1f
        val rawTop = if (topInsetPx.isFinite()) topInsetPx else 0f
        val rawBottom = if (bottomInsetPx.isFinite()) bottomInsetPx else 0f
        val top = rawTop.coerceIn(0f, h)
        val bottom = (h - rawBottom).coerceIn(0f, h)
        if (bottom <= top) {
            val mid = ((top + bottom) / 2f).coerceIn(0f, h)
            return SkyViewport(mid, mid, mid, 1f)
        }
        return SkyViewport(top, bottom, (top + bottom) / 2f, bottom - top)
    }

    /**
     * Dome radius in px for a canvas [widthPx] wide inside [viewport]. 0.46
     * leaves a margin inside half the band (0.5), so the zenith and the
     * horizon rim both stay clear of the header and the dock at every zoom
     * step — the invariant [SkyViewport] tests pin.
     */
    fun domeScalePx(widthPx: Float, viewport: SkyViewport, zoom: Float = 1f): Float {
        val w = if (widthPx.isFinite() && widthPx > 0f) widthPx else 1f
        // Headroom to 12x for the full-screen telescope zoom (1x-10x);
        // the classic camera still clamps itself to 0.6x-2.6x.
        val z = if (zoom.isFinite()) zoom.coerceIn(0.6f, 12f) else 1f
        return minOf(w, viewport.heightPx) * 0.46f * z
    }

    /**
     * Telescope pinch anchoring for the Sky dome (owner gesture fix):
     * when zooming by [zoomRatio] (applied, after clamping) around a
     * 2-finger midpoint at normalized offset ([relXNorm], [relYNorm])
     * from screen centre (-0.5..0.5), rotate the camera by this much
     * (radians) so the dome point under the fingers stays put. Same
     * sign convention as drag-rotate: right/below → yaw/pitch increase.
     * Zero when the ratio is 1 (no zoom change this frame).
     */
    fun anchoredSkyRotation(
        relXNorm: Float, relYNorm: Float, zoomRatio: Float
    ): Pair<Float, Float> {
        val r = zoomRatio.coerceAtLeast(0.01f)
        val frac = 1f - 1f / r
        return Pair(relXNorm * frac * 2.4f, relYNorm * frac * 1.6f)
    }

    // ------------------------------------------------------------------
    // 360° gimbal-lock-free camera basis (owner 0.8.16)
    // ------------------------------------------------------------------

    /** Level reference basis: right = East, up = Zenith, forward = North. */
    fun levelBasis(): Triple<Vec3, Vec3, Vec3> = yawPitchBasis(0.0, 0.0)

    /**
     * Orthonormal (right, up, forward) triple in dome coordinates from a
     * right hint and a forward hint. The convention matches
     * [yawPitchBasis]/[basisFromDeviceVectors] (forward = right × up), so
     * every camera source can be mixed without flipping the sky.
     */
    fun orthonormalBasis(rHint: Vec3, fHint: Vec3): Triple<Vec3, Vec3, Vec3> {
        val f = unitVec(fHint) ?: return levelBasis()
        val rOrtho = unitVec(minusVec(rHint, scaleVec(f, dotVec(rHint, f)))) ?: return levelBasis()
        // Same handedness as yawPitchBasis: forward = right x up, so
        // up = forward x right and right = up x forward.
        val u = cross(f, rOrtho)
        val rFinal = unitVec(cross(u, f)) ?: rOrtho
        return Triple(rFinal, u, f)
    }

    /**
     * Rotationally smooth camera basis (owner 0.8.16).
     *
     * The sensor path (rotation vector → world right/up/forward) is fed
     * here sample by sample. Instead of filtering Euler yaw/pitch — which
     * gimbal-locks at the zenith and flips through 180° — the three basis
     * vectors are low-passed as vectors and then re-orthonormalised with
     * Gram-Schmidt, so:
     *
     *  * the basis is orthonormal after every update (no drift, no skew),
     *  * pointing straight up (zenith), straight down (nadir), full 360°
     *    yaw turns and any roll stay continuous — there is no angle to
     *    wrap, and no singular pose,
     *  * a near-opposite sample snaps to the new pose instead of lerping
     *    through a zero-length vector, so no NaN can ever reach the renderer.
     *
     * [alpha] is the per-sample blend (1 = no smoothing, 0.25 ≈ ~4-sample
     * time constant at the 60 Hz sensor rate).
     */
    class BasisSmoother(private val alpha: Double = 0.25) {

        private var current: Triple<Vec3, Vec3, Vec3>? = null

        /** Last accepted basis (null until the first valid sample). */
        val basis: Triple<Vec3, Vec3, Vec3>? get() = current

        fun reset() {
            current = null
        }

        /**
         * Folds one raw sensor basis (world right/up/forward, already in
         * dome coordinates) into the smoothed basis and returns it.
         */
        fun update(
            rawRight: Vec3,
            rawUp: Vec3,
            rawForward: Vec3
        ): Triple<Vec3, Vec3, Vec3> {
            val f = unitVec(rawForward)
            val r = unitVec(rawRight)
            val u = unitVec(rawUp)
            if (f == null || r == null || u == null) {
                return current ?: SkyProjectionEngine.levelBasis()
            }
            val previous = current
            if (previous == null) {
                val first = SkyProjectionEngine.orthonormalBasis(r, f)
                current = first
                return first
            }
            val smoothedForward = smoothUnitVector(previous.third, f, alpha)
            val smoothedRightHint = smoothUnitVector(previous.first, r, alpha)
            val next = SkyProjectionEngine.orthonormalBasis(smoothedRightHint, smoothedForward)
            current = next
            return next
        }

        /**
         * Basis straight from Android's three device axes expressed in dome
         * coordinates (screen right, screen up, out-of-screen normal). The
         * camera looks along −(out of screen), i.e. out of the phone's back.
         */
        fun updateFromDeviceAxes(
            screenRight: Vec3,
            screenUp: Vec3,
            outOfScreen: Vec3
        ): Triple<Vec3, Vec3, Vec3> =
            update(screenRight, screenUp, scaleVec(outOfScreen, -1.0))
    }

    // ------------------------------------------------------------------
    // Dynamic atmosphere (owner 0.8.16)
    // ------------------------------------------------------------------

    /** One vertical gradient stop, zenith (0) → horizon (1), linear RGB. */
    data class AtmosphereStop(val fraction: Float, val red: Float, val green: Float, val blue: Float)

    /** Multi-stop sky gradient plus the warm band strength toward the Sun. */
    data class Atmosphere(
        val stops: List<AtmosphereStop>,
        /** 0..1 strength of the warmer band around the Sun (twilight). */
        val sunWarmth: Float
    )

    /** Anchor palettes: 5 stops each, from the zenith down to the horizon. */
    private val ATMOSPHERE_DAY = listOf(
        AtmosphereStop(0.00f, 0.055f, 0.220f, 0.470f),
        AtmosphereStop(0.28f, 0.130f, 0.370f, 0.680f),
        AtmosphereStop(0.52f, 0.270f, 0.560f, 0.840f),
        AtmosphereStop(0.76f, 0.560f, 0.780f, 0.930f),
        AtmosphereStop(1.00f, 0.840f, 0.930f, 0.980f)
    )

    private val ATMOSPHERE_CIVIL = listOf(
        AtmosphereStop(0.00f, 0.045f, 0.065f, 0.215f),
        AtmosphereStop(0.28f, 0.160f, 0.135f, 0.340f),
        AtmosphereStop(0.52f, 0.380f, 0.220f, 0.410f),
        AtmosphereStop(0.76f, 0.760f, 0.380f, 0.360f),
        AtmosphereStop(1.00f, 0.960f, 0.590f, 0.300f)
    )

    private val ATMOSPHERE_NAUTICAL = listOf(
        AtmosphereStop(0.00f, 0.018f, 0.030f, 0.095f),
        AtmosphereStop(0.28f, 0.050f, 0.075f, 0.205f),
        AtmosphereStop(0.52f, 0.105f, 0.145f, 0.340f),
        AtmosphereStop(0.76f, 0.190f, 0.225f, 0.440f),
        AtmosphereStop(1.00f, 0.300f, 0.320f, 0.530f)
    )

    private val ATMOSPHERE_NIGHT = listOf(
        AtmosphereStop(0.00f, 0.008f, 0.016f, 0.055f),
        AtmosphereStop(0.28f, 0.022f, 0.040f, 0.110f),
        AtmosphereStop(0.52f, 0.040f, 0.070f, 0.175f),
        AtmosphereStop(0.76f, 0.062f, 0.100f, 0.235f),
        AtmosphereStop(1.00f, 0.095f, 0.135f, 0.290f)
    )

    /** Smooth 0..1 ramp used between the atmosphere anchors. */
    private fun smoothStep(t: Double): Double {
        val x = t.coerceIn(0.0, 1.0)
        return x * x * (3.0 - 2.0 * x)
    }

    private fun blendPalettes(
        from: List<AtmosphereStop>,
        to: List<AtmosphereStop>,
        t: Double
    ): List<AtmosphereStop> {
        val f = smoothStep(t).toFloat()
        return from.indices.map { i ->
            val a = from[i]
            val b = to[i]
            AtmosphereStop(
                fraction = a.fraction + (b.fraction - a.fraction) * f,
                red = a.red + (b.red - a.red) * f,
                green = a.green + (b.green - a.green) * f,
                blue = a.blue + (b.blue - a.blue) * f
            )
        }
    }

    /**
     * Five-stop sky gradient keyed on the Sun's altitude: DAY blends into
     * CIVIL twilight (whose lowest stop is the warm orange band) between
     * +6° and 0°, CIVIL into NAUTICAL indigo down to −18°, and NAUTICAL
     * into NIGHT below that. Every value is a pure function of the
     * altitude, so the sky never jumps between states and time-lapse
     * scrubbing sweeps the whole palette continuously.
     */
    fun atmosphere(sunAltitudeDeg: Double): Atmosphere {
        val alt = sunAltitudeDeg
        val stops = when {
            alt >= 6.0 -> ATMOSPHERE_DAY
            alt >= 0.0 -> blendPalettes(ATMOSPHERE_CIVIL, ATMOSPHERE_DAY, alt / 6.0)
            alt >= -6.0 -> blendPalettes(ATMOSPHERE_NAUTICAL, ATMOSPHERE_CIVIL, (alt + 6.0) / 6.0)
            alt >= -18.0 -> blendPalettes(ATMOSPHERE_NIGHT, ATMOSPHERE_NAUTICAL, (alt + 18.0) / 12.0)
            else -> ATMOSPHERE_NIGHT
        }
        // Warm band toward the Sun: strongest with the Sun at the horizon,
        // gone by ~12° above or below it (daylight / deep night).
        val warmth = ((12.0 - abs(alt)) / 12.0).coerceIn(0.0, 1.0)
        return Atmosphere(stops = stops, sunWarmth = smoothStep(warmth * 1.15).toFloat())
    }
}

// ---------------------------------------------------------------------
// File-private vector helpers shared by the camera basis and the cloud
// field (top-level so nested classes can use them directly).
// ---------------------------------------------------------------------

/** Unit vector, or null when the input is degenerate (zero/NaN). */
private fun unitVec(v: SkyProjectionEngine.Vec3): SkyProjectionEngine.Vec3? {
    val len = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)
    if (!len.isFinite() || len < 1e-9) return null
    return SkyProjectionEngine.Vec3(v.x / len, v.y / len, v.z / len)
}

private fun dotVec(a: SkyProjectionEngine.Vec3, b: SkyProjectionEngine.Vec3): Double =
    a.x * b.x + a.y * b.y + a.z * b.z

private fun scaleVec(a: SkyProjectionEngine.Vec3, k: Double): SkyProjectionEngine.Vec3 =
    SkyProjectionEngine.Vec3(a.x * k, a.y * k, a.z * k)

private fun minusVec(a: SkyProjectionEngine.Vec3, b: SkyProjectionEngine.Vec3): SkyProjectionEngine.Vec3 =
    SkyProjectionEngine.Vec3(a.x - b.x, a.y - b.y, a.z - b.z)

/** Exponential low-pass of two unit vectors; never collapses to zero. */
private fun smoothUnitVector(
    previous: SkyProjectionEngine.Vec3,
    next: SkyProjectionEngine.Vec3,
    alpha: Double
): SkyProjectionEngine.Vec3 {
    val t = alpha.coerceIn(0.01, 1.0)
    // A near-opposite sample (a genuine 180° jump) would lerp through the
    // origin; snapping to the fresh sample keeps the basis orthonormal.
    if (dotVec(previous, next) < -0.9) return next
    val blended = SkyProjectionEngine.Vec3(
        previous.x + (next.x - previous.x) * t,
        previous.y + (next.y - previous.y) * t,
        previous.z + (next.z - previous.z) * t
    )
    return unitVec(blended) ?: next
}
