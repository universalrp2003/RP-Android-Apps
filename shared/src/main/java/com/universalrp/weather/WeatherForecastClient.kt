package com.universalrp.weather

import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Authenticated Tomorrow.io timelines, then explicitly model-based MET Norway/Open-Meteo fallbacks.
 * Provider time steps are not demonstrated local forecast accuracy or raw ground-radar coverage. */
object WeatherForecastClient {

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 12_000
    private const val CYCLONE_ALERT_RADIUS_KM = 260.0
    private const val KEYLESS_CACHE_TTL_MS = 10L * 60_000L

    private data class CachedTileNowcast(
        val tileKey: String,
        val fetchedAtMs: Long,
        val rawJson: String,
    )

    @Volatile private var cachedCycloneCheckAtMs: Long = 0L
    @Volatile private var cachedCycloneJson: String? = null
    @Volatile private var cachedKeylessTile: CachedTileNowcast? = null

    fun fetchNowcast(
        latitude: Double,
        longitude: Double,
        tomorrowApiKey: String? = null,
        nowMs: Long = System.currentTimeMillis(),
        includeCyclone: Boolean = true,
    ): WeatherNowcastSnapshot {
        val cleanKey = tomorrowApiKey?.trim().orEmpty()
        val advisory = if (includeCyclone) runCatching { checkNearbyCyclone(latitude, longitude, nowMs) }.getOrNull() else null

        var tomorrowStatus = if (cleanKey.isEmpty()) "NO_KEY" else "UNAVAILABLE"
        fun failure(error: Throwable) {
            tomorrowStatus = when (error.message) {
                "HTTP 401", "HTTP 403" -> "ACCESS_DENIED"
                "HTTP 429" -> "QUOTA_LIMIT"
                else -> if (tomorrowStatus in setOf("ACCESS_DENIED", "QUOTA_LIMIT")) tomorrowStatus else "UNAVAILABLE"
            }
        }
        // 1. Optional user-supplied personal Tomorrow.io API key (dedicated personal quota)
        if (cleanKey.isNotEmpty()) {
            val keyedTimelines = runCatching {
                val raw = httpRequest(
                    url = "https://api.tomorrow.io/v4/timelines",
                    headers = mapOf("apikey" to cleanKey, "accept" to "application/json"),
                    postBody = tomorrowTimelineBody(latitude, longitude),
                )
                parseTomorrowTimelinesResponse(raw, nowMs, advisory)
            }.onFailure(::failure).getOrNull()
            if (keyedTimelines != null) return keyedTimelines

            val keyedForecast = runCatching {
                val raw = httpGet(
                    url = buildTomorrowUrl(latitude, longitude),
                    headers = mapOf("apikey" to cleanKey, "accept" to "application/json"),
                )
                parseTomorrowResponse(raw, nowMs, advisory)
            }.onFailure(::failure).getOrNull()
            if (keyedForecast != null) return keyedForecast
        }

        // Keyless Tomorrow.io is documented for evaluation only, not a production fallback.
        // No authenticated access: use labelled numerical-model forecasts, never pretend radar.
        // 3. Secondary zero-key fallback if mobile carrier CGNAT IP hits HTTP 429: MET Norway (ECMWF)
        val metNorway = runCatching {
            val raw = httpGet(
                url = buildMetNorwayUrl(latitude, longitude),
                headers = mapOf("accept" to "application/json"),
            )
            parseMetNorwayResponse(raw, nowMs, advisory)
        }.getOrNull()
        if (metNorway != null) return metNorway.copy(tomorrowStatus = tomorrowStatus)

        // 4. Final fallback: calibrated Open-Meteo (with coarse drizzle noise suppression)
        val openMeteoRaw = httpGet(
            url = buildOpenMeteoUrl(latitude, longitude),
            headers = mapOf("accept" to "application/json"),
        )
        return parseOpenMeteoResponse(openMeteoRaw, nowMs, advisory).copy(tomorrowStatus = tomorrowStatus)
    }

