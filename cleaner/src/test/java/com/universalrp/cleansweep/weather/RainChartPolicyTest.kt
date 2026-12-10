package com.universalrp.cleansweep.weather

import com.universalrp.cleansweep.data.RainChartPolicy
import com.universalrp.cleansweep.data.SimpleWeatherPolicy
import com.universalrp.weather.*
import org.junit.Assert.*
import org.junit.Test

class RainChartPolicyTest {
    private val FIXED = RainChartPolicy.AXIS_MAX
    private val at = 1_800_000_000_000L
    private fun snapshot(samples: List<MinuteRainSample>) = WeatherNowcastSnapshot(
        at, WeatherSourceKind.TOMORROW_IO_1M, null, null, 0.0, 0.0, 0, samples, minuteHorizonMinutes = 90)
    // The fixed 10 mm/h axis is no longer what the charts use (see the auto-scale cases below, owner
    // 10 December 2026), but the mapping itself is still absolute intensity at that top, and the
    // notification/widget legends quote these numbers - so the old arithmetic stays pinned.
    @Test fun fixedAxisStillMapsIntensityAbsolutely() {
        assertEquals(0.02, RainChartPolicy.heightFraction(0.2, FIXED), 0.00001)
        assertEquals(0.13, RainChartPolicy.heightFraction(1.3, FIXED), 0.00001)
        assertEquals(0.25, RainChartPolicy.heightFraction(2.5, FIXED), 0.00001)
        assertEquals(0.75, RainChartPolicy.heightFraction(7.5, FIXED), 0.00001)
        assertEquals(1.0, RainChartPolicy.heightFraction(25.0, FIXED), 0.00001)
        assertFalse(RainChartPolicy.clipped(10.0, FIXED)); assertTrue(RainChartPolicy.clipped(10.1, FIXED))
        assertEquals(0.0, RainChartPolicy.heightFraction(Double.NaN, FIXED), 0.0)
    }
    @Test fun staleFutureOrEmptyAreNotPresentedAsDry() {
        val s = snapshot(listOf(MinuteRainSample(60, 1.0)))
        assertNull(RainChartPolicy.chart(s, at - 1))
        assertNull(RainChartPolicy.chart(s, at + SimpleWeatherPolicy.FRESH_MS + 1))
        assertNull(RainChartPolicy.chart(snapshot(emptyList()), at))
    }
    @Test fun drawsOnlyRealSortedValidFutureSamplesWithGaps() {
        val s = snapshot(listOf(MinuteRainSample(60, 2.5), MinuteRainSample(0, 1.0),
            MinuteRainSample(60, 9.0), MinuteRainSample(120, 8.9), MinuteRainSample(30, Double.NaN),
            MinuteRainSample(130, 2.0), MinuteRainSample(80, -1.0)))
        val c = RainChartPolicy.chart(s, at + 60_000)!!
        assertEquals(listOf(at + 60 * 60_000L, at + 120 * 60_000L, at + 130 * 60_000L), c.points.map { it.atMs })
        assertEquals(listOf(2.5, 8.9, 2.0), c.points.map { it.rate })
        assertEquals(at + 60_000L + 360 * 60_000L, c.endMs)
    }
    // December 2026: the owner asked for no graph when nothing is falling. These pin the decision
    // itself, because the graph is drawn by two different surfaces from the same Chart.
    @Test fun everySampleAtZeroIsDryAndNeedsNoPlot() {
        val c = RainChartPolicy.chart(snapshot(listOf(MinuteRainSample(0, 0.0), MinuteRainSample(60, 0.0),
            MinuteRainSample(120, 0.0))), at)!!
        assertTrue(RainChartPolicy.allDry(c))
        val oneDrop = c.copy(points = c.points.dropLast(1) + RainChartPolicy.Point(c.points.last().atMs, 0.1))
        assertFalse("one 0.1 mm/h sample must bring the plot back", RainChartPolicy.allDry(oneDrop))
    }
    @Test fun noSamplesAndUnknownRatesAreNeverReportedAsDry() {
        // "I don't know" must not become "it will not rain" — the same distinction as the note the
        // widget prints, enforced where the drawing decision is actually made.
        assertFalse(RainChartPolicy.allDry(RainChartPolicy.Chart(at, at + 60_000L, emptyList())))
        assertFalse(RainChartPolicy.allDry(RainChartPolicy.Chart(at, at + 60_000L,
            listOf(RainChartPolicy.Point(at, Double.NaN)))))
        assertFalse(RainChartPolicy.allDry(RainChartPolicy.Chart(at, at + 60_000L,
            listOf(RainChartPolicy.Point(at, -1.0)))))
        assertFalse(RainChartPolicy.allDry(RainChartPolicy.Chart(at, at + 60_000L,
            listOf(RainChartPolicy.Point(at, 0.0), RainChartPolicy.Point(at + 1, Double.NaN)))))
    }
    @Test fun defaultSixAndSelectedRangesContainOnlyAvailableSamples() {
        val base = snapshot(listOf(MinuteRainSample(0,0.0), MinuteRainSample(60,1.0)))
        val s = base.copy(outlookTimeline = listOf(MinuteRainSample(60,9.0), MinuteRainSample(195,4.0), MinuteRainSample(355,7.0)))
        assertEquals(listOf(0.0,1.0,4.0,7.0), RainChartPolicy.chart(s,at)!!.points.map { it.rate })
        assertEquals(listOf(0.0,1.0), RainChartPolicy.chart(s,at,1)!!.points.map { it.rate })
        assertEquals(listOf(0.0,1.0), RainChartPolicy.chart(s,at,3)!!.points.map { it.rate })
        assertEquals(360L*60_000L, RainChartPolicy.chart(s,at,99)!!.endMs-at)
        assertEquals(base.timeline, s.timeline) // longer outlook never mutates alert inputs
    }
    @Test fun zeroIsARealSampleAndNoOtherPointsAreCreated() {
        val c = RainChartPolicy.chart(snapshot(listOf(MinuteRainSample(70, 0.0))), at)!!
        assertEquals(1, c.points.size); assertEquals(0.0, c.points.single().rate, 0.0)
    }

