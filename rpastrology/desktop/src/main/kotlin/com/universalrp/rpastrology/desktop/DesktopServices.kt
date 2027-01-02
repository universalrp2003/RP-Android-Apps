package com.universalrp.rpastrology.desktop

import com.universalrp.rpastrology.engine.AstroMath
import com.universalrp.rpastrology.engine.AstrologySettings
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.ProfileJson
import com.universalrp.rpastrology.engine.ProfileStore
import com.universalrp.rpastrology.engine.RpContext
import com.universalrp.rpastrology.engine.SkyLiveProvider
import com.universalrp.rpastrology.engine.SolarLiveProvider
import com.universalrp.rpastrology.engine.SolarSystemEngine
import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.MuhurthamEngine
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.Nakshatra
import com.universalrp.rpastrology.kp.PanchangamEngine
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.PoruthamEngine
import com.universalrp.rpastrology.kp.TodayForecast
import com.universalrp.rpastrology.kp.TodayForecastEngine
import com.universalrp.rpastrology.kp.Vimshottari
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The two platform-specific locations are part of the desktop contract. */
object DesktopPaths {
    fun configDirectory(osName: String = System.getProperty("os.name").orEmpty()): File {
        val windows = osName.lowercase(Locale.ROOT).contains("win")
        return if (windows) {
            val appData = System.getenv("APPDATA")
                ?: System.getProperty("user.home") + File.separator + "AppData" + File.separator + "Roaming"
            File(appData, "RP Astrology")
        } else {
            val xdg = System.getenv("XDG_CONFIG_HOME")
            if (!xdg.isNullOrBlank()) File(xdg, "rp-astrology")
            else File(System.getProperty("user.home"), ".config/rp-astrology")
        }
    }

    fun chartsFile(osName: String = System.getProperty("os.name").orEmpty()): File =
        File(configDirectory(osName), "charts.json")
}

/** Android-compatible profile JSON, with no desktop-only fields added. */
class DesktopChartStore(private val file: File = DesktopPaths.chartsFile()) {
    fun load(): List<com.universalrp.rpastrology.engine.ChartProfile> = runCatching {
        if (!file.isFile) emptyList() else ProfileJson.decode(file.readText(Charsets.UTF_8))
    }.getOrDefault(emptyList())

    fun save(profiles: List<com.universalrp.rpastrology.engine.ChartProfile>) {
        file.parentFile?.mkdirs()
        val temporary = File(file.parentFile, file.name + ".tmp")
        temporary.writeText(ProfileJson.encode(profiles), Charsets.UTF_8)
        if (file.exists() && !file.delete()) {
            temporary.delete()
            throw java.io.IOException("Could not replace ${file.absolutePath}")
        }
        if (!temporary.renameTo(file)) {
            temporary.copyTo(file, overwrite = true)
            temporary.delete()
        }
    }

    fun add(profile: com.universalrp.rpastrology.engine.ChartProfile) {
        val profiles = load().filterNot { it.id == profile.id }.toMutableList()
        profiles += profile
        save(profiles)
    }
}

data class DesktopPorutham(
    val male: ChartResult,
    val female: ChartResult,
    val ten: PoruthamEngine.Report,
    val stellar: PoruthamEngine.StellarReport,
    val kp: PoruthamEngine.KpReport,
    val overall: PoruthamEngine.OverallSummary
)

data class DesktopHora(
    val start: Instant,
    val end: Instant,
    val lord: Graha
)

data class DesktopDailyPanchangam(
    val date: LocalDate,
    val place: Place,
    val chart: ChartResult,
    val sunrise: Instant,
    val sunset: Instant,
    val nextSunrise: Instant?,
    val tithi: PanchangamEngine.Tithi,
    val yogaIndex: Int,
    val karanaIndex: Int,
    val kalams: Map<PanchangamEngine.KalamKind, Pair<Instant, Instant>>,
    val abhijit: Pair<Instant, Instant>,
    val gowri: MuhurthamEngine.GowriSlot,
    val horas: List<DesktopHora>
)

