package com.universalrp.cleansweep.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefingsTest {
    @Test fun missingUsageIsNotZero() {
        assertNull(Briefings.mb(null))
        assertNull(Briefings.mb(-1L))
        assertEquals("0.00",Briefings.mb(0L))
    }
    @Test fun decimalMegabytesStayInMegabytes() {
        assertEquals("<0.01",Briefings.mb(1L))
        assertEquals("1.25",Briefings.mb(1_250_000L))
        assertEquals("6150.00",Briefings.mb(6_150_000_000L))
    }

    // ---- v3.23: the preview's "today", silent missing weather, the voice label and the media guard ----

    @Test fun noCachedRainTimelineSaysNothingAtAll() {
        // The owner must never hear "rain outlook unavailable" as if it were news.
        assertEquals("", Briefings.forecastLine(ta = true, tomorrow = false, hasTimeline = false, rainPossible = false, temperatureC = 31.0))
        assertEquals("", Briefings.forecastLine(ta = false, tomorrow = true, hasTimeline = false, rainPossible = false, temperatureC = null))
        assertEquals("", Briefings.forecastLine(ta = true, tomorrow = true, prefixAsToday = true, hasTimeline = false, rainPossible = false, temperatureC = null))
    }

    @Test fun aRealOutlookIsStillSpokenWithItsDay() {
        assertTrue(Briefings.forecastLine(ta = true, tomorrow = false, hasTimeline = true, rainPossible = true, temperatureC = 31.0)
            .startsWith("இன்று, "))
        assertTrue(Briefings.forecastLine(ta = false, tomorrow = true, hasTimeline = true, rainPossible = false, temperatureC = 31.0)
            .startsWith("Tomorrow, "))
    }

    @Test fun theMorningPreviewSaysTodayInBothLines() {
        // The bug: the calendar line said "இன்று" while the weather line said "நாளை", because the
        // preview reads tomorrow's timeline. Both must now speak as the day the preview is about.
        val weather = Briefings.forecastLine(ta = true, tomorrow = true, prefixAsToday = true,
            hasTimeline = true, rainPossible = true, temperatureC = null)
        assertTrue(weather, weather.startsWith("இன்று, "))
        assertFalse(weather, weather.contains("நாளை"))
        val english = Briefings.forecastLine(ta = false, tomorrow = true, prefixAsToday = true,
            hasTimeline = true, rainPossible = false, temperatureC = null)
        assertTrue(english, english.startsWith("Today, "))
        assertFalse(english, english.contains("Tomorrow"))
    }

    @Test fun aLiveMorningBriefingStillNamesTomorrowWhenItMeansTomorrow() {
        // The evening summary genuinely does talk about tomorrow. prefixAsToday is only for the preview.
        val line = Briefings.forecastLine(ta = true, tomorrow = true, prefixAsToday = false,
            hasTimeline = true, rainPossible = false, temperatureC = null)
        assertTrue(line, line.startsWith("நாளை, "))
    }

    @Test fun temperatureIsNotGuessedForTomorrow() {
        val today = Briefings.forecastLine(ta = false, tomorrow = false, hasTimeline = true, rainPossible = false, temperatureC = 31.4)
        val tomorrow = Briefings.forecastLine(ta = false, tomorrow = true, hasTimeline = true, rainPossible = false, temperatureC = 31.4)
        assertTrue(today, today.contains("Temperature 31"))
        assertFalse(tomorrow, tomorrow.contains("Temperature"))
    }

    @Test fun theVoiceLineShowsANameNeverARawProfileId() {
        val male = com.universalrp.voice.SharedNeuralVoiceEngine.CURATED_VOICES.first { it.id == "online_male_3" }
        assertEquals(male.titleTa, Briefings.voiceLabel(male, tamil = true))
        assertEquals(male.titleEn, Briefings.voiceLabel(male, tamil = false))
        val label = Briefings.voiceLabel(male, tamil = true)
        assertFalse(label, label.contains("online_male_3"))
    }

    @Test fun anUnknownVoiceFallsBackToACleanLabel() {
        assertEquals("Selected HD voice", Briefings.voiceLabel(null, tamil = false))
        assertEquals("தேர்ந்த HD குரல்", Briefings.voiceLabel(null, tamil = true))
        val blank = com.universalrp.voice.SharedNeuralVoiceEngine.CURATED_VOICES.first().copy(titleEn = "   ", titleTa = "   ")
        assertEquals("Selected HD voice", Briefings.voiceLabel(blank, tamil = false))
        assertFalse(Briefings.voiceLabel(blank, tamil = false).contains("·"))
    }

    @Test fun theSpokenVoiceLabelDropsTheGenderEmojiAndSeparators() {
        val speech = Briefings.voiceLabel(com.universalrp.voice.SharedNeuralVoiceEngine.CURATED_VOICES.first(), tamil = false, speech = true)
        assertFalse(speech, speech.any { it.code > 0x1F000 })
        assertTrue(speech, speech.isNotBlank())
    }

    @Test fun theEveningSummaryWaitsWhileMediaIsPlaying() {
        assertNull(Briefings.eveningGate(true, true, true, true, false, false, false, false, false))
        assertEquals("media", Briefings.eveningGate(true, true, true, true, false, false, false, false, true))
        assertEquals("call", Briefings.eveningGate(true, true, true, true, false, false, false, true, true))
        assertEquals("quiet", Briefings.eveningGate(true, true, true, true, false, true, false, false, false))
        assertEquals("silent_place", Briefings.eveningGate(true, true, true, true, false, false, true, false, false))
        assertEquals("said", Briefings.eveningGate(true, true, true, true, true, false, false, false, false))
        assertEquals("off", Briefings.eveningGate(false, true, true, true, false, false, false, false, false))
        assertEquals("disabled", Briefings.eveningGate(true, false, true, true, false, false, false, false, false))
        assertEquals("hour", Briefings.eveningGate(true, true, true, false, false, false, false, false, false))
        // Every one of these is a wait. `maybeEvening` returns before writing the "said" marker, so the
        // next hourly attempt inside the window still speaks the summary.
    }

    @Test fun mediaIsCheckedLastSoACallOrQuietHoursIsReportedFirst() {
        assertEquals("quiet", Briefings.eveningGate(true, true, true, true, false, true, false, false, true))
    }
}