    /** Best-effort separate model outlook, fetched after rain alert processing. Failure is not dry weather. */
    fun fetchExtendedOutlook(latitude: Double, longitude: Double, key: String?, snapshot: WeatherNowcastSnapshot): List<MinuteRainSample> = runCatching {
        when (snapshot.source) {
            WeatherSourceKind.TOMORROW_IO_1M, WeatherSourceKind.TOMORROW_FORECAST -> {
                val clean = key?.trim().orEmpty()
                if (clean.isEmpty()) emptyList() else parseTomorrowOutlook(httpRequest(
                    "https://api.tomorrow.io/v4/timelines", mapOf("apikey" to clean, "accept" to "application/json"),
                    tomorrowHourlyOutlookBody(latitude, longitude)), snapshot.fetchedAtMs)
            }
            WeatherSourceKind.MET_NORWAY_MODEL -> parseMetOutlook(httpGet(buildMetNorwayUrl(latitude, longitude), mapOf("accept" to "application/json")), snapshot.fetchedAtMs)
            WeatherSourceKind.OPEN_METEO_DEFAULT -> parseOpenMeteoOutlook(httpGet(buildOpenMeteoUrl(latitude, longitude, true), mapOf("accept" to "application/json")), snapshot.fetchedAtMs)
        }
    }.getOrDefault(emptyList())

