package com.universalrp.tamilkeyboard;

/**
 * Where the bottom row's keys sit and what the toolbar's keys do.
 *
 * <p>This file is the one place the owner's layout corrections live, because they arrived in
 * several rounds and each round has to survive the next refactor:
 *
 * <ul>
 *   <li>1.5 and earlier: {@code ?123 · , · space · . · ↵ · EN/தமிழ்}, with the keyboard-switch globe
 *       at the top left.
 *   <li>6 December 2026, first request: the draw-pad switch took the EN/தமிழ் place and the
 *       language key moved to the comma's place.
 *   <li>6 December 2026, correction after seeing it on the phone: the <b>bottom left</b> belongs to
 *       the Tamil/English switch, the draw-pad switch stays in its place beside it, the language
 *       key at the bottom right is gone, and {@code ?123} takes that freed right-hand slot. The
 *       keyboard-switch globe returns to the toolbar's first place, in front of the pencil.
 * </ul>
 *
 * <p>The renderer, the unit tests and the emulator tests all read these values, so reordering the
 * row by hand fails a test instead of shipping.
 */
final class KeyLayoutPolicy {

    /** The glyph on the draw-pad key. A pencil, because it opens a drawing surface. */
    static final String DRAW_KEY_LABEL = "✎";

    /** The toolbar's first key: Android's own keyboard chooser, back where it was in 1.5. */
    static final String IME_PICKER_LABEL = "🌐";

    /**
     * The bottom row, left to right: language, draw pad, space, full stop, enter, symbols.
     *
     * <p>The comma is drawn inside the space cluster — see [commaPosition] — so it is not listed
     * here. The language key is at the left-hand end, where {@code ?123} used to be.
     */
    static final String[] BOTTOM_ORDER = {"language", "drawPad", "space", "period", "enter", "symbols"};

    /** The comma sits here in [BOTTOM_ORDER]'s space cluster: immediately left of the space bar. */
    static final int COMMA_BEFORE_INDEX_OF_SPACE = 0;

    /**
     * The toolbar's order, left to right: keyboard switch, draw pad, calculator, settings.
     *
     * <p>"You removed keyboard switch globe, it need to be placed keyboard top left first place
     * before pencil" — 6 December 2026.
     */
    static final String[] TOOLBAR_ORDER = {"imePicker", "drawPad", "calculator", "settings"};

    /** Accessible name for the bottom-row draw-pad key; a bare ✎ would not say what it does. */
    static final String DRAW_KEY_DESCRIPTION = "Draw pad";

    /** The toolbar's pad key shares the glyph but not the name: two controls need two names. */
    static final String TOOLBAR_DRAW_KEY_DESCRIPTION = "Draw pad (top bar)";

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

    /** Position of each named control in [TOOLBAR_ORDER]. */
    static int toolbarIndexOf(String key) {
        for (int i = 0; i < TOOLBAR_ORDER.length; i++) {
            if (TOOLBAR_ORDER[i].equals(key)) return i;
        }
        return -1;
    }

    /**
     * True when the language switch owns the bottom-left place, the draw pad sits second, and the
     * symbols key sits at the right-hand end. One place to answer "did the last correction stick?".
     */
    static boolean languageKeyLeadsTheBottomRow() {
        return BOTTOM_ORDER[0].equals("language")
                && indexOf("drawPad") == 1
                && BOTTOM_ORDER[BOTTOM_ORDER.length - 1].equals("symbols");
    }

    private KeyLayoutPolicy() { }
}
