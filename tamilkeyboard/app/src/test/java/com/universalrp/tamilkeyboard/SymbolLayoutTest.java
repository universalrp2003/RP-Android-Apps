package com.universalrp.tamilkeyboard;
import static org.junit.Assert.*;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

public class SymbolLayoutTest {
    @Test public void symbolsAreUniqueAndFourthPageContainsEmoji() {
        assertEquals(4, SymbolLayout.PAGES.length);
        assertEquals(4, SymbolLayout.PAGE_LABELS.length);
        Set<String> seen = new HashSet<>();
        for (String[][] page : SymbolLayout.PAGES) for (String[] row : page) for (String key : row)
            assertTrue("Duplicate key: " + key, seen.add(key));
        assertTrue(seen.contains("😀")); assertTrue(seen.contains("🙏")); assertTrue(seen.contains("₹"));
        assertEquals(4, SymbolLayout.PAGES[3].length);
    }
}
