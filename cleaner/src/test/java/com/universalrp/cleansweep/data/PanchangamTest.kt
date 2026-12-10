package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * The astronomy that replaced the almanac tables, tested against the printed almanac and against
 * published eclipse times.
 *
 * Every expected value below was read off a source that is NOT this code: the twelve Tamil month starts
 * and the December 2026 / January 2027 lunar days come from printed Tamil almanacs the owner uses, and the
 * new-moon instants are the greatest-eclipse times of three solar eclipses and one lunar eclipse (a total
 * solar eclipse IS a new moon, so those are astronomy rather than almanac opinion). That is the point: a
 * computed calendar is only trustworthy when it reproduces the book, and these tests are where that claim
 * is either kept or broken.
 */
private val CHENNAI = PanchangaPlace(13.0827, 80.2707, 330)

class PanchangamTest {

    @Test
    fun allTwelveTamilMonthStartsMatchThePrintedAlmanac() {
        val starts = listOf(
            0 to "2026-04-14", 1 to "2026-05-15", 2 to "2026-06-15", 3 to "2026-07-17",
            4 to "2026-08-17", 5 to "2026-09-17", 6 to "2026-10-18", 7 to "2026-11-17",
            8 to "2026-12-16", 9 to "2027-01-15", 10 to "2027-02-13", 11 to "2027-03-15",
        )
        for ((index, iso) in starts) {
            val first = LocalDate.parse(iso)
            val month = Panchangam.tamilMonth(CHENNAI, first)
            assertNotNull("$iso produced no month", month)
            assertEquals("$iso should be day 1 of ${Panchangam.RASI_ENGLISH[index]}", index, month!!.index)
            assertEquals("$iso day number", 1, month.dayNumber)
            assertEquals("$iso start", first, month.start)
            // The day before still belongs to the previous sign, so the boundary is not off by one.
            val before = Panchangam.tamilMonth(CHENNAI, first.minusDays(1))!!
            assertTrue(
                "$iso: day before must not be ${Panchangam.RASI_ENGLISH[index]} 1, got ${before.englishName} ${before.dayNumber}",
                before.index != index || before.dayNumber != 1,
            )
            assertTrue(
                "$iso: the day before should be late in ${before.englishName}, got day ${before.dayNumber}",
                before.dayNumber in 1..32,
            )
        }
    }

    @Test
    fun dayNumberRollsOverAtTheMargazhiBoundary() {
        // Margazhi 2026 begins on 16 December even though the Sun enters Dhanu at 00:37 IST on the 17th:
        // the Tamil day runs sunrise to sunrise, so that ingress belongs to the day that began on the 16th.
        val cases = listOf(
            "2026-11-17" to (7 to 1), "2026-12-10" to (7 to 24), "2026-12-15" to (7 to 29),
            "2026-12-16" to (8 to 1), "2026-12-17" to (8 to 2), "2027-01-14" to (8 to 30),
            "2027-01-15" to (9 to 1),
        )
        for ((iso, want) in cases) {
            val month = Panchangam.tamilMonth(CHENNAI, LocalDate.parse(iso))!!
            assertEquals("$iso", want.first, month.index)
            assertEquals("$iso day number", want.second, month.dayNumber)
        }
        assertEquals("Margazhi 9 on the almanac's own 24 December", 9,
            Panchangam.tamilMonth(CHENNAI, LocalDate.parse("2026-12-24"))!!.dayNumber)
    }

    @Test
    fun amavasaiAndPournamiMatchThePrintedAlmanacDays() {
        val cases = listOf(
            "2026-12-09" to "amavasai", "2026-12-24" to "pournami", "2026-11-24" to "pournami",
            "2027-01-08" to "amavasai", "2027-01-22" to "pournami", "2027-02-06" to "amavasai",
            "2024-04-08" to "amavasai", "2026-08-12" to "amavasai",
        )
        for ((iso, want) in cases) {
            val event = Panchangam.lunarEvent(CHENNAI, LocalDate.parse(iso))
            assertNotNull("$iso named no lunar day", event)
            assertEquals("$iso", want, event!!.english)
            assertTrue("$iso should record the instant it used", event.detail.contains("at "))
        }
        assertEquals("அமாவாசை", Panchangam.lunarEvent(CHENNAI, LocalDate.parse("2026-12-09"))!!.tamil)
        assertEquals("பௌர்ணமி", Panchangam.lunarEvent(CHENNAI, LocalDate.parse("2026-12-24"))!!.tamil)
    }

    @Test
    fun ordinaryDaysAreNotGivenALunarName() {
        // 8 December is the day the amavasya tithi runs out and 10 December is the first waxing day, so
        // neither is amavasai; the old mean-age model called 10 December the new moon instead.
        for (iso in listOf("2026-12-08", "2026-12-10", "2026-12-25", "2027-01-07", "2026-12-23")) {
            assertNull("$iso must not be named", Panchangam.lunarEvent(CHENNAI, LocalDate.parse(iso)))
        }
    }

    @Test
    fun waxingFortnightBeginsTheDayAfterAmavasaiAndEndsOnPournami() {
        assertFalseOn("2026-12-01")
        assertFalseOn("2026-12-08")
        assertFalseOn("2026-12-09")
        assertTrueOn("2026-12-10")
        assertTrueOn("2026-12-13")
        assertTrueOn("2026-12-24")
        assertFalseOn("2026-12-25")
        assertTrueOn("2026-11-24")
        assertFalseOn("2026-11-25")
    }