    internal fun tomorrowTimelineBody(latitude: Double, longitude: Double): String {
        require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0)
        return JSONObject().put("location", String.format(Locale.US, "%.4f,%.4f", latitude, longitude))
            .put("fields", JSONArray(listOf("precipitationIntensity", "weatherCode", "windSpeed", "windGust", "temperature", "cloudCover")))
            .put("timesteps", JSONArray(listOf("1m", "1h"))).put("startTime", "now").put("endTime", "nowPlus2h")
            .put("units", "metric").toString()
    }

    internal fun tomorrowHourlyOutlookBody(latitude: Double, longitude: Double): String {
        require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0)
        return JSONObject().put("location", String.format(Locale.US, "%.4f,%.4f", latitude, longitude))
            .put("fields", JSONArray(listOf("precipitationIntensity", "windGust")))
            .put("timesteps", JSONArray(listOf("1h"))).put("startTime", "now").put("endTime", "nowPlus6h")
            .put("units", "metric").toString()
    }

    internal fun buildTomorrowTimelinesUrl(latitude: Double, longitude: Double): String {
        val loc = URLEncoder.encode(String.format(Locale.US, "%.4f,%.4f", latitude, longitude), "UTF-8")
        return "https://api.tomorrow.io/v4/timelines?location=$loc" +
            "&fields=precipitationIntensity,weatherCode,windSpeed,windGust,temperature,cloudCover" +
            "&timesteps=1m,1h&startTime=now&endTime=nowPlus2h&units=metric"
    }

    internal fun buildTomorrowUrl(latitude: Double, longitude: Double): String {
        val loc = URLEncoder.encode(String.format(Locale.US, "%.4f,%.4f", latitude, longitude), "UTF-8")
        return "https://api.tomorrow.io/v4/weather/forecast?location=$loc&units=metric"
    }

    internal fun buildMetNorwayUrl(latitude: Double, longitude: Double): String =
        String.format(
            Locale.US,
            "https://api.met.no/weatherapi/locationforecast/2.0/compact?lat=%.4f&lon=%.4f",
            latitude,
            longitude,
        )

    internal fun buildOpenMeteoUrl(latitude: Double, longitude: Double, extended: Boolean = false): String =
        String.format(
            Locale.US,
            "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                "&current=temperature_2m,precipitation,rain,showers,weather_code,cloud_cover,wind_speed_10m,wind_gusts_10m" +
                "&minutely_15=precipitation,rain,showers,weather_code,wind_gusts_10m" +
                "&forecast_minutely_15=12&wind_speed_unit=kmh&timezone=GMT&timeformat=unixtime" +
                (if (extended) "&hourly=precipitation,wind_gusts_10m&forecast_days=2" else ""),
            latitude,
            longitude,
        )

    /** Small local-day high/low fetch for the widget weather card (Open-Meteo daily block).
     * Presentation-only: never used to trigger or suppress an alert. */
    fun fetchDailyHighLow(latitude: Double, longitude: Double): DailyHighLow? = runCatching {
        require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0)
        val daily = JSONObject(httpGet(
            String.format(
                Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.4f&longitude=%.4f" +
                    "&daily=temperature_2m_max,temperature_2m_min,wind_gusts_10m_max,wind_gusts_10m_min" +
                    "&forecast_days=1&timezone=auto",
                latitude,
                longitude,
            ),
            mapOf("accept" to "application/json"),
        )).optJSONObject("daily") ?: return null
        fun value(key: String, range: ClosedFloatingPointRange<Double>): Double? =
            daily.optJSONArray(key)?.takeIf { it.length() > 0 }
                ?.optDouble(0, Double.NaN)?.takeIf { it.isFinite() && it in range }
        val high = value("temperature_2m_max", -90.0..60.0) ?: return null
        val low = value("temperature_2m_min", -90.0..60.0) ?: return null
        DailyHighLow(high, low, value("wind_gusts_10m_max", 0.0..400.0), value("wind_gusts_10m_min", 0.0..400.0))
    }.getOrNull()

    /**
     * Parses Tomorrow.io `/v4/timelines` response (`data.timelines[{ timestep: "1m"|"1h", intervals: [{ startTime, values }] }]`),
     * returned identically by both keyless default calls and `apikey`-authenticated calls.
     */
    fun parseTomorrowTimelinesResponse(
        jsonText: String,
        nowMs: Long = System.currentTimeMillis(),
        cyclone: OfficialCycloneAdvisory? = null,
    ): WeatherNowcastSnapshot {
        val root = JSONObject(jsonText)
        val dataObj = root.getJSONObject("data")
        val timelinesArr = dataObj.getJSONArray("timelines")

        var minutelyIntervals = JSONArray()
        var hourlyIntervals = JSONArray()
        for (i in 0 until timelinesArr.length()) {
            val tl = timelinesArr.optJSONObject(i) ?: continue
            when (tl.optString("timestep")) {
                "1m" -> minutelyIntervals = tl.optJSONArray("intervals") ?: JSONArray()
                "1h" -> hourlyIntervals = tl.optJSONArray("intervals") ?: JSONArray()
            }
        }

        val samples = mutableListOf<MinuteRainSample>()
        var firstTemp: Double? = null
        var firstCloud: Int? = null

        for (i in 0 until minutelyIntervals.length()) {
            val item = minutelyIntervals.optJSONObject(i) ?: continue
            val epochMs = parseTimestampMs(item.opt("startTime") ?: item.opt("time")) ?: continue
            val values = item.optJSONObject("values") ?: continue
            val rainValue = values.optDouble("precipitationIntensity", values.optDouble("rainIntensity", Double.NaN))
            if (!rainValue.isFinite() || rainValue !in 0.0..1000.0) continue
            val deltaMinutes = ((epochMs - nowMs) / 60_000.0).toInt()
            if (deltaMinutes < -2 || deltaMinutes > 125) continue
            if (firstTemp == null && !values.isNull("temperature")) {
                firstTemp = values.optDouble("temperature").takeIf { it.isFinite() }
            }
            if (firstCloud == null && !values.isNull("cloudCover")) {
                firstCloud = values.optInt("cloudCover")
            }
            val intensity = maxOf(
                values.optDouble("precipitationIntensity", 0.0),
                values.optDouble("rainIntensity", 0.0),
            )
            // Tomorrow.io `units=metric` reports windSpeed & windGust in m/s -> * 3.6 = km/h.
            val gustMs = maxOf(
                values.optDouble("windGust", 0.0),
                values.optDouble("windSpeed", 0.0),
            )
            samples += MinuteRainSample(
                minutesAhead = deltaMinutes.coerceAtLeast(0),
                precipMmPerHour = intensity,
                windGustKmh = gustMs * 3.6,
                weatherCode = values.optInt("weatherCode", 0),
            )
        }

        val minuteHorizon = contiguousMinuteHorizon(samples)
        val maxMinutelyLead = samples.maxOfOrNull { it.minutesAhead } ?: -1
        for (i in 0 until hourlyIntervals.length()) {
            val item = hourlyIntervals.optJSONObject(i) ?: continue
            val epochMs = parseTimestampMs(item.opt("startTime") ?: item.opt("time")) ?: continue
            val values = item.optJSONObject("values") ?: continue
            val rainValue = values.optDouble("precipitationIntensity", values.optDouble("rainIntensity", Double.NaN))
            if (!rainValue.isFinite() || rainValue !in 0.0..1000.0) continue
            if (firstTemp == null && !values.isNull("temperature")) {
                firstTemp = values.optDouble("temperature").takeIf { it.isFinite() }
            }
            if (firstCloud == null && !values.isNull("cloudCover")) {
                firstCloud = values.optInt("cloudCover")
            }
            val deltaMinutes = ((epochMs - nowMs) / 60_000.0).toInt()
            if (deltaMinutes < -59) continue
            if (deltaMinutes <= maxMinutelyLead || deltaMinutes > 125) continue
            val gustMs = maxOf(
                values.optDouble("windGust", 0.0),
                values.optDouble("windSpeed", 0.0),
            )
            samples += MinuteRainSample(
                minutesAhead = deltaMinutes.coerceAtLeast(0),
                precipMmPerHour = maxOf(
                    values.optDouble("precipitationIntensity", 0.0),
                    values.optDouble("rainIntensity", 0.0),
                ),
                windGustKmh = gustMs * 3.6,
                weatherCode = values.optInt("weatherCode", 0),
            )
        }

        if (samples.isEmpty()) throw IllegalStateException("Empty Tomorrow.io timelines")

        val sorted = samples.sortedBy { it.minutesAhead }
        require(sorted.first().minutesAhead <= 5) { "Missing current Tomorrow.io interval" }
        val nowSample = sorted.first()
        return WeatherNowcastSnapshot(
            fetchedAtMs = nowMs,
            source = if (minuteHorizon >= 1) WeatherSourceKind.TOMORROW_IO_1M else WeatherSourceKind.TOMORROW_FORECAST,
            minuteHorizonMinutes = minuteHorizon,
            tomorrowStatus = if (minuteHorizon >= 1) "MINUTE_READY" else "HOURLY_ONLY",
            temperatureC = firstTemp,
            cloudCoverPercent = firstCloud,
            currentPrecipMmPerHour = nowSample.precipMmPerHour,
            currentWindGustKmh = nowSample.windGustKmh,
            currentWeatherCode = nowSample.weatherCode,
            timeline = sorted,
            activeCyclone = cyclone,
        )
    }

    /** Parses Tomorrow.io `/v4/weather/forecast` (`timelines.minutely` + `timelines.hourly`). */
    fun parseTomorrowResponse(
        jsonText: String,
        nowMs: Long = System.currentTimeMillis(),
        cyclone: OfficialCycloneAdvisory? = null,
    ): WeatherNowcastSnapshot {
        val root = JSONObject(jsonText)
        if (root.has("data")) {
            return parseTomorrowTimelinesResponse(jsonText, nowMs, cyclone)
        }
        val timelines = root.getJSONObject("timelines")
        val minutely = timelines.optJSONArray("minutely") ?: JSONArray()
        val hourly = timelines.optJSONArray("hourly") ?: JSONArray()

        val samples = mutableListOf<MinuteRainSample>()
        var firstTemp: Double? = null
        var firstCloud: Int? = null

        for (i in 0 until minutely.length()) {
            val item = minutely.optJSONObject(i) ?: continue
            val epochMs = parseTimestampMs(item.opt("time")) ?: continue
            val values = item.optJSONObject("values") ?: continue
            val rainValue = values.optDouble("precipitationIntensity", values.optDouble("rainIntensity", Double.NaN))
            if (!rainValue.isFinite() || rainValue !in 0.0..1000.0) continue
            val deltaMinutes = ((epochMs - nowMs) / 60_000.0).toInt()
            if (deltaMinutes < -2 || deltaMinutes > 120) continue
            if (firstTemp == null && !values.isNull("temperature")) {
                firstTemp = values.optDouble("temperature").takeIf { it.isFinite() }
            }
            if (firstCloud == null && !values.isNull("cloudCover")) {
                firstCloud = values.optInt("cloudCover")
            }
            val intensity = maxOf(
                values.optDouble("precipitationIntensity", 0.0),
                values.optDouble("rainIntensity", 0.0),
            )
            // Tomorrow.io metric windGust is in m/s -> multiply by 3.6 to get km/h!
            val gustKmh = values.optDouble("windGust", 0.0) * 3.6
            samples += MinuteRainSample(
                minutesAhead = deltaMinutes.coerceAtLeast(0),
                precipMmPerHour = intensity,
                windGustKmh = gustKmh,
                weatherCode = values.optInt("weatherCode", 0),
            )
        }

        // Hourly-only responses are model forecasts, not a one-minute feed. Never promote
        // the first future rainy point into a fictitious current observation.
        val minuteHorizon = contiguousMinuteHorizon(samples)
        val minuteLead=samples.maxOfOrNull {it.minutesAhead} ?: -1
        for (i in 0 until hourly.length()) {
            val item = hourly.optJSONObject(i) ?: continue
            val epochMs = parseTimestampMs(item.opt("time")) ?: continue
            val deltaMinutes = ((epochMs - nowMs) / 60_000.0).toInt()
            if (deltaMinutes !in -59..120 || (minuteLead>=0 && deltaMinutes<=minuteLead)) continue
            val values = item.optJSONObject("values") ?: continue
            val rainValue = values.optDouble("precipitationIntensity", values.optDouble("rainIntensity", Double.NaN))
            if (!rainValue.isFinite() || rainValue !in 0.0..1000.0) continue
            samples += MinuteRainSample(
                minutesAhead = deltaMinutes.coerceAtLeast(0),
                precipMmPerHour = maxOf(
                    values.optDouble("precipitationIntensity", 0.0),
                    values.optDouble("rainIntensity", 0.0),
                ),
                windGustKmh = values.optDouble("windGust", 0.0) * 3.6,
                weatherCode = values.optInt("weatherCode", 0),
            )
        }

        val sorted = samples.sortedBy { it.minutesAhead }
        require(sorted.isNotEmpty() && sorted.first().minutesAhead<=5) { "Empty or missing-current Tomorrow.io forecast" }
        val nowSample = sorted.firstOrNull()
        return WeatherNowcastSnapshot(
            fetchedAtMs = nowMs,
            source = if (minuteHorizon >= 1) WeatherSourceKind.TOMORROW_IO_1M else WeatherSourceKind.TOMORROW_FORECAST,
            minuteHorizonMinutes = minuteHorizon,
            tomorrowStatus = if (minuteHorizon >= 1) "MINUTE_READY" else "HOURLY_ONLY",
            temperatureC = firstTemp,
            cloudCoverPercent = firstCloud,
            currentPrecipMmPerHour = nowSample?.precipMmPerHour ?: 0.0,
            currentWindGustKmh = nowSample?.windGustKmh ?: 0.0,
            currentWeatherCode = nowSample?.weatherCode ?: 0,
            timeline = sorted,
            activeCyclone = cyclone,
        )
    }

    /** Parses MET Norway `Locationforecast 2.0 compact` (`ECMWF` global model, wind in m/s, precip in mm/h). */
    fun parseMetNorwayResponse(
        jsonText: String,
        nowMs: Long = System.currentTimeMillis(),
        cyclone: OfficialCycloneAdvisory? = null,
    ): WeatherNowcastSnapshot {
        val root = JSONObject(jsonText)
        val series = root.getJSONObject("properties").getJSONArray("timeseries")
        val issued=parseTimestampMs(root.getJSONObject("properties").optJSONObject("meta")?.opt("updated_at"))
        require(issued!=null && nowMs-issued in -300_000L..43_200_000L) { "Stale or undated MET Norway model issue" }
        val samples = mutableListOf<MinuteRainSample>()
        var firstTemp: Double? = null
        var firstCloud: Int? = null

        for (i in 0 until series.length()) {
            val entry = series.optJSONObject(i) ?: continue
            val epochMs = parseTimestampMs(entry.opt("time")) ?: continue
            val deltaMinutes = ((epochMs - nowMs) / 60_000.0).toInt()
            if (deltaMinutes < -59 || deltaMinutes > 125) continue
            val data = entry.optJSONObject("data") ?: continue
            val details = data.optJSONObject("instant")?.optJSONObject("details")
            if (firstTemp == null && details != null && !details.isNull("air_temperature")) {
                firstTemp = details.optDouble("air_temperature").takeIf { it.isFinite() }
            }
            if (firstCloud == null && details != null && !details.isNull("cloud_area_fraction")) {
                firstCloud = details.optInt("cloud_area_fraction")
            }
            val windMs = maxOf(
                details?.optDouble("wind_speed_of_gust", 0.0) ?: 0.0,
                details?.optDouble("wind_speed", 0.0) ?: 0.0,
            )
            val next1h = data.optJSONObject("next_1_hours")?.optJSONObject("details")
            val precipMmHr = next1h?.optDouble("precipitation_amount", Double.NaN) ?: Double.NaN
            if(!precipMmHr.isFinite() || precipMmHr !in 0.0..1000.0) continue
            // Suppress trace coarse drizzle (< 0.5 mm/h) so light humid cloud cover never false-alarms.
            val calibratedPrecip = if (precipMmHr < 0.50) 0.0 else precipMmHr
            samples += MinuteRainSample(
                minutesAhead = deltaMinutes.coerceAtLeast(0),
                precipMmPerHour = calibratedPrecip,
                windGustKmh = windMs * 3.6,
                weatherCode = 0,
            )
        }

        if (samples.isEmpty()) throw IllegalStateException("Empty MET Norway timeseries")
        val sorted = samples.sortedBy { it.minutesAhead }
        val nowSample = sorted.first()
        return WeatherNowcastSnapshot(
            fetchedAtMs = nowMs,
            source = WeatherSourceKind.MET_NORWAY_MODEL,
            temperatureC = firstTemp,
            cloudCoverPercent = firstCloud,
            currentPrecipMmPerHour = nowSample.precipMmPerHour,
            currentWindGustKmh = nowSample.windGustKmh,
            currentWeatherCode = 0,
            timeline = sorted,
            activeCyclone = cyclone,
        )
    }

    /**
     * Parses Open-Meteo `current` + `minutely_15`, suppressing coarse NWP trace drizzle
     * (`< 0.35 mm` per 15-min bucket when probability `< 65%`) so humid Tamil Nadu cloud cover
     * never triggers a false "Rain starting now" banner.
     */
    fun parseOpenMeteoResponse(
        jsonText: String,
        nowMs: Long = System.currentTimeMillis(),
        cyclone: OfficialCycloneAdvisory? = null,
    ): WeatherNowcastSnapshot {
        val root = JSONObject(jsonText)
        val current = root.optJSONObject("current")
        val tempC = current?.takeIf { !it.isNull("temperature_2m") }?.optDouble("temperature_2m")
        val cloudPct = current?.takeIf { !it.isNull("cloud_cover") }?.optInt("cloud_cover")
        val currentAt=parseTimestampMs(current?.opt("time"))
        require(currentAt!=null && nowMs-currentAt in -15L*60_000..30L*60_000) { "Stale or undated Open-Meteo current data" }
        val currentRain=current?.optDouble("precipitation",Double.NaN) ?: Double.NaN
        require(currentRain.isFinite() && currentRain in 0.0..1000.0) { "Missing precipitation measurement" }
        val currentPrecip15 = maxOf(
            current?.optDouble("precipitation", 0.0) ?: 0.0,
            (current?.optDouble("rain", 0.0) ?: 0.0) + (current?.optDouble("showers", 0.0) ?: 0.0),
        )
        val currentRate = if (currentPrecip15 < 0.35) 0.0 else currentPrecip15 * 4.0
        val currentGust = current?.optDouble("wind_gusts_10m", 0.0) ?: 0.0
        val currentCode = current?.optInt("weather_code", 0) ?: 0

        val m15 = root.optJSONObject("minutely_15")
        val times = m15?.optJSONArray("time") ?: JSONArray()
        val precips = m15?.optJSONArray("precipitation") ?: JSONArray()
        val rains = m15?.optJSONArray("rain") ?: JSONArray()
        val showers = m15?.optJSONArray("showers") ?: JSONArray()
        val probs = m15?.optJSONArray("precipitation_probability")
        val gusts = m15?.optJSONArray("wind_gusts_10m") ?: JSONArray()
        val codes = m15?.optJSONArray("weather_code") ?: JSONArray()

        val samples = mutableListOf<MinuteRainSample>()
        for (i in 0 until times.length()) {
            val epochMs = parseTimestampMs(times.opt(i)) ?: continue
            val deltaMinutes = ((epochMs - nowMs) / 60_000.0).toInt()
            if (deltaMinutes < -14 || deltaMinutes > 135) continue
            val supplied=precips.optDouble(i,Double.NaN)
            if(!supplied.isFinite() || supplied !in 0.0..1000.0) continue
            val mm15 = maxOf(
                precips.optDouble(i, 0.0),
                rains.optDouble(i, 0.0) + showers.optDouble(i, 0.0),
            )
            val prob = probs?.optInt(i, 0) ?: 0
            val effectiveRate = if (mm15 < 0.35 && prob < 65) 0.0 else mm15 * 4.0
            samples += MinuteRainSample(
                minutesAhead = deltaMinutes.coerceAtLeast(0),
                precipMmPerHour = effectiveRate,
                windGustKmh = gusts.optDouble(i, 0.0),
                weatherCode = if (effectiveRate == 0.0) 2 else codes.optInt(i, 0),
            )
        }

        require(samples.isNotEmpty()) { "Missing Open-Meteo forecast" }
        return WeatherNowcastSnapshot(
            fetchedAtMs = nowMs,
            source = WeatherSourceKind.OPEN_METEO_DEFAULT,
            temperatureC = tempC?.takeIf { it.isFinite() },
            cloudCoverPercent = cloudPct,
            currentPrecipMmPerHour = currentRate,
            currentWindGustKmh = currentGust,
            currentWeatherCode = if (currentRate == 0.0) 2 else currentCode,
            timeline = samples.sortedBy { it.minutesAhead },
            activeCyclone = cyclone,
        )
    }

    /** Forecast samples only. Hourly amounts are 1-hour totals, equivalent to an average mm/h
     * over that hour, not an instant or a minute-precision start time. Never used for alerts. */
    internal fun parseTomorrowOutlook(raw: String, now: Long): List<MinuteRainSample> {
        val root = JSONObject(raw)
        val items = if (root.has("data")) {
            val all = root.getJSONObject("data").getJSONArray("timelines")
            (0 until all.length()).asSequence().mapNotNull { all.optJSONObject(it) }
                .firstOrNull { it.optString("timestep") == "1h" }?.optJSONArray("intervals") ?: JSONArray()
        } else root.optJSONObject("timelines")?.optJSONArray("hourly") ?: JSONArray()
        return (0 until items.length()).mapNotNull { i ->
            val item = items.optJSONObject(i) ?: return@mapNotNull null
            val ms = parseTimestampMs(item.opt("startTime") ?: item.opt("time")) ?: return@mapNotNull null
            val minute = ((ms-now)/60_000.0).toInt()
            val v = item.optJSONObject("values") ?: return@mapNotNull null
            val rate = v.optDouble("precipitationIntensity", v.optDouble("rainIntensity", Double.NaN))
            if (ms < now || minute !in 0..360 || !rate.isFinite() || rate !in 0.0..1000.0) return@mapNotNull null
            MinuteRainSample(minute, rate, v.optDouble("windGust",0.0).takeIf { it.isFinite() && it in 0.0..140.0 }?.times(3.6) ?: 0.0)
        }.sortedBy { it.minutesAhead }.distinctBy { it.minutesAhead }
    }

    internal fun parseMetOutlook(raw: String, now: Long): List<MinuteRainSample> {
        val properties = JSONObject(raw).getJSONObject("properties")
        val issued = parseTimestampMs(properties.optJSONObject("meta")?.opt("updated_at"))
        require(issued != null && now-issued in -300_000L..43_200_000L) { "Stale or undated MET outlook" }
        val items = properties.getJSONArray("timeseries")
        return (0 until items.length()).mapNotNull { i ->
            val item = items.optJSONObject(i) ?: return@mapNotNull null
            val ms = parseTimestampMs(item.opt("time")) ?: return@mapNotNull null
            val minute = ((ms-now)/60_000.0).toInt()
            val data = item.optJSONObject("data") ?: return@mapNotNull null
            val rate = data.optJSONObject("next_1_hours")?.optJSONObject("details")?.optDouble("precipitation_amount",Double.NaN) ?: Double.NaN
            if (ms < now || minute !in 0..360 || !rate.isFinite() || rate !in 0.0..1000.0) return@mapNotNull null
            val gust = data.optJSONObject("instant")?.optJSONObject("details")?.optDouble("wind_speed_of_gust",0.0) ?: 0.0
            MinuteRainSample(minute,rate,gust.takeIf { it.isFinite() && it in 0.0..140.0 }?.times(3.6) ?: 0.0)
        }.sortedBy { it.minutesAhead }.distinctBy { it.minutesAhead }
    }

    internal fun parseOpenMeteoOutlook(raw: String, now: Long): List<MinuteRainSample> {
        val root = JSONObject(raw)
        val currentAt = parseTimestampMs(root.optJSONObject("current")?.opt("time"))
        require(currentAt != null && now-currentAt in -15L*60_000..30L*60_000) { "Stale or undated Open-Meteo outlook" }
        val hourly = root.optJSONObject("hourly") ?: return emptyList()
        val times = hourly.optJSONArray("time") ?: return emptyList()
        val rain = hourly.optJSONArray("precipitation") ?: return emptyList()
        val gust = hourly.optJSONArray("wind_gusts_10m")
        return (0 until times.length()).mapNotNull { i ->
            val ms = parseTimestampMs(times.opt(i)) ?: return@mapNotNull null
            val minute = ((ms-now)/60_000.0).toInt()
            val rate = rain.optDouble(i,Double.NaN)
            if (ms < now || minute !in 0..360 || !rate.isFinite() || rate !in 0.0..1000.0) return@mapNotNull null
            MinuteRainSample(minute,rate,gust?.optDouble(i,0.0)?.takeIf { it.isFinite() && it in 0.0..500.0 } ?: 0.0)
        }.sortedBy { it.minutesAhead }.distinctBy { it.minutesAhead }
    }

    /** Parses GDACS GeoJSON Tropical Cyclone list (`eventtype = TC`, Orange/Red alert near coordinates). */
    fun parseGdacsCycloneAdvisory(
        jsonText: String,
        latitude: Double,
        longitude: Double,
        nowMs: Long? = null,
    ): OfficialCycloneAdvisory? {
        val root = JSONObject(jsonText)
        val features = root.optJSONArray("features") ?: return null
        var closest: OfficialCycloneAdvisory? = null
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val props = feature.optJSONObject("properties") ?: continue
            if (props.optString("eventtype") != "TC") continue
            if (nowMs != null) {
                val updated = parseTimestampMs(props.optString("datemodified")) ?: continue
                if (nowMs - updated !in 0..18L*60*60_000 || props.optString("iscurrent") != "true") continue
                val ended=parseTimestampMs(props.optString("todate")) ?: continue
                if(nowMs-ended>18L*60*60_000) continue
            }
            if (feature.optJSONObject("geometry")?.optString("type") != "Point") continue
            val level = props.optString("alertlevel")
            if (level != "Red" && level != "Orange") continue
            val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val stormLon = coords.optDouble(0, Double.NaN)
            val stormLat = coords.optDouble(1, Double.NaN)
            if (!stormLat.isFinite() || !stormLon.isFinite()) continue
            val distKm = haversineKm(latitude, longitude, stormLat, stormLon)
            if (distKm <= CYCLONE_ALERT_RADIUS_KM && (closest == null || distKm < closest.distanceKm)) {
                val name = props.optString("name").ifBlank { props.optString("eventname", "Cyclone") }
                closest = OfficialCycloneAdvisory(
                    eventName = name,
                    alertLevel = level,
                    distanceKm = distKm,
                    maxWindKmh = props.optJSONObject("severitydata")?.optDouble("severity", 0.0) ?: 0.0,
                )
            }
        }
        return closest
    }

    private fun checkNearbyCyclone(latitude: Double, longitude: Double, nowMs: Long): OfficialCycloneAdvisory? {
        val fresh = cachedCycloneJson?.takeIf { nowMs - cachedCycloneCheckAtMs < 60 * 60_000L }
            ?: httpGet(
                url = "https://www.gdacs.org/gdacsapi/api/events/geteventlist/MAP?eventtype=TC",
                headers = mapOf("accept" to "application/json"),
            ).also {
                cachedCycloneJson = it
                cachedCycloneCheckAtMs = nowMs
            }
        return parseGdacsCycloneAdvisory(fresh, latitude, longitude, nowMs)
    }

    private fun parseTimestampMs(raw: Any?): Long? = when (raw) {
        is Number -> raw.toLong() * 1_000L
        is String -> {
            val trimmed = raw.trim()
            trimmed.toLongOrNull()?.let { return it * 1_000L }
            runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
                ?: runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
                ?: runCatching { LocalDateTime.parse(trimmed).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
        }
        else -> null
    }

    internal fun contiguousMinuteHorizon(samples: List<MinuteRainSample>): Int {
        val minutes = samples.map { it.minutesAhead }.distinct().sorted()
        if (minutes.size < 2 || minutes.first() !in 0..2) return -1
        var end = minutes.first()
        for (minute in minutes.drop(1)) {
            if (minute - end > 2) break
            end = minute
        }
        return if (end > minutes.first()) end else -1
    }

    internal fun httpGet(url: String, headers: Map<String, String> = emptyMap()): String = httpRequest(url, headers)

    private fun httpRequest(url: String, headers: Map<String, String>, postBody: String? = null): String {
        val target = URL(url)
        require(target.protocol == "https" && target.userInfo == null && target.port in setOf(-1,443) &&
            target.host in setOf("api.tomorrow.io", "api.met.no", "api.open-meteo.com", "www.gdacs.org"))
        require("apikey" !in headers || target.host == "api.tomorrow.io")
        val conn = (target.openConnection() as HttpURLConnection).apply {
            requestMethod = if (postBody == null) "GET" else "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty(
                "User-Agent",
                "RP-LiveGuard-Weather/1.1 (+https://github.com/universalrp2003/RP-Android-Apps)",
            )
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            if (postBody != null) {
                val body = postBody.toByteArray(Charsets.UTF_8)
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setFixedLengthStreamingMode(body.size)
                conn.outputStream.use { it.write(body) }
            }
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val bytes = conn.inputStream.use { it.readBytesBounded(2_000_000) }
            bytes.toString(Charsets.UTF_8)
        } finally {
            conn.disconnect()
        }
    }

    private fun java.io.InputStream.readBytesBounded(limit: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream(); val block = ByteArray(8192)
        while (true) { val count = read(block); if (count < 0) break
            require(out.size() + count <= limit) { "Weather response too large" }; out.write(block,0,count) }
        return out.toByteArray()
    }

    internal fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val dLat = rLat2 - rLat1
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).let { it * it } + cos(rLat1) * cos(rLat2) * sin(dLon / 2).let { it * it }
        return 2.0 * 6_371.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
    }
}
