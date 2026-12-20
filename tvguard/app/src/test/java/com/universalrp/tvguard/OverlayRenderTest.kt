package com.universalrp.tvguard

import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.universalrp.tvguard.overlay.OVERLAY_METRICS
import com.universalrp.tvguard.overlay.buildPill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Measures the real status pill after a real layout pass.
 *
 * This exists because 1.2 passed every assertion while drawing five vertical columns of
 * one-character lines on a 1080p TV: the cells were WRAP_CONTENT, one longer reading squeezed
 * the others, and Android wrapped them a character per line.
 *
 * The check here is deliberately about geometry rather than screenshots. Drawing to a bitmap
 * under Robolectric produced empty canvases even in native graphics mode, and an empty canvas
 * would make any pixel assertion pass for the wrong reason. What the TV failure really was is
 * text that did not fit its cell, and that is measured directly: every cell must end up one
 * line with no ellipsis, and the text must fit inside the cell it was given.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w1920dp-h1080dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OverlayRenderTest {

    private val screenWidth = 1920

    /** The width the overlay service asks for: eight tenths of the screen. */
    private val pillWidth = screenWidth * 8 / 10

    private fun pill(values: List<String>): LinearLayout {
        val (container, _) = buildPill(ApplicationProvider.getApplicationContext())
        assertEquals("one cell per reading", OVERLAY_METRICS.size, container.childCount)
        for (i in 0 until container.childCount) {
            (container.getChildAt(i) as TextView).text = values[i]
        }
        container.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(pillWidth, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
        )
        container.layout(0, 0, container.measuredWidth, container.measuredHeight)
        return container
    }

    private fun cell(pill: LinearLayout, index: Int) = pill.getChildAt(index) as TextView

    private fun assertEveryCellFits(pill: LinearLayout) {
        for (i in 0 until pill.childCount) {
            val cell = cell(pill, i)
            // A laid-out TextView exposes its Layout; one line and no ellipsis means the text
            // fits exactly as drawn, which is what the TV needed and did not get in 1.2.
            val layout = cell.layout ?: error("cell $i was never laid out")
            assertEquals("cell $i wrapped onto ${layout.lineCount} lines", 1, layout.lineCount)
            assertEquals("cell $i had to be truncated", 0, layout.getEllipsisCount(0))
            val available = cell.width - cell.paddingLeft - cell.paddingRight
            assertTrue(
                "cell $i text is ${layout.getLineWidth(0)}px but only ${available}px is available",
                layout.getLineWidth(0) <= available + 1f
            )
        }
    }

    @Test
    fun downloadAndUploadUseDifferentColoursWithoutChangingAmounts() {
        val data = com.universalrp.tvguard.network.DataBytes(4_520_000_000L, 59_000_000L)
        val result = com.universalrp.tvguard.overlay.styledUsage(data, true, 0) as android.text.Spanned
        assertEquals("DATA 4.52 GB ↓ 59 MB ↑", result.toString())
        val spans = result.getSpans(0, result.length, android.text.style.ForegroundColorSpan::class.java)
        assertEquals(2, spans.size)
        assertEquals(android.graphics.Color.rgb(0, 230, 118), spans[0].foregroundColor)
        assertEquals(android.graphics.Color.rgb(255, 183, 77), spans[1].foregroundColor)
        assertEquals("4.52 GB ↓", result.subSequence(result.getSpanStart(spans[0]), result.getSpanEnd(spans[0])).toString())
        assertEquals("59 MB ↑", result.subSequence(result.getSpanStart(spans[1]), result.getSpanEnd(spans[1])).toString())
        assertTrue(com.universalrp.tvguard.overlay.styledUsage(data, false, 1) !is android.text.Spanned)
        assertTrue(com.universalrp.tvguard.overlay.styledUsage(null, false, 0) !is android.text.Spanned)
    }

    @Test
    fun largeBitmapIconIsScaledWithinMemoryBound() {
        val input = android.graphics.Bitmap.createBitmap(512, 256, android.graphics.Bitmap.Config.ARGB_8888)
        val drawable = android.graphics.drawable.BitmapDrawable(ApplicationProvider.getApplicationContext<android.content.Context>().resources, input)
        val result = com.universalrp.tvguard.ui.drawableToBitmap(drawable)!!
        assertEquals(128, result.width)
        assertEquals(64, result.height)
    }

    @Test
    fun storageValueHasNoLabel() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertEquals("3.03 GB", context.getString(R.string.overlay_internal_available, "3.03 GB"))
    }

    @Test
    fun theRealPillIsOneShortRowWithEveryReadingVisible() {
        val container = pill(listOf("62%", "832 MB", "2.6 GB", "50.3 °C", "good", "500 MB ↓ 345 MB ↑"))
        assertEveryCellFits(container)
        // One row, not six stacked readings.
        assertTrue("the pill must be one short row, was ${container.measuredHeight}px", container.measuredHeight < 200)
        for (i in 0 until container.childCount) {
            assertTrue("cell $i must be visible", cell(container, i).visibility == android.view.View.VISIBLE)
        }
    }

    @Test
    fun theReadingsSitSideBySideAcrossTheRow() {
        val container = pill(listOf("62%", "832 MB", "2.6 GB", "50.3 °C", "good", "500 MB ↓ 345 MB ↑"))
        // Each cell must start where the previous one ended: that is "side by side", and it is
        // the opposite of the rejected rendering, which stacked the readings in one column.
        val lefts = (0 until container.childCount).map { cell(container, it).left }
        val rights = (0 until container.childCount).map { cell(container, it).right }
        assertTrue("cells must be ordered left to right, got $lefts", lefts == lefts.sorted())
        assertTrue("cells must be laid out in one row, got $rights", rights.distinct().size == rights.size)
        for (i in 1 until lefts.size) {
            assertTrue("cell $i must begin after cell ${i - 1} ends", lefts[i] >= rights[i - 1] - 1)
        }
        // And the readings must actually spread across the strip, not huddle at one edge.
        assertTrue("the last cell must reach into the right half", rights.last() > pillWidth / 2)
    }

    @Test
    fun everyCellKeepsOneLineEvenWithALongReading() {
        // The exact case that collapsed the neighbours on the TV: one cell much longer than the
        // rest. Nothing may wrap, and storage gets a larger share without collapsing the other cells.
        val container = pill(listOf("62%", "832 MB", "2.6 GB", "50.3 °C", "unavailable", "12.5 GB ↓ 1.25 GB ↑"))
        val widths = (0 until container.childCount).map { cell(container, it).width }
        // The labelled storage cell gets more space.
        assertTrue(
            "storage cell must be wider, got $widths",
            widths[2] > widths[0]
        )
        assertEveryCellFits(container)
    }

    @Test
    fun dataUseSitsRightOfInternetQualityAndFitsAtEverySize() {
        val (plain, _) = buildPill(ApplicationProvider.getApplicationContext())
        val keys = (0 until plain.childCount).map { plain.getChildAt(it).tag }
        assertEquals("data use must directly follow internet quality", keys.indexOf("net") + 1, keys.indexOf("usage"))
        // The widest things each cell can say at once: four-digit RAM, a three-digit percentage,
        // and both data amounts at their longest.
        for (usage in listOf("0 KB ↓ 0 KB ↑", "999 MB ↓ 999 MB ↑", "99.9 GB ↓ 99.9 GB ↑", "9999 GB ↓ 9999 GB ↑", "-- ↓ -- ↑")) {
            val container = pill(listOf("100%", "3832 MB", "128.5 GB", "100.3 °C", "medium", usage))
            assertEveryCellFits(container)
            val widths = (0 until container.childCount).map { cell(container, it).width }
            assertTrue("data use must be the widest cell, got $widths", widths[5] == widths.max())
        }
    }

    @Test
    fun thePillPaintsNoBackgroundPanel() {
        val container = pill(listOf("62%", "832 MB", "2.6 GB", "50.3 °C", "good", "500 MB ↓ 345 MB ↑"))
        assertNull("the strip must have no background", container.background)
        for (i in 0 until container.childCount) {
            assertNull("cell $i must have no background", cell(container, i).background)
        }
    }

    @Test
    fun theSecurityShieldIsAnOptInLastCellOnTheRight() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        // Default: the user never asked for it, so the pill keeps exactly its six readings.
        val (plain, _) = buildPill(context)
        assertEquals(OVERLAY_METRICS.size, plain.childCount)

        // Opted in through the Security audit: one more cell, tagged for the sampler, last in the row.
        val features = com.universalrp.tvguard.settings.TvFeaturePreferences(context)
        features.save(com.universalrp.tvguard.settings.TvFeatureSettings(expertMode = true)
            .withFeature(com.universalrp.tvguard.settings.TvFeature.SECURITY_AUDIT, true))
        com.universalrp.tvguard.security.SecurityAuditPreferences(context).overlayShield = true
        val (withShield, _) = buildPill(context)
