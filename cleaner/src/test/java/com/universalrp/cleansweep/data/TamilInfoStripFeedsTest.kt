package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import com.universalrp.weather.WeatherPlaceCandidate
import org.junit.Test
import java.net.URLDecoder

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

    // v3.23 review: the saved Home Place now buys its own request rather than only a reorder of
    // statewide stories. These three pin the feed it adds — and that it adds nothing at all when no
    // place is saved, so a fresh install fetches exactly what it fetched before.

    @Test fun theSavedPlaceAddsOneGoogleNewsSearchFeed() {
        val place = WeatherPlaceCandidate("Anna Nagar", "Chennai, Tamil Nadu", "600020", 13.0827, 80.2100)
        val tamil = TamilInfoStripRepo.localPlaceFeeds(place, tamil = true)
        val english = TamilInfoStripRepo.localPlaceFeeds(place, tamil = false)
        assertEquals(1, tamil.size)
        assertEquals(1, english.size)
        assertEquals("தமிழ்நாடு", tamil.first().first)
        assertEquals("Tamil Nadu", english.first().first)
        assertTrue("aggregator label must be checked like the other Google feeds",
            tamil.first().second.startsWith("Google News"))
        assertTrue(tamil.first().third, "சென்னை" in URLDecoder.decode(tamil.first().third, "UTF-8"))
        assertTrue(english.first().third, english.first().third.contains("Chennai"))
        // The freshness window, read back out of the encoding: `when:2d` goes on the wire as
        // `when%3A2d`, because the query is a percent-encoded parameter and not raw text.
        assertTrue(english.first().third, URLDecoder.decode(english.first().third, "UTF-8").contains("when:2d"))
        assertTrue(tamil.first().third, tamil.first().third.endsWith("&hl=ta&gl=IN&ceid=IN:ta"))
        assertFalse(tamil.first().third, tamil.first().third.contains(" "))
    }

    @Test fun noSavedPlaceMeansNoExtraFeed() {
        assertTrue(TamilInfoStripRepo.localPlaceFeeds(null, tamil = true).isEmpty())
        // A place with no usable coordinates and no district in its name is not local news either.
        assertTrue(TamilInfoStripRepo.localPlaceFeeds(
            WeatherPlaceCandidate("12B, Secretariat Road", "", "", 0.0, 0.0), tamil = false).isEmpty())
        // The static configured list is untouched: the local feed is built per fetch, per owner.
        assertFalse(TamilInfoStripRepo.configuredFeedUrls(tamil = true).any { "when:2d" in it })
    }

    @Test fun theLocalFeedGoesThroughTheSameBackoffList() {
        // The feed is a normal entry in the list handed to the fetcher, which is what makes the
        // six-hour cooldown, the shared deadline and the trusted-publisher rule apply to it as well.
        val place = WeatherPlaceCandidate("Peelam", "Coimbatore", "641004", 10.9841, 76.9510)
        val local = TamilInfoStripRepo.localPlaceFeeds(place, tamil = true)
        val url = local.single().third
        val others = TamilInfoStripRepo.configuredFeedUrls(tamil = true).take(3)
        val pool = listOf(url) + others
        val cooling = mapOf(url to FeedBackoffPolicy.State(failures = 2, cooldownUntilMs = System.currentTimeMillis() + 6L * 3_600_000L))
        val ready = FeedBackoffPolicy.select(pool, cooling, System.currentTimeMillis())
        assertFalse("a cooling local feed still got fetched", url in ready)
        assertEquals(others, ready)
        // Once the cooldown expires the same place is asked again, and a healthy list asks every time.
        val expired = mapOf(url to FeedBackoffPolicy.State(failures = 2, cooldownUntilMs = System.currentTimeMillis() - 1_000L))
        assertEquals(pool, FeedBackoffPolicy.select(pool, expired, System.currentTimeMillis()))
    }
}
