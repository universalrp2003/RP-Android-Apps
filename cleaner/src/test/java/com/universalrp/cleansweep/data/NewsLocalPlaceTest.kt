package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

/**
 * v3.23 — the saved Home Place has to buy the owner an actual local fetch, not just a reorder of
 * statewide stories. Pinned here: the district lookup, the query both scripts produce, and the exact
 * shape of the Google News search URL, because `hl`, `ceid` and the `when:2d` window are what decide
 * whether a Tamil read searches the Tamil index.
 */
class NewsLocalPlaceTest {
    @Test fun everyDistrictHasACentreAndNothingElse() {
        assertEquals(
            BalancedNewsPolicy.TN_DISTRICT_NAMES.sorted(),
            NewsLocalPlace.TN_DISTRICT_CENTRES.keys.sorted(),
        )
        assertEquals(38, NewsLocalPlace.TN_DISTRICT_CENTRES.size)
        NewsLocalPlace.TN_DISTRICT_CENTRES.forEach { (district, centre) ->
            assertTrue("$district latitude outside Tamil Nadu", centre.first in 7.9..13.7)
            assertTrue("$district longitude outside Tamil Nadu", centre.second in 76.0..80.6)
        }
    }

    @Test fun theTermListStillGroupsIntoThirtyEightDistricts() {
        val groups = NewsLocalPlace.groupedDistrictTerms()
        assertEquals(BalancedNewsPolicy.TN_DISTRICT_NAMES, groups.keys.toList())
        // Each group opens with the district's own English spelling; the Tamil one is inside it.
        groups.forEach { (district, terms) ->
            assertEquals(district.lowercase(), terms.first())
            assertTrue("$district has no Tamil spelling in its group", terms.any { it.any { c -> c.code > 127 } })
        }
    }

    @Test fun everyDistrictHasATamilSpellingForTheQuery() {
        assertEquals(
            BalancedNewsPolicy.TN_DISTRICT_NAMES.sorted(),
            NewsLocalPlace.TN_DISTRICT_TAMIL.keys.sorted(),
        )
        NewsLocalPlace.TN_DISTRICT_TAMIL.forEach { (district, tamil) ->
            assertTrue("$district tamil spelling is not Tamil", tamil.any { it.code in 0x0B80..0x0BFF })
        }
        assertEquals("மதுரை", NewsLocalPlace.TN_DISTRICT_TAMIL["Madurai"])
        assertEquals("திருச்சிராப்பள்ளி", NewsLocalPlace.TN_DISTRICT_TAMIL["Tiruchirappalli"])
    }

    @Test fun aSavedPlaceMapsToItsOwnDistrict() {
        assertEquals("Chennai", NewsLocalPlace.nearestDistrict(13.0827, 80.2100))           // Anna Nagar
        assertEquals("Tiruchirappalli", NewsLocalPlace.nearestDistrict(10.7905, 78.7047))
        assertEquals("Madurai", NewsLocalPlace.nearestDistrict(9.9200, 78.1100))             // Goripalayam
        assertEquals("Nilgiris", NewsLocalPlace.nearestDistrict(11.4064, 76.6932))           // Ooty
        assertEquals("Kanyakumari", NewsLocalPlace.nearestDistrict(8.1969, 77.4514))         // Nagercoil
        assertEquals("Thoothukudi", NewsLocalPlace.nearestDistrict(8.7642, 78.1348))         // Tuticorin
        assertEquals("Coimbatore", NewsLocalPlace.nearestDistrict(11.0168, 76.9558))
    }

    @Test fun aPlaceOutsideTamilNaduHasNoDistrict() {
        // The radius is the whole point: an owner who saved Bengaluru must not be told their local
        // news is Krishnagiri's, and a place saved without coordinates sits at 0,0 in some stores.
        assertNull(NewsLocalPlace.nearestDistrict(28.6139, 77.2090))
        assertNull(NewsLocalPlace.nearestDistrict(19.0760, 72.8777))
        assertNull(NewsLocalPlace.nearestDistrict(0.0, 0.0))
        assertNull(NewsLocalPlace.nearestDistrict(null, 79.0))
        assertNull(NewsLocalPlace.nearestDistrict(Double.NaN, 79.0))
        assertNull(NewsLocalPlace.districtFor("Some Street", "", 0.0, 0.0))
    }

    @Test fun coordinatesWinOverATypedLabel() {
        // A saved place whose name says one district and whose coordinates are another was geocoded,
        // so the coordinates are the fact and the name is a label the owner typed.
        val place = NewsLocalPlace.districtFor("Chennai", "Tamil Nadu", 9.9252, 78.1198)
        assertEquals("Madurai", place)
    }

    @Test fun theNameIsUsedWhenThereAreNoCoordinates() {
        assertEquals("Thoothukudi", NewsLocalPlace.districtFor("Tuticorin", "", null, null))
        assertEquals("Coimbatore", NewsLocalPlace.districtFor("கோவை", "", 0.0, 0.0))
        assertEquals("Tiruchirappalli", NewsLocalPlace.districtFor("Trichy", "Tamil Nadu 620001", 0.0, 0.0))
        assertEquals("Madurai", NewsLocalPlace.districtFor("மதுரை", "", null, null))
        // A word that merely contains a district name is not that district.
        assertNull(NewsLocalPlace.namedDistrict("the eroded cliff path"))
    }

