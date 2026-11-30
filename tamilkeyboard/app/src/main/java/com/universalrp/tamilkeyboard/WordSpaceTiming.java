package com.universalrp.tamilkeyboard;

/** Shorter delays can split a word if the typist pauses between its letters. */
final class WordSpaceTiming {
    private static final int[] DELAYS_MS = {500, 1000, 1800, 3000};
    private static final String[] LABELS = {"0.5", "1.0", "1.8", "3.0"};
    static final int DEFAULT_INDEX = 1;
    static int safeIndex(int value) { return value >= 0 && value < DELAYS_MS.length ? value : DEFAULT_INDEX; }
    static int delayMs(int index) { return DELAYS_MS[safeIndex(index)]; }
    static String label(int index) { return LABELS[safeIndex(index)]; }
    static int nextIndex(int index) { return (safeIndex(index) + 1) % DELAYS_MS.length; }
    private WordSpaceTiming() { }
}