/** Native-backed calculations live here; the composables only render data. */
object DesktopAstrology {
    fun chart(context: RpContext, input: BirthInput): ChartResult =
        ChartEngine.calculate(context, input, AstrologySettings.DEFAULT)

    fun porutham(context: RpContext, maleInput: BirthInput, femaleInput: BirthInput): DesktopPorutham {
        val male = chart(context, maleInput)
        val female = chart(context, femaleInput)
        val ten = PoruthamEngine.match(
            male.moon.starIndex, male.moon.signIndex,
            female.moon.starIndex, female.moon.signIndex
        )
        val stellar = PoruthamEngine.stellar(male, female)
        val kp = PoruthamEngine.kpReport(male, female, AstrologySettings.DEFAULT)
        return DesktopPorutham(
            male, female, ten, stellar, kp,
            PoruthamEngine.overallSummary(ten, stellar, kp)
        )
    }

    private fun instantJd(instant: Instant): Double =
        2440587.5 + instant.epochSecond.toDouble() / 86400.0

    /** Build all daily elements from one sunrise chart and sun times. */
    fun dailyFromChart(
        date: LocalDate,
        place: Place,
        chart: ChartResult,
        sunrise: Instant,
        sunset: Instant,
        nextSunrise: Instant?
    ): DesktopDailyPanchangam {
        val zone = chart.input.zoneId
        val sun = chart.planet(Graha.SUN).siderealLon
        val moon = chart.moon.siderealLon
        val tithi = PanchangamEngine.tithi(sun, moon)
        val weekday = sunrise.atZone(zone).dayOfWeek
        val nightEnd = nextSunrise ?: sunset.plusSeconds(12L * 3600L)
        val kalams = PanchangamEngine.KalamKind.entries.associateWith {
            PanchangamEngine.kalamWindow(it, weekday, sunrise, sunset)
        }
        val hours = mutableListOf<DesktopHora>()
        fun addHours(from: Instant, to: Instant) {
            val span = (to.toEpochMilli() - from.toEpochMilli()).coerceAtLeast(1L)
            for (index in 0 until 12) {
                val start = Instant.ofEpochMilli(from.toEpochMilli() + Math.round(index * span / 12.0))
                val end = Instant.ofEpochMilli(from.toEpochMilli() + Math.round((index + 1) * span / 12.0))
                val middle = Instant.ofEpochMilli((start.toEpochMilli() + end.toEpochMilli()) / 2)
                hours += DesktopHora(
                    start, end,
                    PanchangamEngine.horaLordAt(sunrise, sunset, nightEnd, middle, weekday)
                )
            }
        }
        addHours(sunrise, sunset)
        addHours(sunset, nightEnd)
        return DesktopDailyPanchangam(
            date = date,
            place = place,
            chart = chart,
            sunrise = sunrise,
            sunset = sunset,
            nextSunrise = nextSunrise,
            tithi = tithi,
            yogaIndex = PanchangamEngine.yogaIndex(sun, moon),
            karanaIndex = PanchangamEngine.karanaIndex(sun, moon),
            kalams = kalams,
            abhijit = MuhurthamEngine.abhijitWindow(
                MuhurthamEngine.DayContext(
                    date, sunrise, sunset, nextSunrise, weekday, tithi.index,
                    PanchangamEngine.yogaIndex(sun, moon), chart.moon.starIndex,
                    chart.moon.signIndex, MuhurthamEngine.gowriSlot(weekday, tithi.index)
                )
            ),
            gowri = MuhurthamEngine.gowriSlot(weekday, tithi.index),
            horas = hours
        )
    }

