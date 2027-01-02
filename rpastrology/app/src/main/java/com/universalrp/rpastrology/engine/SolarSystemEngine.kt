package com.universalrp.rpastrology.engine

import com.universalrp.rpastrology.kp.Graha
import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Bodies of the heliocentric top view (owner 0.8.24). Planet ids follow this
 * vendored Swiss Ephemeris numbering (swephexp.h:101-115); Earth is 14 here
 * and only ever computed heliocentrically. [graha] is null for Earth, which
 * has no Navagraha — it is the sightline origin, never a sightline target.
 */
enum class SolarBody(
    val planetId: Int,
    val graha: Graha?,
    val en: String,
    val ta: String,
    val shortEn: String,
    val shortTa: String
) {
    MERCURY(2, Graha.MERCURY, "Mercury", "புதன்", "Me", "புத"),
    VENUS(3, Graha.VENUS, "Venus", "சுக்கிரன்", "Ve", "சுக்"),
    EARTH(14, null, "Earth", "பூமி", "Ea", "பூ"),
    MARS(4, Graha.MARS, "Mars", "செவ்வாய்", "Ma", "செவ்"),
    JUPITER(5, Graha.JUPITER, "Jupiter", "குரு", "Ju", "குரு"),
    SATURN(6, Graha.SATURN, "Saturn", "சனி", "Sa", "சனி"),
    MOON(1, Graha.MOON, "Moon", "சந்திரன்", "Mo", "சந்");

    fun name(tamil: Boolean): String = if (tamil) ta else en

    fun short(tamil: Boolean): String = if (tamil) shortTa else shortEn

    companion object {
        /** Bodies the bottom chip strip / canvas tap can select. */
        val SELECTABLE: List<SolarBody> =
            listOf(MERCURY, VENUS, MARS, JUPITER, SATURN, MOON)
    }
}

/**
 * Pure-Kotlin heliocentric mathematics for the full-screen planetarium:
 * state vectors from `SEFLG_HELCTR` output, Keplerian orbit elements,
 * AU ↔ crore-km conversion and the two display scale modes (compact
 * power compression / true proportional distance). No native code — the
 * `swe_calc_ut` calls live in [SolarLiveProvider], so all of this is
 * JVM-unit-testable. Every frame is KP-sidereal ecliptic (tropical
 * longitude − ayanamsa), the same frame as the outer zodiac ring.
 */
object SolarSystemEngine {

    /** Exact AU in kilometres (IAU 2012 definition). */
    const val AU_KM = 149_597_870.7
    const val KM_PER_CRORE = 10_000_000.0
    /** Crore kilometres per AU (≈ 14.96). */
    const val CRORE_KM_PER_AU = AU_KM / KM_PER_CRORE
    /** Frame edge for true scale: Saturn's aphelion is ≈ 10.07 AU. */
    const val AU_MAX = 10.2
    /**
     * Zodiac-ring radii in AU: Saturn's aphelion (0.987 × AU_MAX) sits at
     * ~0.84 × the ring-inner radius, leaving a clean margin inside the ring.
     */
    const val RING_INNER_AU = AU_MAX / 0.851
    const val RING_OUTER_AU = RING_INNER_AU * 1.09
    /** GM_sun in AU³/day² (Gaussian constant squared). */
    const val MU_SUN_AU_DAY = 0.0002959122082855912
    /** GM_earth in AU³/day², derived from 398600.4418 km³/s². */
    val MU_EARTH_AU_DAY: Double =
        398600.4418 * 86_400.0 * 86_400.0 / (AU_KM * AU_KM * AU_KM)
    /** Power-law exponent of the compact (compressed) display scale. */
    const val COMPACT_EXPONENT = 0.42

    /** Display scale: compressed (readable inner system) or true AU. */
    enum class ScaleMode { COMPACT, TRUE }

    /** One body's heliocentric ecliptic state (sidereal frame). */
    data class BodyState(
        val body: SolarBody,
        val siderealLonDeg: Double,
        val eclipticLatDeg: Double,
        /** Heliocentric distance from the Sun's centre, AU. */
        val distanceAu: Double,
        /** Heliocentric longitude rate, °/day. */
        val speedLonDegDay: Double,
        /** Position, AU: x toward sidereal 0°, y toward 90°, z north. */
        val posAu: SkyProjectionEngine.Vec3,
        /** Velocity, AU/day, same frame. */
        val velAuDay: SkyProjectionEngine.Vec3
    )

