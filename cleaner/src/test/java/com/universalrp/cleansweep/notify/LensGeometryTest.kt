package com.universalrp.cleansweep.notify

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The magnifier lens arithmetic: what part of the screen the lens shows, and where the lens window
 * goes. These are the numbers that decide whether the feature does the one thing it promises —
 * magnify what is under the finger — and they are the numbers no on-device smoke test would catch,
 * because a crop that is 40 pixels too far left still looks like a working magnifier.
 */
class LensGeometryTest {
    private val phone = LensGeometry.Frame(1080, 2400)

    @Test fun theLensOpensAtTwoAndAHalfTimes() {
        assertEquals(2.5f, LensGeometry.DEFAULT_ZOOM, 0.0001f)
        assertEquals(listOf(2.0f, 3.0f, 4.0f), LensGeometry.ZOOM_LEVELS)
        assertEquals(220, LensGeometry.LENS_WIDTH_DP)
        assertEquals(140, LensGeometry.LENS_HEIGHT_DP)
        assertEquals(42, LensGeometry.HANDLE_DP)
    }

    @Test fun higherZoomMeansASmallerPieceOfScreen() {
        // 220 x 140 lens pixels. The source is the lens divided by the magnification, which is the
        // whole point: 4x is not "more screen", it is less screen, bigger.
        assertEquals(110 to 70, LensGeometry.sourceSize(220, 140, 2.0f).let { it.width to it.height })
        assertEquals(88 to 56, LensGeometry.sourceSize(220, 140, 2.5f).let { it.width to it.height })
        assertEquals(73 to 47, LensGeometry.sourceSize(220, 140, 3.0f).let { it.width to it.height })
        assertEquals(55 to 35, LensGeometry.sourceSize(220, 140, 4.0f).let { it.width to it.height })
        val small = LensGeometry.sourceSize(220, 140, 4.0f)
        val large = LensGeometry.sourceSize(220, 140, 2.0f)
        assertTrue(small.width.toLong() * small.height < large.width.toLong() * large.height)
    }

    @Test fun theCropStaysInsideTheFrameEverywhere() {
        // A sweep across the screen, including the corners and outside it: the crop must always be a
        // legal rectangle the capture buffer can actually supply.
        val xs = listOf(-400, 0, 1, 540, 1079, 1080, 4000)
        val ys = listOf(-400, 0, 1, 1200, 2399, 2400, 9000)
        listOf(2.0f, 2.5f, 3.0f, 4.0f).forEach { zoom ->
            xs.forEach { x ->
                ys.forEach { y ->
                    val crop = LensGeometry.crop(x, y, 220, 140, zoom, phone)
                    assertTrue("x off frame at ($x,$y) $zoom", crop.x >= 0)
                    assertTrue("y off frame at ($x,$y) $zoom", crop.y >= 0)
                    assertTrue("right edge at ($x,$y) $zoom", crop.x + crop.width <= phone.width)
                    assertTrue("bottom edge at ($x,$y) $zoom", crop.y + crop.height <= phone.height)
                    assertTrue("degenerate crop at ($x,$y) $zoom", crop.width > 0 && crop.height > 0)
                }
            }
        }
    }

    @Test fun theCropIsCentredOnTheFingerInTheMiddleOfTheScreen() {
        val crop = LensGeometry.crop(540, 1200, 220, 140, 2.5f, phone)
        assertEquals(88, crop.width)
        assertEquals(56, crop.height)
        assertEquals(540 - 44, crop.x)
        assertEquals(1200 - 28, crop.y)
    }

    @Test fun anEdgeFingerKeepsItsMagnificationAndStopsBeingCentred() {
        // A hand-held magnifier does the same: it slides along the edge instead of showing nothing.
        val left = LensGeometry.crop(4, 1200, 220, 140, 2.5f, phone)
        assertEquals(0, left.x)
        assertEquals(88, left.width)
        val right = LensGeometry.crop(1079, 1200, 220, 140, 2.5f, phone)
        assertEquals(1080 - 88, right.x)
        val bottom = LensGeometry.crop(540, 2399, 220, 140, 2.5f, phone)
        assertEquals(2400 - 56, bottom.y)
    }

    @Test fun theLensSitsAboveTheFingerAndNeverOffTheTop() {
        val lensHeight = 140
        val gap = 18
        // Comfortable in the middle: the lens bottom is `gap` above the finger point.
        assertEquals(1200 - gap - lensHeight, LensGeometry.lensTop(1200, lensHeight, gap, phone))
        // Near the top there is nowhere to go above, so it stops at zero rather than flipping down
        // onto the finger that is already there.
        assertEquals(0, LensGeometry.lensTop(60, lensHeight, gap, phone))
        assertEquals(0, LensGeometry.lensTop(0, lensHeight, gap, phone))
        // It never runs past the bottom either.
        val atBottom = LensGeometry.lensTop(4000, lensHeight, gap, phone)
        assertTrue(atBottom + lensHeight <= phone.height)
    }

