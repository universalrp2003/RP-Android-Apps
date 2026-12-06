package com.universalrp.tamilkeyboard;

/**
 * Where the bottom row's keys sit.
 *
 * <p>6 December 2026, the owner's request on the Phone to Phone screenshot: the draw-pad switch
 * takes the EN/தமிழ் place between ?123 and the comma, and the language key moves onto the comma's
 * place at the end of the row — "put draw pad switch in place of EN தமிழ் place and move en tam
 * switch to , and ?123 between".
 *
 * <p>That is a three-key swap, so it is written once here and read by the renderer, the unit tests
 * and the emulator tests. A refactor that reorders the row by hand would have to change this file
 * and would fail the tests that pin the three positions.
 */
final class KeyLayoutPolicy {

    /** The glyph on the draw-pad key. A pencil, because it opens a drawing surface. */
    static final String DRAW_KEY_LABEL = "✎";

    /**
     * The bottom row, left to right: symbols toggle, draw pad, space, full stop, enter, language.
     *
     * <p>The comma is not in this list because it is drawn as part of the space cluster — see
     * [commaPosition]. The language key is at the right-hand end, where the comma used to be.
     */
    static final String[] BOTTOM_ORDER = {"symbols", "drawPad", "space", "period", "enter", "language"};

    /** The comma sits here in [BOTTOM_ORDER]'s space cluster: immediately left of the space bar. */
    static final int COMMA_BEFORE_INDEX_OF_SPACE = 0;

    /** Accessible name for the draw-pad key; the screenshot's ✎ alone would not say what it does. */
    static final String DRAW_KEY_DESCRIPTION = "Draw pad";

    /** The label the language key shows: the language you would switch *to*. */
    static String languageLabel(boolean tamil) {
        return tamil ? "EN" : "தமிழ்";
    }

    /** Position of each named key in [BOTTOM_ORDER], for tests and for the renderer. */
    static int indexOf(String key) {
        for (int i = 0; i < BOTTOM_ORDER.length; i++) {
            if (BOTTOM_ORDER[i].equals(key)) return i;
        }
        return -1;
    }

    /**
     * True when the draw pad owns the place the language key used to have, and the language key
     * owns the place the comma used to have. One place to answer the owner's question.
     */
    static boolean drawPadReplacedLanguageKey() {
        return indexOf("drawPad") == 1 && indexOf("language") == BOTTOM_ORDER.length - 1;
    }

    private KeyLayoutPolicy() { }
}
