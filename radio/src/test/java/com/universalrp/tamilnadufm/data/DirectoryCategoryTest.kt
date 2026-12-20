package com.universalrp.tamilnadufm.data

import org.junit.Assert.assertEquals
import org.junit.Test

class DirectoryCategoryTest {
    @Test fun unknownDirectoryStationsDoNotDefaultToTamil() {
        val mexican = RadioStation(id = "mx", name = "La Ke Buena 92.9", url = "https://example.org/mx",
            language = "spanish", countryCode = "MX", category = Category.OTHER)
        assertEquals(Category.OTHER, DirectoryClient.categoryFor(mexican, Category.OTHER))
        assertEquals(false, Category.is80s90s(mexican))
        assertEquals(false, Category.isTamilTown(mexican))
        assertEquals(Category.TAMIL, DirectoryClient.categoryFor(mexican.copy(language = "tamil"), Category.OTHER))
    }

    @Test fun generalMusicTaggedNewsIsNotAutomaticallyNews() {
        val mixed = RadioStation(id = "mixed", name = "Shakthi FM", url = "https://example.org/stream",
            tags = "local news,tamil music", language = "Tamil", countryCode = "LK")
        assertEquals(Category.TAMIL_FM, DirectoryClient.categoryFor(mixed, Category.TAMIL))
        val namedNews = mixed.copy(name = "Tamil News Radio")
        assertEquals(Category.TAMIL_NEWS, DirectoryClient.categoryFor(namedNews, Category.TAMIL))
    }
}
