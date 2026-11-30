package com.universalrp.tamilkeyboard;

import static org.junit.Assert.*;
import org.junit.Test;

public class WordSpaceTimingTest {
    @Test public void defaultsToOneSecondAndCyclesAllChoices() {
        int i = WordSpaceTiming.DEFAULT_INDEX;
        assertEquals(1000, WordSpaceTiming.delayMs(i)); assertEquals("1.0", WordSpaceTiming.label(i));
        i = WordSpaceTiming.nextIndex(i); assertEquals(1800, WordSpaceTiming.delayMs(i));
        i = WordSpaceTiming.nextIndex(i); assertEquals(3000, WordSpaceTiming.delayMs(i));
        i = WordSpaceTiming.nextIndex(i); assertEquals(500, WordSpaceTiming.delayMs(i));
        i = WordSpaceTiming.nextIndex(i); assertEquals(1000, WordSpaceTiming.delayMs(i));
    }
    @Test public void invalidPreferencesFallBackSafely() {
        assertEquals(1000, WordSpaceTiming.delayMs(-1));
        assertEquals("1.0", WordSpaceTiming.label(999));
        assertEquals(2, WordSpaceTiming.nextIndex(999));
    }
}
