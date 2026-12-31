package com.universalrp.rpastrology

import com.universalrp.rpastrology.kp.FamousCharts
import java.time.LocalDateTime
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Owner 0.8.22: famous reference charts are data-correct and strictly read-only. */
class FamousChartsTest {

    private val all = FamousCharts.ALL

    @Test
    fun exactlyTenUniqueCharts() {
        assertEquals(10, all.size)
        assertEquals(10, all.map { it.id }.toSet().size)
    }

    @Test
    fun namesAndSourcesAreNotBlank() {
        all.forEach { c ->
            assertTrue("${c.id} nameEn", c.nameEn.isNotBlank())
            assertTrue("${c.id} nameTa", c.nameTa.isNotBlank())
            assertTrue("${c.id} sourceEn", c.sourceEn.isNotBlank())
            assertTrue("${c.id} sourceTa", c.sourceTa.isNotBlank())
            assertTrue("${c.id} placeEn", c.placeEn.isNotBlank())
            assertTrue("${c.id} placeTa", c.placeTa.isNotBlank())
        }
    }

    @Test
    fun coordinatesMatchSpec() {
        val expected = mapOf(
            "einstein" to Pair(48.4011, 9.9876),
            "obama" to Pair(21.3069, -157.8583),
            "jobs" to Pair(37.7749, -122.4194),
            "elizabeth2" to Pair(51.5074, -0.1278),
            "diana" to Pair(52.8297, 0.5144),
            "ali" to Pair(38.2527, -85.7585),
            "gates" to Pair(47.6062, -122.3321),
            "indira" to Pair(25.4358, 81.8463),
            "vivekananda" to Pair(22.5726, 88.3639),
            "gandhi" to Pair(21.6417, 69.6293)
        )
        assertEquals(expected.keys, all.map { it.id }.toSet())
        all.forEach { c ->
            val (lat, lon) = expected.getValue(c.id)
            assertEquals(c.id, lat, c.lat, 0.0)
            assertEquals(c.id, lon, c.lon, 0.0)
            assertTrue(c.id, c.lat in -90.0..90.0 && c.lon in -180.0..180.0)
        }
    }

    @Test
    fun timezonesAreValidAndBirthTimesExistLocally() {
        all.forEach { c ->
            // Throws if the zone id is unknown.
            val zone = c.zone
            // A birth time inside a DST gap would be silently shifted; reject that.
            val zdt = ZonedDateTime.of(c.birth, zone)
            assertEquals(c.id, c.birth, zdt.toLocalDateTime())
        }
    }

    @Test
    fun birthDatesMatchSpec() {
        assertEquals(LocalDateTime.of(1879, 3, 14, 11, 30), byId("einstein").birth)
        assertEquals(LocalDateTime.of(1961, 8, 4, 19, 24), byId("obama").birth)
        assertEquals(LocalDateTime.of(1955, 2, 24, 19, 15), byId("jobs").birth)
        assertEquals(LocalDateTime.of(1926, 4, 21, 2, 40), byId("elizabeth2").birth)
        assertEquals(LocalDateTime.of(1961, 7, 1, 19, 45), byId("diana").birth)
        assertEquals(LocalDateTime.of(1942, 1, 17, 18, 35), byId("ali").birth)
        assertEquals(LocalDateTime.of(1955, 10, 28, 22, 0), byId("gates").birth)
        assertEquals(LocalDateTime.of(1917, 11, 19, 23, 11), byId("indira").birth)
        assertEquals(LocalDateTime.of(1863, 1, 12, 6, 33), byId("vivekananda").birth)
        assertEquals(LocalDateTime.of(1869, 10, 2, 7, 11), byId("gandhi").birth)
    }

    @Test
    fun everyChartHasThreeSortedDatedMilestones() {
        all.forEach { c ->
            assertEquals(c.id, 3, c.milestones.size)
            val dates = c.milestones.map { it.date }
            assertEquals(c.id, dates.sorted(), dates)
            c.milestones.forEach { m ->
                assertTrue(c.id, m.en.isNotBlank() && m.ta.isNotBlank())
                assertTrue(c.id, m.date.isAfter(c.birth.toLocalDate()))
            }
        }
    }

    @Test
    fun everyChartIsReadOnlyAndWritesAreRefused() {
        all.forEach { c ->
            assertTrue(c.id, c.readOnly)
            assertFalse(c.id, FamousCharts.mayWrite(c))
            try {
                FamousCharts.requireWritable(c)
                fail("${c.id} must refuse writes")
            } catch (expected: IllegalStateException) {
                // expected
            }
        }
    }

    private fun byId(id: String) = all.first { it.id == id }
}
