package com.universalrp.rpastrology.desktop

import com.universalrp.rpastrology.engine.BirthInput
import com.universalrp.rpastrology.engine.ChartEngine
import com.universalrp.rpastrology.engine.ChartProfile
import com.universalrp.rpastrology.engine.ChartResult
import com.universalrp.rpastrology.engine.ProfileJson
import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.engine.SolarBody
import com.universalrp.rpastrology.engine.SolarSystemEngine
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Names
import com.universalrp.rpastrology.kp.PoruthamEngine
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.text.PDFTextStripper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM Phase 2 contracts; native reference vectors remain in SwissEphDesktopTest. */
class DesktopPhase2Test {
    private fun syntheticChart(offset: Double = 0.0, name: String = "Ramesh Prathap"): ChartResult {
        val grahas = listOf(
            Graha.SUN, Graha.MOON, Graha.MARS, Graha.MERCURY, Graha.JUPITER,
            Graha.VENUS, Graha.SATURN, Graha.RAHU, Graha.KETU,
            Graha.URANUS, Graha.NEPTUNE, Graha.PLUTO
        )
        return ChartResult(
            input = BirthInput(
                name, LocalDateTime.of(1981, 8, 13, 12, 26, 30),
                ZoneId.of("Asia/Kolkata"), 10.716667, 77.883333
            ),
            jdUt = 2445000.5,
            ayanamsaDeg = 23.509897,
            planets = grahas.mapIndexed { index, graha ->
                ChartEngine.positionOf(graha, (index * 27.3 + offset) % 360.0)
            },
            ascendantSidereal = (208.928611 + offset) % 360.0,
            cuspsSidereal = (0 until 12).map { (208.928611 + it * 30.0 + offset) % 360.0 },
            dashaBalanceLord = Graha.KETU,
            dashaBalanceDays = 100.0
        )
    }

    @Test
    fun androidJsonSchemaAndDesktopPathsRoundTrip() {
        val directory = Files.createTempDirectory("rp-desktop-json").toFile()
        val file = File(directory, "charts.json")
        val store = DesktopChartStore(file)
        val profile = ChartProfile(
            42L, "ரமேஷ்", "1981-08-13", "12:26:30",
            10.716667, 77.883333, "பள்ளப்பட்டி", "Asia/Kolkata"
        )
        store.save(listOf(profile))
        val decoded = ProfileJson.decode(file.readText(Charsets.UTF_8))
        assertEquals(listOf(profile), decoded)
        assertTrue(file.readText().contains("\"date\":\"1981-08-13\""))
        assertTrue(DesktopPaths.chartsFile("Windows 11").path.replace('\\', '/')
            .endsWith("/RP Astrology/charts.json"))
        val linuxPath = DesktopPaths.chartsFile("Linux").path.replace('\\', '/')
        assertTrue(linuxPath.endsWith("/rp-astrology/charts.json"))
        if (System.getenv("XDG_CONFIG_HOME").isNullOrBlank()) {
            assertTrue(linuxPath.endsWith("/.config/rp-astrology/charts.json"))
        }
    }

    @Test
    fun keyboardCameraControlsMirrorGestureBoundsAndReset() {
        val camera = DesktopCamera()
        val beforeYaw = camera.skyYaw
        camera.keyboardAction(DesktopCamera.View.SKY, KeyboardCameraAction.ROTATE_LEFT)
        assertTrue(camera.skyYaw < beforeYaw)
        camera.keyboardAction(DesktopCamera.View.SKY, KeyboardCameraAction.ROTATE_DOWN)
        assertTrue(camera.skyPitch > -0.05)
        camera.keyboardAction(DesktopCamera.View.SKY, KeyboardCameraAction.ZOOM_IN)
        assertTrue(camera.skyZoom > 1f)
        camera.keyboardAction(DesktopCamera.View.SKY, KeyboardCameraAction.ZOOM_OUT)
        assertEquals(1f, camera.skyZoom, 0.0001f)
        camera.rotate(DesktopCamera.View.SKY, 0f, 1000f)
        camera.keyboardAction(DesktopCamera.View.SKY, KeyboardCameraAction.RESET)
        assertEquals(0.0, camera.skyYaw, 0.0)
        assertEquals(-0.05, camera.skyPitch, 0.0)
        assertEquals(1f, camera.skyZoom, 0.0f)

        camera.keyboardAction(DesktopCamera.View.SOLAR, KeyboardCameraAction.ZOOM_IN)
        assertTrue(camera.solarZoom > 1f)
        camera.keyboardAction(DesktopCamera.View.SOLAR, KeyboardCameraAction.RESET)
        assertEquals(1f, camera.solarZoom, 0.0f)
        assertEquals(52.0, camera.solarTilt, 0.0)
    }

    @Test
    fun poruthamGatesAndOverallVerdictStayAndroidCompatible() {
        val report = PoruthamEngine.match(0, 0, 0, 0)
        assertEquals(6.0, report.totalScore, 0.0)
        assertFalse(report.rajjuMet)
        assertTrue(report.vedhaMet)
        assertEquals("ரஜ்ஜு தோஷம்", PoruthamEngine.rajjuLabel(report.rajjuMet, true))
        assertEquals("வேத தோஷம் இல்லை", PoruthamEngine.vedhaLabel(report.vedhaMet, true))
        val overall = PoruthamEngine.overallSummary(report, null, null)
        assertEquals(PoruthamEngine.OverallVerdictKind.CAUTION, overall.verdict)
        assertTrue(overall.watchouts(true).isNotEmpty())
        assertTrue(overall.interpretation(true).contains("பொருத்தம்"))
    }

