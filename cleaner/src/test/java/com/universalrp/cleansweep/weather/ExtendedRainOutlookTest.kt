package com.universalrp.cleansweep.weather

import com.universalrp.weather.WeatherForecastClient
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class ExtendedRainOutlookTest {
    private val at = 1_800_000_000_000L
    private fun time(m: Int) = Instant.ofEpochMilli(at + m*60_000L).toString()
    @Test fun tomorrowParsesOnlyRealHourlyIntervalsAndKeepsGaps() {
        val raw = """{"data":{"timelines":[{"timestep":"1h","intervals":[
            {"startTime":"${time(60)}","values":{"precipitationIntensity":0}},
            {"startTime":"${time(195)}","values":{"precipitationIntensity":8.9}},
            {"startTime":"${time(250)}","values":{}},
            {"startTime":"${time(361)}","values":{"precipitationIntensity":5}}]}]}}"""
        val values = WeatherForecastClient.parseTomorrowOutlook(raw,at)
        assertEquals(listOf(60,195), values.map { it.minutesAhead })
        assertEquals(listOf(0.0,8.9), values.map { it.precipMmPerHour })
        val body=WeatherForecastClient.tomorrowHourlyOutlookBody(10.0,78.0)
        assertTrue(body.contains("nowPlus6h")); assertTrue(body.contains("1h")); assertFalse(body.contains("1m"))
    }
    @Test fun metRetainsHourlyAmountAndRejectsStaleIssue() {
        fun raw(issue: String) = """{"properties":{"meta":{"updated_at":"$issue"},"timeseries":[{"time":"${time(195)}","data":{"next_1_hours":{"details":{"precipitation_amount":0.2}}}}]}}"""
        assertEquals(0.2,WeatherForecastClient.parseMetOutlook(raw(time(0)),at).single().precipMmPerHour,0.001)
        try { WeatherForecastClient.parseMetOutlook(raw("2020-01-01T00:00:00Z"),at); fail("stale") } catch (_:IllegalArgumentException) { }
    }
    @Test fun openMeteoHourlyMissingIsNotZero() {
        val raw="""{"current":{"time":${at/1000}},"hourly":{"time":[${(at+60*60_000L)/1000},${(at+120*60_000L)/1000}],"precipitation":[null,2.1]}}"""
        assertEquals(listOf(120),WeatherForecastClient.parseOpenMeteoOutlook(raw,at).map { it.minutesAhead })
        assertTrue(WeatherForecastClient.buildOpenMeteoUrl(10.0,78.0,true).contains("hourly=precipitation"))
        assertFalse(WeatherForecastClient.buildOpenMeteoUrl(10.0,78.0).contains("hourly=precipitation"))
    }
}
