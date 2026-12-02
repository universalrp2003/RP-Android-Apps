package com.universalrp.cleansweep.widget

import com.universalrp.cleansweep.data.SimpleWeatherPolicy
import com.universalrp.cleansweep.data.SimpleWeatherStore
import com.universalrp.weather.*
import org.junit.Assert.*
import org.junit.Test

class RainWidgetPolicyTest {
    private val at = 1_800_000_000_000L
    private val place = WeatherPlaceCandidate("Town", "", "", 10.0, 78.0)
    private val snap = WeatherNowcastSnapshot(at, WeatherSourceKind.TOMORROW_FORECAST, null, null, 0.0, 0.0, 0,
        listOf(MinuteRainSample(30, 0.0), MinuteRainSample(90, 3.2)))
    private val result = SimpleWeatherStore.Result(place, snap, false)
    private fun chart(enabled: Boolean = true, r: SimpleWeatherStore.Result? = result,
        selected: WeatherPlaceCandidate? = place, name: String = "Town", checked: Long = at, now: Long = at) =
        RainWidgetPolicy.chart(enabled, r, selected, name, checked, now)
    @Test fun freshMatchingResultUsesActualSamples() {
        val chart = chart()!!
        assertEquals(listOf(0.0, 3.2), chart.points.map { it.rate })
    }
    @Test fun offErrorMissingAndStaleNeverDisplayOldChart() {
        assertNull(chart(enabled=false)); assertNull(chart(r=null)); assertNull(chart(r=result.copy(error=true)))
        assertNull(chart(r=result.copy(snapshot=null))); assertNull(chart(now=at+SimpleWeatherPolicy.FRESH_MS+1))
        assertNull(chart(now=at-1)); assertNull(chart(checked=at-1))
    }
    @Test fun wrongPlaceNeverBorrowsCachedForecast() {
        assertNull(chart(selected=null)); assertNull(chart(name="Other"))
        assertNull(chart(selected=place.copy(name="Other")))
        assertNull(chart(selected=place.copy(latitude=12.0)))
        assertNull(chart(selected=place.copy(latitude=Double.NaN)))
    }
}
