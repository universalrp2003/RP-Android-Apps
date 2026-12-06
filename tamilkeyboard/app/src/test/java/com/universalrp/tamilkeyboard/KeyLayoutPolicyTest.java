package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;

import org.junit.Test;

/**
 * The owner's layout corrections, pinned as pure data so a reorder fails a test instead of shipping.
 *
 * <p>The last correction (6 December 2026) is what these assertions defend: "the bottom left is for
 * tamil eng switch, the bottom right தமிழ்/EN not needed, move this switch to bottom left pencil
 * place" and "you removed keyboard switch globe, it need to be placed keyboard top left first place
 * before pencil".
 */
public class KeyLayoutPolicyTest {

    @Test public void languageSwitchOwnsTheBottomLeftPlace() {
        assertEquals(0, KeyLayoutPolicy.indexOf("language"));
        assertEquals("language", KeyLayoutPolicy.BOTTOM_ORDER[0]);
    }

    @Test public void drawPadStaysBesideItInThePencilPlace() {
        assertEquals(1, KeyLayoutPolicy.indexOf("drawPad"));
        assertEquals("drawPad", KeyLayoutPolicy.BOTTOM_ORDER[1]);
    }

    @Test public void symbolsKeyTookTheFreedRightHandEnd() {
        int last = KeyLayoutPolicy.BOTTOM_ORDER.length - 1;
        assertEquals("symbols", KeyLayoutPolicy.BOTTOM_ORDER[last]);
        assertEquals(last, KeyLayoutPolicy.indexOf("symbols"));
        // The row no longer ends with a language key: that is what the owner crossed out.
        assertNotEquals("language", KeyLayoutPolicy.BOTTOM_ORDER[last]);
    }

    @Test public void everyBottomRowKeyKeepsItsOrder() {
        assertArrayEquals(new String[]{"language", "drawPad", "space", "period", "enter", "symbols"},
                KeyLayoutPolicy.BOTTOM_ORDER);
        assertTrue(KeyLayoutPolicy.languageKeyLeadsTheBottomRow());
        assertTrue(KeyLayoutPolicy.indexOf("space") > KeyLayoutPolicy.indexOf("drawPad"));
    }

    @Test public void theCommaStaysBesideTheSpaceBar() {
        assertEquals(0, KeyLayoutPolicy.COMMA_BEFORE_INDEX_OF_SPACE);
        // ?123 is no longer next to the comma, so the comma's neighbour is the space bar.
        assertEquals(-1, KeyLayoutPolicy.indexOf("comma"));
    }

    @Test public void keyboardSwitchIsTheToolbarsFirstKeyAgain() {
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

    @Test public void drawKeyIsAPencilWithASpokenName() {
        assertEquals("✎", KeyLayoutPolicy.DRAW_KEY_LABEL);
        assertEquals("Draw pad", KeyLayoutPolicy.DRAW_KEY_DESCRIPTION);
        // The toolbar's pencil is a different control, so it must not share the name.
        assertEquals("Draw pad (top bar)", KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION);
        assertNotEquals(KeyLayoutPolicy.DRAW_KEY_DESCRIPTION, KeyLayoutPolicy.TOOLBAR_DRAW_KEY_DESCRIPTION);
        assertFalse(KeyLayoutPolicy.DRAW_KEY_LABEL.matches("[A-Za-z]"));
    }

    @Test public void everyBottomRowKeyIsNamedOnce() {
        for (String key : new String[]{"language", "drawPad", "space", "period", "enter", "symbols"}) {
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
