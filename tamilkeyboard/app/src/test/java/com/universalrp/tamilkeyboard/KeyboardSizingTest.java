package com.universalrp.tamilkeyboard;
import static org.junit.Assert.*;
import org.junit.Test;

public class KeyboardSizingTest {
    @Test public void sideNavigationReclaimsSpaceAndDefaultFitsHalfScreen() {
        for (int height : new int[]{330, 360, 400, 480, 600}) for (int bottom : new int[]{4, 52}) {
            int key = KeyboardSizing.initialLandscapeHeight(76, height, bottom);
            assertTrue("height " + height, 32 + 5 * (key + 2) + 3 + bottom + 4 <= height / 2);
        }
        assertTrue(KeyboardSizing.initialLandscapeHeight(76, 400, 4) > KeyboardSizing.initialLandscapeHeight(76, 400, 52));
    }
    @Test public void bottomGapIsSmallAndPortraitLimitAccountsForIt() {
        assertEquals(4, KeyboardSizing.BOTTOM_GAP_DP);
        assertEquals(48, KeyboardSizing.portraitHeight(48, 800));
        int h = 400, key = KeyboardSizing.portraitHeight(76, h);
        assertTrue(42 + 3 + KeyboardSizing.BOTTOM_GAP_DP + 5 * (key + 2) <= h * .72f);
    }
    @Test public void measuredBottomPaddingIsGapPlusNavigationInset() {
        // Zero inset: the IME window already sits above the navigation bar (some Redmi
        // phones) — padding is just the small visual gap, no double reservation.
        assertEquals(4, KeyboardSizing.bottomPaddingDp(0, 2f));
        assertEquals(4, KeyboardSizing.bottomPaddingDp(-10, 2f));
        assertEquals(4, KeyboardSizing.bottomPaddingDp(96, 0f));
        // Edge-to-edge window overlapping the bar: bar height + the same small gap.
        assertEquals(28, KeyboardSizing.bottomPaddingDp(48, 2f));
        assertEquals(52, KeyboardSizing.bottomPaddingDp(96, 2f));
    }
    @Test public void landscapeAdjustmentIsIndependentAndCanGrowBeyondDefault() {
        int portrait = 64, initial = KeyboardSizing.landscapeHeight(0, portrait, 400, 4);
        assertEquals(initial + 2, KeyboardSizing.landscapeHeight(initial + 2, portrait, 400, 4));
        assertEquals(KeyboardSizing.landscapeMax(400, 4), KeyboardSizing.landscapeHeight(999, portrait, 400, 4));
        assertEquals(portrait, KeyboardSizing.portraitHeight(portrait, 900));
    }
    @Test public void drawPadPanelIsThreeQuartersOfPortraitAndLandscapeScreens() {
        for (int screen : new int[]{320, 400, 800, 1920, 2400, 3200}) {
            assertEquals(Math.round(screen * .75f), KeyboardSizing.drawPadPanelHeight(screen));
        }
    }
    @Test public void drawPadReservesItsHeaderToolsAndInsetsInsideThePanel() {
        for (int screen : new int[]{320, 400, 800, 1920, 2400}) {
            int panel = KeyboardSizing.drawPadPanelHeight(screen);
            for (int chrome : new int[]{40, 80, 160}) {
                int paper = KeyboardSizing.drawPadHeight(panel, chrome);
                assertTrue("Paper must remain visible on a " + screen + "px screen", paper > 0);
                assertEquals(paper + chrome, panel);
            }
        }
        assertEquals(1, KeyboardSizing.drawPadHeight(0, 20));
        assertEquals(1, KeyboardSizing.drawPadHeight(100, 200));
    }
    @Test public void freeResizeRangeAndVerticalMoveStayOnScreen() {
        // Free resize (25 December 2026): sliders move in 1dp steps across the wider range.
        assertEquals(30, KeyboardPreferences.MIN_HEIGHT);
        assertEquals(92, KeyboardPreferences.MAX_HEIGHT);
        // The default move is the bottom: zero offset, clamped at both ends, never off-screen.
        assertEquals(0, KeyboardSizing.clampBottomOffset(0, 120));
        assertEquals(120, KeyboardSizing.clampBottomOffset(500, 120));
        assertEquals(0, KeyboardSizing.clampBottomOffset(-5, 120));
        assertEquals(0, KeyboardSizing.clampBottomOffset(50, 0));
        int max = KeyboardSizing.bottomOffsetMax(800, 56, false);
        assertTrue("A tall portrait screen allows lifting: " + max, max > 100);
        int approxKeyboard = 42 + 3 + 5 * (56 + 2);
        assertTrue("Keyboard plus maximum lift stays inside 80% of the screen",
                approxKeyboard + max <= (int)(800 * .8f));
        assertEquals(0, KeyboardSizing.bottomOffsetMax(200, 56, false));
        assertTrue(KeyboardSizing.bottomOffsetMax(400, 30, true) >= 0);
        // Bigger keys leave less room to lift.
        assertTrue(KeyboardSizing.bottomOffsetMax(800, 92, false) < max);
    }
}
