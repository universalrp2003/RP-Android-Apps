package com.universalrp.speechengine
import org.junit.Test
import org.junit.Assert.*
class ReviewTest {
    @Test fun loops(){
        assertTrue(Review.suspicious("செய்துவிடுவிடுவிடுவிடுவிடுவிடு"))
        assertTrue(Review.suspicious("hello there hello there hello there hello there"))
        assertFalse(Review.suspicious("மெல்ல மெல்ல"))
    }
    @Test fun corrections(){
        assertEquals("மலை ஏறினேன்",Review.suggest("மலை ஏறினேன்", emptyMap()))
        assertEquals("மழை பெய்தது.",Review.suggest("மலை பெய்தது.", emptyMap()))
        assertEquals("B C ABC",Review.suggest("A B ABC",mapOf("A" to "B","B" to "C")))
    }
}
