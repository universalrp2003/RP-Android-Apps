package com.universalrp.cleansweep.data

import com.universalrp.weather.MinuteRainSample
import com.universalrp.weather.WeatherNowcastSnapshot

/** Read-only presentation policy. Never changes alert eligibility, speech or polling. */
object RainForecastDetails {
    data class Point(val atMs: Long, val rainMmPerHour: Double, val gustKmh: Double?)

    fun points(snapshot: WeatherNowcastSnapshot, nowMs: Long, hours: Int = 6): List<Point> {
        val age = nowMs - snapshot.fetchedAtMs
        if (snapshot.fetchedAtMs <= 0 || age !in 0..SimpleWeatherPolicy.FRESH_MS) return emptyList()
        val elapsed = ((age + 59_999L) / 60_000L).toInt()
        val end = nowMs + RainChartPolicy.range(hours) * 60 * 60_000L
        return (snapshot.timeline + snapshot.outlookTimeline).asSequence()
            .filter { it.minutesAhead in elapsed..360 && snapshot.fetchedAtMs + it.minutesAhead * 60_000L <= end && validRate(it) }
            .sortedBy { it.minutesAhead }
            .distinctBy { it.minutesAhead }
            // Sample existing points only; never interpolate missing periods or invent totals.
            .distinctBy { (it.minutesAhead - elapsed) / 30 }
            .take(13)
            .map { Point(snapshot.fetchedAtMs + it.minutesAhead * 60_000L, it.precipMmPerHour,
                it.windGustKmh.takeIf { gust -> gust.isFinite() && gust > 0.0 && gust <= 500.0 }) }
            .toList()
    }

    private fun validRate(sample: MinuteRainSample): Boolean =
        sample.precipMmPerHour.isFinite() && sample.precipMmPerHour in 0.0..1000.0
}
