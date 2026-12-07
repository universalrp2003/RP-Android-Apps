package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * The owner's layout corrections, pinned as pure data so a reorder fails a test instead of shipping.
 *
 * <p>The last correction (7 December 2026, after using v1.8 on the phone) is what these assertions
 * defend: "Still தமிழ் /EN button and ?123 on same placed i asked swap the keys place" — so ?123 owns
 * the far-left key and தமிழ் sits immediately to its right, with no bottom-row pencil at all.
 */
public class KeyLayoutPolicyTest {

    @Test public void symbolsKeyOwnsTheLeftEdge() {
        assertEquals(0, KeyLayoutPolicy.indexOf("symbols"));
        assertEquals("symbols", KeyLayoutPolicy.BOTTOM_ORDER[0]);
    }

    @Test public void languageSwitchSitsImmediatelyRightOfTheSymbolsKey() {
        assertEquals(1, KeyLayoutPolicy.indexOf("language"));
        assertEquals("language", KeyLayoutPolicy.BOTTOM_ORDER[1]);
        // "swap the keys place": the two have exchanged positions, not been left side by side.
        assertTrue(KeyLayoutPolicy.indexOf("symbols") < KeyLayoutPolicy.indexOf("language"));
        assertTrue(KeyLayoutPolicy.indexOf("language") < KeyLayoutPolicy.indexOf("space"));
    }

    @Test public void theBottomRowHasNoPencilAnyMore() {
        // "Remove bottom pencil completely because pencil key already there in top left."
        assertEquals(-1, KeyLayoutPolicy.indexOf("drawPad"));
        for (String key : KeyLayoutPolicy.BOTTOM_ORDER) assertNotEquals("drawPad", key);
    }

    @Test public void enterClosesTheRow() {
        int last = KeyLayoutPolicy.BOTTOM_ORDER.length - 1;
        assertEquals("enter", KeyLayoutPolicy.BOTTOM_ORDER[last]);
        assertNotEquals("symbols", KeyLayoutPolicy.BOTTOM_ORDER[last]);
        assertNotEquals("language", KeyLayoutPolicy.BOTTOM_ORDER[last]);
    }

    @Test public void everyBottomRowKeyKeepsItsOrder() {
        assertArrayEquals(new String[]{"symbols", "language", "space", "period", "enter"},
                KeyLayoutPolicy.BOTTOM_ORDER);
        assertTrue(KeyLayoutPolicy.symbolsLeadsTheBottomRow());
        assertTrue(KeyLayoutPolicy.indexOf("space") > KeyLayoutPolicy.indexOf("language"));
    }

    @Test public void theCommaStaysBesideTheSpaceBar() {
        assertEquals(0, KeyLayoutPolicy.COMMA_BEFORE_INDEX_OF_SPACE);
        // The comma is drawn inside the space cluster, between ?123 and the space bar.
        assertEquals(-1, KeyLayoutPolicy.indexOf("comma"));
    }

    @Test public void keyboardSwitchIsTheToolbarsFirstKey() {
        assertEquals(0, KeyLayoutPolicy.toolbarIndexOf("imePicker"));
        assertEquals(1, KeyLayoutPolicy.toolbarIndexOf("drawPad"));
        // "before pencil": the globe comes first, the pencil second.
        assertTrue(KeyLayoutPolicy.toolbarIndexOf("imePicker") < KeyLayoutPolicy.toolbarIndexOf("drawPad"));
        assertArrayEquals(new String[]{"imePicker", "drawPad", "calculator", "settings"},
                KeyLayoutPolicy.TOOLBAR_ORDER);
        assertEquals("🌐", KeyLayoutPolicy.IME_PICKER_LABEL);
    }

    @Test public void languageKeyShowsTheLanguageYouWouldSwitchTo() {
        // English keyboard: the key offers தமிழ். Tamil keyboard: it offers EN.
        assertEquals("தமிழ்", KeyLayoutPolicy.languageLabel(false));
        assertEquals("EN", KeyLayoutPolicy.languageLabel(true));
    }

    @Test public void theToolbarsPencilIsTheOnlyPencil() {
        assertEquals("✎", KeyLayoutPolicy.DRAW_KEY_LABEL);
        assertEquals("Draw pad", KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION);
        assertFalse(KeyLayoutPolicy.DRAW_KEY_LABEL.matches("[A-Za-z]"));
    }

    @Test public void everyBottomRowKeyIsNamedOnce() {
        for (String key : new String[]{"symbols", "language", "space", "period", "enter"}) {
            assertEquals("duplicate or missing: " + key, 1, count(key));
        }
        assertEquals(-1, KeyLayoutPolicy.indexOf("comma"));
        assertEquals("no bottom-row pencil", 0, count("drawPad"));
    }

    private static int count(String key) {
        int found = 0;
        for (String value : KeyLayoutPolicy.BOTTOM_ORDER) if (value.equals(key)) found++;
        return found;
    }
}
