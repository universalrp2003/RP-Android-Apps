package com.universalrp.cleansweep.weather

import com.universalrp.cleansweep.data.RainChartPolicy
import com.universalrp.cleansweep.data.SimpleWeatherPolicy
import com.universalrp.weather.*
import org.junit.Assert.*
import org.junit.Test

class RainChartPolicyTest {
    private val at = 1_800_000_000_000L
    private fun snapshot(samples: List<MinuteRainSample>) = WeatherNowcastSnapshot(
        at, WeatherSourceKind.TOMORROW_IO_1M, null, null, 0.0, 0.0, 0, samples, minuteHorizonMinutes = 90)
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
        assertEquals(listOf(at + 60 * 60_000L, at + 120 * 60_000L), c.points.map { it.atMs })
        assertEquals(listOf(2.5, 8.9), c.points.map { it.rate })
        assertEquals(at + 120 * 60_000L, c.endMs)
    }
    @Test fun zeroIsARealSampleAndNoOtherPointsAreCreated() {
        val c = RainChartPolicy.chart(snapshot(listOf(MinuteRainSample(70, 0.0))), at)!!
        assertEquals(1, c.points.size); assertEquals(0.0, c.points.single().rate, 0.0)
    }
}
