package com.universalrp.cleansweep.data

import android.content.Context
import com.universalrp.cleansweep.voice.Briefings
import com.universalrp.cleansweep.voice.NewsHeadlinesVoiceWatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * What a fresh install says, and what it keeps quiet about.
 *
 * The v3.23 review asked for these defaults to be decided rather than drifted into: the briefing
 * sections an owner asked for are on, the price alerts are on but mute until a number actually moves,
 * and automatic news does not require headphones. Defaults are a promise, so they belong in a test and
 * not in a comment. The last case is the promise about what is *not* in the build: no part of Live
 * Guard can see the screen, which is the shape the magnifier lens left behind when it was removed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveGuard323DefaultsTest {
    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Test fun theEveningSummaryAndTheUsageLineAreTheOnlyOptIns() {
        // Briefings themselves speak every evening, and the morning usage line reports on the owner's
        // own phone. Those two still wait to be asked.
        assertFalse(Briefings.on(app, "evening"))
        assertFalse(Briefings.on(app, "morningUsage"))
        assertTrue(Briefings.on(app, "greeting"))
        assertTrue(Briefings.on(app, "calendar"))
        assertTrue(Briefings.on(app, "weather"))
    }

    @Test fun theEveningHeadlineReadIsOnFromTheFirstBoot() {
        assertTrue(Briefings.on(app, "nightHeadlines"))
    }

    @Test fun priceAlertsAreOnWithEveryCategoryOnThem() {
        assertTrue(DailyPricesRepo.alertsEnabled(app))
        DailyPricesPolicy.Category.values().forEach { category ->
            assertTrue("$category is off", DailyPricesRepo.categoryEnabled(app, category))
            assertTrue("$category is off in the sheet", DailyPricesRepo.categoryStored(app, category))
        }
    }

    @Test fun aDayWithNoSignificantChangeSaysNothingAtAll() {
        // "On" is not chatty. With nothing cached — and with nothing that crossed a threshold — both
        // briefings are silent, in both languages, and nothing is claimed.
        listOf(true, false).forEach { tamil ->
            listOf(true, false).forEach { morning ->
                val (speech, items) = DailyPricesRepo.briefingSpeech(app, tamil, morning, claim = true)
                assertEquals("", speech)
                assertTrue(items.isEmpty())
            }
        }
        assertEquals("", DailyPricesRepo.previewSpeech(app, true, morning = true))
    }

    @Test fun automaticNewsDoesNotWaitForHeadphonesUntilAsked() {
        assertFalse(NewsHeadlinesVoiceWatcher.headphonesOnly(app))
    }

    @Test fun theMorningBriefingNeverReadsTheBatteryOutLoud() {
        // Item 3 of the review: the charge announcer already says the battery on every change, so the
        // morning briefing's own battery sentence was repeating the lock screen. The evening summary
        // keeps its battery and sampled-drop lines, which is why this asserts on morning() only.
        listOf(true, false).forEach { tamil ->
            val speech = Briefings.morning(app, tamil, if (tamil) "இன்று புதன்." else "Wednesday.")
            assertFalse("the morning briefing still reads the battery", speech.contains("Battery", ignoreCase = true))
            assertFalse("the morning briefing still reads the battery", speech.contains("பேட்டரி"))
            assertFalse(speech.contains("charging", ignoreCase = true))
            assertFalse(speech.contains("சார்ஜ்"))
            assertTrue(speech.isNotBlank())
        }
    }

    @Test fun nothingInTheBuildCanSeeTheScreen() {
        // The floating magnifier lens was taken out before release. Android 16 hands a MediaProjection
        // client a per-session "share one app" chooser, which is the wrong shape for a reading aid
        // that has to follow a finger across another app's text: it would mean answering a system
        // dialog every single time the owner wanted to read a small font.
        //
        // What replaces the feature is the stronger promise, asserted rather than documented — these
        // classes are not in the build, so no code path in it can capture the screen at all, and the
        // switch's stored preference is honoured by nothing that survived.
        listOf(
            "com.universalrp.cleansweep.notify.LensProjectionService",
            "com.universalrp.cleansweep.notify.FloatingLensControl",
            "com.universalrp.cleansweep.notify.LensGeometry",
            "com.universalrp.cleansweep.ui.LensPermissionActivity",
        ).forEach { name ->
            val stillThere = runCatching { Class.forName(name) }.isSuccess
            assertFalse("screen-capture class is still in the build: $name", stillThere)
        }
        assertFalse(
            "the lens switch's preference key is still read",
            app.getSharedPreferences("cleansweep_state", Context.MODE_PRIVATE)
                .contains("floating_lens_button"),
        )
    }
}
