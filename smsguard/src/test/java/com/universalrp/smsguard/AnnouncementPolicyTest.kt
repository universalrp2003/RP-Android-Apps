package com.universalrp.smsguard

import com.universalrp.smsguard.engine.AnnouncementLogCodec
import com.universalrp.smsguard.engine.AnnouncementOutcome
import com.universalrp.smsguard.engine.AnnouncementRecord
import com.universalrp.smsguard.engine.AnnouncementStopPolicy
import com.universalrp.smsguard.engine.PlaybackWaitPolicy
import com.universalrp.smsguard.ui.AnnouncementLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 13 December 2026: a bank debit SMS was shown on the lock screen and never read aloud; other
 * messages were read aloud minutes late. These rules are the parts of the fix that can be
 * checked without a phone.
 */
class AnnouncementPolicyTest {

    private fun record(
        outcome: AnnouncementOutcome = AnnouncementOutcome.SPOKEN,
        waitMs: Long = 120L,
        mediaVolumeZero: Boolean = false,
    ) = AnnouncementRecord(
        atEpochMs = 1_797_000_000_000L,
        outcome = outcome,
        engine = "downloaded",
        waitMs = waitMs,
        runMs = 6_400L,
        keptAwake = true,
        mediaVolumeZero = mediaVolumeZero,
    )

    // --- the notification's own screen wake must not cancel the announcement ---

    @Test
    fun screenWakeCausedByTheNotificationDoesNotStopTheAnnouncement() {
        val requested = 50_000L
        // The lock screen lights up a moment after the notification is posted.
        for (delay in longArrayOf(0L, 150L, 900L, 2_500L, AnnouncementStopPolicy.NOTIFICATION_WAKE_GRACE_MS)) {
            assertFalse(
                "wake $delay ms after the request is the notification's own wake",
                AnnouncementStopPolicy.shouldStopForScreenWake(requested + delay, requested),
            )
        }
    }

    @Test
    fun ownerTurningTheScreenOnLaterStillStopsTheAnnouncement() {
        val requested = 50_000L
        assertTrue(
            AnnouncementStopPolicy.shouldStopForScreenWake(
                requested + AnnouncementStopPolicy.NOTIFICATION_WAKE_GRACE_MS + 1L,
                requested,
            ),
        )
        assertTrue(AnnouncementStopPolicy.shouldStopForScreenWake(requested + 30_000L, requested))
    }

    @Test
    fun screenWakeWithNoAnnouncementEverRequestedKeepsTheOldBehaviour() {
        assertTrue(AnnouncementStopPolicy.shouldStopForScreenWake(10_000L, null))
    }

    @Test
    fun aClockThatSeemsToRunBackwardsIsNotTreatedAsTheOwnerReading() {
        assertFalse(AnnouncementStopPolicy.shouldStopForScreenWake(1_000L, 5_000L))
    }

    @Test
    fun theGraceIsShortEnoughThatPickingUpThePhoneToReadStillSilencesIt() {
        // Long enough for a lock-screen wake, far shorter than any spoken announcement.
        assertTrue(AnnouncementStopPolicy.NOTIFICATION_WAKE_GRACE_MS in 2_000L..6_000L)
    }

    // --- playback can never hold the voice thread for ever ---

    @Test
    fun playbackWaitIsBoundedByTheLengthOfTheAudio() {
        // 10 s of 22.05 kHz mono audio.
        assertEquals(10_000L + PlaybackWaitPolicy.SLACK_MS, PlaybackWaitPolicy.maxWaitMillis(220_500, 22_050))
        // 95 s, the longest readout: must not overflow or be cut short.
        assertEquals(95_000L + PlaybackWaitPolicy.SLACK_MS, PlaybackWaitPolicy.maxWaitMillis(95 * 22_050, 22_050))
    }

    @Test
    fun playbackWaitSurvivesNonsenseInput() {
        assertEquals(PlaybackWaitPolicy.SLACK_MS, PlaybackWaitPolicy.maxWaitMillis(0, 22_050))
        assertEquals(PlaybackWaitPolicy.SLACK_MS, PlaybackWaitPolicy.maxWaitMillis(1_000, 0))
        assertEquals(PlaybackWaitPolicy.SLACK_MS, PlaybackWaitPolicy.maxWaitMillis(-5, -1))
    }

    // --- the on-phone record of what happened ---

    @Test
    fun recordsSurviveARoundTrip() {
        val records = listOf(
            record(),
            record(AnnouncementOutcome.STOPPED_SCREEN).copy(engine = "", keptAwake = false),
            record(AnnouncementOutcome.SKIPPED_CALL).copy(engine = "system", mediaVolumeZero = true),
        )
        assertEquals(records, AnnouncementLogCodec.decode(AnnouncementLogCodec.encode(records)))
    }

    @Test
    fun everyOutcomeHasAStableUniqueCode() {
        val codes = AnnouncementOutcome.entries.map { it.code }
        assertEquals(codes.size, codes.toSet().size)
        for (outcome in AnnouncementOutcome.entries) {
            assertEquals(outcome, AnnouncementOutcome.fromCode(outcome.code))
            assertFalse("a code is one field of a '|' separated line", outcome.code.contains('|'))
            assertFalse(outcome.code.contains('\n'))
        }
    }

