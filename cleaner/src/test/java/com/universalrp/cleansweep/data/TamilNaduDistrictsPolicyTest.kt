package com.universalrp.cleansweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

/**
 * v3.23 — every Tamil Nadu district is a state marker, and the owner's saved Home Place decides which
 * state stories are read first.
 *
 * Before this, only five cities were listed, so a Virudhunagar or Mayiladuthurai story carried no
 * state marker at all and was dropped as "uncertain" rather than filling the STATE quota.
 */
class TamilNaduDistrictsPolicyTest {
    // A neutral feed label: the district word in the text must be the only thing that can make the
    // story a STATE item, or the test would pass on the feed's own label.
    private fun story(title: String, description: String = "") =
        NewsHeadline("செய்திகள்", title, "Source", System.currentTimeMillis(), "https://example.com/a", description)

    @Test fun allThirtyEightDistrictsAreListed() {
        assertEquals("the state has 38 districts", 38, BalancedNewsPolicy.TN_DISTRICT_NAMES.size)
        assertEquals(38, BalancedNewsPolicy.TN_DISTRICT_NAMES.distinct().size)
    }

    @Test fun everyDistrictInEnglishIsAStateMarker() {
        BalancedNewsPolicy.TN_DISTRICT_NAMES.forEach { district ->
            val item = story("A $district development project clears final approval today")
            assertEquals("$district should be a STATE story", BalancedNewsPolicy.Category.STATE, BalancedNewsPolicy.category(item))
        }
    }

    @Test fun everyDistrictInTamilIsAStateMarker() {
        // The Tamil spellings are what a Tamil bulletin actually reads.
        val tamilNames = listOf(
            "அரியலூர்", "செங்கல்பட்டு", "சென்னை", "கோயம்புத்தூர்", "கடலூர்", "தருமபுரி", "திண்டுக்கல்", "ஈரோடு",
            "கள்ளக்குறிச்சி", "காஞ்சிபுரம்", "கன்னியாகுமரி", "கரூர்", "கிருஷ்ணகிரி", "மதுரை", "மயிலாடுதுறை",
            "நாகப்பட்டினம்", "நாமக்கல்", "நீலகிரி", "பெரம்பலூர்", "புதுக்கோட்டை", "இராமநாதபுரம்", "இராணிப்பேட்டை",
            "சேலம்", "சிவகங்கை", "தென்காசி", "தஞ்சாவூர்", "தேனி", "தூத்துக்குடி", "திருச்சிராப்பள்ளி", "திருநெல்வேலி",
            "திருப்பத்தூர்", "திருப்பூர்", "திருவள்ளூர்", "திருவண்ணாமலை", "திருவாரூர்", "வேலூர்", "விழுப்புரம்", "விருதுநகர்",
        )
        assertEquals(38, tamilNames.size)
        tamilNames.forEach { district ->
            // Deliberately no water / rain / forest words here: those are ENVIRONMENT markers and would
            // answer the assertion through the wrong rule.
            val item = story("$district மாவட்டத்தில் புதிய நூலகக் கட்டிடம் தொடங்கப்பட்டது")
            assertEquals("$district should be a STATE story", BalancedNewsPolicy.Category.STATE, BalancedNewsPolicy.category(item))
        }
    }

    @Test fun commonAlternateSpellingsAreCovered() {
        listOf("Trichy", "Tuticorin", "Ooty", "Kovai", "Nagercoil", "Tanjore", "Villupuram", "Kanchipuram", "Nellai").forEach { name ->
            val item = story("Officials review the $name bypass road alignment today")
            assertEquals("$name should be a STATE story", BalancedNewsPolicy.Category.STATE, BalancedNewsPolicy.category(item))
        }
    }

    @Test fun aStateMarkerIsNotConfusedWithAWholeWord() {
        // "Erode" the verb must not turn a geology story into Tamil Nadu news; the word-boundary rule
        // is what keeps the 38-district list from spraying false matches.
        val item = story("Scientists explain how coastal soil eroded faster after the cyclone")
        assertFalse(BalancedNewsPolicy.category(item) == BalancedNewsPolicy.Category.STATE)
    }

    // -------------------------------------------------------------- home place