    /**
     * Kepler ellipse: elements plus the drawn polyline as true 3D ecliptic
     * points (AU, sidereal frame) so the canvas can tilt-project them with
     * real orbital inclination and depth-sort the arcs.
     */
    data class Orbit(
        val semiMajorAxisAu: Double,
        val eccentricity: Double,
        val points: List<SkyProjectionEngine.Vec3>
    )

    /** Everything the planetarium canvas draws for one instant. */
    data class SolarFrame(
        val jdUt: Double,
        val ayanamsaDeg: Double,
        val states: Map<SolarBody, BodyState>,
        val orbits: Map<SolarBody, Orbit>,
        /** Moon's Earth-relative orbit as absolute heliocentric 3D points. */
        val moonOrbit: List<SkyProjectionEngine.Vec3>
    ) {
        fun state(body: SolarBody): BodyState = states.getValue(body)

        fun orbit(body: SolarBody): Orbit = orbits.getValue(body)

        /** Straight-line distance from Earth's centre, AU. */
        fun earthDistanceAu(body: SolarBody): Double {
            val a = state(body).posAu
            val b = state(SolarBody.EARTH).posAu
            val dx = a.x - b.x
            val dy = a.y - b.y
            val dz = a.z - b.z
            return sqrt(dx * dx + dy * dy + dz * dz)
        }
    }

    fun croreKm(au: Double): Double = au * CRORE_KM_PER_AU

    /** Geocentric test: negative apparent longitude speed = retrograde. */
    fun isRetrograde(geocentricSpeedDegPerDay: Double): Boolean =
        geocentricSpeedDegPerDay < 0.0

    /** Display radius in px for a heliocentric distance [au]. */
    fun scaledRadiusPx(au: Double, mode: ScaleMode, maxRadiusPx: Float): Float {
        val frac = (au / AU_MAX).coerceIn(0.0, 1.0).toFloat()
        return when (mode) {
            ScaleMode.TRUE -> frac * maxRadiusPx
            ScaleMode.COMPACT -> maxRadiusPx * frac.toDouble().pow(COMPACT_EXPONENT).toFloat()
        }
    }

    /**
     * Radial compression factor for the compact scale: screen radius grows
     * as (au/AU_MAX)^0.42, i.e. projected coordinates scale by this factor
     * (1.0 at the frame edge, ≈3.85 at 1 AU). TRUE scale is always 1.0.
     */
    fun radialCompressK(au: Double, mode: ScaleMode): Double {
        if (mode == ScaleMode.TRUE || au < 1e-9) return 1.0
        return (au / AU_MAX).pow(COMPACT_EXPONENT - 1.0)
    }

    /**
     * Tilted top-view projection of an ecliptic point: yaw around the
     * ecliptic pole, then tilt from top-down (0°) toward edge-on (68°).
     * Returns (screenRight, screenUp, depthTowardViewer) in AU units;
     * depth drives the painter's sort (larger = nearer the viewer).
     */
    fun projectTilted(
        p: SkyProjectionEngine.Vec3,
        yawDeg: Double,
        tiltDeg: Double
    ): Triple<Double, Double, Double> {
        val yaw = Math.toRadians(yawDeg)
        val tilt = Math.toRadians(tiltDeg)
        val xr = p.x * cos(yaw) - p.y * sin(yaw)
        val yr = p.x * sin(yaw) + p.y * cos(yaw)
        val u = xr
        val v = yr * cos(tilt) - p.z * sin(tilt)
        val w = yr * sin(tilt) + p.z * cos(tilt)
        return Triple(u, v, w)
    }

    /**
     * Pinch-zoom bounds: 0.7×..16× around the Sun; while following a
     * focused body the range extends so Earth/Moon neighbourhoods (which
     * need >1000× at system scale) stay pinchable.
     */
    fun pinchZoom(current: Float, change: Float, following: Boolean): Float {
        val maxZ = if (following) 6000f else 16f
        return (current * change).coerceIn(0.7f, maxZ)
    }

    /**
     * Zoom (relative to the fit-all 1× view) that frames [body]'s
     * neighbourhood: Earth/Moon fit by their true separation so the Moon's
     * orbit fills a good part of the screen; the other planets by a fixed
     * comfortable magnification. [basePxPerAU1] is px-per-AU at zoom 1.
     */
    fun focusZoomFor(
        body: SolarBody,
        mode: ScaleMode,
        basePxPerAU1: Double,
        baseRpx: Double,
        moonSepAu: Double
    ): Float {
        val sep = moonSepAu.coerceAtLeast(1e-6)
        val targetPxPerAU = when (body) {
            SolarBody.MOON -> (baseRpx * 0.36) / sep
            SolarBody.EARTH -> (baseRpx * 0.30) / sep
            else -> basePxPerAU1 * when (body) {
                SolarBody.MERCURY -> 7.0
                SolarBody.VENUS -> 6.0
                SolarBody.MARS -> 5.0
                SolarBody.JUPITER -> 3.0
                SolarBody.SATURN -> 2.6
                else -> 3.0
            }
        }
        var zoom = (targetPxPerAU / basePxPerAU1).toFloat()
        if (mode == ScaleMode.COMPACT && (body == SolarBody.EARTH || body == SolarBody.MOON)) {
            // Compact compression already magnifies the 1 AU neighbourhood.
            zoom /= radialCompressK(1.0, ScaleMode.COMPACT).toFloat()
        }
        return zoom.coerceIn(1.2f, 6000f)
    }

