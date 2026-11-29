package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import org.junit.Test;

public class KeyboardThemesTest {
    private static double channel(int c) {
        double v = c / 255.0;
        return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
    }
    private static double luminance(int color) {
        return 0.2126 * channel((color >> 16) & 255) + 0.7152 * channel((color >> 8) & 255) + 0.0722 * channel(color & 255);
    }
    @Test public void allThemesHaveReadableKeyTextAndPreserveExistingIndices() {
        assertArrayEquals(new String[]{"Light", "Dark", "Blue", "Green", "Purple", "Rose", "Amber"}, KeyboardThemes.NAMES);
        assertEquals(KeyboardThemes.NAMES.length, KeyboardThemes.KEYS.length);
        assertEquals(KeyboardThemes.NAMES.length, KeyboardThemes.TEXT.length);
        assertEquals(KeyboardThemes.NAMES.length, KeyboardThemes.BACKGROUNDS.length);
        for (int i = 0; i < KeyboardThemes.NAMES.length; i++) {
            double a = luminance(KeyboardThemes.KEYS[i]), b = luminance(KeyboardThemes.TEXT[i]);
            double ratio = (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
            assertTrue(KeyboardThemes.NAMES[i] + " contrast " + ratio, ratio >= 4.5);
        }
    }
}