    private val now = System.currentTimeMillis()
    private val zone: ZoneId = ZoneId.systemDefault()
    // One unique link per story on purpose: `select` de-duplicates by canonical link, and a shared
    // fixture link would silently drop candidates and make the ordering assertions meaningless.
    private var seq = 0
    private fun local(title: String) = NewsHeadline("செய்திகள்", title, "Source", now, "https://example.com/local-${seq++}", spokenText = title)
    private fun other(title: String) = NewsHeadline("செய்திகள்", title, "Distant Source", now, "https://example.com/away-${seq++}", spokenText = title)

    @Test fun aPlaceNameIsReducedToItsLocalityWords() {
        assertEquals(listOf("madurai"), BalancedNewsPolicy.homePlaceTerms("Madurai, Tamil Nadu 625001"))
        assertEquals(listOf("velachery", "chennai"), BalancedNewsPolicy.homePlaceTerms("Velachery, Chennai"))
        assertEquals(listOf("மதுரை"), BalancedNewsPolicy.homePlaceTerms("மதுரை"))
        assertTrue(BalancedNewsPolicy.homePlaceTerms("").isEmpty())
        assertTrue("a PIN alone is not a place", BalancedNewsPolicy.homePlaceTerms("625001").isEmpty())
    }

    @Test fun theHomePlaceMatchesItsOwnStoriesOnly() {
        val home = local("Madurai corporation begins a new storm-water drainage plan")
        val away = other("Salem steel plant workers win a revised wage settlement")
        assertTrue(BalancedNewsPolicy.isHomePlaceStory(home, "Madurai"))
        assertFalse(BalancedNewsPolicy.isHomePlaceStory(away, "Madurai"))
        assertFalse("no saved place means no boost", BalancedNewsPolicy.isHomePlaceStory(home, ""))
        assertFalse(BalancedNewsPolicy.isHomePlaceStory(away, "625001"))
    }

    private val districtCandidates = listOf(
        other("Salem steel plant workers win a revised wage settlement"),
        other("Erode textile exporters report a strong quarter of orders"),
        local("Virudhunagar fireworks unit accident case reaches final hearing"),
    )

    private fun selectWith(homePlace: String) =
        BalancedNewsPolicy.select(districtCandidates, emptySet(), emptyList(), false, now, zone, 0, homePlace = homePlace)

    @Test fun theSavedPlaceDecidesWhichStateStoryIsReadFirst() {
        // The whole feature in three lines: whoever lives in Virudhunagar hears Virudhunagar first,
        // and nobody's bulletin loses the other two district stories.
        assertEquals("Virudhunagar fireworks unit accident case reaches final hearing",
            selectWith("Virudhunagar").first().title)
        assertEquals("Salem steel plant workers win a revised wage settlement", selectWith("Salem").first().title)
        assertEquals("Erode textile exporters report a strong quarter of orders", selectWith("Erode").first().title)
        assertEquals("a home match reorders, it never discards", 3, selectWith("Virudhunagar").size)
    }

    @Test fun withoutASavedPlaceTheOldOrderingStands() {
        assertEquals("Salem steel plant workers win a revised wage settlement", selectWith("").first().title)
        assertEquals(3, selectWith("").size)
    }

    @Test fun aHomePlaceNeverBorrowSlotsFromAnotherCategory() {
        // Boosting is an ordering rule inside STATE. The quotas are ceilings, not a target to pad, so
        // a home match must not push a science story out or claim a science slot for itself.
        val science = NewsHeadline("செய்திகள்", "Isro launches a new earth observation satellite into orbit",
            "Space Source", now, "https://example.com/science",
            spokenText = "Isro launches a new earth observation satellite into orbit")
        val candidates = listOf(local("Madurai temple festival draws record crowds this year"), science)
        val withHome = BalancedNewsPolicy.select(candidates, emptySet(), emptyList(), false, now, zone, 0, homePlace = "Madurai")
        assertEquals(BalancedNewsPolicy.Category.STATE, BalancedNewsPolicy.category(withHome.first()))
        val withoutHome = BalancedNewsPolicy.select(candidates, emptySet(), emptyList(), false, now, zone, 0)
        assertEquals(withHome.map { it.title }, withoutHome.map { it.title })
        assertTrue(withoutHome.any { BalancedNewsPolicy.category(it) == BalancedNewsPolicy.Category.SCIENCE })
    }
}