    private fun window(vararg rates: Double) = RainChartPolicy.Chart(at, at + 6 * 3_600_000L,
        rates.mapIndexed { i, r -> RainChartPolicy.Point(at + i * 600_000L, r) })

    // Auto-scaled axis, owner 10 December 2026 ("better scale for light rain"): a 0.4 mm/h window used to
    // fill 4% of the frame, which looks identical to the flat line the app was told to stop drawing.
    @Test fun lightRainWindowIsScaledOffTheFloor() {
        val chart = window(0.4, 0.2)
        assertEquals(0.5, RainChartPolicy.axisMax(chart), 0.00001)
        assertEquals(0.8, RainChartPolicy.heightFraction(0.4, RainChartPolicy.axisMax(chart)), 0.00001)
        assertEquals("0.5", RainChartPolicy.axisLabel(RainChartPolicy.axisMax(chart)))
    }
    @Test fun axisSnapsToTheCategoryLadderAndNeverBeyondTheCap() {
        assertEquals(0.5, RainChartPolicy.axisMax(window(0.05)), 0.00001)
        assertEquals(2.5, RainChartPolicy.axisMax(window(1.2)), 0.00001)
        // A window topping out exactly at "medium" ends on the medium line, so the printed axis label and
        // the legend agree without a gridline sitting on the frame edge.
        assertEquals(2.5, RainChartPolicy.axisMax(window(2.5)), 0.00001)
        assertEquals(7.5, RainChartPolicy.axisMax(window(6.0)), 0.00001)
        assertEquals(RainChartPolicy.AXIS_MAX, RainChartPolicy.axisMax(window(8.0)), 0.00001)
        assertEquals(RainChartPolicy.AXIS_MAX, RainChartPolicy.axisMax(window(24.0)), 0.00001)
        assertTrue(RainChartPolicy.clipped(24.0, RainChartPolicy.axisMax(window(24.0))))
    }
    @Test fun dryUnknownAndEmptyWindowsKeepTheFullAxisInsteadOfCollapsing() {
        // "No data" and "no rain" must not become a maximally-zoomed near-empty plot; allDry already hides
        // the rain case, and a NaN-only window is unknown rather than tiny.
        assertEquals(RainChartPolicy.AXIS_MAX, RainChartPolicy.axisMax(window(0.0, 0.0)), 0.00001)
        assertEquals(RainChartPolicy.AXIS_MAX, RainChartPolicy.axisMax(window(Double.NaN)), 0.00001)
        assertEquals(RainChartPolicy.AXIS_MAX, RainChartPolicy.axisMax(RainChartPolicy.Chart(at, at, emptyList())), 0.00001)
        assertEquals(0.0, RainChartPolicy.heightFraction(1.0, 0.0), 0.00001)
    }
    @Test fun axisLabelAvoidsMeaninglessDecimals() {
        assertEquals("10", RainChartPolicy.axisLabel(10.0)); assertEquals("1", RainChartPolicy.axisLabel(1.0))
        assertEquals("0.5", RainChartPolicy.axisLabel(0.5)); assertEquals("2.5", RainChartPolicy.axisLabel(2.5))
    }
}