    @Test fun theQueryNamesThePlaceAndItsDistrictInOneScript() {
        assertEquals("Anna Nagar Chennai", NewsLocalPlace.queryFor("Anna Nagar", "", 13.0827, 80.2100, false))
        assertEquals("அண்ணா நகர் சென்னை", NewsLocalPlace.queryFor("அண்ணா நகர்", "", 13.0827, 80.2100, true))
        // A place whose name is already the district is not said twice.
        assertEquals("Madurai", NewsLocalPlace.queryFor("Madurai", "", 9.9252, 78.1198, false))
        assertEquals("மதுரை", NewsLocalPlace.queryFor("மதுரை", "", 9.9252, 78.1198, true))
        assertEquals("", NewsLocalPlace.queryFor("", "", 28.6139, 77.2090, false))
    }

    @Test fun theFeedIsABoundedGoogleNewsSearch() {
        val feed = NewsLocalPlace.feed("Madurai", false)!!
        assertEquals("Tamil Nadu", feed.first)
        assertTrue(feed.second, feed.second.startsWith("Google News"))
        assertTrue(feed.third, feed.third.startsWith("https://news.google.com/rss/search?q="))
        val query = URLDecoder.decode(feed.third.substringAfter("q=").substringBefore("&"), "UTF-8")
        assertEquals("Madurai when:${NewsLocalPlace.FRESHNESS_DAYS}d", query)
        assertTrue(feed.third, feed.third.endsWith("&hl=en-IN&gl=IN&ceid=IN:en"))
        assertFalse("a space would break the request", feed.third.contains(" "))
    }

    @Test fun theTamilFeedSearchesTheTamilIndex() {
        val feed = NewsLocalPlace.feed("மதுரை", true)!!
        assertTrue(feed.third, feed.third.endsWith("&hl=ta&gl=IN&ceid=IN:ta"))
        assertTrue(feed.third, !feed.third.contains("en-IN"))
        // Tamil characters are percent-encoded, never pasted raw into a URL.
        assertFalse(feed.third.substringAfter("q=").substringBefore("&").any { it.code in 0x0B80..0x0BFF })
        assertEquals("மதுரை when:2d", URLDecoder.decode(feed.third.substringAfter("q=").substringBefore("&"), "UTF-8"))
        assertNull(NewsLocalPlace.feed("   ", tamil = false))
        assertTrue(NewsLocalPlace.feedsFor("", "", 0.0, 0.0, true).isEmpty())
    }

    @Test fun theLocalFeedIsWhatThePolicyAlreadyMatchesOn() {
        // Every district name, in either script, has to be a term BalancedNewsPolicy recognises as
        // Tamil Nadu. The feed's own category label is the fallback, so a story about Karur or கரூர்
        // reaches the STATE quota even when the publisher filed it under something generic.
        val districts = NewsLocalPlace.TN_DISTRICT_CENTRES.keys.toList() + NewsLocalPlace.TN_DISTRICT_TAMIL.values
        districts.forEach { district ->
            val item = NewsHeadline("Tamil Nadu", "$district corporation begins a road widening project",
                "Source", System.currentTimeMillis(), "https://example.com/local")
            assertEquals("$district was not classified as a Tamil Nadu story",
                BalancedNewsPolicy.Category.STATE, BalancedNewsPolicy.category(item))
        }
        // A Tamil home place gives Tamil terms, which is what a Tamil bulletin's stories are written in.
        assertEquals(listOf("anna", "nagar", "chennai"), BalancedNewsPolicy.homePlaceTerms("Anna Nagar Chennai"))
        val terms = BalancedNewsPolicy.homePlaceTerms("அண்ணா நகர் சென்னை")
        assertTrue(terms.joinToString("|"), terms.contains("சென்னை"))
        val local = NewsHeadline("Tamil Nadu", "Chennai metro work reaches its final stage", "Source",
            System.currentTimeMillis(), "https://example.com/m")
        val other = NewsHeadline("Tamil Nadu", "Madurai temple festival draws large crowds", "Source",
            System.currentTimeMillis(), "https://example.com/o")
        assertTrue(BalancedNewsPolicy.isHomePlaceStory(local, terms = listOf("chennai")))
        assertFalse(BalancedNewsPolicy.isHomePlaceStory(other, terms = listOf("chennai")))
        // The story that names the saved district goes first inside the STATE quota.
        val picked = BalancedNewsPolicy.select(
            // "other" is deliberately the newer of the two: recency must lose to locality here.
            listOf(other, local), emptySet(), emptyList(), false, System.currentTimeMillis(),
            java.time.ZoneId.of("Asia/Kolkata"), 0, homePlace = "Anna Nagar Chennai",
        )
        assertEquals(local.title, picked.first().title)
    }
}
