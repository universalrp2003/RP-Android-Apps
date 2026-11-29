package com.universalrp.tamilkeyboard;

/** Height in dp; retain the saved portrait preference even if landscape needs a cap. */
final class KeyboardSizing {
    static int keyHeight(int requested, int screenDp, boolean landscape) {
        if (landscape) {
            // Reserve 32dp for the toolbar, 10dp for row margins, 55dp root padding (including space for navigation gestures),
            // and 4dp for additional rounding. Five key rows
            // are the tallest layout, including Tamil and its symbols page.
            int cap = Math.max(12, (screenDp / 2 - 32 - 10 - 55 - 4) / 5);
            return Math.min(requested, cap);
        }
        int maxVisible = Math.max(26, (int)((screenDp * .72f - 94) / 5));
        return Math.min(requested, maxVisible);
    }
    private KeyboardSizing() { }
}
