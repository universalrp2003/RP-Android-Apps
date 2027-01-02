package com.universalrp.rpastrology.desktop

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.kp.PlaceAtlas
import com.universalrp.rpastrology.kp.PoruthamEngine
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import javax.imageio.ImageIO
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Render the real Phase 2 destinations, not a mock or a blank placeholder. */
@OptIn(ExperimentalTestApi::class)
class DesktopPhase2ScreenshotTest {
    @Test
    fun renderFiveDestinationsInEnglishAndTamil() {
        val runtime = DesktopRuntime()
        val pallapatti = PlaceAtlas.byNameEn("Pallapatti")!!
        val dindigul = PlaceAtlas.byNameEn("Dindigul")!!
        val primaryInput = BirthInput(
            "Ramesh Prathap", LocalDateTime.of(1981, 8, 13, 12, 26, 30),
            ZoneId.of(pallapatti.zoneId), pallapatti.lat, pallapatti.lon
        )
        val secondaryInput = BirthInput(
            "Sasikala", LocalDateTime.of(1985, 9, 28, 21, 30, 0),
            ZoneId.of(dindigul.zoneId), dindigul.lat, dindigul.lon
        )
        val primary = ChartEngine.calculate(runtime.context, primaryInput)
        val secondary = ChartEngine.calculate(runtime.context, secondaryInput)
        val live = ChartEngine.calculate(runtime.context,
            primaryInput.copy(localDateTime = LocalDateTime.of(2024, 6, 1, 9, 0, 0)))
        val ten = PoruthamEngine.match(primary.moon.starIndex, primary.moon.signIndex,
            secondary.moon.starIndex, secondary.moon.signIndex)
        val stellar = PoruthamEngine.stellar(primary, secondary)
        val kp = PoruthamEngine.kpReport(primary, secondary)
        val comparison = DesktopPorutham(primary, secondary, ten, stellar, kp,
            PoruthamEngine.overallSummary(ten, stellar, kp))
        val instant = Instant.parse("2024-06-01T03:30:00Z")
        val daily = DesktopAstrology.daily(runtime.context, LocalDate.of(2024, 6, 1), pallapatti)
        val sky = DesktopAstrology.sky(runtime.context, instant, pallapatti)
        val solar = DesktopAstrology.solar(runtime.context, instant)
        val output = File(System.getProperty("rpastrology.screenshot.dir", "build/screenshots")).apply { mkdirs() }
        val controller = DesktopController(
            runtime = runtime,
            initialPrimary = primaryInput,
            initialSecondary = secondaryInput,
            initialPrimaryChart = primary,
            initialSecondaryChart = secondary,
            initialLiveChart = live,
            initialPorutham = comparison,
            initialDaily = daily,
            initialSky = sky,
            initialSolar = solar,
            initialPlace = pallapatti,
            chartStore = DesktopChartStore(File(output, "screenshot-charts.json"))
        )
        controller.skyInstant = instant
        val destinations = listOf(
            DesktopDestination.HOROSCOPE to "horoscope",
            DesktopDestination.PORUTHAM to "porutham",
            DesktopDestination.PANCHANGAM to "panchangam",
            DesktopDestination.SKY to "sky",
            DesktopDestination.SOLAR to "solar"
        )
        for ((destination, slug) in destinations) {
            for ((language, tamil) in listOf("en" to false, "ta" to true)) {
                controller.destination = destination
                controller.tamil = tamil
                controller.dark = false
                runDesktopComposeUiTest(width = 1400, height = 1000) {
                    setContent { DesktopApp(controller) }
                    waitForIdle()
                    val screenshot = Image.makeFromBitmap(captureToImage().asSkiaBitmap())
                    val png = screenshot.encodeToData(EncodedImageFormat.PNG)
                        ?: error("Could not encode $slug $language screenshot")
                    val file = File(output, "phase2-$slug-$language.png")
                    file.writeBytes(png.bytes)
                    val decoded = ImageIO.read(file)
                    assertEquals(1400, decoded.width)
                    assertEquals(1000, decoded.height)
                    val colors = mutableSetOf<Int>()
                    for (y in 0 until decoded.height step 25) {
                        for (x in 0 until decoded.width step 25) colors += decoded.getRGB(x, y)
                    }
                    assertTrue("Phase 2 $slug $language screenshot appears blank", colors.size > 20)
                }
            }
        }
    }
}
