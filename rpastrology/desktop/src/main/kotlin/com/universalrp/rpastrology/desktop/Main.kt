package com.universalrp.rpastrology.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.kp.Place
import com.universalrp.rpastrology.kp.PlaceAtlas
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.system.exitProcess

fun main() {
    val runtime = DesktopRuntime()
    val initialPlace = PlaceAtlas.byNameEn("Pallapatti") ?: PlaceAtlas.PLACES.first()
    val initialZone = ZoneId.of(initialPlace.zoneId)
    val initialInput = BirthInput(
        name = "Ramesh Prathap",
        localDateTime = LocalDateTime.of(1981, 8, 13, 12, 26, 30),
        zoneId = initialZone,
        latitudeDeg = initialPlace.lat,
        longitudeDeg = initialPlace.lon
    )
    val initial = runCatching {
        ChartEngine.calculate(runtime.context, initialInput)
    }
    val live = runCatching {
        ChartEngine.calculate(
            runtime.context,
            initialInput.copy(localDateTime = LocalDateTime.now(initialZone))
        )
    }
    val initialError = (initial.exceptionOrNull() ?: live.exceptionOrNull())?.message

    application {
        main {
            var tamil by remember { mutableStateOf(true) }
            var dark by remember { mutableStateOf(false) }
            var name by remember { mutableStateOf(initialInput.name) }
            var date by remember { mutableStateOf("1981-08-13") }
            var time by remember { mutableStateOf("12:26:30") }
            var selectedPlace by remember { mutableStateOf(initialPlace) }
            var placeQuery by remember { mutableStateOf(initialPlace.nameEn) }
            var placeResults by remember { mutableStateOf<List<Place>>(emptyList()) }
            var chart by remember { mutableStateOf<ChartResult?>(initial.getOrNull()) }
            var liveChart by remember { mutableStateOf<ChartResult?>(live.getOrNull()) }
            var calculating by remember { mutableStateOf(false) }
            var error by remember { mutableStateOf(initialError) }
            val scope = rememberCoroutineScope()

            LaunchedEffect(placeQuery) {
                val results = withContext(Dispatchers.IO) {
                    delay(150)
                    PlaceAtlas.searchIncludingExtended(runtime.context, placeQuery, limit = 6)
                }
                placeResults = results
            }

            Window(
                onCloseRequest = ::exitProcess,
                title = "RP Astrology — Desktop Phase 1",
                state = rememberWindowState(width = 1400.dp, height = 1000.dp)
            ) {
                Phase1App(
                    tamil = tamil,
                    dark = dark,
                    onTamilChange = { tamil = it },
                    onDarkChange = { dark = it },
                    name = name,
                    onNameChange = { name = it },
                    date = date,
                    onDateChange = { date = it },
                    time = time,
                    onTimeChange = { time = it },
                    placeQuery = placeQuery,
                    onPlaceQueryChange = {
                        placeQuery = it
                        placeResults = emptyList()
                    },
                    placeResults = placeResults,
                    onPlaceSelected = {
                        selectedPlace = it
                        placeQuery = it.name(tamil)
                        placeResults = emptyList()
                    },
                    onCalculate = {
                        calculating = true
                        error = null
                        scope.launch {
                            try {
                                val zone = ZoneId.of(selectedPlace.zoneId)
                                val input = BirthInput(
                                    name = name,
                                    localDateTime = LocalDateTime.of(
                                        LocalDate.parse(date), LocalTime.parse(time)
                                    ),
                                    zoneId = zone,
                                    latitudeDeg = selectedPlace.lat,
                                    longitudeDeg = selectedPlace.lon
                                )
                                val calculated = withContext(Dispatchers.IO) {
                                    val birth = ChartEngine.calculate(runtime.context, input)
                                    val now = ChartEngine.calculate(
                                        runtime.context,
                                        input.copy(localDateTime = LocalDateTime.now(zone))
                                    )
                                    birth to now
                                }
                                chart = calculated.first
                                liveChart = calculated.second
                            } catch (exception: Exception) {
                                error = exception.message ?: exception.javaClass.simpleName
                            } finally {
                                calculating = false
                            }
                        }
                    },
                    chart = chart,
                    liveChart = liveChart,
                    calculating = calculating,
                    error = error
                )
            }
        }
    }
}
