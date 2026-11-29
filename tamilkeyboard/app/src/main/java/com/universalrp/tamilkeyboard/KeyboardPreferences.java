package com.universalrp.tamilkeyboard;

import android.content.Context;
import android.content.SharedPreferences;

final class KeyboardPreferences {
    static final int[] HEIGHTS = {42, 48, 56, 64};
    static final int[] LETTERS = {15, 18, 22, 26};
    static SharedPreferences get(Context c) { return c.getSharedPreferences("keyboard_appearance", Context.MODE_PRIVATE); }
    static int index(SharedPreferences p, String key, int count, int fallback) {
        int value = p.getInt(key, fallback);
        return value >= 0 && value < count ? value : fallback;
    }
}
