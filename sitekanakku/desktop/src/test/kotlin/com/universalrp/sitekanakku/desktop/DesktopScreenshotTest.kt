package com.universalrp.sitekanakku.desktop

import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runDesktopComposeUiTest
import com.universalrp.sitekanakku.AppLanguage
import com.universalrp.sitekanakku.CashType
import com.universalrp.sitekanakku.LedgerActions
import com.universalrp.sitekanakku.LedgerTestFixtures
import java.io.File
import javax.imageio.ImageIO
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalTestApi::class)
class DesktopScreenshotTest {
    @Test
    fun renderNonBlankEnglishTamilAndDarkScreenshots() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.0)
        data = LedgerActions.recordCash(data, "maistry-1", LedgerTestFixtures.start,
            CashType.ADVANCE, 500, note = "morning")
        data = LedgerActions.updateBusinessProfile(data, "Acme Constructions", "9999999999 · Trichy")
        val output = File(System.getProperty("sitekanakku.screenshot.dir", "build/screenshots")).apply { mkdirs() }
        val controller = DesktopController(
            store = DesktopLedgerStore(File(output, "screenshot-ledger.json")), initialData = data,
        )
        val cases = listOf(
            ScreenshotCase("dashboard", DesktopDestination.DASHBOARD, false),
            ScreenshotCase("attendance", DesktopDestination.ATTENDANCE, false),
            ScreenshotCase("settings-dark", DesktopDestination.SETTINGS, true),
        )
        cases.forEach { case ->
            listOf("en" to AppLanguage.ENGLISH, "ta" to AppLanguage.TAMIL).forEach { (slug, language) ->
                controller.destination = case.destination
                controller.selectedSiteId = "site-a"
                controller.setLanguage(language)
                controller.setDark(case.dark)
                runDesktopComposeUiTest(width = 1400, height = 1000) {
                    setContent { DesktopApp(controller) }
                    waitForIdle()
                    val screenshot = Image.makeFromBitmap(captureToImage().asSkiaBitmap())
                    val png = screenshot.encodeToData(EncodedImageFormat.PNG)
                        ?: error("Could not encode ${case.slug} $slug screenshot")
                    val file = File(output, "${case.slug}-${slug}.png")
                    file.writeBytes(png.bytes)
                    val decoded = ImageIO.read(file)
                    assertEquals(1400, decoded.width)
                    assertEquals(1000, decoded.height)
                    val colors = mutableSetOf<Int>()
                    for (y in 0 until decoded.height step 25) {
                        for (x in 0 until decoded.width step 25) colors += decoded.getRGB(x, y)
                    }
                    assertTrue("${case.slug} $slug screenshot appears blank", colors.size > 20)
                }
            }
        }
    }

    private data class ScreenshotCase(
        val slug: String,
        val destination: DesktopDestination,
        val dark: Boolean,
    )
}
