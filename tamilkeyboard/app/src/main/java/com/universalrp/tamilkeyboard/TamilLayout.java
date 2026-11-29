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
    static String[] leftKeys(String base) {
        if (base == null) return VOWELS.clone();
        String[] forms = new String[SIGNS.length];
        for (int i = 0; i < SIGNS.length; i++) forms[i] = base + SIGNS[i];
        return forms;
    }
}
