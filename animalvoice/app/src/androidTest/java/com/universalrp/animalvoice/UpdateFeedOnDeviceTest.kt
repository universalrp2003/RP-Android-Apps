package com.universalrp.animalvoice

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.updates.AppUpdates
import com.universalrp.updates.SisterApps
import com.universalrp.updates.updateFeedFor
import com.universalrp.updates.websiteReleaseVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The daily update check of 0.21 and 0.22 asked a feed that does not name this app, failed its
 * "exactly one entry" check and stayed silent, as a failed check is meant to. These tests run the
 * same check from the device against the official website. They need the network; nothing is
 * downloaded but the small feed, and no audio is involved.
 */
@RunWith(AndroidJUnit4::class)
class UpdateFeedOnDeviceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun theOfficialFeedAnswersForThisApp() {
        val app = SisterApps.byId("animalvoice")
        assertNotNull(app)
        assertEquals(context.packageName, app!!.packageName)
        // Throws, as it does inside the app, when the feed does not name this app or one of the
        // entry's fields is not what the app accepts.
        val latest = websiteReleaseVersion(context.packageName, app.id, app.tagPrefix)
        assertTrue(latest, latest.matches(Regex("[0-9]+(?:\\.[0-9]+){1,3}")))
        // The published version is 0.22 or later, so a phone on an older one is told about it,
        assertTrue(latest, AppUpdates.newer(latest, "0.21"))
        // and a phone that already has the published version is left alone.
        assertFalse(AppUpdates.newer(latest, latest))
    }

    @Test fun theOldFeedDoesNotNameThisAppAndIsNotAsked() {
        assertEquals("catalog-v9.json", updateFeedFor("animalvoice"))
        assertEquals("catalog-v2.json", updateFeedFor("dailyvault"))
    }
}