    @Test
    fun skyAndThreeDimensionalCameraMathHonorDesktopBounds() {
        val camera = DesktopCamera()
        camera.rotate(DesktopCamera.View.SOLAR, 20f, 1000f)
        assertTrue(camera.solarTilt in 0.0..68.0)
        camera.rotate(DesktopCamera.View.SKY, 20f, -1000f)
        assertTrue(camera.skyPitch in -85.0..85.0)
        camera.zoomAt(DesktopCamera.View.SOLAR, 500f, 350f, 1000f, 700f, -100f)
        assertTrue(camera.solarZoom in 0.7f..16f)
        camera.zoomAt(DesktopCamera.View.SKY, 500f, 350f, 1000f, 700f, 100f)
        assertTrue(camera.skyZoom in 1f..10f)
        val before = camera.solarPanX to camera.solarPanY
        camera.zoomAt(DesktopCamera.View.SOLAR, 100f, 100f, 1000f, 700f, 100f)
        assertTrue((before.first != camera.solarPanX) || (before.second != camera.solarPanY))
        camera.reset(DesktopCamera.View.SOLAR)
        assertEquals(1f, camera.solarZoom, 0.0f)
        assertEquals(52.0, camera.solarTilt, 0.0)
        camera.skyYaw = 20.0
        camera.skyPitch = 30.0
        val expectedBasis = SkyProjectionEngine.yawPitchBasis(
            Math.toRadians(20.0), Math.toRadians(30.0)
        )
        assertEquals(expectedBasis.first.x, camera.skyBasis().first.x, 0.000001)
        assertEquals(expectedBasis.second.y, camera.skyBasis().second.y, 0.000001)
        val start = Instant.parse("2024-01-01T00:00:00Z")
        assertEquals(Instant.parse("2024-01-03T00:00:00Z"),
            DesktopCamera.playbackInstant(start, 1.0, 2.0))
        val tilted = SolarSystemEngine.projectTilted(SkyProjectionEngine.Vec3(1.0, 0.0, 0.0), 0.0, 68.0)
        assertEquals(1.0, tilted.first, 0.0001)
        assertEquals(0.0, tilted.second, 0.0001)
        assertEquals(16f, SolarSystemEngine.pinchZoom(15f, 2f, false), 0.0f)
        assertEquals(0.7f, SolarSystemEngine.pinchZoom(1f, 0.01f, false), 0.0f)
    }

    @Test
    fun pdfExportsContainReadableTextAndEmbeddedTamilFont() {
        val directory = Files.createTempDirectory("rp-desktop-pdf").toFile()
        val chart = syntheticChart()
        val exporter = DesktopPdfExporter()
        val unsupported = listOf(
            '±', 'α', 'β', 'δ', 'λ', '஘', '′', '″', '→', '↔', '↺', '⇒',
            '≈', '≤', '≥', '①', '②', '③', '④', '⑤', '▶', '▾', '◎', '●', '★', '✓', '✗', '❚'
        )
        val sanitized = exporter.pdfSafe(unsupported.joinToString(""))
        unsupported.forEach { assertFalse("Unsafe PDF glyph: $it", sanitized.contains(it)) }
        val english = File(directory, "horoscope-en.pdf")
        val tamil = File(directory, "horoscope-ta.pdf")
        exporter.horoscope(chart, null, false, english)
        exporter.horoscope(chart, null, true, tamil)
        assertTrue(english.length() > 1000)
        assertTrue(tamil.length() > 1000)
        Loader.loadPDF(english).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            val excerpt = normalized.take(1200)
            assertTrue("Missing name; extracted text: $excerpt", normalized.contains("Ramesh Prathap"))
            assertTrue("Missing heading; extracted text: $excerpt", normalized.contains("Planetary Longitudes"))
            assertEmbeddedFont(document)
        }
        Loader.loadPDF(tamil).use { document ->
            val text = PDFTextStripper().getText(document)
            val normalized = text.replace(Regex("\\s+"), " ")
            assertTrue("Missing Tamil heading; extracted text: ${normalized.take(1200)}",
                normalized.contains("பிறப்பு"))
            assertEmbeddedFont(document)
        }
    }

    @Test
    fun poruthamPdfContainsVerdictAndComparisonSections() {
        val directory = Files.createTempDirectory("rp-porutham-pdf").toFile()
        val male = syntheticChart(0.0, "Groom")
        val female = syntheticChart(17.0, "Bride")
        val ten = PoruthamEngine.match(male.moon.starIndex, male.moon.signIndex,
            female.moon.starIndex, female.moon.signIndex)
        val stellar = PoruthamEngine.stellar(male, female)
        val kp = PoruthamEngine.kpReport(male, female)
        val data = DesktopPorutham(male, female, ten, stellar, kp,
            PoruthamEngine.overallSummary(ten, stellar, kp))
        val output = File(directory, "porutham.pdf")
        DesktopPdfExporter().porutham(data, false, output)
        Loader.loadPDF(output).use { document ->
            val text = PDFTextStripper().getText(document).replace(Regex("\\s+"), " ")
            assertTrue(text.contains("Overall Verdict"))
            assertTrue(text.contains("Ten Porutham"))
            assertTrue(text.contains("Stellar"))
            assertTrue(text.contains("Blessings"))
            assertTrue(text.contains("Relationships"))
            assertTrue(text.contains("KP Porutham"))
            assertFalse(text.contains("→"))
            assertFalse(text.contains("✓"))
            assertEmbeddedFont(document)
        }
    }

    private fun assertEmbeddedFont(document: PDDocument) {
        val resources = document.getPage(0).resources
        assertTrue(resources.fontNames.any { name -> resources.getFont(name) is PDType0Font })
    }
}
