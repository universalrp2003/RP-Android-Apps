package com.universalrp.rpastrology.kp

import com.universalrp.rpastrology.engine.AstrologySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * BTR scoring + scan logic. The full known-vector (18-MAR-2002
 * Pollachi 18:58; RP Moon 20-DEC-2024 10:23 Lalgudi = Sun/Ket/Moo/
 * Mer/Moo → top match 18:56:30) was verified against pyswisseph;
 * here the identical levels are injected synthetically so the
 * coarse-to-fine scan is exercised without the native library.
 */
class BtrEngineTest {

    private fun levels(
        signLord: Graha, starLord: Graha, subLord: Graha,
        subSubLord: Graha, subSubSubLord: Graha
    ) = FiveLevels(signLord, starLord, subLord, subSubLord, subSubSubLord)

    private val rpMoon = levels(Graha.SUN, Graha.KETU, Graha.MOON, Graha.MERCURY, Graha.MOON)
    private val rpLagna = levels(Graha.SATURN, Graha.MARS, Graha.KETU, Graha.MARS, Graha.MERCURY)
    // Venus at every level: disjoint from both RP level sets (0 matches).
    private val other = levels(Graha.VENUS, Graha.VENUS, Graha.VENUS, Graha.VENUS, Graha.VENUS)

    @Test
    fun levelMatchWeights() {
        assertEquals(15, BtrEngine.levelMatchPoints(rpMoon, rpMoon))
        assertEquals(0, BtrEngine.levelMatchPoints(other, rpMoon))
        // Only SSS matches: +1
        val almost = levels(Graha.MARS, Graha.MARS, Graha.MARS, Graha.MARS, Graha.MOON)
        assertEquals(1, BtrEngine.levelMatchPoints(almost, rpMoon))
        // Only Rasi matches: +5
        val rasiOnly = levels(Graha.SUN, Graha.MARS, Graha.MARS, Graha.MARS, Graha.MARS)
        assertEquals(5, BtrEngine.levelMatchPoints(rasiOnly, rpMoon))
    }

    @Test
    fun modeAScoreWeightsMoonTriple() {
        val rp = BtrEngine.RpSnapshot(rpLagna, rpMoon, Graha.JUPITER)
        assertEquals(45, BtrEngine.modeAScore(rpMoon, other, rp))
        assertEquals(15, BtrEngine.modeAScore(other, rpLagna, rp))
        assertEquals(60, BtrEngine.modeAScore(rpMoon, rpLagna, rp))
    }

    @Test
    fun scanFindsKnownVectorInstant() {
        val zone = ZoneId.of("Asia/Kolkata")
        val recorded = Instant.parse("2002-03-18T13:28:00Z") // 18:58 IST
        val target = Instant.parse("2002-03-18T13:26:30Z")   // 18:56:30 IST
        val rp = BtrEngine.RpSnapshot(rpLagna, rpMoon, Graha.JUPITER)
        val candidates = BtrEngine.scanModeA(
            AstrologySettings.DEFAULT, recorded, zone,
            Place("Pollachi", "பொள்ளாச்சி", 10.6667, 77.0067, "Asia/Kolkata"),
            rp, 5
        ) { instant ->
            // Pair is (lagnaLevels, moonLevels) — RP Moon matches only at target.
            if (instant == target) other to rpMoon else other to other
        }
        assertTrue(candidates.isNotEmpty())
        assertEquals(target, candidates.first().birthInstant)
        assertEquals(45, candidates.first().score)
    }

    @Test
    fun eventHouseMappings() {
        assertEquals(setOf(2, 7, 11), BtrEngine.housesFor("marriage"))
        assertEquals(7, BtrEngine.decidingHouseFor("marriage"))
        assertEquals(10, BtrEngine.decidingHouseFor("job"))
        assertEquals(5, BtrEngine.decidingHouseFor("child"))
        assertEquals(setOf(6, 8, 12), BtrEngine.housesFor("surgery"))
    }
}