assertEquals("the readings plus the shield", OVERLAY_METRICS.size + 1, withShield.childCount)
        assertEquals("shield", withShield.getChildAt(withShield.childCount - 1).tag)
        for (i in 0 until withShield.childCount) {
            (withShield.getChildAt(i) as TextView).text =
                listOf("100%", "3832 MB", "128.5 GB", "100.3 °C", "medium", "99.9 GB ↓ 99.9 GB ↑", "unavailable")[i]
        }
        withShield.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(pillWidth, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(0, android.view.View.MeasureSpec.UNSPECIFIED)
        )
        withShield.layout(0, 0, withShield.measuredWidth, withShield.measuredHeight)
        assertEveryCellFits(withShield)
        val widths = (0 until withShield.childCount).map { cell(withShield, it).width }
        assertTrue("storage cell must be wider, got $widths", widths[2] > widths[0])

        // Disabling the audit pauses its saved shield without erasing the choice.
        features.save(com.universalrp.tvguard.settings.TvFeatureSettings())
        assertEquals(OVERLAY_METRICS.size, buildPill(context).first.childCount)
        assertTrue(com.universalrp.tvguard.security.SecurityAuditPreferences(context).overlayShield)
        // Switching it off again restores the pill without the shield.
        com.universalrp.tvguard.security.SecurityAuditPreferences(context).overlayShield = false
        val (again, _) = buildPill(context)
        assertEquals(OVERLAY_METRICS.size, again.childCount)
    }

    @Test
    fun theTextIsReadableAtTVDistance() {
        val container = pill(listOf("62%", "832 MB", "2.6 GB", "50.3 °C", "good", "500 MB ↓ 345 MB ↑"))
        // 15sp on a 1080p panel: the readings must not shrink below a legible size.
        for (i in 0 until container.childCount) {
            val cell = cell(container, i)
            assertTrue("cell $i text is too small", cell.textSize >= 30f)
            // A shadow, not a panel, is what keeps it readable over bright video.
            assertTrue("cell $i needs a shadow to stay readable", cell.shadowRadius > 0f)
        }
    }
}