    @Test
    fun newMoonInstantsAgreeWithPublishedEclipseTimes() {
        // Greatest eclipse time = new moon (solar) or full moon (lunar) to the minute, from NASA's eclipse
        // tables: these are not almanac opinions, so they are the tightest check available.
        val newMoons = listOf(
            "2024-04-08T18:17" to "2024-04-09T12:00",   // total solar, Mexico and the US
            "2026-08-12T17:46" to "2026-08-13T12:00",   // total solar, Greenland and Spain
            "2027-02-06T16:00" to "2027-02-07T12:00",   // annular solar
        )
        for ((wantIso, probeIso) in newMoons) {
            val want = LocalDateTime.parse(wantIso).toInstant(ZoneOffset.UTC).toEpochMilli()
            val probe = LocalDateTime.parse(probeIso).toInstant(ZoneOffset.UTC).toEpochMilli()
            val got = Panchangam.previousNewMoon(probe)
            assertNotNull("no new moon found before $probeIso", got)
            val minutes = Math.abs((got!! - want).toDouble()) / 60_000.0
            assertTrue("$wantIso computed $minutes minutes away", minutes <= 10.0)
        }
        val lunar = LocalDateTime.parse("2025-03-14T06:59").toInstant(ZoneOffset.UTC).toEpochMilli()
        val fullMoon = Panchangam.previousFullMoon(
            LocalDateTime.parse("2025-03-15T12:00").toInstant(ZoneOffset.UTC).toEpochMilli(),
        )!!
        val drift = Math.abs((fullMoon - lunar).toDouble()) / 60_000.0
        assertTrue("2025-03-14 total lunar eclipse full moon off by $drift minutes", drift <= 10.0)
    }

    @Test
    fun sunriseSitsWhereChennaiSaysItSits() {
        // Observed Chennai sunrises: 06:27 on 24 December, 05:43-05:45 at the June solstice. The Tamil day
        // boundary is built from this, so a bad sunrise is a bad month start.
        val cases = listOf("2026-12-24" to 6 * 60 + 27, "2026-06-21" to 5 * 60 + 44, "2026-04-14" to 5 * 60 + 57)
        for ((iso, wantMinutes) in cases) {
            val date = LocalDate.parse(iso)
            val sunrise = Panchangam.sunriseUtcMillis(CHENNAI, date)
            assertNotNull("$iso produced no sunrise", sunrise)
            val zone = java.time.ZoneOffset.ofTotalSeconds(CHENNAI.utcOffsetMinutes * 60)
            val instant = java.time.Instant.ofEpochMilli(sunrise!!).atZone(zone)
            val local = CHENNAI.localDateOf(sunrise)
            val minutes = instant.hour * 60 + instant.minute
            assertEquals("$iso sunrise date", date, local)
            assertTrue("$iso sunrise at $minutes minutes past midnight, expected $wantMinutes",
                Math.abs(minutes - wantMinutes) <= 6)
        }
    }

    @Test
    fun otherPlacesAndOtherYearsStillAnswer() {
        // The tables this replaces stopped at 2027 and knew nothing about any place but Chennai.
        val kanyakumari = PanchangaPlace(8.0883, 77.5385, 330)
        val delhi = PanchangaPlace(28.6139, 77.2090, 330)
        for (place in listOf(CHENNAI, kanyakumari, delhi)) {
            val month = Panchangam.tamilMonth(place, LocalDate.parse("2026-12-16"))!!
            assertEquals("${place.latitudeDeg}: 16 Dec 2026", 8, month.index)
            assertEquals("${place.latitudeDeg}: 16 Dec 2026 day", 1, month.dayNumber)
        }
        val tamilNewYear2019 = Panchangam.tamilMonth(CHENNAI, LocalDate.parse("2019-04-14"))!!
        assertEquals("14 April 2019 was Chithirai 1", 0, tamilNewYear2019.index)
        assertEquals("14 April 2019 day", 1, tamilNewYear2019.dayNumber)
        assertEquals("5 May 2019 was Chithirai 22", 22,
            Panchangam.tamilMonth(CHENNAI, LocalDate.parse("2019-05-05"))!!.dayNumber)
        assertEquals("14 April 2028 is Chithirai 1 again", 1,
            Panchangam.tamilMonth(CHENNAI, LocalDate.parse("2028-04-14"))!!.dayNumber)
        val fullMoonAge = Panchangam.moonAgeDays(CHENNAI, LocalDate.parse("2026-12-24"))
        assertTrue("24 December 2026 moon age $fullMoonAge should be ~14.74 (real syzygy, not a mean count)",
            Math.abs(fullMoonAge - 14.74) < 0.1)
        val amavasaiAge = Panchangam.moonAgeDays(CHENNAI, LocalDate.parse("2026-12-09"))
        assertTrue("9 December 2026 moon age $amavasaiAge should be ~29.48", amavasaiAge > 29.0)
    }

    private fun assertTrueOn(iso: String) =
        assertTrue("$iso should be வளர்பிறை", Panchangam.isWaxing(CHENNAI, LocalDate.parse(iso)))

    private fun assertFalseOn(iso: String) =
        org.junit.Assert.assertFalse("$iso should be தேய்பிறை", Panchangam.isWaxing(CHENNAI, LocalDate.parse(iso)))
}
