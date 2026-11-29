package com.universalrp.tamilkeyboard;

/** The first three columns switch from independent vowels to the current consonant's forms. */
final class TamilLayout {
    static final String[] VOWELS = {"அ", "ஆ", "இ", "ஈ", "உ", "ஊ", "எ", "ஏ", "ஐ", "ஒ", "ஓ", "ஔ"};
    static final String[] SIGNS = {"்", "ா", "ி", "ீ", "ு", "ூ", "ெ", "ே", "ை", "ொ", "ோ", "ௌ"};
    static final String[][] CONSONANTS = {
        {"க", "ங", "ச", "ஞ", "ட", "ண"},
        {"த", "ந", "ப", "ம", "ய", "ர"},
        {"ல", "வ", "ழ", "ள", "ற", "ன"},
        {"ஷ", "ஸ", "ஜ", "ஹ", "க்ஷ", "ஶ"}
    };
    static final class Syllable {
        final String base, text;
        Syllable(String base, String text) { this.base = base; this.text = text; }
    }
    // Match only known consonant+vowel suffixes. Do not retain surrounding user text.
    static Syllable lastSyllable(String before) {
        if (before == null) return null;
        Syllable best = null;
        String[][] bases = {CONSONANTS[0], CONSONANTS[1], CONSONANTS[2], CONSONANTS[3], {"ஶ"}};
        for (String[] row : bases) for (String base : row) {
            for (String sign : new String[]{"", "்", "ா", "ி", "ீ", "ு", "ூ", "ெ", "ே", "ை", "ொ", "ோ", "ௌ", "ொ", "ோ", "ௌ"}) {
                String form = base + sign;
                if (before.endsWith(form) && (best == null || form.length() > best.text.length())) best = new Syllable(base, form);
            }
        }
        return best;
    }
    static String[] leftKeys(String base) {
        if (base == null) return VOWELS.clone();
        String[] forms = new String[SIGNS.length];
        for (int i = 0; i < SIGNS.length; i++) forms[i] = base + SIGNS[i];
        return forms;
    }
}