    @Test
    fun onlyTheNewestRecordsAreKept() {
        var log = emptyList<AnnouncementRecord>()
        repeat(AnnouncementLogCodec.MAX_RECORDS + 7) { i ->
            log = AnnouncementLogCodec.append(log, record().copy(atEpochMs = 1_797_000_000_000L + i))
        }
        assertEquals(AnnouncementLogCodec.MAX_RECORDS, log.size)
        assertEquals(1_797_000_000_000L + AnnouncementLogCodec.MAX_RECORDS + 6, log.last().atEpochMs)
        assertEquals(AnnouncementLogCodec.MAX_RECORDS, AnnouncementLogCodec.decode(AnnouncementLogCodec.encode(log)).size)
    }

    @Test
    fun damagedLinesAreDroppedNotGuessed() {
        val good = AnnouncementLogCodec.encode(listOf(record()))
        val raw = listOf(
            "",
            "not a record",
            "1797000000000|spoken|downloaded|1|2|1",          // a field short
            "1797000000000|unknown_outcome|downloaded|1|2|1|0",
            "1797000000000|spoken|someone@example.com|1|2|1|0", // engine is a closed list
            "abc|spoken|system|1|2|1|0",
            "1797000000000|spoken|system|-4|2|1|0",
            "1797000000000|spoken|system|1|2|yes|0",
            good,
        ).joinToString("\n")
        assertEquals(listOf(record()), AnnouncementLogCodec.decode(raw))
        assertEquals(emptyList<AnnouncementRecord>(), AnnouncementLogCodec.decode(null))
        assertEquals(emptyList<AnnouncementRecord>(), AnnouncementLogCodec.decode("   "))
    }

    @Test
    fun aRecordCannotCarryAnythingButItsOwnFields() {
        // The engine field is the only free text; anything outside the closed list is blanked.
        val encoded = AnnouncementLogCodec.encode(listOf(record().copy(engine = "ICICI Rs 500 debited")))
        assertFalse(encoded.contains("ICICI"))
        assertEquals("", AnnouncementLogCodec.decode(encoded).single().engine)
    }

    @Test
    fun aLateAnnouncementIsReportedAsLate() {
        assertFalse(AnnouncementLogCodec.wasLate(record(waitMs = 800L)))
        assertTrue(AnnouncementLogCodec.wasLate(record(waitMs = 9 * 60_000L)))
        assertFalse(
            "a message that was never read is 'not read', not 'late'",
            AnnouncementLogCodec.wasLate(record(AnnouncementOutcome.FAILED, waitMs = 9 * 60_000L)),
        )
        val late = AnnouncementLabels.describe(record(waitMs = 9 * 60_000L), tamil = false)
        assertTrue(late, late.contains("late") && late.contains("540 s"))
        assertTrue(AnnouncementLabels.isProblem(record(waitMs = 9 * 60_000L)))
        assertFalse(AnnouncementLabels.isProblem(record()))
    }

    @Test
    fun everyOutcomeIsExplainedInBothLanguages() {
        val tamilScript = Regex("[\\u0B80-\\u0BFF]")
        val english = mutableSetOf<String>()
        for (outcome in AnnouncementOutcome.entries) {
            val en = AnnouncementLabels.describe(record(outcome), tamil = false)
            val ta = AnnouncementLabels.describe(record(outcome), tamil = true)
            assertTrue("English label for $outcome", en.isNotBlank() && !tamilScript.containsMatchIn(en))
            assertTrue("Tamil label for $outcome must be Tamil: $ta", tamilScript.containsMatchIn(ta))
            assertNotEquals(en, ta)
            english.add(en)
        }
        assertEquals("each outcome reads differently", AnnouncementOutcome.entries.size, english.size)
        for (tamil in listOf(false, true)) {
            assertTrue(AnnouncementLabels.title(tamil).isNotBlank())
            assertTrue(AnnouncementLabels.empty(tamil).isNotBlank())
            assertTrue(AnnouncementLabels.footnote(tamil).isNotBlank())
        }
        assertTrue(tamilScript.containsMatchIn(AnnouncementLabels.title(true)))
    }

    @Test
    fun silentPhoneVolumeIsCalledOutEvenThoughTheVoiceRan() {
        val muted = record(mediaVolumeZero = true)
        assertTrue(AnnouncementLabels.describe(muted, tamil = false).contains("media volume was 0"))
        assertTrue(AnnouncementLabels.isProblem(muted))
        // It is only worth saying for a message that was actually spoken.
        val skipped = record(AnnouncementOutcome.SKIPPED_CALL, mediaVolumeZero = true)
        assertFalse(AnnouncementLabels.describe(skipped, tamil = false).contains("media volume"))
    }

    @Test
    fun stoppingOnPurposeIsNotShownAsAProblem() {
        assertFalse(AnnouncementLabels.isProblem(record(AnnouncementOutcome.STOPPED_BY_OWNER)))
        assertFalse(AnnouncementLabels.isProblem(record(AnnouncementOutcome.REPLACED)))
        assertTrue(AnnouncementLabels.isProblem(record(AnnouncementOutcome.STOPPED_SCREEN)))
        assertTrue(AnnouncementLabels.isProblem(record(AnnouncementOutcome.NO_VOICE)))
    }
}
