package com.universalrp.rpastrology.kp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.abs

/**
 * KP table/dasha verification against the reference printouts:
 * sub-lord boundaries, star/pada/lords and Vimshottari end dates.
 */
class KpTablesTest {

    private fun dms(d: Int, m: Int, s: Double = 0.0): Double = d + m / 60.0 + s / 3600.0

    @Test
    fun subLordTableHas243ContiguousSegments() {
        val segs = SubLordTable.segments
        assertEquals(243, segs.size)
        assertEquals(0.0, segs.first().startDeg, 1e-9)
        assertEquals(360.0, segs.last().endDeg, 1e-6)
        for (i in 1 until segs.size) {
            assertEquals(segs[i - 1].endDeg, segs[i].startDeg, 1e-9)
        }
    }

    @Test
    fun ashwiniBoundariesMatchPrintedKpTable() {
        val segs = SubLordTable.segments.subList(0, 4)
        assertEquals(Graha.KETU, segs[0].lord)
        assertEquals(dms(0, 46, 40.0), segs[0].endDeg, 1e-6)
        assertEquals(Graha.VENUS, segs[1].lord)
        assertEquals(dms(3, 0, 0.0), segs[1].endDeg, 1e-6)
        assertEquals(Graha.SUN, segs[2].lord)
        assertEquals(dms(3, 40, 0.0), segs[2].endDeg, 1e-6)
        assertEquals(Graha.MOON, segs[3].lord)
        assertEquals(dms(4, 46, 40.0), segs[3].endDeg, 1e-9)
    }

    @Test
    fun subLordsMatchReferenceChart() {
        // Ramesh Prathap printout (KP details page): Planet RL NL SL SSL.
        // Moon 268°00'18" Dhanus: Ju Su Mo Me
        assertEquals(Graha.MOON, SubLordTable.subLordOf(268.005).lord)
        assertEquals(Graha.MERCURY, SubLordTable.subSubLordOf(268.005).lord)
        // Lagna 208°55'43" Thula: Ve Ju Su Ra
        assertEquals(Graha.SUN, SubLordTable.subLordOf(dms(208, 55, 43.0)).lord)
        assertEquals(Graha.RAHU, SubLordTable.subSubLordOf(dms(208, 55, 43.0)).lord)
        // Sun 116°56'25" Kataka: Mo Me Ju Ke
        assertEquals(Graha.JUPITER, SubLordTable.subLordOf(dms(116, 56, 25.0)).lord)
        assertEquals(Graha.KETU, SubLordTable.subSubLordOf(dms(116, 56, 25.0)).lord)
        // Sasikala printout: Lagna 37°48'06" Vrishabha: Ve Su Ve Ve
        assertEquals(Graha.VENUS, SubLordTable.subLordOf(dms(37, 48, 6.0)).lord)
        assertEquals(Graha.VENUS, SubLordTable.subSubLordOf(dms(37, 48, 6.0)).lord)
        // Moon 338°06'36" Meena: Ju Sa Ke Me
        assertEquals(Graha.KETU, SubLordTable.subLordOf(dms(338, 6, 36.0)).lord)
        assertEquals(Graha.MERCURY, SubLordTable.subSubLordOf(dms(338, 6, 36.0)).lord)
    }

    @Test
    fun nakshatraLookupMatchesPrintouts() {
        // Ramesh Moon: U.Ashadha-1, lord Sun
        assertEquals(20, Nakshatra.starIndexOf(268.005))
        assertEquals(Graha.SUN, Nakshatra.lordOfStar(20))
        assertEquals(1, Nakshatra.padaOf(268.005))
        // Sasikala Moon: U.Bhadrapada-2, lord Saturn
        assertEquals(25, Nakshatra.starIndexOf(dms(338, 6, 36.0)))
        assertEquals(Graha.SATURN, Nakshatra.lordOfStar(25))
        assertEquals(2, Nakshatra.padaOf(dms(338, 6, 36.0)))
        // Ramesh lagna in Libra, lord Venus
        assertEquals(6, Nakshatra.signIndexOf(dms(208, 55, 43.0)))
        assertEquals(Graha.VENUS, Nakshatra.signLordOf(dms(208, 55, 43.0)))
    }

    private fun assertInstantClose(expectedIso: String, actual: Instant, toleranceDays: Double = 1.0) {
        val expected = Instant.parse(expectedIso)
        val diffDays = abs(actual.epochSecond - expected.epochSecond) / 86400.0
        assertTrue("$actual vs $expected: $diffDays days apart", diffDays <= toleranceDays)
    }

    @Test
    fun rameshDashaMatchesPrintout() {
        // Birth 13-Aug-1981 12:26:30 IST = 06:56:30Z; Moon 268°00'18".
        val birth = Instant.parse("1981-08-13T06:56:30Z")
        val moonLon = 268.005
        val (lord, balance) = Vimshottari.balanceAtBirth(moonLon)
        assertEquals(Graha.SUN, lord)
        assertTrue("balance $balance days", abs(balance - 1971.1) < 1.0)

        val mds = Vimshottari.mahadashas(birth, moonLon, count = 9)
        // Printout: Sun MD 05-Jan-1981 → 06-Jan-1987 (end shown as date)
        assertEquals(Graha.SUN, mds[0].lord)
        assertInstantClose("1987-01-06T00:00:00Z", mds[0].end)
        // Printout bhukti ends: Sun 25-Apr-1981, Moon 24-Oct-1981
        val bhs = Vimshottari.bhuktisOf(mds[0])
        assertEquals(Graha.SUN, bhs[0].lord)
        assertInstantClose("1981-04-25T00:00:00Z", bhs[0].end)
        assertEquals(Graha.MOON, bhs[1].lord)
        assertInstantClose("1981-10-24T00:00:00Z", bhs[1].end)
        // Next MD is Moon, ending 05-Jan-1997 per printout.
        assertEquals(Graha.MOON, mds[1].lord)
        assertInstantClose("1997-01-05T00:00:00Z", mds[1].end)
    }

    @Test
    fun sasikalaDashaMatchesPrintout() {
        // Birth 28-Sep-1985 21:30 IST = 16:00Z; Moon 338°06'36".
        val birth = Instant.parse("1985-09-28T16:00:00Z")
        val moonLon = dms(338, 6, 36.0)
        val (lord, _) = Vimshottari.balanceAtBirth(moonLon)
        assertEquals(Graha.SATURN, lord)

        val mds = Vimshottari.mahadashas(birth, moonLon, count = 9)
        // Printout: Saturn MD ends 08-Dec-1997; Saturn-Ketu ends 29-Sep-1985.
        assertInstantClose("1997-12-08T00:00:00Z", mds[0].end)
        val bhs = Vimshottari.bhuktisOf(mds[0])
        assertEquals(Graha.KETU, bhs[2].lord)
        assertInstantClose("1985-09-29T00:00:00Z", bhs[2].end)
    }
}