    /** Procedural disc growth with zoom: gentle power law, clamped. */
    fun discRadiusPx(basePx: Float, zoomRel: Float): Float {
        val g = zoomRel.coerceAtLeast(0.01f).toDouble().pow(0.35)
        val grown = basePx.toDouble() * g
        return grown.coerceIn(basePx.toDouble() * 0.85, basePx.toDouble() * 5.5).toFloat()
    }

    /** 0 at fit-all zoom, 1 from 6× up: drives disc → shaded-sphere detail. */
    fun detailForZoom(zoomRel: Float): Float {
        if (zoomRel <= 1f) return 0f
        return (ln(zoomRel.toDouble()) / ln(6.0)).toFloat().coerceIn(0f, 1f)
    }

    /**
     * How one touch frame is interpreted (owner gesture fix): 1 finger
     * rotates, 2+ fingers pan + pinch only, and a lone leftover finger
     * after a 2→1 lift is SUPPRESSED until every pointer is up, so the
     * camera never jumps or spins when a pinch ends.
     */
    enum class TouchMode { ROTATE, PINCH_PAN, SUPPRESSED }

    fun touchMode(pointerCount: Int, hadMultiTouch: Boolean): TouchMode = when {
        pointerCount >= 2 -> TouchMode.PINCH_PAN
        pointerCount == 1 && !hadMultiTouch -> TouchMode.ROTATE
        else -> TouchMode.SUPPRESSED
    }

    /**
     * Centroid-anchored pinch pan: keeps the world point under the
     * 2-finger midpoint fixed on screen while zooming and dragging.
     * [centroidRelX]/[centroidRelY] is the midpoint offset from the
     * canvas centre (same origin the pan offsets use), [centroidDx]/
     * [centroidDy] this frame's midpoint movement, [zoomRatio] the
     * *applied* zoom ratio (newZoom/oldZoom after clamping).
     *   newPan = centroid − (centroid − oldPan) × ratio + centroidDelta
     */
    fun anchoredPan(
        panX: Float, panY: Float,
        centroidRelX: Float, centroidRelY: Float,
        centroidDx: Float, centroidDy: Float,
        zoomRatio: Float
    ): Pair<Float, Float> {
        val r = zoomRatio.coerceAtLeast(0.01f)
        return Pair(
            centroidRelX - (centroidRelX - panX) * r + centroidDx,
            centroidRelY - (centroidRelY - panY) * r + centroidDy
        )
    }

    /** Inner-system bodies whose labels can crowd near the Sun. */
    val INNER_LABEL_BODIES: List<SolarBody> =
        listOf(SolarBody.MERCURY, SolarBody.VENUS, SolarBody.EARTH, SolarBody.MARS)

    /**
     * Zoom gate for planetarium labels (owner 0.8.24 polish): the Moon's
     * label appears at zoom >= 1.6 (compact) / >= 1.8 (true) or on
     * selection; at true scale below 1.8 the inner planets stay unlabelled
     * so they cannot pile onto the Sun — Jupiter, Saturn and the selected
     * body are always labelled. The Moon's dot is always drawn.
     */
    fun labelVisible(
        body: SolarBody,
        selected: SolarBody?,
        mode: ScaleMode,
        zoom: Float
    ): Boolean {
        if (selected == body) return true
        if (body == SolarBody.MOON) {
            return zoom >= if (mode == ScaleMode.TRUE) 1.8f else 1.6f
        }
        if (mode == ScaleMode.TRUE && zoom < 1.8f &&
            body != SolarBody.JUPITER && body != SolarBody.SATURN
        ) {
            return false
        }
        return true
    }

