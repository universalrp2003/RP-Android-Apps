package com.universalrp.cleansweep.voice

import com.universalrp.cleansweep.data.NewsHeadline
import com.universalrp.cleansweep.data.NewsSpeechSanitizer
import org.junit.Assert.*
import org.junit.Test

class NewsPlaybackPlanTest {
    private fun story(title: String, spoken: String = "") =
        NewsHeadline("state", title, "Source", 1L, "https://example.com/news", spokenText = spoken)

    @Test fun emptySelectionHasNoIntroOrConsumptionMarker() {
        assertTrue(NewsPlaybackPlan.build(emptyList(), true, "Rain warning.").isEmpty())
    }
    @Test fun oneStoryCompletesOnlyAtItsFinalClip() {
        val plan = NewsPlaybackPlan.build(listOf(story("A complete headline about a new public service")), false)
        assertEquals(0, plan.last().completedHeadline)
        assertTrue(plan.dropLast(1).all { it.completedHeadline == null })
        assertTrue(plan.first().text.startsWith("Today's top news headlines."))
    }
    @Test fun allEightStoriesHaveSeparateExactCompletionBoundaries() {
        val items = (0..7).map { story("News story $it reports a distinct important development") }
        val plan = NewsPlaybackPlan.build(items, false)
        assertEquals((0..7).toList(), plan.mapNotNull { it.completedHeadline })
        assertEquals(8, plan.size)
        assertTrue(plan.last().text.contains("story 7"))
    }
    @Test fun longStoryPrefixIsNotMistakenForACompletedStory() {
        val plan = NewsPlaybackPlan.build(listOf(story("Detailed report ".repeat(35))), false)
        assertTrue(plan.size > 2)
        assertTrue(plan.dropLast(1).all { it.completedHeadline == null })
        assertEquals(listOf(0), plan.mapNotNull { it.completedHeadline })
        assertTrue(plan.all { it.text.length <= NewsSpeechSanitizer.MAX_HD_SYNTHESIS_CHARS })
    }
    @Test fun aLaterFailureCannotUndoAnEarlierCompletedBoundary() {
        val plan = NewsPlaybackPlan.build(listOf(story("First complete headline describing a real event"),
            story("Second long report ".repeat(25))), false)
        val prefix = plan.take(2).mapNotNull { it.completedHeadline }
        assertEquals(listOf(0), prefix)
    }
    @Test fun weatherLeadDoesNotCreateAnExtraStoryOrConsumeAPrefix() {
        val lead = "Severe weather warning. ".repeat(15)
        val plan = NewsPlaybackPlan.build(listOf(story("Today's important local headline about public transport")), false, lead)
        assertTrue(plan.first().text.startsWith("Severe weather warning."))
        assertEquals(listOf(0), plan.mapNotNull { it.completedHeadline })
        assertTrue(plan.dropLast(1).all { it.completedHeadline == null })
    }
    @Test fun validatedTranslationRatherThanEnglishSourceIsSpoken() {
        val plan = NewsPlaybackPlan.build(listOf(story("Rewilding project aims to restore peatland",
            "ஈரநிலங்களை மீட்டெடுக்க புதிய சுற்றுச்சூழல் திட்டம் தொடங்கப்பட்டுள்ளது")), true)
        assertTrue(plan.first().text.startsWith("இன்றைய முக்கியச் செய்திகள்."))
        assertFalse(plan.any { it.text.contains("Rewilding") })
        assertTrue(plan.last().text.contains("சுற்றுச்சூழல்"))
    }
    @Test fun mediaGateChecksOtherAudioBeforeStartingButNotItsOwnBetweenClipTail() {
        assertTrue(NewsPlaybackPlan.checkOtherMedia(false))
        assertFalse(NewsPlaybackPlan.checkOtherMedia(true))
    }
    // ---- v3.23: category transitions and a closing wrap-up ----

    private fun section(category: String, title: String) =
        NewsHeadline(category, title, "Source", System.currentTimeMillis(), "https://example.com/$category",
            spokenText = title)

    @Test fun everyBulletinEndsWithOneSpokenWrapUp() {
        val plan = NewsPlaybackPlan.build(listOf(section("state", "Chennai metro phase two work enters its final stage")), tamil = false)
        val spoken = plan.joinToString(" ") { it.text }
        assertTrue(spoken, spoken.endsWith(NewsPlaybackPlan.closing(false)))
        assertEquals(1, Regex(Regex.escape("That wraps up today's headlines.")).findAll(spoken).count())
    }

    @Test fun theWrapUpIsTamilWhenTheBulletinIsTamil() {
        val plan = NewsPlaybackPlan.build(listOf(section("state", "சென்னை மெட்ரோ இரண்டாம் கட்டப் பணிகள் நிறைவடைகின்றன")), tamil = true)
        val spoken = plan.joinToString(" ") { it.text }
        assertTrue(spoken, spoken.endsWith("இத்துடன் இன்றைய செய்தி அறிக்கை நிறைவடைகிறது."))
        assertTrue(spoken, spoken.startsWith("இன்றைய முக்கியச் செய்திகள்."))
    }

    @Test fun aSectionChangeIsAnnouncedOnceInItsOwnLanguage() {
        val plan = NewsPlaybackPlan.build(listOf(
            section("தமிழ்நாடு", "Chennai metro phase two construction enters its final stage"),
            section("இந்தியா", "Parliament passes the new urban housing bill this week"),
            section("சர்வதேசம்", "United Nations envoys resume talks on the border crisis"),
            section("அறிவியல்", "ISRO schedules its next commercial satellite launch this month"),
        ), tamil = true)
        val spoken = plan.joinToString(" ") { it.text }
        assertTrue(spoken, spoken.contains("அடுத்து இந்திய செய்திகள்."))
        assertTrue(spoken, spoken.contains("அடுத்து உலக செய்திகள்."))
        assertTrue(spoken, spoken.contains("அடுத்து அறிவியல் செய்திகள்."))
        assertFalse(spoken, spoken.contains("அடுத்து சைபர் செய்திகள்."))
    }

    @Test fun storiesInTheSameSectionAreNotInterruptedAndTheFirstNeedsNoCue() {
        val plan = NewsPlaybackPlan.build(listOf(
            section("இந்தியா", "Supreme Court hears arguments on the state tax dispute"),
            section("இந்தியா", "Reserve Bank keeps the repo rate unchanged for this quarter"),
        ), tamil = true)
        val spoken = plan.joinToString(" ") { it.text }
        // The opening line already says this is the news; a cue before story one would be noise, and a
        // cue between two stories of the same section would be a stutter.
        assertEquals(0, Regex(Regex.escape("அடுத்து இந்திய செய்திகள்.")).findAll(spoken).count())
    }

    @Test fun aTransitionNeverCreatesAnExtraStoryBoundary() {
        val items = listOf(
            section("இந்தியா", "Parliament passes the new urban housing bill this week"),
            section("சர்வதேசம்", "United Nations envoys resume talks on the border crisis"),
        )
        val plan = NewsPlaybackPlan.build(items, tamil = true)
        assertEquals(listOf(0, 1), plan.mapNotNull { it.completedHeadline })
        assertTrue(plan.all { it.text.length <= NewsSpeechSanitizer.MAX_HD_SYNTHESIS_CHARS })
    }

    @Test fun theFirstStoryNeverCarriesATransition() {
        val plan = NewsPlaybackPlan.build(listOf(section("சர்வதேசம்", "United Nations envoys resume talks on the border crisis right now")), tamil = true)
        assertFalse(plan.first().text.contains("அடுத்து"))
    }
}
