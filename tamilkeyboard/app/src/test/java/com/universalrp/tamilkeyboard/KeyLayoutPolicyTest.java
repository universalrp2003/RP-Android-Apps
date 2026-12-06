package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * 6 December 2026 — the owner's layout request, pinned as pure data so a reorder fails a test
 * instead of shipping: "put draw pad switch in place of EN தமிழ் place and move en tam switch to ,
 * and ?123 between".
 */
public class KeyLayoutPolicyTest {

    @Test public void drawPadSitsWhereTheLanguageKeyWas() {
        // Second key on the bottom row: between ?123 and the comma.
        assertEquals(1, KeyLayoutPolicy.indexOf("drawPad"));
        assertEquals(0, KeyLayoutPolicy.indexOf("symbols"));
    }

    @Test public void languageKeyTookTheCommasPlaceAtTheEndOfTheRow() {
        assertEquals("language", KeyLayoutPolicy.BOTTOM_ORDER[KeyLayoutPolicy.BOTTOM_ORDER.length - 1]);
        assertEquals(5, KeyLayoutPolicy.indexOf("language"));
    }

    @Test public void theCommaStaysBesideTheSpaceBar() {
        assertEquals(0, KeyLayoutPolicy.COMMA_BEFORE_INDEX_OF_SPACE);
        assertTrue(KeyLayoutPolicy.indexOf("space") > KeyLayoutPolicy.indexOf("drawPad"));
    }

    @Test public void theOwnerRequestIsAnsweredInOnePlace() {
        assertTrue(KeyLayoutPolicy.drawPadReplacedLanguageKey());
    }

    @Test public void languageKeyShowsTheLanguageYouWouldSwitchTo() {
        // English keyboard: the key offers தமிழ். Tamil keyboard: it offers EN.
        assertEquals("தமிழ்", KeyLayoutPolicy.languageLabel(false));
        assertEquals("EN", KeyLayoutPolicy.languageLabel(true));
    }

    @Test public void drawKeyIsAPencilWithASpokenName() {
        assertEquals("✎", KeyLayoutPolicy.DRAW_KEY_LABEL);
        assertEquals("Draw pad", KeyLayoutPolicy.DRAW_KEY_DESCRIPTION);
        // A pencil is not a word, so it never looks like a letter key.
        assertFalse(KeyLayoutPolicy.DRAW_KEY_LABEL.matches("[A-Za-z]"));
    }

    @Test public void everyBottomRowKeyIsNamedOnce() {
        for (String key : new String[]{"symbols", "drawPad", "space", "period", "enter", "language"}) {
            assertEquals("duplicate or missing: " + key, 1, count(key));
        }
        assertEquals(-1, KeyLayoutPolicy.indexOf("comma"));
    }

    private static int count(String key) {
        int found = 0;
        for (String value : KeyLayoutPolicy.BOTTOM_ORDER) if (value.equals(key)) found++;
        return found;
    }
}