    @Test fun theLensStaysOnScreenHorizontally() {
        assertEquals(0, LensGeometry.lensLeft(10, 220, phone))
        assertEquals(540 - 110, LensGeometry.lensLeft(540, 220, phone))
        assertEquals(1080 - 220, LensGeometry.lensLeft(1070, 220, phone))
    }

    @Test fun theZoomButtonsCycleUpwardsThenWrap() {
        assertEquals(3.0f, LensGeometry.nextZoom(2.0f), 0.0001f)
        assertEquals(4.0f, LensGeometry.nextZoom(3.0f), 0.0001f)
        // From 4x the cycle starts again, and from the 2.5x default the first press steps up.
        assertEquals(2.0f, LensGeometry.nextZoom(4.0f), 0.0001f)
        assertEquals(3.0f, LensGeometry.nextZoom(2.5f), 0.0001f)
        assertTrue(LensGeometry.isLevel(2.5f, 2.5f))
        assertFalse("a selected button must not be the neighbouring level", LensGeometry.isLevel(2.5f, 2.0f))
    }

    @Test fun aNonsenseStoredZoomCannotBreakTheLens() {
        // The pref is a float an older build or a restored backup could have written anything into.
        assertEquals(LensGeometry.DEFAULT_ZOOM, LensGeometry.sanitizeZoom(null), 0.0001f)
        assertEquals(LensGeometry.DEFAULT_ZOOM, LensGeometry.sanitizeZoom(Float.NaN), 0.0001f)
        assertEquals(LensGeometry.DEFAULT_ZOOM, LensGeometry.sanitizeZoom(-3f), 0.0001f)
        assertEquals(LensGeometry.DEFAULT_ZOOM, LensGeometry.sanitizeZoom(0f), 0.0001f)
        assertEquals(LensGeometry.DEFAULT_ZOOM, LensGeometry.sanitizeZoom(99f), 0.0001f)
        assertEquals(4f, LensGeometry.sanitizeZoom(4f), 0.0001f)
        // A zoom of 1 or below would ask for a source bigger than the lens; still a legal crop, never
        // a zero- or negative-sized one.
        val crop = LensGeometry.crop(540, 1200, 220, 140, 0.5f, phone)
        assertTrue(crop.width > 0 && crop.height > 0)
        assertTrue(crop.x + crop.width <= phone.width)
    }

    @Test fun dpAlwaysBecomesAtLeastOnePixel() {
        // A tiny-density or scaled-down display must not produce a 0-pixel window: addView() throws on
        // that, and the lens would then never open again.
        assertEquals(1, LensGeometry.dpToPx(0, 1f))
        assertEquals(1, LensGeometry.dpToPx(1, 0.01f))
        assertEquals(220, LensGeometry.dpToPx(220, 1f))
        assertEquals(605, LensGeometry.dpToPx(220, 2.75f))
        assertEquals(385, LensGeometry.dpToPx(140, 2.75f))
    }

    @Test fun aLensSmallerThanTheScreenStillCropsTheScreenNotTheWorld() {
        // Wear-sized and foldable-outer displays: the source rectangle can exceed the frame, and the
        // crop has to be clamped to the frame instead of reading past the buffer.
        val tiny = LensGeometry.Frame(300, 200)
        val crop = LensGeometry.crop(150, 100, 220, 140, 2.0f, tiny)
        assertEquals(110, crop.width)
        assertEquals(70, crop.height)
        assertEquals(95, crop.x)
        assertEquals(65, crop.y)
        assertTrue(crop.x + crop.width <= tiny.width)
        assertTrue(crop.y + crop.height <= tiny.height)
        val narrower = LensGeometry.crop(10, 10, 2200, 1400, 2.0f, tiny)
        assertTrue(narrower.width <= tiny.width && narrower.height <= tiny.height)
    }

    @Test fun theLensHandleGeometryMatchesTheVolumeButtonSize() {
        // Deliberate: the two overlays are the same size so they read as the same kind of thing, and a
        // change to one should be a visible decision rather than an accident in a test.
        assertEquals(42, LensGeometry.HANDLE_DP)
        assertTrue(LensGeometry.FINGER_GAP_DP > 0)
    }
}
