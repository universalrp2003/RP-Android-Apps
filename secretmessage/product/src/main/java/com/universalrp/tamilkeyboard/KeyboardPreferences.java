package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.content.SharedPreferences;

final class KeyboardPreferences {
    static final int[] HEIGHTS = {42, 48, 56, 64}; // migration from 0.2
    static final int[] LETTERS = {15, 18, 22, 26};
    // Free resize (25 December 2026): the sliders move in 1dp steps across this wider range;
    // the −/+ buttons keep the familiar 2dp step inside it.
    static final int MIN_HEIGHT = 30, MAX_HEIGHT = 92, HEIGHT_STEP = 2;
    /** Absolute sanity bound for the vertical move; the service clamps further per screen. */
    static final int MAX_BOTTOM_OFFSET_DP = 200;
    static SharedPreferences get(Context c) { return c.getSharedPreferences("keyboard_appearance", Context.MODE_PRIVATE); }
    static int index(SharedPreferences p, String key, int count, int fallback) {
        int value = p.getInt(key, fallback);
        return value >= 0 && value < count ? value : fallback;
    }
    static int height(SharedPreferences p) {
        int fallback = HEIGHTS[index(p, "height", HEIGHTS.length, 1)];
        return Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, p.getInt("height_dp", fallback)));
    }
    static int changeHeight(SharedPreferences p, int delta) {
        int updated = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, height(p) + delta));
        p.edit().putInt("height_dp", updated).apply();
        return updated;
    }
    static int setHeight(SharedPreferences p, int value) {
        int clamped = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, value));
        p.edit().putInt("height_dp", clamped).apply();
        return clamped;
    }
    /** Extra space below the keys so the whole keyboard sits higher; 0 is the bottom (default). */
    static int bottomOffset(SharedPreferences p) {
        return Math.max(0, Math.min(MAX_BOTTOM_OFFSET_DP, p.getInt("bottom_offset_dp", 0)));
    }
    static int setBottomOffset(SharedPreferences p, int value) {
        int clamped = Math.max(0, Math.min(MAX_BOTTOM_OFFSET_DP, value));
        p.edit().putInt("bottom_offset_dp", clamped).apply();
        return clamped;
    }
}