    /**
     * Compact-scale label nudge set: inner planets sorted by sidereal
     * longitude; whenever neighbours sit closer than 25° the later label
     * flips inward, alternating back outward for the next close neighbour,
     * so crowded inner labels separate instead of stacking on each other.
     */
    fun compactNudgedLabels(siderealLons: Map<SolarBody, Double>): Set<SolarBody> {
        val sorted = INNER_LABEL_BODIES
            .filter { it in siderealLons }
            .sortedBy { AstroMath.normalize360(siderealLons.getValue(it)) }
        val nudged = mutableSetOf<SolarBody>()
        var flipNext = false
        for (i in 1 until sorted.size) {
            val a = AstroMath.normalize360(siderealLons.getValue(sorted[i - 1]))
            val b = AstroMath.normalize360(siderealLons.getValue(sorted[i]))
            val diff = abs(b - a)
            val circular = minOf(diff, 360.0 - diff)
            if (circular < 25.0) {
                if (flipNext) {
                    flipNext = false
                } else {
                    nudged.add(sorted[i])
                    flipNext = true
                }
            } else {
                flipNext = false
            }
        }
        return nudged
    }

    /**
     * Converts one `swe_calc_ut` result ([lon, lat, dist, speedLon, speedLat,
     * speedDist], tropical °/AU/per-day) into a sidereal-frame state:
     * position and velocity rotate by −ayanamsa about the ecliptic pole, so
     * longitudes read directly on the KP zodiac ring.
     */
    fun stateFromXx(body: SolarBody, xx: DoubleArray, ayanamsaDeg: Double): BodyState {
        val lonRad = Math.toRadians(xx[0])
        val latRad = Math.toRadians(xx[1])
        val r = xx[2]
        val cosLat = cos(latRad)
        val sinLat = sin(latRad)
        val cosLon = cos(lonRad)
        val sinLon = sin(lonRad)
        val pos = SkyProjectionEngine.Vec3(r * cosLat * cosLon, r * cosLat * sinLon, r * sinLat)
        val lonDot = Math.toRadians(xx[3])
        val latDot = Math.toRadians(xx[4])
        val rDot = xx[5]
        val vel = SkyProjectionEngine.Vec3(
            rDot * cosLat * cosLon - r * sinLat * cosLon * latDot -
                r * cosLat * sinLon * lonDot,
            rDot * cosLat * sinLon - r * sinLat * sinLon * latDot +
                r * cosLat * cosLon * lonDot,
            rDot * sinLat + r * cosLat * latDot
        )
        val (sPos, sVel) = rotateSidereal(pos, vel, ayanamsaDeg)
        return BodyState(
            body = body,
            siderealLonDeg = AstroMath.normalize360(xx[0] - ayanamsaDeg),
            eclipticLatDeg = xx[1],
            distanceAu = r,
            speedLonDegDay = xx[3],
            posAu = sPos,
            velAuDay = sVel
        )
    }

    /** Rz(−A): sidereal longitude = tropical − ayanamsa. */
    private fun rotateSidereal(pos: SkyProjectionEngine.Vec3, vel: SkyProjectionEngine.Vec3, ayanamsaDeg: Double): Pair<SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3> {
        if (ayanamsaDeg == 0.0) return pos to vel
        val a = Math.toRadians(ayanamsaDeg)
        val c = cos(a)
        val s = sin(a)
        fun rot(v: SkyProjectionEngine.Vec3) = SkyProjectionEngine.Vec3(v.x * c + v.y * s, -v.x * s + v.y * c, v.z)
        return rot(pos) to rot(vel)
    }

    /**
     * Keplerian elements from a state vector: vis-viva semi-major axis and
     * the eccentricity vector give the ellipse; [samples] points make the
     * drawn polyline smooth at any zoom. Orbital inclination is honoured —
     * points are computed in 3D and projected onto the ecliptic plane.
     */
    fun orbitFromState(pos: SkyProjectionEngine.Vec3, vel: SkyProjectionEngine.Vec3, mu: Double, samples: Int = 72): Orbit {
        val r = norm(pos)
        val h = cross(pos, vel)
        val hLen = norm(h).coerceAtLeast(1e-12)
        val vh = cross(vel, h)
        val eVec = SkyProjectionEngine.Vec3(
            vh.x / mu - pos.x / r,
            vh.y / mu - pos.y / r,
            vh.z / mu - pos.z / r
        )
        val e = norm(eVec)
        if (e >= 1.0 || r <= 0.0) {
            // Not expected for solar-system bodies; fall back to a circle so
            // the canvas always receives a sane polyline.
            val pts = (0 until samples).map { i ->
                val ang = 2.0 * PI * i / samples
                SkyProjectionEngine.Vec3(r * cos(ang), r * sin(ang), 0.0)
            }
            return Orbit(r, 0.0, pts)
        }
        val energy = dot(vel, vel) / 2.0 - mu / r
        val a = if (energy < -1e-12) -mu / (2.0 * energy) else r
        val peri = if (e > 1e-6) scale(eVec, 1.0 / e) else scale(pos, 1.0 / r)
        val quad = cross(scale(h, 1.0 / hLen), peri)
        val param = a * (1.0 - e * e)
        val points = ArrayList<SkyProjectionEngine.Vec3>(samples)
        for (i in 0 until samples) {
            val nu = 2.0 * PI * i / samples
            val along = param / (1.0 + e * cos(nu))
            val alongCos = along * cos(nu)
            val alongSin = along * sin(nu)
            points.add(
                SkyProjectionEngine.Vec3(
                    peri.x * alongCos + quad.x * alongSin,
                    peri.y * alongCos + quad.y * alongSin,
                    peri.z * alongCos + quad.z * alongSin
                )
            )
        }
        return Orbit(a, e, points)
    }

