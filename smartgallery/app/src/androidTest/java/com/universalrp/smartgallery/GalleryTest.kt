package com.universalrp.smartgallery

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.*

@androidx.test.filters.SdkSuppress(minSdkVersion = 29)
class GalleryTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    companion object {
        @JvmStatic @org.junit.BeforeClass fun setup() {
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("gallery", 0).edit().putBoolean("asked", true).apply()
        }
    }

    @Test fun navigate() {
        ui.onNodeWithText("Albums").performClick()
        ui.onNodeWithText("Favourites").performClick()
        ui.onNodeWithText("Library").performClick()
        ui.onNodeWithText("Videos").assertExists()
        ui.onNodeWithContentDescription("Settings").performClick()
        ui.onNodeWithText("தமிழ்").performClick()
        ui.onNodeWithText("English").performClick()
    }

    @Test fun copyAndBrowse() {
        val resolver = ui.activity.contentResolver
        val image = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val edited = Adjust(turns = 1).render(image)
        Assert.assertEquals(80, edited.width)
        Assert.assertEquals(120, edited.height)
        Assert.assertEquals(80, Adjust(square = true).render(image).width)
        val uri = resolver.saveCopy(edited)
        try {
            val shot = resolver.library().first { it.name.startsWith("SmartGallery_") }
            ui.activityRule.scenario.recreate()
            ui.waitUntil(10000) { ui.onAllNodesWithContentDescription(shot.name).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription(shot.name).performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithTag("photo").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription("Favourite").performClick()
            ui.onNodeWithContentDescription("Edit").performClick()
            ui.onNodeWithText("Rotate").performClick()
            ui.onNodeWithText("Square crop").performClick()
            ui.onNodeWithContentDescription("Cancel").performClick()
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Favourites").performClick()
            ui.onNodeWithContentDescription(shot.name).assertExists()
        } finally { resolver.delete(uri, null, null) }
    }
}
