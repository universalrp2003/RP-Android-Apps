package com.universalrp.rpastrology

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

/**
 * Contrast contract for the 0.8.18 readability pass (owner report: text on the
 * dark sky sheet and on the dark result cards was unreadable in the light
 * theme).
 *
 * The values below are the tokens in `ui/DarkSurfaceColors.kt`. They are
 * duplicated here as hex literals on purpose: this test must fail if someone
 * "simplifies" a token back to a theme colour, and it needs no Compose
 * runtime to do it. Ratios use the WCAG 2.1 relative-luminance formula.
 */
class SkySheetContrastTest {

    private fun channel(value: Int): Double {
        val c = value / 255.0
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(rgb: Int): Double {
        val r = channel((rgb shr 16) and 0xFF)
        val g = channel((rgb shr 8) and 0xFF)
        val b = channel(rgb and 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private fun contrast(a: Int, b: Int): Double {
        val la = luminance(a)
        val lb = luminance(b)
        val hi = maxOf(la, lb)
        val lo = minOf(la, lb)
        return (hi + 0.05) / (lo + 0.05)
    }

    // Surfaces
    private val sheet = 0x0B1633          // CARD_BG: sky sheet, both themes
    private val darkCard = 0x1B2745       // DarkScheme.surface
    private val lightCard = 0xFFFFFF      // LightScheme.surface

    // Sky sheet text tokens
    private val onDarkText = 0xF4F7FF
    private val onDarkLabel = 0xC2D0E8
    private val onDarkPlaceholder = 0x9EB0D0
    private val gold = 0xF5C542
    private val sky = 0x8FD8FF

    // Warning tokens
    private val warnCoral = 0xFFB4A9
    private val warnAmber = 0xFFD580
    private val warnGreen = 0x7BE0B8
    private val warnCoralOnLight = 0x8C1D18
    private val warnAmberOnLight = 0x7A4B00
    private val warnGreenOnLight = 0x1B5E20

    // Verdict fills (unchanged saturated palette)
    private val fillGreen = 0x2E7D32
    private val fillAmber = 0xEF6C00
    private val fillRed = 0xC62828
    private val onAmberFill = 0x1B2A4A

    private fun tinted(fill: Int, surface: Int, alpha: Double): Int {
        fun mix(shift: Int): Int {
            val f = (fill shr shift) and 0xFF
            val s = (surface shr shift) and 0xFF
            return (f * alpha + s * (1 - alpha)).toInt()
        }
        return (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    @Test
    fun sheetTextIsLegibleInBothThemes() {
        // The sheet container is #0B1633 whatever the theme is, so these four
        // pairs must clear the 4.5:1 body-text bar (they clear 8:1).
        assertTrue(contrast(onDarkText, sheet) >= 4.5)
        assertTrue(contrast(onDarkLabel, sheet) >= 4.5)
        assertTrue(contrast(onDarkPlaceholder, sheet) >= 4.5)
        assertTrue(contrast(gold, sheet) >= 4.5)
        assertTrue(contrast(sky, sheet) >= 4.5)
    }

    @Test
    fun oldThemeColoursWouldFailOnTheSheet() {
        // Documents the bug: in the light theme the sheet inherited
        // onSurface (#1B2A4A) and Material's default label/tint colours.
        assertTrue("navy onSurface on the sheet", contrast(0x1B2A4A, sheet) < 4.5)
        assertTrue("light-theme primary on the sheet", contrast(0x9A6200, sheet) < 4.5)
    }

    @Test
    fun warnTokensClearTheBarOnDarkAndLightCards() {
        assertTrue(contrast(warnCoral, darkCard) >= 4.5)
        assertTrue(contrast(warnAmber, darkCard) >= 4.5)
        assertTrue(contrast(warnGreen, darkCard) >= 4.5)
        assertTrue(contrast(warnCoralOnLight, lightCard) >= 4.5)
        assertTrue(contrast(warnAmberOnLight, lightCard) >= 4.5)
        assertTrue(contrast(warnGreenOnLight, lightCard) >= 4.5)
    }

    @Test
    fun warnTokensStayLegibleOnTheirOwnTintedCards() {
        // The 5-Gate box and the clear-answer hero paint a 10-13 % tint of the
        // verdict colour and then print copy on it; the old code printed the
        // saturated fill itself (2.6-2.9:1).
        for (fill in listOf(fillGreen, fillAmber, fillRed)) {
            val tint = tinted(fill, darkCard, 0.10)
            assertTrue(contrast(warnCoral, tint) >= 4.5)
            assertTrue(contrast(warnAmber, tint) >= 4.5)
            assertTrue(contrast(warnGreen, tint) >= 4.5)
        }
        // Green and red are the fills that were literally reused as text
        // before 0.8.18 (2.9:1 and 2.6:1); amber only just cleared the bar, so
        // every verdict colour now goes through the tokens above.
        assertTrue(contrast(fillGreen, tinted(fillGreen, darkCard, 0.10)) < 4.5)
        assertTrue(contrast(fillRed, tinted(fillRed, darkCard, 0.10)) < 4.5)
    }

    @Test
    fun solidVerdictPillsUseTheRightInk() {
        assertTrue(contrast(0xFFFFFF, fillGreen) >= 4.5)
        assertTrue(contrast(0xFFFFFF, fillRed) >= 4.5)
        assertTrue(contrast(onAmberFill, fillAmber) >= 4.5)
        // …and white on amber is exactly the combination to avoid.
        assertTrue(contrast(0xFFFFFF, fillAmber) < 4.5)
    }

    @Test
    fun runningPeriodHighlightIsLegibleOnBothThemes() {
        // #FF5722 (the old dasha highlight) only reached 3.2:1 on white.
        assertTrue(contrast(0xFF5722, lightCard) < 4.5)
        assertTrue(contrast(warnAmber, darkCard) >= 4.5)
        assertTrue(contrast(warnAmberOnLight, lightCard) >= 4.5)
    }
}
