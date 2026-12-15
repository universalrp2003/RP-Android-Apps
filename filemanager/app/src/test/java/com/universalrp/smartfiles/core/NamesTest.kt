package com.universalrp.smartfiles.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NamesTest {
    @Test fun aNameIsSplitAtItsLastDotButArchivesKeepBothEndings() {
        assertEquals("photo" to ".jpg", Names.split("photo.jpg"))
        assertEquals("a.b" to ".c", Names.split("a.b.c"))
        assertEquals("backup" to ".tar.gz", Names.split("backup.tar.gz"))
        assertEquals(".bashrc" to "", Names.split(".bashrc"))
        assertEquals("noext" to "", Names.split("noext"))
        assertEquals("trailing." to "", Names.split("trailing."))
        assertEquals("jpg", Names.extension("PHOTO.JPG"))
    }

    @Test fun keepBothCountsUpAndContinuesAnExistingNumber() {
        val taken = mutableSetOf("a.txt", "a (1).txt", "folder", "b (7).txt", "x.tar.gz")
        assertEquals("a (2).txt", Names.keepBoth("a.txt", false) { it in taken })
        assertEquals("b (8).txt", Names.keepBoth("b (7).txt", false) { it in taken })
        assertEquals("folder (1)", Names.keepBoth("folder", true) { it in taken })
        assertEquals("x (1).tar.gz", Names.keepBoth("x.tar.gz", false) { it in taken })
        assertEquals("free.txt", Names.keepBoth("free.txt", false) { it in taken })
        // A folder called "v1.2" is not split at its dot.
        assertEquals("v1.2 (1)", Names.keepBoth("v1.2", true) { it == "v1.2" })
    }

    @Test fun namesTheStorageCannotKeepAreRefused() {
        for (bad in listOf("", " ", ".", "..", "a/b", "a\\b", "a:b", "a*b", "what?", "\"q\"", "<x>", "a|b", "tab\tname", "end.", "end ", "x".repeat(256))) {
            assertFalse("should refuse '$bad'", Names.isValid(bad))
        }
        for (good in listOf("a", "தமிழ் கோப்பு.txt", ".hidden", "a.b.c", "x".repeat(255), "name (1).jpg", "50% & more #1")) {
            assertTrue("should accept '$good'", Names.isValid(good))
        }
        // Tamil letters take three bytes each: 86 of them are 258 bytes, over the limit of 255.
        assertFalse(Names.isValid("த".repeat(86)))
        assertTrue(Names.isValid("த".repeat(85)))
    }

    @Test fun sanitizeAlwaysGivesAValidName() {
        for (raw in listOf("a:b*c?.txt", "..", ".", "", "   ", "con\u0000trol", "dots...", "த".repeat(200), "a/b\\c")) {
            val safe = Names.sanitize(raw)
            assertTrue("'$raw' became '$safe'", Names.isValid(safe))
        }
        assertEquals("a_b_c_.txt", Names.sanitize("a:b*c?.txt"))
    }

    @Test fun numbersInNamesSortByValue() {
        val sorted = listOf("file10.txt", "file2.txt", "File1.txt", "file02.txt", "a", "B").sortedWith { a, b -> Names.natural(a, b) }
        assertEquals(listOf("a", "B", "File1.txt", "file2.txt", "file02.txt", "file10.txt"), sorted)
    }

    @Test fun sizesAreShortAndUseUnitsOf1024() {
        assertEquals("0 B", Names.size(0))
        assertEquals("1023 B", Names.size(1023))
        assertEquals("1.00 KB", Names.size(1024))
        assertEquals("1.50 KB", Names.size(1536))
        assertEquals("10.8 MB", Names.size(11_364_697))
        assertEquals("117 GB", Names.size(125_627_793_408))
    }

    @Test fun categoriesComeFromTheEnding() {
        assertEquals(Category.IMAGE, Names.category("IMG_1.JPG"))
        assertEquals(Category.ARCHIVE, Names.category("x.tar.gz"))
        assertEquals(Category.APK, Names.category("app.apk"))
        assertEquals(Category.OTHER, Names.category("README"))
    }
}
