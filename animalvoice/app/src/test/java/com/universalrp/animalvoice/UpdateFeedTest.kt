package com.universalrp.animalvoice

import com.universalrp.updates.AppUpdates
import com.universalrp.updates.updateFeedFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateFeedTest {
    @Test fun thisAppAsksTheFeedThatNamesIt() {
        // catalog-v2.json is held at 13 apps and has no entry for Animal Sounds: 0.21 and 0.22
        // asked it and their update notice never appeared.
        assertEquals("catalog-v9.json", updateFeedFor("animalvoice"))
        assertEquals("catalog-v9.json", updateFeedFor("filemanager"))
        assertEquals("catalog-v2.json", updateFeedFor("dailyvault"))
        assertEquals("catalog-v2.json", updateFeedFor("secretmessage"))
    }

    @Test fun aNewerPublishedVersionIsAnUpdateAndTheSameOneIsNot() {
        assertTrue(AppUpdates.newer("0.24", "0.23"))
        assertFalse(AppUpdates.newer("0.23", "0.23"))
        assertFalse(AppUpdates.newer("0.22", "0.23"))
    }
}
