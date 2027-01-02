package com.universalrp.rpastrology.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.engine.SolarSystemEngine
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.MuhurthamEngine
import com.universalrp.rpastrology.kp.TodayForecast
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class DesktopDestination {
    HOROSCOPE, PORUTHAM, PANCHANGAM, SKY, SOLAR, SAVED
}

/**
 * Small desktop-only state holder.  It deliberately does not inherit an
 * Android ViewModel: the same object is useful in a window and in headless
 * Compose screenshot tests.
 */
class DesktopController(
    val runtime: DesktopRuntime,
    initialPrimary: BirthInput,
    initialSecondary: BirthInput,
    initialPrimaryChart: ChartResult? = null,
    initialSecondaryChart: ChartResult? = null,
    initialLiveChart: ChartResult? = null,
    initialPorutham: DesktopPorutham? = null,
    initialDaily: DesktopDailyPanchangam? = null,
    initialSky: SkyProjectionEngine.SkySnapshot? = null,
    initialSolar: SolarSystemEngine.SolarFrame? = null,
    initialForecast: TodayForecast? = null,
    initialDestination: DesktopDestination = DesktopDestination.HOROSCOPE,
    initialPlace: Place = PlaceAtlas.byNameEn("Pallapatti")
        ?: PlaceAtlas.PLACES.first(),
    private val chartStore: DesktopChartStore = DesktopChartStore()
) {
    var tamil by mutableStateOf(true)
    var dark by mutableStateOf(false)
    var destination by mutableStateOf(initialDestination)
    var primaryInput by mutableStateOf(initialPrimary)
    var secondaryInput by mutableStateOf(initialSecondary)
    var primaryChart by mutableStateOf(initialPrimaryChart)
    var secondaryChart by mutableStateOf(initialSecondaryChart)
    var liveChart by mutableStateOf(initialLiveChart)
    var porutham by mutableStateOf(initialPorutham)
    var daily by mutableStateOf(initialDaily)
    var dailyDate by mutableStateOf(initialDaily?.date ?: LocalDate.now())
    var muhurthamWindows by mutableStateOf<List<MuhurthamEngine.Window>>(emptyList())
    var forecast by mutableStateOf(initialForecast)
    var sky by mutableStateOf(initialSky)
    var solar by mutableStateOf(initialSolar)
    var skyInstant by mutableStateOf(Instant.now())
    var skyPlace by mutableStateOf(initialPlace)
    var camera by mutableStateOf(DesktopCamera())
    var playing by mutableStateOf(false)
    var playbackSpeed by mutableStateOf(1.0)
    var focusedSkyGraha by mutableStateOf<com.universalrp.rpastrology.kp.Graha?>(null)
    var focusedSolarBody by mutableStateOf<com.universalrp.rpastrology.engine.SolarBody?>(null)
    var follow by mutableStateOf(false)
    var placeQuery by mutableStateOf(initialPlace.nameEn)
    var placeResults by mutableStateOf<List<Place>>(emptyList())
    var secondaryPlaceQuery by mutableStateOf(initialSecondary.name)
    var secondaryPlaceResults by mutableStateOf<List<Place>>(emptyList())
    var profiles by mutableStateOf<List<ChartProfile>>(emptyList())
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var showSkyDateDialog by mutableStateOf(false)
    var showSkyPlaceDialog by mutableStateOf(false)
    var skyDateText by mutableStateOf("")
    var skyTimeText by mutableStateOf("")
    var skyPlaceQuery by mutableStateOf(initialPlace.nameEn)
    var skyPlaceResults by mutableStateOf<List<Place>>(emptyList())

    init {
        profiles = chartStore.load()
        skyDateText = skyInstant.atZone(ZoneId.of(skyPlace.zoneId)).toLocalDate().toString()
        skyTimeText = skyInstant.atZone(ZoneId.of(skyPlace.zoneId)).toLocalTime().toString()
    }

    fun searchPlaces(query: String, secondary: Boolean = false, sky: Boolean = false) {
        val results = PlaceAtlas.searchIncludingExtended(runtime.context, query, limit = 7)
        when {
            sky -> skyPlaceResults = results
            secondary -> secondaryPlaceResults = results
            else -> placeResults = results
        }
    }

    fun selectPlace(place: Place, secondary: Boolean = false, sky: Boolean = false) {
        when {
            sky -> {
                skyPlace = place
                skyPlaceQuery = place.nameEn
                skyPlaceResults = emptyList()
                scopeForDialogs?.let { refreshSkyAsync(it) }
            }
            secondary -> {
                secondaryInput = secondaryInput.copy(
                    latitudeDeg = place.lat, longitudeDeg = place.lon,
                    zoneId = ZoneId.of(place.zoneId)
                )
                secondaryPlaceQuery = place.nameEn
                secondaryPlaceResults = emptyList()
            }
            else -> {
                primaryInput = primaryInput.copy(
                    latitudeDeg = place.lat, longitudeDeg = place.lon,
                    zoneId = ZoneId.of(place.zoneId)
                )
                placeQuery = place.nameEn
                placeResults = emptyList()
            }
        }
    }

    fun calculatePrimary(scope: CoroutineScope) {
        busy = true
        error = null
        scope.launch {
            try {
                val input = primaryInput
                val result = withContext(Dispatchers.IO) {
                    val birth = DesktopAstrology.chart(runtime.context, input)
                    val live = DesktopAstrology.chart(
                        runtime.context,
                        input.copy(localDateTime = LocalDateTime.now(input.zoneId))
                    )
                    birth to live
                }
                primaryChart = result.first
                liveChart = result.second
                forecast = null
            } catch (exception: Exception) {
                error = exception.message ?: exception.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun calculateForecast(scope: CoroutineScope) {
        val chart = primaryChart ?: return
        busy = true
        error = null
        scope.launch {
            try {
                forecast = withContext(Dispatchers.IO) {
                    DesktopAstrology.forecast(runtime.context, chart)
                }
            } catch (exception: Exception) {
                error = exception.message ?: exception.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun compare(scope: CoroutineScope) {
        busy = true
        error = null
        scope.launch {
            try {
                porutham = withContext(Dispatchers.IO) {
                    DesktopAstrology.porutham(runtime.context, primaryInput, secondaryInput)
                }
                primaryChart = porutham?.male
                secondaryChart = porutham?.female
            } catch (exception: Exception) {
                error = exception.message ?: exception.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun calculateDaily(scope: CoroutineScope) {
        val date = dailyDate
        busy = true
        error = null
        scope.launch {
            try {
                daily = withContext(Dispatchers.IO) {
                    DesktopAstrology.daily(runtime.context, date, skyPlace)
                }
            } catch (exception: Exception) {
                error = exception.message ?: exception.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun scanMuhurtham(scope: CoroutineScope, event: MuhurthamEngine.EventType, dayCount: Int = 3) {
        val native = primaryChart
        busy = true
        error = null
        scope.launch {
            try {
                muhurthamWindows = withContext(Dispatchers.IO) {
                    MuhurthamEngine.scan(
                        runtime.context, com.universalrp.rpastrology.engine.AstrologySettings.DEFAULT,
                        native, skyPlace, dailyDate, dayCount, event
                    )
                }
            } catch (exception: Exception) {
                error = exception.message ?: exception.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun refreshSky() {
        error = null
        val instant = skyInstant
        val place = skyPlace
        // Native work is intentionally performed by callers on Dispatchers.IO
        // when possible.  This method is also useful for deterministic tests
        // which supply a snapshot and only change the camera.
        try {
            sky = DesktopAstrology.sky(runtime.context, instant, place)
            solar = DesktopAstrology.solar(runtime.context, instant)
        } catch (exception: Exception) {
            error = exception.message ?: exception.javaClass.simpleName
        }
    }

    fun refreshSkyAsync(scope: CoroutineScope) {
        busy = true
        error = null
        scope.launch {
            try {
                val instant = skyInstant
                val place = skyPlace
                val result = withContext(Dispatchers.IO) {
                    DesktopAstrology.sky(runtime.context, instant, place) to
                        DesktopAstrology.solar(runtime.context, instant)
                }
                sky = result.first
                solar = result.second
            } catch (exception: Exception) {
                error = exception.message ?: exception.javaClass.simpleName
            } finally {
                busy = false
            }
        }
    }

    fun setSkyDateTime() {
        try {
            val zone = ZoneId.of(skyPlace.zoneId)
            val date = LocalDate.parse(skyDateText)
            val time = LocalTime.parse(skyTimeText)
            skyInstant = date.atTime(time).atZone(zone).toInstant()
            showSkyDateDialog = false
            refreshSkyAsync(rememberScope())
        } catch (exception: Exception) {
            error = exception.message ?: "Invalid date/time"
        }
    }

    /** Set by the composable while a coroutine scope is available. */
    private var scopeForDialogs: CoroutineScope? = null
    fun attachScope(scope: CoroutineScope) { scopeForDialogs = scope }
    private fun rememberScope(): CoroutineScope = scopeForDialogs
        ?: throw IllegalStateException("No desktop coroutine scope attached")

    fun openSkyDateDialog() {
        val zone = ZoneId.of(skyPlace.zoneId)
        skyDateText = skyInstant.atZone(zone).toLocalDate().toString()
        skyTimeText = skyInstant.atZone(zone).toLocalTime().withNano(0).toString()
        showSkyDateDialog = true
    }

    fun saveCurrentChart() {
        val input = primaryInput
        val profile = ChartProfile(
            id = System.currentTimeMillis(),
            name = input.name,
            dateIso = input.localDateTime.toLocalDate().toString(),
            timeHms = input.localDateTime.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
            lat = input.latitudeDeg,
            lon = input.longitudeDeg,
            placeLabel = placeQuery.ifBlank { input.name },
            zoneId = input.zoneId.id
        )
        val store = chartStore
        store.add(profile)
        profiles = store.load()
        notice = if (tamil) "ஜாதகம் சேமிக்கப்பட்டது" else "Chart saved"
    }

    fun openProfile(profile: ChartProfile, scope: CoroutineScope) {
        val input = BirthInput(
            name = profile.name,
            localDateTime = LocalDateTime.of(
                LocalDate.parse(profile.dateIso), LocalTime.parse(profile.timeHms)
            ),
            zoneId = runCatching { ZoneId.of(profile.zoneId) }.getOrDefault(ZoneId.of("Asia/Kolkata")),
            latitudeDeg = profile.lat,
            longitudeDeg = profile.lon
        )
        primaryInput = input
        placeQuery = profile.placeLabel
        scope.launch {
            try {
                primaryChart = withContext(Dispatchers.IO) {
                    DesktopAstrology.chart(runtime.context, input)
                }
                destination = DesktopDestination.HOROSCOPE
            } catch (exception: Exception) {
                error = exception.message ?: exception.javaClass.simpleName
            }
        }
    }

    fun deleteProfile(profile: ChartProfile) {
        val store = chartStore
        store.save(profiles.filterNot { it.id == profile.id })
        profiles = store.load()
    }

    fun advancePlayback(elapsedSeconds: Double) {
        skyInstant = DesktopCamera.playbackInstant(skyInstant, playbackSpeed, elapsedSeconds)
        scopeForDialogs?.let { refreshSkyAsync(it) }
    }

    fun cameraChanged() {
        camera = camera.copy()
    }

    fun resetCamera(view: DesktopCamera.View) {
        camera.reset(view)
        camera = camera.copy()
        focusedSkyGraha = null
        focusedSolarBody = null
        follow = false
    }
}
