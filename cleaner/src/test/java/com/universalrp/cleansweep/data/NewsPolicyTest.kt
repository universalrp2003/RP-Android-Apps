package com.universalrp.cleansweep.data

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class NewsPolicyTest {
    private val now = Instant.parse("2026-10-11T12:00:00Z").toEpochMilli()
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun item(title: String = "தமிழ்நாட்டில் புதிய செய்தி அறிவிப்பு", time: Long = now - 60_000, link: String = "https://example.org/news/1") =
        NewsHeadline("செய்தி", title, "Publisher", time, link)

    @Test fun rfcPublicationTimeHasAnActualYearAndOffset() {
        assertEquals(Instant.parse("2026-10-11T07:30:00Z").toEpochMilli(), NewsPolicy.publicationTime("Sun, 11 Oct 2026 13:00:00 +0530")!!)
    }
    @Test fun atomPublicationTimesSupportIsoOffsets() {
        assertEquals(Instant.parse("2026-10-11T07:30:00Z").toEpochMilli(), NewsPolicy.publicationTime("2026-10-11T13:00:00+05:30")!!)
        assertEquals(now, NewsPolicy.publicationTime("2026-10-11T12:00:00Z")!!)
    }
    @Test fun missingInvalidAndYearlessDatesNeverBecomeToday() {
        for (date in listOf("", "இன்று", "recent", "9/10", "bad date")) assertNull(NewsPolicy.publicationTime(date))
    }
    @Test fun yesterdayAndTwoDaysOldAreExcludedEvenIfFetchedNow() {
        assertEquals(1, NewsPolicy.today(listOf(item(), item("நேற்றைய பழைய செய்தி தகவல்", now - 86_400_000), item("இரண்டு நாள் பழைய செய்தி", now - 172_800_000)), now, zone).size)
    }
    @Test fun todayMeansThePhonesLocalTimezoneNotTheFeedOrUtcDay() {
        val published = Instant.parse("2026-10-10T20:00:00Z").toEpochMilli()
        assertTrue(NewsPolicy.isToday(published, now, zone))
        assertFalse(NewsPolicy.isToday(published, now, ZoneId.of("UTC")))
    }
    @Test fun futureTimestampsAndZeroAreNotFreshEvidence() {
        assertFalse(NewsPolicy.isToday(now + 1, now, zone)); assertFalse(NewsPolicy.isToday(0, now, zone))
    }
    @Test fun trackingAndFragmentVariantsDoNotRepeatAnArticle() {
        val items = listOf(item(link = "https://example.org/news/1?utm_source=feed#top"), item("மாறிய தலைப்புடன் அதே செய்தி", link = "https://example.org/news/1?fbclid=123"))
        assertEquals(1, NewsPolicy.today(items, now, zone).size)
    }
    @Test fun normalizedTamilTitlesDeduplicateAcrossPublishers() {
        val items = listOf(item(), item("தமிழ்நாட்டில் புதிய செய்தி அறிவிப்பு!", link = "https://second.org/news"))
        assertEquals(1, NewsPolicy.today(items, now, zone).size)
    }
    @Test fun newestDuplicateWinsAndNoCallerOrderAssumptionIsNeeded() {
        val old = item(time = now - 120_000); val newer = item(time = now - 1_000, link = "https://new.org/news")
        assertEquals(newer, NewsPolicy.today(listOf(old, newer), now, zone).single())
    }
    @Test fun emptyShortOrNonTamilHeadlinesCannotFillTheTamilNewsBanner() {
        assertTrue(NewsPolicy.today(listOf(item(""), item("செய்தி"), item("English placeholder")), now, zone).isEmpty())
    }
    @Test fun rssParsesPublishedHeadlinesAndOnlyKnownPublisherSuffixes() {
        val xml = """<rss><channel><item><title>தமிழ்நாடு புதிய செய்தி - Publisher</title><link>https://example.org/a</link><pubDate>Sun, 11 Oct 2026 10:00:00 GMT</pubDate></item></channel></rss>"""
        val result = NewsPolicy.parseFeed(xml, "செய்தி", "Publisher").single()
        assertEquals("தமிழ்நாடு புதிய செய்தி", result.title)
        assertEquals("தமிழ்நாடு - முக்கிய புதிய அறிவிப்பு", NewsPolicy.cleanTitle("தமிழ்நாடு - முக்கிய புதிய அறிவிப்பு", "Publisher"))
    }
    @Test fun atomUpdatedAndFeedBuildDatesDoNotPretendToBePublicationDates() {
        val xml = """<feed xmlns="http://www.w3.org/2005/Atom"><updated>2026-10-11T10:00:00Z</updated><entry><title>புதிய தமிழ்நாடு செய்தி அறிவிப்பு</title><link href="https://example.org/a"/><published>2026-10-11T09:00:00Z</published></entry><entry><title>பழைய செய்தி புதுப்பிக்கப்பட்டது</title><link href="https://example.org/b"/><updated>2026-10-11T10:00:00Z</updated></entry></feed>"""
        assertEquals(1, NewsPolicy.parseFeed(xml, "செய்தி", "Source").size)
    }
    @Test fun unsafeEntitiesUrlsOversizeAndMalformedXmlFailClosed() {
        assertTrue(NewsPolicy.parseFeed("<!DOCTYPE rss [<!ENTITY x SYSTEM 'file:///secret'>]><rss/>", "", "").isEmpty())
        assertTrue(NewsPolicy.parseFeed("x".repeat(NewsPolicy.MAX_FEED_CHARS + 1), "", "").isEmpty())
        assertTrue(NewsPolicy.parseFeed("<rss><broken>", "", "").isEmpty())
        assertNull(NewsPolicy.canonicalLink("javascript:alert(1)")); assertNull(NewsPolicy.canonicalLink("https://user:password@example.org/a"))
    }
    @Test fun boundedPoolAndShownQueueDoNotAutomaticallyCycleOldHeadlines() {
        val list = (1..120).map { item("தமிழ்நாடு புதிய செய்தி அறிவிப்பு எண் $it", now - it * 1_000, "https://example.org/$it") }
        val today = NewsPolicy.today(list, now, zone)
        assertEquals(NewsPolicy.MAX_ITEMS, today.size)
        assertEquals(today.first(), NewsPolicy.nextUnseen(today, emptySet()))
        assertNull(NewsPolicy.nextUnseen(today, today.map { it.key }.toSet()))
    }
    @Test fun namedHtmlEntitiesInHeadlinesAreDecoded() {
        assertEquals("R&D செய்தித் தலைப்பு", NewsPolicy.cleanTitle("R&amp;D செய்தித் தலைப்பு", ""))
        assertEquals("“முக்கிய” செய்தி", NewsPolicy.cleanTitle("&ldquo;முக்கிய&rdquo; செய்தி", ""))
        assertEquals("India–Pakistan — வழிமுறை", NewsPolicy.cleanTitle("India&ndash;Pakistan &mdash; வழிமுறை", ""))
        assertEquals("Café செய்தி", NewsPolicy.cleanTitle("Caf&eacute; செய்தி", ""))
    }
    @Test fun numericAndHexEntitiesAreDecoded() {
        assertEquals("It's 100% செய்தி", NewsPolicy.cleanTitle("It&#39;s 100% செய்தி", ""))
        assertEquals("Quotes “x” செய்தி", NewsPolicy.cleanTitle("Quotes &#x201C;x&#x201D; செய்தி", ""))
        assertEquals("Café செய்தி", NewsPolicy.cleanTitle("Caf&#233; செய்தி", ""))
    }
    @Test fun nbspAndUnicodeSpacesCollapseToPlainSpaces() {
        assertEquals("a b செய்தி", NewsPolicy.cleanTitle("a&nbsp;b செய்தி", ""))
    }
    @Test fun unknownOrOutOfRangeEntitiesAreLeftIntact() {
        assertEquals("&bogus; செய்தி", NewsPolicy.cleanTitle("&bogus; செய்தி", ""))
        assertEquals("&#xFFFFFF; செய்தி", NewsPolicy.cleanTitle("&#xFFFFFF; செய்தி", ""))
        assertEquals("&#xD800; செய்தி", NewsPolicy.cleanTitle("&#xD800; செய்தி", ""))
    }
    @Test fun entityDecodingIsSinglePassSoAmpersandSequencesDoNotCollapse() {
        // "&amp;lt;" is the escaped literal "&lt;"; a single pass yields "&lt;", never "<".
        assertEquals("&lt;b&gt; செய்தி", NewsPolicy.cleanTitle("&amp;lt;b&amp;gt; செய்தி", ""))
    }
    @Test fun literalAngleBracketsSurviveSoComparisonHeadlinesAreNotMangled() {
        // Entities decode AFTER tag-stripping, so a decoded "<" is never treated as a tag.
        assertEquals("5 < 10 செய்தி", NewsPolicy.cleanTitle("5 &lt; 10 செய்தி", ""))
    }
    @Test fun rssDoubleEncodedEntitiesDecodeToReadableHeadlines() {
        val xml = """<rss><channel><item><title>R&amp;amp;D செலவு அதிகரிப்பு</title><link>https://example.org/a</link><pubDate>Sun, 11 Oct 2026 10:00:00 GMT</pubDate></item></channel></rss>"""
        assertEquals("R&D செலவு அதிகரிப்பு", NewsPolicy.parseFeed(xml, "செய்தி", "Publisher").single().title)
    }
    @Test fun decodeEntitiesHandlesMixedReferencesDirectly() {
        assertEquals("A & B < C > D", NewsPolicy.decodeEntities("A &amp; B &lt; C &gt; D"))
        assertEquals("‘q’ “r” … — ", NewsPolicy.decodeEntities("&lsquo;q&rsquo; &ldquo;r&rdquo; &hellip; &mdash; "))
    }

    // The queued 2.61 polish item asked for numeric references specifically, including an astral-plane
    // one. Decimal, hexadecimal and upper-case-X forms all have to reach the banner as real characters,
    // because a headline shown as "&#x1f537; கப்பல் துறை" is the bug the owner reported.
    @Test fun numericReferencesDecodeIncludingAstralPlaneCodePoints() {
        assertEquals("’", NewsPolicy.decodeEntities("&#8217;"))
        assertEquals("🔷", NewsPolicy.decodeEntities("&#x1f537;"))
        assertEquals("🔷", NewsPolicy.decodeEntities("&#X1F537;"))
        assertEquals("🔷 கப்பல் துறை", NewsPolicy.decodeEntities("&#x1f537; கப்பல் துறை"))
    }

    @Test fun numericReferencesReachTheHeadlineThroughParsing() {
        val xml = "<rss><channel><item><title>&#x1f537; கப்பல் துறை அறிவிப்பு வெளியீடு</title>" +
            "<link>https://example.org/b</link><pubDate>Sun, 11 Oct 2026 10:00:00 GMT</pubDate></item></channel></rss>"
        assertEquals("🔷 கப்பல் துறை அறிவிப்பு வெளியீடு", NewsPolicy.parseFeed(xml, "செய்தி", "Publisher").single().title)
    }

    // Out-of-range, control and lone-surrogate references must be left exactly as the publisher wrote
    // them. Substituting something plausible, or emitting half a surrogate pair, would be worse than
    // the unreadable text: the headline would no longer be what the publisher published.
    @Test fun unrepresentableReferencesAreLeftUntouched() {
        assertEquals("&#xD800;", NewsPolicy.decodeEntities("&#xD800;"))
        assertEquals("&#x110000;", NewsPolicy.decodeEntities("&#x110000;"))
        assertEquals("&#0;", NewsPolicy.decodeEntities("&#0;"))
        assertEquals("&#; &#x; &#99999999999;", NewsPolicy.decodeEntities("&#; &#x; &#99999999999;"))
        assertEquals("&notaknownentity;", NewsPolicy.decodeEntities("&notaknownentity;"))
    }

    // One pass only. A feed that double-encodes gets one level unwrapped and stays visibly escaped
    // rather than collapsing into markup that cleanTitle would then have to strip.
    @Test fun decodingIsASinglePassAndNeverReScansItsOwnOutput() {
        assertEquals("&#8217;", NewsPolicy.decodeEntities("&amp;#8217;"))
        assertEquals("<", NewsPolicy.decodeEntities("&lt;"))
    }
}
