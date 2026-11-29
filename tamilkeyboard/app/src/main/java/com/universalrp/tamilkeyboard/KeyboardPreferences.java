package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.content.SharedPreferences;

final class KeyboardPreferences {
    static final int[] HEIGHTS = {42, 48, 56, 64}; // migration from 0.2
    static final int[] LETTERS = {15, 18, 22, 26};
    static final int MIN_HEIGHT = 34, MAX_HEIGHT = 76, HEIGHT_STEP = 2;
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
}
