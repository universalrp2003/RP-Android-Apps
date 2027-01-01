package com.universalrp.cleansweep.voice

import com.universalrp.cleansweep.data.NewsHeadline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** v3.23 — the "which story am I hearing" tracker behind Stop / Skip next / Open article. */
class NewsPlaybackProgressTest {
    private fun story(title: String, link: String) =
        NewsHeadline("state", title, "Source", 1L, link, spokenText = title)
    private val batch = listOf(story("First story about the city water supply", "https://a.example/1"),
        story("Second story about the new ring road project", "https://b.example/2"),
        story("Third story about the school grant scheme", "https://c.example/3"))

    /** Story two is long enough to need two HD clips, exactly like a real bulletin. */
    private fun plan() = NewsPlaybackPlan.build(batch, tamil = false)

    @Before fun reset() { NewsPlaybackProgress.finish() }

    @Test fun nothingIsReadingBeforeABulletinStarts() {
        assertFalse(NewsPlaybackProgress.state.value.reading)
        assertNull(NewsPlaybackProgress.state.value.current)
        assertEquals(-1, NewsPlaybackProgress.nextStoryClip())
    }

    @Test fun theFirstClipBelongsToTheFirstStory() {
        NewsPlaybackProgress.start(plan(), batch, manual = true)
        assertEquals(0, NewsPlaybackProgress.state.value.storyIndex)
        assertEquals("First story about the city water supply", NewsPlaybackProgress.state.value.current?.title)
        assertEquals(3, NewsPlaybackProgress.state.value.totalStories)
    }

    @Test fun skipNextJumpsPastEveryClipOfTheCurrentStory() {
        val plan = NewsPlaybackPlan.build(listOf(
            story("Short lead headline for the morning bulletin", "https://a.example/1"),
            story(("A long district report about flood relief that needs more than one clip to speak. ").repeat(6), "https://b.example/2"),
            story("Third story about the school grant scheme", "https://c.example/3"),
        ), tamil = false)
        assertTrue("the middle story must actually span several clips for this test",
            plan.count { it.completedHeadline == 1 } == 1 && plan.size > 3)
        NewsPlaybackProgress.start(plan, batch, manual = true)
        val target = NewsPlaybackProgress.nextStoryClip()
        assertTrue(target > 0)
        assertEquals(plan.indexOfFirst { it.completedHeadline == 0 } + 1, target)
    }

    @Test fun advancingClipsWalksThroughTheStoriesInOrder() {
        val plan = plan()
        NewsPlaybackProgress.start(plan, batch, manual = false)
        val seen = mutableListOf(NewsPlaybackProgress.state.value.storyIndex)
        plan.forEachIndexed { index, _ ->
            NewsPlaybackProgress.clipCompleted(index)
            seen.add(NewsPlaybackProgress.state.value.storyIndex)
        }
        // One clip per story here: completing clip N moves the card to story N+1, and the last clip
        // leaves no story current at all, which is what hides the controls again.
        assertEquals(listOf(0, 1, 2, -1), seen)
        assertFalse(NewsPlaybackProgress.state.value.reading)
    }

    @Test fun theLastClipEndsTheReadingState() {
        val plan = plan()
        NewsPlaybackProgress.start(plan, batch, manual = true)
        NewsPlaybackProgress.clipCompleted(plan.lastIndex)
        assertFalse(NewsPlaybackProgress.state.value.reading)
        assertEquals(-1, NewsPlaybackProgress.nextStoryClip())
    }

    @Test fun theFinalStoryCannotBeSkippedForward() {
        val plan = plan()
        NewsPlaybackProgress.start(plan, batch, manual = true)
        NewsPlaybackProgress.jumpedTo(plan.indexOfFirst { it.completedHeadline == 1 } + 1)
        assertEquals(2, NewsPlaybackProgress.state.value.storyIndex)
        assertEquals(-1, NewsPlaybackProgress.nextStoryClip())
        assertFalse(NewsPlaybackProgress.state.value.canSkip)
    }

    @Test fun finishClearsEverythingSoAStaleCardCannotOfferDeadControls() {
        NewsPlaybackProgress.start(plan(), batch, manual = true)
        NewsPlaybackProgress.finish()
        assertFalse(NewsPlaybackProgress.state.value.reading)
        assertEquals(0, NewsPlaybackProgress.state.value.totalStories)
        assertNull(NewsPlaybackProgress.state.value.current)
    }

    @Test fun aDisasterTailAfterTheHeadlinesReportsNoArticleToOpen() {
        val plan = plan() + NewsPlaybackPlan.Part("Cyclone warning text follows.")
        NewsPlaybackProgress.start(plan, batch, manual = false)
        NewsPlaybackProgress.jumpedTo(plan.lastIndex)
        assertEquals(-1, NewsPlaybackProgress.state.value.storyIndex)
        assertNull(NewsPlaybackProgress.state.value.current)
    }

    @Test fun theGuardOnlyWaitsWhenBothSwitchesSaySo() {
        assertEquals("headphones", NewsHeadlinesVoiceWatcher.headphonesGuard(headphonesOnly = true, headphonesConnected = false))
        assertNull(NewsHeadlinesVoiceWatcher.headphonesGuard(headphonesOnly = true, headphonesConnected = true))
        assertNull(NewsHeadlinesVoiceWatcher.headphonesGuard(headphonesOnly = false, headphonesConnected = false))
        assertNull(NewsHeadlinesVoiceWatcher.headphonesGuard(headphonesOnly = false, headphonesConnected = true))
    }
}
