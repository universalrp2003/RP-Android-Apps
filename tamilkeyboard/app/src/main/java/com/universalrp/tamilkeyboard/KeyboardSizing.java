package com.universalrp.tamilkeyboard;

/** dp-based sizing; landscape has an independent, user-adjustable preference. */
final class KeyboardSizing {
    // Small visual gap only; system navigation is managed by the IME window.
    static final int BOTTOM_GAP_DP = 4;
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
    static int portraitHeight(int requested, int screenDp) {
        return Math.min(requested, Math.max(26, (int)((screenDp * .72f - 42 - BOTTOM_GAP_DP - 10 - 3) / 5)));
    }
    private KeyboardSizing() { }
}
