package com.universalrp.cleansweep.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v3.23 — the configured feed list itself: dead sources out, verified replacements in. */
class TamilInfoStripFeedsTest {
    @Test fun noRetiredFeedComesBack() {
        val configured = TamilInfoStripRepo.configuredFeedUrls(tamil = true) + TamilInfoStripRepo.configuredFeedUrls(tamil = false)
        TamilInfoStripRepo.RETIRED_FEED_URLS.forEach { retired ->
            assertFalse("retired feed is configured again: $retired", retired in configured)
            assertTrue("the retired list must hold full urls", retired.startsWith("https://"))
        }
    }

    @Test fun everyReplacementIsActuallyConfigured() {
        val configured = TamilInfoStripRepo.configuredFeedUrls(tamil = true) + TamilInfoStripRepo.configuredFeedUrls(tamil = false)
        TamilInfoStripRepo.NEW_VERIFIED_FEED_URLS.forEach { assertTrue("missing replacement: $it", it in configured) }
    }

    @Test fun everyFeedIsHttpsAndWellFormed() {
        (TamilInfoStripRepo.configuredFeedUrls(tamil = true) + TamilInfoStripRepo.configuredFeedUrls(tamil = false))
            .forEach { url ->
                assertTrue("not https: $url", url.startsWith("https://"))
                assertTrue("no host: $url", url.substringAfter("https://").substringBefore('/').contains('.'))
                assertFalse("blank in a url: $url", url.contains(" "))
            }
    }

    @Test fun theVerifiedWorkingFeedsStayConfigured() {
        val configured = TamilInfoStripRepo.configuredFeedUrls(tamil = true) + TamilInfoStripRepo.configuredFeedUrls(tamil = false)
        listOf(
            "https://feeds.bbci.co.uk/tamil/rss.xml",
            "https://tamil.oneindia.com/rss/feeds/tamil-news-fb.xml",
            "https://tamil.oneindia.com/rss/feeds/tamil-technology-fb.xml",
            "https://news.google.com/rss?hl=ta&gl=IN&ceid=IN:ta",
            "https://www.thehindu.com/news/national/tamil-nadu/feeder/default.rss",
            "https://www.thehindu.com/news/national/feeder/default.rss",
            "https://www.thehindu.com/sci-tech/science/feeder/default.rss",
            "https://feeds.feedburner.com/ndtvnews-top-stories",
            "https://indianexpress.com/section/india/feed/",
            "https://feeds.bbci.co.uk/news/world/rss.xml",
            "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml",
            "https://www.nasa.gov/news-release/feed/",
            "https://www.bleepingcomputer.com/feed/",
            "https://india.mongabay.com/feed/",
        ).forEach { assertTrue("a working feed was dropped: $it", it in configured) }
    }

    @Test fun bothLanguagesStillHaveEnoughSources() {
        assertTrue(TamilInfoStripRepo.configuredFeedUrls(tamil = true).size >= 6)
        assertTrue(TamilInfoStripRepo.configuredFeedUrls(tamil = false).size >= 10)
    }
}
