package com.universalrp.cleansweep.widget

import com.universalrp.cleansweep.data.RainChartPolicy
import com.universalrp.cleansweep.data.SimpleWeatherStore
import com.universalrp.weather.WeatherForecastClient
import com.universalrp.weather.WeatherPlaceCandidate

/** A widget must never borrow another location's or a failed check's forecast. */
internal object RainWidgetPolicy {
    data class Chosen(val chart: RainChartPolicy.Chart, val checkedAt: Long)

    /** Choose only matching fresh snapshots; the separate widget cache cannot mutate alert state. */
    fun bestChart(alert: SimpleWeatherStore.Result?, auto: SimpleWeatherStore.Result?, selected: WeatherPlaceCandidate?,
                  alertPlace: String, alertAt: Long, now: Long, hours: Int = 6): Chosen? {
        val alertChart = chart(true, alert, selected, alertPlace, alertAt, now, hours)?.let { Chosen(it, alertAt) }
        val autoAt = auto?.snapshot?.fetchedAtMs ?: 0L
        val autoChart = chart(true, auto, selected, auto?.place?.name.orEmpty(), autoAt, now, hours)?.let { Chosen(it, autoAt) }
        return listOfNotNull(alertChart, autoChart).maxByOrNull { it.checkedAt }
    }

    fun chart(enabled: Boolean, result: SimpleWeatherStore.Result?, selected: WeatherPlaceCandidate?,
              cachedPlace: String, cachedAt: Long, now: Long, hours: Int = 6): RainChartPolicy.Chart? {
        if (!enabled || !matches(result, selected, cachedPlace, cachedAt, now)) return null
        return RainChartPolicy.chart(result!!.snapshot!!, now, hours)
    }
    fun matches(result: SimpleWeatherStore.Result?, selected: WeatherPlaceCandidate?, cachedPlace: String,
                cachedAt: Long, now: Long): Boolean {
        if (result == null || result.error || selected == null) return false
        if (selected.name != result.place.name || selected.name != cachedPlace ||
            !selected.latitude.isFinite() || !selected.longitude.isFinite() ||
            !result.place.latitude.isFinite() || !result.place.longitude.isFinite() ||
            WeatherForecastClient.haversineKm(selected.latitude, selected.longitude, result.place.latitude, result.place.longitude) > 0.1) return false
        val snapshot = result.snapshot ?: return false
        return snapshot.fetchedAtMs == cachedAt && cachedAt > 0 && now - cachedAt in 0..com.universalrp.cleansweep.data.SimpleWeatherPolicy.FRESH_MS
    }

}