    /**
     * Assembles one planetarium frame. [helioXx] holds the `SEFLG_HELCTR`
     * results for Mercury…Saturn including Earth; [moonGeoXx] is the Moon's
     * ordinary geocentric result, added vectorially to Earth's heliocentric
     * state (this vendored library is never asked to place the Moon
     * heliocentrically, so the Moon stays exact at any ephemeris vintage).
     */
    fun buildFrame(
        jdUt: Double,
        ayanamsaDeg: Double,
        helioXx: Map<SolarBody, DoubleArray>,
        moonGeoXx: DoubleArray
    ): SolarFrame {
        val states = mutableMapOf<SolarBody, BodyState>()
        for ((body, xx) in helioXx) {
            states[body] = stateFromXx(body, xx, ayanamsaDeg)
        }
        val earth = states.getValue(SolarBody.EARTH)
        val moonGeo = stateFromXx(SolarBody.MOON, moonGeoXx, ayanamsaDeg)
        val moonPos = add(earth.posAu, moonGeo.posAu)
        val moonVel = add(earth.velAuDay, moonGeo.velAuDay)
        val moonDist = norm(moonPos)
        val moonLon = AstroMath.normalize360(Math.toDegrees(atan2(moonPos.y, moonPos.x)))
        val moonLat = Math.toDegrees(asin((moonPos.z / moonDist).coerceIn(-1.0, 1.0)))
        val horiz2 = (moonPos.x * moonPos.x + moonPos.y * moonPos.y).coerceAtLeast(1e-12)
        val moonSpeed = Math.toDegrees((moonPos.x * moonVel.y - moonPos.y * moonVel.x) / horiz2)
        states[SolarBody.MOON] = BodyState(
            body = SolarBody.MOON,
            siderealLonDeg = moonLon,
            eclipticLatDeg = moonLat,
            distanceAu = moonDist,
            speedLonDegDay = moonSpeed,
            posAu = moonPos,
            velAuDay = moonVel
        )
        val orbits = mutableMapOf<SolarBody, Orbit>()
        for ((body, st) in states) {
            if (body == SolarBody.MOON) continue
            orbits[body] = orbitFromState(st.posAu, st.velAuDay, MU_SUN_AU_DAY)
        }
        val moonRelOrbit = orbitFromState(
            moonGeo.posAu, moonGeo.velAuDay, MU_EARTH_AU_DAY, samples = 48
        )
        val moonOrbit = moonRelOrbit.points.map { rel -> add(earth.posAu, rel) }
        return SolarFrame(jdUt, ayanamsaDeg, states, orbits, moonOrbit)
    }

    private fun norm(v: SkyProjectionEngine.Vec3): Double = sqrt(v.x * v.x + v.y * v.y + v.z * v.z)

    private fun dot(a: SkyProjectionEngine.Vec3, b: SkyProjectionEngine.Vec3): Double = a.x * b.x + a.y * b.y + a.z * b.z

    private fun cross(a: SkyProjectionEngine.Vec3, b: SkyProjectionEngine.Vec3): SkyProjectionEngine.Vec3 = SkyProjectionEngine.Vec3(
        a.y * b.z - a.z * b.y,
        a.z * b.x - a.x * b.z,
        a.x * b.y - a.y * b.x
    )

    private fun add(a: SkyProjectionEngine.Vec3, b: SkyProjectionEngine.Vec3): SkyProjectionEngine.Vec3 = SkyProjectionEngine.Vec3(a.x + b.x, a.y + b.y, a.z + b.z)

    private fun scale(v: SkyProjectionEngine.Vec3, k: Double): SkyProjectionEngine.Vec3 = SkyProjectionEngine.Vec3(v.x * k, v.y * k, v.z * k)
}
