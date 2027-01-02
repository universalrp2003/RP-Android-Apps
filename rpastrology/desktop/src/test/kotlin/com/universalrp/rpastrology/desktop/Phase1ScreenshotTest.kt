package com.universalrp.rpastrology.desktop

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.kp.PlaceAtlas
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import javax.imageio.ImageIO
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Render the actual Phase 1 composable without opening a desktop window. */
@OptIn(ExperimentalTestApi::class)
class Phase1ScreenshotTest {
    @Test
    fun renderEnglishAndTamilPngs() {
        val runtime = DesktopRuntime()
        val place = PlaceAtlas.byNameEn("Pallapatti")!!
        val zone = ZoneId.of(place.zoneId)
        val input = BirthInput(
            "Ramesh Prathap",
            LocalDateTime.of(1981, 8, 13, 12, 26, 30),
            zone,
            place.lat,
            place.lon
        )
        // Use the real native bridge for both cards, just as the window does.
        val chart = ChartEngine.calculate(runtime.context, input)
        val live = ChartEngine.calculate(
            runtime.context,
            input.copy(localDateTime = LocalDateTime.of(2024, 6, 1, 9, 0, 0))
        )
        val output = File(
            System.getProperty("rpastrology.screenshot.dir", "build/screenshots")
        ).apply { mkdirs() }

        for ((language, tamil) in listOf("en" to false, "ta" to true)) {
            runDesktopComposeUiTest(width = 1400, height = 1000) {
                setContent {
                    Phase1App(
                        tamil = tamil,
                        dark = false,
                        name = input.name,
                        date = "1981-08-13",
                        time = "12:26:30",
                        placeQuery = place.nameEn,
                        placeResults = listOf(place),
                        chart = chart,
                        liveChart = live
                    )
                }
                waitForIdle()
                val screenshot = Image.makeFromBitmap(captureToImage().asSkiaBitmap())
                val png = screenshot.encodeToData(EncodedImageFormat.PNG)
                    ?: error("Could not encode Phase 1 screenshot as PNG")
                val screenshotFile = File(output, "phase1-$language.png")
                screenshotFile.writeBytes(png.bytes)
                val decoded = ImageIO.read(screenshotFile)
                assertEquals(1400, decoded.width)
                assertEquals(1000, decoded.height)
                val sampledColors = mutableSetOf<Int>()
                for (y in 0 until decoded.height step 25) {
                    for (x in 0 until decoded.width step 25) {
                        sampledColors += decoded.getRGB(x, y)
                    }
                }
                assertTrue("Phase 1 $language screenshot appears blank", sampledColors.size > 20)
            }
        }
    }
}