    fun daily(context: RpContext, date: LocalDate, place: Place): DesktopDailyPanchangam {
        val zone = runCatching { ZoneId.of(place.zoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata"))
        val times = PanchangamEngine.sunTimesForDay(date, zone, place.lat, place.lon)
        val sunrise = times.sunrise
            ?: throw IllegalStateException("Sunrise is unavailable for this date and place")
        val sunset = times.sunset
            ?: throw IllegalStateException("Sunset is unavailable for this date and place")
        val input = BirthInput(
            name = "",
            localDateTime = LocalDateTime.ofInstant(sunrise, zone),
            zoneId = zone,
            latitudeDeg = place.lat,
            longitudeDeg = place.lon
        )
        return dailyFromChart(date, place, chart(context, input), sunrise, sunset, times.nextSunrise)
    }

    fun forecast(context: RpContext, chart: ChartResult, date: LocalDate = LocalDate.now(chart.input.zoneId)): TodayForecast {
        val zone = chart.input.zoneId
        val noon = date.atTime(12, 0).atZone(zone).toInstant()
        val snapshot = SkyLiveProvider.snapshot(
            context, instantJd(noon), chart.input.latitudeDeg, chart.input.longitudeDeg
        )
        val transit = snapshot.planets.associate { it.graha to it.siderealLonDeg }
        return TodayForecastEngine.compute(
            chart = chart,
            settings = AstrologySettings.DEFAULT,
            today = date,
            siderealLonAt = { graha, _ -> transit[graha] }
        )
    }

    fun sky(context: RpContext, instant: Instant, place: Place): SkyProjectionEngine.SkySnapshot =
        SkyLiveProvider.snapshot(
            context, instantJd(instant), place.lat, place.lon
        )

    fun solar(context: RpContext, instant: Instant): SolarSystemEngine.SolarFrame {
        val ayanamsa = com.universalrp.rpastrology.engine.Ayanamsa.degFor(
            com.universalrp.rpastrology.engine.AyanamsaMode.KP_NEW, instantJd(instant)
        )
        return SolarLiveProvider.snapshot(context, instantJd(instant), ayanamsa)
    }

    fun dashaChain(chart: ChartResult, at: Instant = Instant.now(), levels: Int = 3) =
        Vimshottari.runningChain(
            chart.input.localDateTime.atZone(chart.input.zoneId).toInstant(),
            chart.moon.siderealLon, at, levels = levels, yearDays = AstrologySettings.DEFAULT.yearDays
        )

    fun formatSkyChip(instant: Instant, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("dd/MM/yyyy hh:mm a", Locale.ENGLISH)
            .format(instant.atZone(zone))
}

enum class KeyboardCameraAction { ROTATE_LEFT, ROTATE_RIGHT, ROTATE_UP, ROTATE_DOWN, ZOOM_IN, ZOOM_OUT, RESET }

/** Pure desktop camera model.  All gesture entry points eventually call this. */
data class DesktopCamera(
    var solarYaw: Double = 0.0,
    var solarTilt: Double = 52.0,
    var solarZoom: Float = 1f,
    var solarPanX: Float = 0f,
    var solarPanY: Float = 0f,
    var skyYaw: Double = 0.0,
    var skyPitch: Double = -0.05,
    var skyZoom: Float = 1f,
    var skyPanX: Float = 0f,
    var skyPanY: Float = 0f
) {
    enum class View { SKY, SOLAR }

    /** Keyboard alternatives to pointer gestures, shared by both sky views. */
    fun keyboardAction(view: View, action: KeyboardCameraAction) {
        when (action) {
            KeyboardCameraAction.ROTATE_LEFT -> rotate(view, -4f, 0f)
            KeyboardCameraAction.ROTATE_RIGHT -> rotate(view, 4f, 0f)
            KeyboardCameraAction.ROTATE_UP -> rotate(view, 0f, -4f)
            KeyboardCameraAction.ROTATE_DOWN -> rotate(view, 0f, 4f)
            KeyboardCameraAction.ZOOM_IN -> zoom(view, true)
            KeyboardCameraAction.ZOOM_OUT -> zoom(view, false)
            KeyboardCameraAction.RESET -> reset(view)
        }
    }

    fun zoom(view: View, zoomIn: Boolean) {
        if (view == View.SOLAR) {
            solarZoom = SolarSystemEngine.pinchZoom(solarZoom, if (zoomIn) 1.12f else 1f / 1.12f, true)
        } else {
            skyZoom = (skyZoom * if (zoomIn) 1.12f else 1f / 1.12f).coerceIn(0.5f, 10f)
        }
    }

    fun reset(view: View) {
        if (view == View.SOLAR) {
            solarYaw = 0.0; solarTilt = 52.0; solarZoom = 1f; solarPanX = 0f; solarPanY = 0f
        } else {
            skyYaw = 0.0; skyPitch = -0.05; skyZoom = 1f; skyPanX = 0f; skyPanY = 0f
        }
    }

    fun rotate(view: View, dx: Float, dy: Float) {
        if (view == View.SOLAR) {
            solarYaw += dx.toDouble() * 0.35
            solarTilt = (solarTilt + dy.toDouble() * 0.25).coerceIn(0.0, 68.0)
        } else {
            skyYaw += dx.toDouble() * 0.35
            skyPitch = (skyPitch + dy.toDouble() * 0.25).coerceIn(-85.0, 85.0)
        }
    }

    fun pan(view: View, dx: Float, dy: Float, width: Float, height: Float) {
        val w = width.coerceAtLeast(1f)
        val h = height.coerceAtLeast(1f)
        if (view == View.SOLAR) {
            solarPanX += dx / w
            solarPanY -= dy / h
        } else {
            skyPanX += dx / w
            skyPanY -= dy / h
        }
    }

    /** Cursor-anchored zoom; normalized pan coordinates keep this resolution independent. */
    fun zoomAt(
        view: View,
        cursorX: Float,
        cursorY: Float,
        width: Float,
        height: Float,
        wheelDelta: Float
    ): Float {
        val old: Float
        val new: Float
        if (view == View.SOLAR) {
            old = solarZoom
            new = SolarSystemEngine.pinchZoom(old, if (wheelDelta > 0) 1.12f else 1f / 1.12f, false)
            val ratio = new / old.coerceAtLeast(0.01f)
            val relX = (cursorX - width / 2f) / width.coerceAtLeast(1f)
            val relY = (cursorY - height / 2f) / height.coerceAtLeast(1f)
            val anchored = SolarSystemEngine.anchoredPan(solarPanX, solarPanY, relX, relY, 0f, 0f, ratio)
            solarPanX = anchored.first
            solarPanY = anchored.second
            solarZoom = new
        } else {
            old = skyZoom
            new = (old * if (wheelDelta > 0) 1.12f else 1f / 1.12f).coerceIn(1f, 10f)
            val ratio = new / old.coerceAtLeast(0.01f)
            val relX = (cursorX - width / 2f) / width.coerceAtLeast(1f)
            val relY = (cursorY - height / 2f) / height.coerceAtLeast(1f)
            val anchored = SolarSystemEngine.anchoredPan(skyPanX, skyPanY, relX, relY, 0f, 0f, ratio)
            skyPanX = anchored.first
            skyPanY = anchored.second
            val rotation = SkyProjectionEngine.anchoredSkyRotation(relX, relY, ratio)
            // anchoredSkyRotation returns radians; the desktop camera model
            // stores degrees so its clamps and drag semantics stay consistent.
            skyYaw += Math.toDegrees(rotation.first.toDouble())
            skyPitch = (skyPitch + Math.toDegrees(rotation.second.toDouble())).coerceIn(-85.0, 85.0)
            skyZoom = new
        }
        return new
    }

    /** Shared dome basis with the desktop camera's degree-based angles. */
    fun skyBasis(): Triple<SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3, SkyProjectionEngine.Vec3> =
        SkyProjectionEngine.yawPitchBasis(Math.toRadians(skyYaw), Math.toRadians(skyPitch))

    fun reset(view: View) {
        if (view == View.SOLAR) {
            solarYaw = 0.0; solarTilt = 52.0; solarZoom = 1f; solarPanX = 0f; solarPanY = 0f
        } else {
            skyYaw = 0.0; skyPitch = -0.05; skyZoom = 1f; skyPanX = 0f; skyPanY = 0f
        }
    }

    companion object {
        val PLAYBACK_SPEEDS_DAYS_PER_SECOND = listOf(1.0, 2.0, 5.0, 10.0, 30.0, 90.0)

        fun playbackInstant(start: Instant, speedDaysPerSecond: Double, elapsedSeconds: Double): Instant =
            start.plusSeconds(Math.round(elapsedSeconds.coerceAtLeast(0.0) * speedDaysPerSecond * 86400.0))
    }
}
