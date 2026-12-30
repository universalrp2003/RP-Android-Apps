package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.PlanetPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Kakshya day-level transit filter (owner 0.8.15, Gate 3).
 *
 * Pins the classical 8-Kakshya order inside every 30° sign (3°45' each),
 * the index arithmetic at all eight boundaries, and the Bindu lookup
 * against the same contribution tables [AshtakavargaEngine.bav] builds
 * from: one contributor per Kakshya, so the eight Kakshya answers for a
 * sign must add up exactly to that sign's Bhinnashtakavarga value.
 */
class AshtakavargaKakshyaTest {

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

    private val rameshCusps = listOf(
        208.92875279, 237.79889397, 267.00086411, 297.74191070, 329.74255893, 0.72331317,
        28.92875279, 57.79889397, 87.00086411, 117.74191070, 149.74255893, 180.72331317
    )

    private fun ramesh(): ChartResult {
        val bodies = listOf(
            Triple(Graha.SUN, 116.93049141, 0.95992032),
            Triple(Graha.MOON, 268.00334273, 12.63839015),
            Triple(Graha.MARS, 83.73329084, 0.65353884),
            Triple(Graha.MERCURY, 120.16030491, 1.99064244),
            Triple(Graha.JUPITER, 164.66555992, 0.17594355),
            Triple(Graha.VENUS, 150.18942157, 1.19617934),
            Triple(Graha.SATURN, 163.17406784, 0.09726939),
            Triple(Graha.RAHU, 97.12655220, -0.05293902)
        )
        val planets = bodies.map { (g, l, s) -> position(g, l, s) }.toMutableList()
        val rahu = planets.first { it.graha == Graha.RAHU }
        planets.add(position(Graha.KETU, (rahu.siderealLon + 180.0) % 360.0, rahu.speedLonDegPerDay))
        val (balanceLord, balanceDays) =
            Vimshottari.balanceAtBirth(planets.first { it.graha == Graha.MOON }.siderealLon)
        return ChartResult(
            input = BirthInput(
                name = "Ramesh",
                localDateTime = LocalDateTime.of(1981, 8, 13, 12, 26, 30),
                zoneId = ZoneId.of("Asia/Kolkata"),
                latitudeDeg = 10.716667,
                longitudeDeg = 77.883333
            ),
            jdUt = 0.0,
            ayanamsaDeg = 23.76657693,
            planets = planets,
            ascendantSidereal = rameshCusps[0],
            cuspsSidereal = rameshCusps,
            dashaBalanceLord = balanceLord,
            dashaBalanceDays = balanceDays
        )
    }

    @Test
    fun kakshyaOrderIsTheClassicalEight() {
        assertEquals(
            listOf(
                Graha.SATURN, Graha.JUPITER, Graha.MARS, Graha.SUN,
                Graha.VENUS, Graha.MERCURY, Graha.MOON, null
            ),
            AshtakavargaEngine.KAKSHYA_ORDER
        )
        assertEquals(3.75, AshtakavargaEngine.KAKSHYA_LEN_DEG, 1e-12)
        assertEquals(8, AshtakavargaEngine.KAKSHYA_ORDER.size)
    }

    @Test
    fun kakshyaBoundariesAreThreeDegreesFortyFiveMinutes() {
        // Every 3°45' step, from the sign start to its last second.
        val expected = listOf(
            0.0 to 0, 3.7499 to 0, 3.75 to 1, 7.4999 to 1, 7.5 to 2,
            11.25 to 3, 15.0 to 4, 18.75 to 5, 22.5 to 6, 26.25 to 7, 29.999 to 7
        )
        for ((lon, index) in expected) {
            assertEquals("lon $lon", index, AshtakavargaEngine.kakshyaIndex(lon))
        }
        // The same eight bands repeat in every sign, at every 360° wrap.
        for (sign in 0 until 12) {
            for (k in 0 until 8) {
                val lon = sign * 30.0 + k * 3.75 + 0.5
                assertEquals("sign $sign kakshya $k", k, AshtakavargaEngine.kakshyaIndex(lon))
            }
        }
        assertEquals(0, AshtakavargaEngine.kakshyaIndex(30.0))
        assertEquals(0, AshtakavargaEngine.kakshyaIndex(360.0))
        assertEquals(7, AshtakavargaEngine.kakshyaIndex(359.999))
        assertEquals(7, AshtakavargaEngine.kakshyaIndex(-1.0)) // normalised to 359°: last band
    }

    @Test
    fun kakshyaLordsFollowTheOrderInEverySign() {
        for (sign in 0 until 12) {
            val lords = (0 until 8).map { k ->
                AshtakavargaEngine.kakshyaLord(sign * 30.0 + k * 3.75 + 1.0)
            }
            assertEquals(
                listOf(
                    Graha.SATURN, Graha.JUPITER, Graha.MARS, Graha.SUN,
                    Graha.VENUS, Graha.MERCURY, Graha.MOON, null
                ),
                lords
            )
        }
    }

    @Test
    fun kakshyaBindusAddUpToTheBhinnashtakavargaValue() {
        val chart = ramesh()
        val bav = AshtakavargaEngine.allBav(chart)
        for (owner in AshtakavargaEngine.OWNERS) {
            val arr = bav.getValue(owner)
            for (sign in 0..11) {
                val counted = (0..7).count { k ->
                    AshtakavargaEngine.kakshyaHasBindu(owner, sign * 30.0 + k * 3.75 + 1.0, chart)
                }
                assertEquals("$owner sign $sign", arr[sign], counted)
            }
        }
    }

    @Test
    fun kakshyaBinduUsesTheNatalContributorSign() {
        val chart = ramesh()
        // Aries 1° is the Saturn Kakshya. Saturn stands in Virgo (house 8
        // counted from Virgo to Aries), and the Sun's Saturn row includes
        // the 8th house — so the Sun gets a bindu there.
        assertEquals(Graha.SATURN, AshtakavargaEngine.kakshyaLord(1.0))
        assertEquals(5, chart.planet(Graha.SATURN).signIndex)
        assertTrue(AshtakavargaEngine.kakshyaHasBindu(Graha.SUN, 1.0, chart))
        // Same sign, Lagna Kakshya (26.25°–30°): the Lagna is in Libra
        // (house 7 from Libra to Aries), which is NOT in the Sun's Lagna
        // row (3, 4, 6, 10, 11, 12).
        assertNull(AshtakavargaEngine.kakshyaLord(27.0))
        assertFalse(AshtakavargaEngine.kakshyaHasBindu(Graha.SUN, 27.0, chart))
        // An owner outside the seven BAV owners never gets bindus.
        assertFalse(AshtakavargaEngine.kakshyaHasBindu(Graha.RAHU, 1.0, chart))
    }

    @Test
    fun transitKakshyaScoreMirrorsSavAndBindu() {
        val chart = ramesh()
        val sav = AshtakavargaEngine.sav(chart)
        val transits = listOf(
            position(Graha.JUPITER, 100.0, 0.2),   // Cancer 10°  (Kakshya 2, Mars)
            position(Graha.SATURN, 300.0, 0.05),   // Aquarius 0° (Kakshya 0, Saturn)
            position(Graha.MOON, 15.0, 13.0),      // Aries 15°   (Kakshya 4, Venus)
            position(Graha.SUN, 200.0, 1.0),
            position(Graha.RAHU, 45.0, -0.05)      // not a BAV owner
        )
        val scores = AshtakavargaEngine.transitKakshyaScore(chart, transits)
        assertEquals(
            setOf(Graha.JUPITER, Graha.SATURN, Graha.MOON, Graha.SUN),
            scores.keys
        )
        assertEquals(sav[3], scores.getValue(Graha.JUPITER).first)   // Cancer
        assertEquals(sav[10], scores.getValue(Graha.SATURN).first)   // Aquarius
        assertEquals(sav[0], scores.getValue(Graha.MOON).first)      // Aries
        for ((owner, value) in scores) {
            val transitLon = transits.first { it.graha == owner }.siderealLon
            assertEquals(
                "$owner bindu",
                AshtakavargaEngine.kakshyaHasBindu(owner, transitLon, chart),
                value.second
            )
        }
    }

    @Test
    fun emptyTransitListYieldsEmptyScores() {
        assertTrue(AshtakavargaEngine.transitKakshyaScore(ramesh(), emptyList()).isEmpty())
    }

    @Test
    fun chartEnginePositionHelperMatchesTheNatalPositions() {
        // The convergence engine feeds transient positions through
        // ChartEngine.positionOf; it must produce the same KP levels as
        // the natal chart builder for the same longitude.
        val chart = ramesh()
        val rebuilt = ChartEngine.positionOf(Graha.MOON, chart.moon.siderealLon)
        assertEquals(chart.moon.starLord, rebuilt.starLord)
        assertEquals(chart.moon.subLord, rebuilt.subLord)
        assertEquals(chart.moon.pada, rebuilt.pada)
        assertEquals(chart.moon.signIndex, rebuilt.signIndex)
    }
}
