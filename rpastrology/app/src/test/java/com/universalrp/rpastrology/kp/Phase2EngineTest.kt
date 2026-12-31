package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs

/**
 * Phase-2 engine verification. Chart fixtures are the host-verified
 * sidereal positions (Swiss Ephemeris DE431 tropical minus the fitted
 * KP New ayanamsa, rounded PDF birth coordinates) for Ramesh Prathap and
 * Sasikala, with expected table values produced by an independent Python
 * oracle implementing the same published rules.
 */
class Phase2EngineTest {

    private fun position(graha: Graha, lon: Double, speed: Double): PlanetPosition {
        val star = Nakshatra.starIndexOf(lon)
        return PlanetPosition(
            graha = graha,
            siderealLon = lon,
            speedLonDegPerDay = speed,
            retrograde = speed < 0,
            signIndex = Nakshatra.signIndexOf(lon),
            starIndex = star,
            pada = Nakshatra.padaOf(lon),
            starLord = Nakshatra.lordOfStar(star),
            subLord = SubLordTable.subLordOf(lon).lord,
            subSubLord = SubLordTable.subSubLordOf(lon).lord,
            subSubSubLord = SubLordTable.subSubSubLordOf(lon).lord
        )
    }

    private fun fixture(
        name: String,
        dateTime: LocalDateTime,
        lat: Double,
        lonE: Double,
        cusps: List<Double>,
        bodies: List<Triple<Graha, Double, Double>>
    ): ChartResult {
        val planets = bodies.map { (g, l, s) -> position(g, l, s) }.toMutableList()
        val rahu = planets.first { it.graha == Graha.RAHU }
        val ketuLon = (rahu.siderealLon + 180.0) % 360.0
        planets.add(KpSignificatorEngine.GRAHA_ORDER.indexOf(Graha.KETU), position(Graha.KETU, ketuLon, rahu.speedLonDegPerDay))
        val moonLon = planets.first { it.graha == Graha.MOON }.siderealLon
        val (balanceLord, balanceDays) = Vimshottari.balanceAtBirth(moonLon)
        return ChartResult(
            input = BirthInput(
                name = name,
                localDateTime = dateTime,
                zoneId = ZoneId.of("Asia/Kolkata"),
                latitudeDeg = lat,
                longitudeDeg = lonE
            ),
            jdUt = 0.0,
            ayanamsaDeg = 0.0,
            planets = planets,
            ascendantSidereal = cusps[0],
            cuspsSidereal = cusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    private val rameshCusps = listOf(
        208.92875279, 237.79889397, 267.00086411, 297.74191070, 329.74255893, 0.72331317,
        28.92875279, 57.79889397, 87.00086411, 117.74191070, 149.74255893, 180.72331317
    )
    private val ramesh = fixture(
        "Ramesh", LocalDateTime.of(1981, 8, 13, 12, 26, 30), 10.716667, 77.883333, rameshCusps,
        listOf(
            Triple(Graha.SUN, 116.93049141, 0.95992032),
            Triple(Graha.MOON, 268.00334273, 12.63839015),
            Triple(Graha.MARS, 83.73329084, 0.65353884),
            Triple(Graha.MERCURY, 120.16030471, 1.99064244),
            Triple(Graha.JUPITER, 164.66555992, 0.17594355),
            Triple(Graha.VENUS, 150.18942157, 1.19617934),
            Triple(Graha.SATURN, 163.17406784, 0.09726939),
            Triple(Graha.RAHU, 97.12655220, -0.05293902),
            Triple(Graha.URANUS, 212.57666643, 0.00777589),
            Triple(Graha.NEPTUNE, 238.69336553, -0.01086099),
            Triple(Graha.PLUTO, 178.53018161, 0.02307356)
        )
    )

    private val sasikalaCusps = listOf(
        37.80179341, 64.93620041, 91.19487648, 119.42763166, 151.21453979, 185.16279358,
        217.80179341, 244.93620041, 271.19487648, 299.42763166, 331.21453979, 5.16279358
    )
    private val sasikala = fixture(
        "Sasikala", LocalDateTime.of(1985, 9, 28, 21, 30, 0), 10.366667, 77.966667, sasikalaCusps,
        listOf(
            Triple(Graha.SUN, 161.90515169, 0.98150981),
            Triple(Graha.MOON, 338.10638367, 12.19261699),
            Triple(Graha.MARS, 138.21314044, 0.63109162),
            Triple(Graha.MERCURY, 166.54361088, 1.72800807),
            Triple(Graha.JUPITER, 283.58933393, -0.01529769),
            Triple(Graha.VENUS, 134.42825346, 1.22312659),
            Triple(Graha.SATURN, 211.08123222, 0.09080890),
            Triple(Graha.RAHU, 17.24824695, -0.05299569),
            Triple(Graha.URANUS, 230.96640288, 0.03051541),
            Triple(Graha.NEPTUNE, 247.35406547, 0.00901458),
            Triple(Graha.PLUTO, 189.96425524, 0.03663262)
        )
    )

    @Test
    fun rameshPlanetHouses() {
        val h = KpSignificatorEngine.planetHouses(ramesh)
        assertEquals(KpSignificatorEngine.GRAHA_ORDER.size, h.size)
        assertEquals(9, h[Graha.SUN])
        assertEquals(3, h[Graha.MOON])
        assertEquals(8, h[Graha.MARS])
        assertEquals(10, h[Graha.MERCURY])
        assertEquals(11, h[Graha.JUPITER])
        assertEquals(11, h[Graha.VENUS])
        assertEquals(11, h[Graha.SATURN])
        assertEquals(9, h[Graha.RAHU])
        assertEquals(3, h[Graha.KETU])
        assertEquals(1, h[Graha.URANUS])
        assertEquals(2, h[Graha.NEPTUNE])
        assertEquals(11, h[Graha.PLUTO])
    }

    @Test
    fun rameshClassicSignificators() {
        val sig = KpSignificatorEngine.houseSignificators(ramesh)
        val h9 = sig[8]
        assertEquals(listOf(Graha.MOON, Graha.VENUS, Graha.KETU), h9.levelA)
        assertEquals(listOf(Graha.SUN, Graha.RAHU), h9.levelB)
        assertEquals(listOf(Graha.SUN, Graha.NEPTUNE), h9.levelC)
        assertEquals(listOf(Graha.MERCURY), h9.levelD)
        assertEquals(Graha.VENUS, h9.levelE)

        val h3 = sig[2]
        assertEquals(listOf(Graha.MERCURY, Graha.JUPITER, Graha.SATURN), h3.levelA)
        assertEquals(listOf(Graha.MOON, Graha.KETU), h3.levelB)
        assertEquals(listOf(Graha.MARS, Graha.URANUS), h3.levelC)
        assertEquals(listOf(Graha.JUPITER), h3.levelD)
        assertEquals(Graha.SUN, h3.levelE)

        val h11 = sig[10]
        assertEquals(listOf(Graha.MARS, Graha.RAHU, Graha.URANUS), h11.levelA)
        assertEquals(listOf(Graha.JUPITER, Graha.VENUS, Graha.SATURN, Graha.PLUTO), h11.levelB)
        assertEquals(listOf(Graha.MOON, Graha.VENUS, Graha.KETU), h11.levelC)
        assertEquals(listOf(Graha.SUN), h11.levelD)
        assertEquals(Graha.RAHU, h11.levelE)

        val h1 = sig[0]
        assertTrue(h1.levelA.isEmpty())
        assertEquals(listOf(Graha.URANUS), h1.levelB)
        assertEquals(listOf(Graha.VENUS), h1.levelD)
        assertEquals(Graha.SUN, h1.levelE)
    }

    @Test
    fun rameshDevarajLinks() {
        val links = KpSignificatorEngine.planetLinks(ramesh).associateBy { it.planet }
        val sun = links.getValue(Graha.SUN)
        assertEquals(listOf(1, 3), sun.ownCusps)
        assertFalse(sun.untenanted)
        assertEquals(listOf(2, 4, 8, 10, 12), sun.effectiveLinks)
        val moon = links.getValue(Graha.MOON)
        assertTrue(moon.inOwnStarOrSub)
        assertEquals(listOf(1, 3, 5), moon.effectiveLinks)
        val venus = links.getValue(Graha.VENUS)
        assertTrue(venus.untenanted)
        assertEquals(listOf(1, 3, 9, 11), venus.effectiveLinks)
        val uranus = links.getValue(Graha.URANUS)
        assertTrue(uranus.untenanted)
        assertEquals(listOf(2, 4, 8, 10, 11), uranus.effectiveLinks)
        assertEquals(listOf(3, 7), links.getValue(Graha.PLUTO).effectiveLinks)
        // `#` fallback (owner 0.8.12): Saturn owns no cusp as Sub Lord
        // but is Sub-Sub Lord of cusp 3 in this chart, so Mars (SbL
        // Saturn) and Rahu (StL Saturn) link cusp 3 as well.
        assertEquals(listOf(2, 3, 4, 8, 10), links.getValue(Graha.MARS).effectiveLinks)
        assertEquals(listOf(3, 12), links.getValue(Graha.RAHU).effectiveLinks)

        val cuspLinks = KpSignificatorEngine.cuspLinks(ramesh)
        val c1 = cuspLinks[0]
        assertEquals(Graha.SUN, c1.subLordA)
        assertEquals(Graha.MERCURY, c1.aStarLord)
        assertEquals(Graha.JUPITER, c1.aSubLord)
        assertFalse(c1.aPlacedInThisHouse)
        assertEquals(listOf(2, 4, 8, 10, 12), c1.effectiveLinks)
    }

    @Test
    fun rameshBaskaranTables() {
        val bc = KpSignificatorEngine.baskaranCusps(ramesh)
        assertEquals(KpSignificatorEngine.BaskaranCusp(1, Graha.SUN, 9, 10, 11), bc[0])
        assertEquals(KpSignificatorEngine.BaskaranCusp(5, Graha.MOON, 3, 9, 3), bc[4])
        val bp = KpSignificatorEngine.baskaranPlanets(ramesh).associateBy { it.planet }
        assertEquals(listOf(1, 8, 9, 11, 12), bp.getValue(Graha.VENUS).significatorHouses)
        assertEquals(listOf(9), bp.getValue(Graha.VENUS).cusps)
        assertEquals(listOf(1, 3), bp.getValue(Graha.SUN).cusps)
        assertEquals(listOf(9, 10, 11), bp.getValue(Graha.SUN).significatorHouses)
    }

    @Test
    fun nodesRepresentMatchesOracle() {
        // Owner 0.8.21: node conjunctions use an 8° orb, and the nodal Star
        // Lord and Sign Lord always join the representation set.
        val (rRahu, rKetu) = KpSignificatorEngine.nodesRepresent(ramesh)
        assertEquals(KpSignificatorEngine.NodeMethod.ASPECT, rRahu.method)
        assertEquals(listOf(3, 8, 11), rRahu.houses)
        assertEquals(listOf(Graha.MOON, Graha.MARS, Graha.SATURN), rRahu.planets)
        assertEquals(KpSignificatorEngine.NodeMethod.ASPECT, rKetu.method)
        assertEquals(listOf(3, 8, 9, 11), rKetu.houses)
        assertEquals(listOf(Graha.SUN, Graha.MOON, Graha.MARS, Graha.SATURN), rKetu.planets)

        val (sRahu, sKetu) = KpSignificatorEngine.nodesRepresent(sasikala)
        assertEquals(KpSignificatorEngine.NodeMethod.ASPECT, sRahu.method)
        assertEquals(listOf(4, 5, 6, 9, 11), sRahu.houses)
        assertEquals(
            listOf(Graha.MOON, Graha.MARS, Graha.MERCURY, Graha.JUPITER, Graha.VENUS, Graha.SATURN),
            sRahu.planets
        )
        assertEquals(KpSignificatorEngine.NodeMethod.ASPECT, sKetu.method)
        assertEquals(listOf(4, 6, 9), sKetu.houses)
        assertEquals(listOf(Graha.MARS, Graha.JUPITER, Graha.VENUS, Graha.SATURN), sKetu.planets)
    }

    @Test
    fun rameshNadiRows() {
        val nadi = KpSignificatorEngine.nadi(ramesh).associateBy { it.planet }
        val moon = nadi.getValue(Graha.MOON)
        assertEquals(listOf(3, 10), moon.ownHouses)
        assertEquals(listOf(9, 11), moon.starLordHouses)
        assertEquals(listOf(3, 10), moon.subLordHouses)
        val sun = nadi.getValue(Graha.SUN)
        assertEquals(listOf(9, 11), sun.ownHouses)
        assertEquals(listOf(9, 10), sun.starLordHouses)
        assertEquals(listOf(3, 11), sun.subLordHouses)
    }

    @Test
    fun punarphooAndRetrogradeObstruction() {
        assertTrue(KpSignificatorEngine.hasPunarphoo(ramesh)) // Saturn in Moon's star
        assertTrue(KpSignificatorEngine.hasPunarphoo(sasikala)) // Moon in Saturn's star
        // Mercury stands in retrograde Ketu's star; the Moon in direct Sun's star.
        assertTrue(KpSignificatorEngine.obstructedByRetrogradeStarLord(ramesh, ramesh.planet(Graha.MERCURY)))
        assertFalse(KpSignificatorEngine.obstructedByRetrogradeStarLord(ramesh, ramesh.planet(Graha.MOON)))
        assertFalse(KpSignificatorEngine.obstructedByRetrogradeStarLord(ramesh, ramesh.planet(Graha.RAHU)))
    }

    @Test
    fun punarphooAbsentSynthetic() {
        val bodies = KpSignificatorEngine.GRAHA_ORDER.filter { it != Graha.KETU }.map { g ->
            val lon = when (g) {
                Graha.MOON -> 8.5
                Graha.SATURN -> 100.0
                else -> 0.0
            }
            Triple(g, lon, 1.0)
        }
        val synth = fixture("Synth", LocalDateTime.of(2000, 1, 1, 0, 0), 0.0, 0.0, (0 until 12).map { it * 30.0 }, bodies)
        assertFalse(KpSignificatorEngine.hasPunarphoo(synth))
    }

    @Test
    fun aspectReferenceCells() {
        fun hit(a: Graha, b: Graha) = KpAspectEngine.between(ramesh.planet(a).siderealLon, ramesh.planet(b).siderealLon)
        val js = hit(Graha.JUPITER, Graha.SATURN)
        assertNotNull(js)
        assertEquals(KpAspectEngine.CONJUNCTION.key, js!!.def.key)
        assertEquals(9.01, js.weight, 1e-9)
        assertEquals(7.85, hit(Graha.SUN, Graha.MERCURY)!!.weight, 1e-9)
        val mm = hit(Graha.MOON, Graha.MARS)!!
        assertEquals(KpAspectEngine.OPPOSITION.key, mm.def.key)
        assertEquals(7.15, mm.weight, 1e-9)
        assertEquals(10.00, hit(Graha.RAHU, Graha.KETU)!!.weight, 1e-9)
        val mv = hit(Graha.MOON, Graha.VENUS)!!
        assertEquals(KpAspectEngine.TRINE.key, mv.def.key)
        assertEquals(1.91, mv.weight, 1e-9)
        assertEquals(0.51, hit(Graha.MERCURY, Graha.JUPITER)!!.weight, 1e-9)

        val moonC5 = KpAspectEngine.between(ramesh.planet(Graha.MOON).siderealLon, rameshCusps[4])!!
        assertEquals(KpAspectEngine.SEXTILE.key, moonC5.def.key)
        assertEquals(2.13, moonC5.weight, 1e-9)
        // Published Squr 1.99 -> 2.01 and Qcun 0.06 -> 0.94 read 2.00 / 0.93
        // from exact longitudes (printed cells used rounded positions).
        val sunC1 = KpAspectEngine.between(ramesh.planet(Graha.SUN).siderealLon, rameshCusps[0])!!
        assertEquals(KpAspectEngine.SQUARE.key, sunC1.def.key)
        assertEquals(2.00, sunC1.weight, 1e-9)
        val sunC3 = KpAspectEngine.between(ramesh.planet(Graha.SUN).siderealLon, rameshCusps[2])!!
        assertEquals(KpAspectEngine.QUINCUNX.key, sunC3.def.key)
        assertEquals(0.93, sunC3.weight, 1e-9)
    }

    @Test
    fun horaryTableIs249() {
        val entries = HoraryTable.entries
        assertEquals(249, entries.size)
        assertEquals(1, entries.first().number)
        assertEquals(249, entries.last().number)
        assertEquals(0.0, entries.first().startDeg, 1e-9)
        assertEquals(360.0, entries.last().endDeg, 1e-6)
        for (i in 1 until entries.size) {
            assertEquals(entries[i - 1].endDeg, entries[i].startDeg, 1e-6)
        }
        // Splits at 30/90/150/210/270/330; exact-boundary cases do not split.
        for (b in listOf(30.0, 90.0, 150.0, 210.0, 270.0, 330.0)) {
            assertTrue("boundary $b", entries.any { abs(it.startDeg - b) < 1e-6 })
        }
        assertEquals(Graha.SUN, HoraryTable.entryFor(rameshCusps[0]).subLord) // Lagna sub-lord
        assertEquals(6, HoraryTable.entryFor(rameshCusps[0]).signIndex)
        assertEquals(Graha.MOON, HoraryTable.entryFor(ramesh.moon.siderealLon).subLord)
    }

    @Test
    fun vargaAnchorExample() {
        // Saturn at 21°55' Sagittarius (261.916667°) — Jagannatha Hora example.
        val lon = 261.916667
        assertEquals(8, Vargas.signOf(lon, 1))
        assertEquals(4, Vargas.signOf(lon, 3))
        assertEquals(2, Vargas.signOf(lon, 4))
        assertEquals(1, Vargas.signOf(lon, 7))
        assertEquals(6, Vargas.signOf(lon, 9))
        assertEquals(3, Vargas.signOf(lon, 10))
        assertEquals(7, Vargas.signOf(lon, 16))
        assertEquals(2, Vargas.signOf(lon, 30))
        assertEquals(3, Vargas.signOf(lon, 60))
        // D30 worked examples: Jupiter 11°27' Gemini -> Sagittarius;
        // Venus 12°31' Capricorn -> Pisces; Sun 16°51' Sagittarius -> Sagittarius.
        assertEquals(8, Vargas.signOf(60.0 + 11.45, 30))
        assertEquals(11, Vargas.signOf(270.0 + 12.516667, 30))
        assertEquals(8, Vargas.signOf(240.0 + 16.85, 30))
        // D2 Hora halves and D5 absolute tables.
        assertEquals(4, Vargas.signOf(8.0, 2))
        assertEquals(3, Vargas.signOf(20.0, 2))
        assertEquals(3, Vargas.signOf(38.0, 2))
        assertEquals(0, Vargas.signOf(3.0, 5))
        assertEquals(4, Vargas.signOf(27.0, 5))
        assertEquals(10, Vargas.signOf(9.0, 5))
        // Owner 0.8.13 D40 seed: odd sign -> 0, even sign -> 6 (absolute).
        assertEquals(0, Vargas.signOf(0.0, 40))
        assertEquals(6, Vargas.signOf(30.0, 40))
        assertEquals(5, Vargas.signOf(3.75, 40))
        assertEquals(11, Vargas.signOf(33.75, 40))
        // Owner 0.8.13 D45 seed: sign % 3 -> 0 / 4 / 8 (absolute).
        assertEquals(0, Vargas.signOf(0.0, 45))
        assertEquals(4, Vargas.signOf(30.0, 45))
        assertEquals(8, Vargas.signOf(60.0, 45))
        assertEquals(0, Vargas.signOf(90.0, 45))
    }

    @Test
    fun panchangamFormulas() {
        val t = PanchangamEngine.tithi(0.0, 15.0)
        assertEquals(1, t.index)
        assertTrue(t.waxing)
        assertEquals(2, t.number)
        assertEquals("Dwitiya", PanchangamEngine.tithiName(t, false))
        assertEquals(1, PanchangamEngine.yogaIndex(0.0, 15.0))
        assertEquals("Preeti", PanchangamEngine.yogaName(1, false))
        assertEquals(2, PanchangamEngine.karanaIndex(0.0, 15.0))
        assertEquals("Balava", PanchangamEngine.karanaName(2, false))
        val ama = PanchangamEngine.tithi(5.0, 355.0)
        assertEquals(29, ama.index)
        assertTrue(ama.isAmavasya)
        // Ramesh birth: elongation 151.07° — Shukla Trayodashi, yoga Preeti, karana Taitila.
        val sun = ramesh.planet(Graha.SUN).siderealLon
        val moon = ramesh.moon.siderealLon
        val rt = PanchangamEngine.tithi(sun, moon)
        assertEquals(12, rt.index)
        assertTrue(rt.waxing)
        assertEquals("Trayodashi", PanchangamEngine.tithiName(rt, false))
        assertEquals("Preeti", PanchangamEngine.yogaName(PanchangamEngine.yogaIndex(sun, moon), false))
        assertEquals("Taitila", PanchangamEngine.karanaName(PanchangamEngine.karanaIndex(sun, moon), false))
    }

    @Test
    fun horaAndKalamWindows() {
        assertEquals(Graha.MOON, PanchangamEngine.weekdayLord(DayOfWeek.MONDAY))
        assertEquals(Graha.SUN, PanchangamEngine.weekdayLord(DayOfWeek.SUNDAY))
        val sunrise = Instant.parse("2024-01-01T00:30:00Z") // Monday 06:00 IST
        val sunset = Instant.parse("2024-01-01T13:00:00Z") // 12.5 h day
        val nextSunrise = Instant.parse("2024-01-02T00:30:00Z")
        assertEquals(Graha.MOON, PanchangamEngine.horaLordAt(sunrise, sunset, nextSunrise, sunrise, DayOfWeek.MONDAY))
        // 12.5 h / 12 ≈ 1.0417 h per hora: +1.1 h is the second hora
        // (Saturn in the Chaldean cycle after Monday's Moon, owner 0.8.12).
        val second = sunrise.plusSeconds(3960)
        assertEquals(Graha.SATURN, PanchangamEngine.horaLordAt(sunrise, sunset, nextSunrise, second, DayOfWeek.MONDAY))
        // Monday Rahu Kalam = 2nd segment of daylight (printed
        // Tamil panchangam table; corrected owner 0.7.8).
        val window = PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.RAHU_KALAM, DayOfWeek.MONDAY, sunrise, sunset)
        val dayMs = sunset.toEpochMilli() - sunrise.toEpochMilli()
        assertEquals(sunrise.toEpochMilli() + dayMs / 8, window.first.toEpochMilli())
        assertEquals(sunrise.toEpochMilli() + 2 * dayMs / 8, window.second.toEpochMilli())
        // Saturday Gulikai = 1st segment.
        val g = PanchangamEngine.kalamWindow(PanchangamEngine.KalamKind.GULIKAI, DayOfWeek.SATURDAY, sunrise, sunset)
        assertEquals(sunrise.toEpochMilli(), g.first.toEpochMilli())
    }

    @Test
    fun panchapakshiRules() {
        assertEquals(PanchangamEngine.PakshiBird.VULTURE, PanchangamEngine.birdOfStar(0))
        assertEquals(PanchangamEngine.PakshiBird.OWL, PanchangamEngine.birdOfStar(10))
        assertEquals(PanchangamEngine.PakshiBird.CROW, PanchangamEngine.birdOfStar(11))
        assertEquals(PanchangamEngine.PakshiBird.PEACOCK, PanchangamEngine.birdOfStar(21))
        assertTrue(PanchangamEngine.isPadupakshi(PanchangamEngine.PakshiBird.VULTURE, DayOfWeek.THURSDAY, true))
        assertTrue(PanchangamEngine.isPadupakshi(PanchangamEngine.PakshiBird.OWL, DayOfWeek.SUNDAY, true))
        assertFalse(PanchangamEngine.isPadupakshi(PanchangamEngine.PakshiBird.CROW, DayOfWeek.SUNDAY, true))

        // Sunday waxing day: Vulture rules; first sub-period it eats;
        // in the second yama its own sub-period activity is Die while the
        // yama ruler (Owl) occupies the yama.
        val s0 = PanchangamEngine.pakshiState(PanchangamEngine.PakshiBird.VULTURE, DayOfWeek.SUNDAY, true, true, 0.02)
        assertEquals(PanchangamEngine.PakshiActivity.EAT, s0.activity)
        assertEquals(PanchangamEngine.PakshiBird.VULTURE, s0.activeBirdNow)
        assertEquals(PanchangamEngine.PakshiActivity.EAT, s0.activeActivityNow)
        assertTrue(s0.nativeActiveNow)
        assertEquals(0, s0.yamaIndex)
        val s1 = PanchangamEngine.pakshiState(PanchangamEngine.PakshiBird.VULTURE, DayOfWeek.SUNDAY, true, true, 0.30)
        assertEquals(1, s1.yamaIndex)
        assertEquals(PanchangamEngine.PakshiBird.OWL, s1.rulingBirdOfYama)
        assertEquals(PanchangamEngine.PakshiActivity.DIE, s1.activity)
    }

    @Test
    fun avkahadaBasics() {
        val avk = PanchangamEngine.avkahada(3, 20) // Cancer, Uttara Ashadha
        assertEquals(PanchangamEngine.Varna.BRAHMIN, avk.varna)
        assertEquals(PanchangamEngine.Tatwa.WATER, avk.tatwa)
        assertEquals(PanchangamEngine.NadiType.ADI, avk.nadi)
        assertEquals(PanchangamEngine.GanaType.MANUSHYA, avk.gana)
        val a2 = PanchangamEngine.avkahada(0, 0) // Aries, Ashwini
        assertEquals(PanchangamEngine.Varna.KSHATRIYA, a2.varna)
        assertEquals(PanchangamEngine.NadiType.ADI, a2.nadi)
        assertEquals(PanchangamEngine.GanaType.DEVA, a2.gana)
    }
}
