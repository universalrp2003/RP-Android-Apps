package com.universalrp.rpastrology.desktop

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import androidx.compose.ui.unit.dp
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.kp.PlaceAtlas
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.system.exitProcess

fun main() {
    val runtime = DesktopRuntime()
    val pallapatti = PlaceAtlas.byNameEn("Pallapatti") ?: PlaceAtlas.PLACES.first()
    val dindigul = PlaceAtlas.byNameEn("Dindigul") ?: pallapatti
    val primary = BirthInput(
        name = "Ramesh Prathap",
        localDateTime = LocalDateTime.of(1981, 8, 13, 12, 26, 30),
        zoneId = ZoneId.of(pallapatti.zoneId),
        latitudeDeg = pallapatti.lat,
        longitudeDeg = pallapatti.lon
    )
    val secondary = BirthInput(
        name = "Sasikala",
        localDateTime = LocalDateTime.of(1985, 9, 28, 21, 30, 0),
        zoneId = ZoneId.of(dindigul.zoneId),
        latitudeDeg = dindigul.lat,
        longitudeDeg = dindigul.lon
    )
    val primaryChart = runCatching { DesktopAstrology.chart(runtime.context, primary) }.getOrNull()
    val secondaryChart = runCatching { DesktopAstrology.chart(runtime.context, secondary) }.getOrNull()
    val liveChart = runCatching {
        DesktopAstrology.chart(runtime.context, primary.copy(localDateTime = LocalDateTime.now(primary.zoneId)))
    }.getOrNull()
    val instant = Instant.now()
    val sky = runCatching { DesktopAstrology.sky(runtime.context, instant, pallapatti) }.getOrNull()
    val solar = runCatching { DesktopAstrology.solar(runtime.context, instant) }.getOrNull()
    val controller = DesktopController(
        runtime = runtime,
        initialPrimary = primary,
        initialSecondary = secondary,
        initialPrimaryChart = primaryChart,
        initialSecondaryChart = secondaryChart,
        initialLiveChart = liveChart,
        initialSky = sky,
        initialSolar = solar,
        initialPlace = pallapatti
    )
    controller.skyInstant = instant

    application {
        Window(
            onCloseRequest = { exitProcess(0) },
            title = "RP Astrology — Desktop 0.8.27",
            state = rememberWindowState(width = 1400.dp, height = 1000.dp)
        ) {
            DesktopApp(controller)
        }
    }
}
