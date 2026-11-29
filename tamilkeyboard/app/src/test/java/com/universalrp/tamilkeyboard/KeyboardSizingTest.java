package com.universalrp.tamilkeyboard;
import static org.junit.Assert.*;
import org.junit.Test;

public class KeyboardSizingTest {
    @Test public void landscapeKeepsFiveRowsAndNavigationWithinHalfScreen() {
        for (int height : new int[]{280, 320, 360, 400, 480, 600}) for (int requested : new int[]{34, 48, 76}) {
            int key = KeyboardSizing.keyHeight(requested, height, true);
            assertTrue(key <= requested);
            assertTrue("height " + height, 32 + 5 * (key + 2) + 6 + 32 <= height / 2);
        }
    }
    @Test public void portraitPreferenceIsNotChangedByLandscapeCap() {
        int saved = 64;
        assertTrue(KeyboardSizing.keyHeight(saved, 360, true) < saved);
        assertEquals(saved, KeyboardSizing.keyHeight(saved, 900, false));
    }
}
