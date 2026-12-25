package com.universalrp.tamilkeyboard;

/** dp-based sizing; landscape has an independent, user-adjustable preference. */
final class KeyboardSizing {
    // Small visual gap only; system navigation is managed by the IME window.
    static final int BOTTOM_GAP_DP = 4;

    /** The open draw pad owns three quarters of the screen, independent of key-height settings. */
    static final float DRAW_PAD_SCREEN_FRACTION = .75f;

    static int drawPadPanelHeight(int screenHeightPx) {
        return Math.max(1, Math.round(screenHeightPx * DRAW_PAD_SCREEN_FRACTION));
    }

    /** Reserve the header, tools and IME insets inside that three-quarter panel. */
    static int drawPadHeight(int panelHeightPx, int chromeHeightPx) {
        return Math.max(1, panelHeightPx - Math.max(0, chromeHeightPx));
    }

    static int initialLandscapeHeight(int portrait, int screenDp, int bottom) {
        return Math.min(portrait, Math.max(12, (screenDp / 2 - 32 - 10 - 3 - bottom - 4) / 5));
    }
    static int landscapeMax(int screenDp, int bottom) {
        return Math.max(12, Math.min(76, (int)((screenDp * .75f - 32 - 10 - 3 - bottom) / 5)));
    }
    static int landscapeHeight(int saved, int portrait, int screenDp, int bottom) {
        int initial = initialLandscapeHeight(portrait, screenDp, bottom);
        return saved <= 0 ? initial : Math.max(12, Math.min(landscapeMax(screenDp, bottom), saved));
    }
    /**
     * Bottom padding from the measured navigation-bar inset (px) plus the small visual gap.
     * A zero inset (IME window already sits above the navigation bar, or side navigation)
     * yields just the gap; an edge-to-edge window overlapping the bar yields bar + gap, so
     * the bottom row ends the same small distance above the system buttons either way.
     */
    static int bottomPaddingDp(int navBottomPx, float density) {
        int navDp = density > 0 ? Math.round(Math.max(0, navBottomPx) / density) : 0;
        return BOTTOM_GAP_DP + navDp;
    }

    static int portraitHeight(int requested, int screenDp) {
        return Math.min(requested, Math.max(26, (int)((screenDp * .72f - 94) / 5)));
    }
    private KeyboardSizing() { }
}
