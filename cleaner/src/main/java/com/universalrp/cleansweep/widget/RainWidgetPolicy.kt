package com.universalrp.cleansweep.widget

import com.universalrp.cleansweep.data.RainChartPolicy
import com.universalrp.cleansweep.data.SimpleWeatherStore
import com.universalrp.weather.WeatherForecastClient
import com.universalrp.weather.WeatherPlaceCandidate

/** A widget must never borrow another location's or a failed check's forecast. */
internal object RainWidgetPolicy {
    fun chart(enabled: Boolean, result: SimpleWeatherStore.Result?, selected: WeatherPlaceCandidate?,
              cachedPlace: String, cachedAt: Long, now: Long, hours: Int = 6): RainChartPolicy.Chart? {
        if (!enabled || result == null || result.error || selected == null) return null
        if (selected.name != result.place.name || selected.name != cachedPlace ||
            !selected.latitude.isFinite() || !selected.longitude.isFinite() ||
            !result.place.latitude.isFinite() || !result.place.longitude.isFinite() ||
            WeatherForecastClient.haversineKm(selected.latitude, selected.longitude, result.place.latitude, result.place.longitude) > 0.1) return null
        val snapshot = result.snapshot ?: return null
        if (snapshot.fetchedAtMs != cachedAt) return null
        return RainChartPolicy.chart(snapshot, now, hours)
    }
}
