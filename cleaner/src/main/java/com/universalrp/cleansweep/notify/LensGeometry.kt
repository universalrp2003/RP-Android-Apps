package com.universalrp.cleansweep.notify

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The arithmetic behind the floating magnifier lens, kept apart from the overlay so it can be tested.
 *
 * Everything here is in pixels and pure. It is the whole reason the lens is honest about what it
 * shows: a crop that ran off the edge of the captured frame would be clamped silently, and a crop
 * computed in the wrong scale is the difference between a magnifier and a blur.
 */
object LensGeometry {
    /** The little round handle the owner drags. Matches [FloatingVolumeControl] on purpose. */
    const val HANDLE_DP = 42

    /** The lens window itself: wider than tall, because text lines run sideways. */
    const val LENS_WIDTH_DP = 220
    const val LENS_HEIGHT_DP = 140

    /** How far the bottom of the lens sits above the finger, so the handle is not what gets read. */
    const val FINGER_GAP_DP = 18

    /** What the lens opens at. Comfortable for body text and still steady in a moving hand. */
    const val DEFAULT_ZOOM = 2.5f

    /** The toggle buttons in the lens: 2×, 3× and 4×, in that order. */
    val ZOOM_LEVELS = listOf(2.0f, 3.0f, 4.0f)

    /** A rectangle in captured-frame pixels. */
    data class Frame(val width: Int, val height: Int) {
        val valid: Boolean get() = width > 0 && height > 0
    }

    /** The part of the captured frame the lens is showing. */
    data class Crop(val x: Int, val y: Int, val width: Int, val height: Int)

    /** dp to px, never zero: a zero-pixel window cannot be added to WindowManager. */
    fun dpToPx(dp: Int, density: Float): Int = max(1, (dp * density).roundToInt())

    /**
     * The region of screen that fits inside the lens at [zoom].
     *
     * The lens always paints [lensWidthPx] × [lensHeightPx], so the source has to be that divided by
     * the magnification — which is why a higher number shows *less* of the screen. Never below one
     * pixel: a zero-width crop throws inside the blit, at the worst possible moment.
     */
    fun sourceSize(lensWidthPx: Int, lensHeightPx: Int, zoom: Float): Frame {
        val safe = if (zoom.isFinite() && zoom >= 1f) zoom else 1f
        return Frame(
            max(1, (lensWidthPx / safe).roundToInt()),
            max(1, (lensHeightPx / safe).roundToInt()),
        )
    }

    /**
     * The crop centred on the finger point, pulled back inside the frame when it overhangs.
     *
     * Clamping rather than shrinking: the lens keeps its magnification at an edge and simply stops
     * being centred, which is what a hand-held magnifier does too. A finger outside the frame —
     * possible for one frame while the owner is dragging — still yields a legal crop.
     */
    fun crop(
        fingerX: Int,
        fingerY: Int,
        lensWidthPx: Int,
        lensHeightPx: Int,
        zoom: Float,
        screen: Frame,
    ): Crop {
        val source = sourceSize(lensWidthPx, lensHeightPx, zoom)
        val width = minOf(source.width, max(1, screen.width))
        val height = minOf(source.height, max(1, screen.height))
        return Crop(
            x = (fingerX - width / 2).coerceIn(0, max(0, screen.width - width)),
            y = (fingerY - height / 2).coerceIn(0, max(0, screen.height - height)),
            width = width,
            height = height,
        )
    }

    /**
     * Where the lens window goes: [FINGER_GAP_DP] above the finger, and never off the top of the
     * screen. When there is no room above the finger the lens sits at the very top instead of
     * flipping below, because below is exactly where the owner's finger already is.
     */
    fun lensTop(fingerY: Int, lensHeightPx: Int, gapPx: Int, screen: Frame): Int =
        (fingerY - gapPx - lensHeightPx).coerceIn(0, max(0, screen.height - lensHeightPx))

    /** Left edge of the lens, horizontally centred on the finger and kept on screen. */
    fun lensLeft(fingerX: Int, lensWidthPx: Int, screen: Frame): Int =
        (fingerX - lensWidthPx / 2).coerceIn(0, max(0, screen.width - lensWidthPx))

    /** The next level in the 2× → 3× → 4× → 2× cycle; from the 2.5× default the cycle goes up. */
    fun nextZoom(current: Float): Float =
        ZOOM_LEVELS.firstOrNull { it > current + 0.001f } ?: ZOOM_LEVELS.first()

    /** True when a level button should be drawn as selected. */
    fun isLevel(current: Float, level: Float): Boolean = abs(current - level) < 0.001f

    /** The nearest advertised level, used when a stored zoom is nonsense (an old pref, a bad float). */
    fun sanitizeZoom(stored: Float?): Float {
        val value = stored ?: return DEFAULT_ZOOM
        if (!value.isFinite() || value < 1f || value > 8f) return DEFAULT_ZOOM
        return value
    }
}
