package com.universalrp.cleansweep.voice

import android.content.Context
import androidx.work.Configuration
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.universalrp.cleansweep.data.NewsHeadline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * v3.23 — today's read batch, which is what makes "Replay today's read news" possible, and the
 * earphones-only switch that decides when an automatic bulletin is allowed to speak at all.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class NewsReadBatchTest {
    private val c: Context get() = RuntimeEnvironment.getApplication()
    private val morning = 1_700_000_000_000L

    private fun story(index: Int) = NewsHeadline("state", "Headline number $index about a civic project today",
        "Source $index", morning, "https://example.com/$index", description = "Summary $index",
        spokenText = "Spoken headline $index about a civic project")

    @Before fun clean() {
        c.getSharedPreferences("cleansweep_news_voice", Context.MODE_PRIVATE).edit().clear().commit()
        NewsHeadlinesVoiceWatcher.clockMs = { morning }
        // Saving the earphones-only switch reschedules the due-check worker, so the test runtime has
        // to provide one (the app disables the default WorkManager initializer in its manifest).
        WorkManagerTestInitHelper.initializeTestWorkManager(c, Configuration.Builder().setExecutor(SynchronousExecutor()).build())
    }

    @Test fun nothingIsOfferedBeforeTheFirstRead() {
        assertTrue(NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = true).isEmpty())
        assertFalse(NewsHeadlinesVoiceWatcher.canReplayToday(c, tamil = true))
    }

    @Test fun aCompletedStoryIsRememberedWithTheFieldsReplayNeeds() {
        NewsHeadlinesVoiceWatcher.recordReadBatch(c, listOf(story(1)), tamil = true, nowMs = morning)
        val stored = NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = true, nowMs = morning)
        assertEquals(1, stored.size)
        assertEquals(story(1).title, stored.first().title)
        assertEquals(story(1).link, stored.first().link)
        assertEquals(story(1).source, stored.first().source)
        assertEquals(story(1).category, stored.first().category)
        assertEquals(story(1).description, stored.first().description)
        assertTrue(NewsHeadlinesVoiceWatcher.canReplayToday(c, tamil = true, nowMs = morning))
    }

    @Test fun theBatchIsPerLanguageSoAReplaySpeaksTheSameWords() {
        NewsHeadlinesVoiceWatcher.recordReadBatch(c, listOf(story(1)), tamil = true, nowMs = morning)
        assertTrue(NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = false, nowMs = morning).isEmpty())
        NewsHeadlinesVoiceWatcher.recordReadBatch(c, listOf(story(2)), tamil = false, nowMs = morning)
        assertEquals(1, NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = true, nowMs = morning).size)
        assertEquals(1, NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = false, nowMs = morning).size)
    }

    @Test fun repeatedReadsDoNotDuplicateAStory() {
        NewsHeadlinesVoiceWatcher.recordReadBatch(c, listOf(story(1), story(2)), tamil = true, nowMs = morning)
        NewsHeadlinesVoiceWatcher.recordReadBatch(c, listOf(story(2)), tamil = true, nowMs = morning)
        assertEquals(2, NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = true, nowMs = morning).size)
    }

    @Test fun yesterdayIsForgottenEntirely() {
        NewsHeadlinesVoiceWatcher.recordReadBatch(c, listOf(story(1)), tamil = true, nowMs = morning)
        val tomorrow = morning + 24L * 60L * 60L * 1000L
        assertTrue(NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = true, nowMs = tomorrow).isEmpty())
        assertFalse(NewsHeadlinesVoiceWatcher.canReplayToday(c, tamil = true, nowMs = tomorrow))
    }

    @Test fun theStoredBatchIsBoundedSoTheFileCannotGrowForever() {
        (1..40).forEach { NewsHeadlinesVoiceWatcher.recordReadBatch(c, listOf(story(it)), tamil = true, nowMs = morning) }
        val stored = NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = true, nowMs = morning)
        assertEquals(24, stored.size)
        // The newest stories survive; a replay reads what the owner heard last, not the oldest.
        assertTrue(stored.last().title.contains("40"))
    }

    @Test fun aCorruptRecordReadsAsNoBatchInsteadOfCrashingTheCard() {
        // The day scope must be the one the watcher computes for the pinned clock, so this exercises
        // decoding a damaged item list rather than accidentally passing on a date mismatch.
        val zone = java.time.ZoneId.systemDefault()
        val scope = zone.id + "|" + java.time.Instant.ofEpochMilli(morning).atZone(zone).toLocalDate()
        c.getSharedPreferences("cleansweep_news_voice", Context.MODE_PRIVATE).edit()
            .putString("news_read_day_ta", scope)
            .putString("news_read_items_ta", "]]not json").commit()
        assertTrue(NewsHeadlinesVoiceWatcher.readBatchToday(c, tamil = true).isEmpty())
        assertFalse(NewsHeadlinesVoiceWatcher.canReplayToday(c, tamil = true))
    }

    @Test fun earphonesOnlyIsOffUntilTheOwnerAsksForIt() {
        assertFalse("a new setting must never change behaviour underneath the owner",
            NewsHeadlinesVoiceWatcher.headphonesOnly(c))
        NewsHeadlinesVoiceWatcher.setHeadphonesOnly(c, true)
        assertTrue(NewsHeadlinesVoiceWatcher.headphonesOnly(c))
        NewsHeadlinesVoiceWatcher.setHeadphonesOnly(c, false)
        assertFalse(NewsHeadlinesVoiceWatcher.headphonesOnly(c))
    }
}
