package com.universalrp.smartgallery

import android.content.ContentValues
import android.provider.MediaStore
import android.widget.VideoView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.*

@androidx.test.filters.SdkSuppress(minSdkVersion = 30)
class MovieTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    companion object {
        @JvmStatic @BeforeClass fun setup() {
            InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("gallery",0).edit().putBoolean("asked",true).apply()
        }
    }
    @Test fun startsOnTapAndSwipe() {
        val resolver = ui.activity.contentResolver
        val fixtures = mutableListOf<android.net.Uri>()
        try {
            for (i in 1..2) {
                val uri = checkNotNull(resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, ContentValues().apply {
                    put("_display_name", "AutoTest$i.mp4"); put("mime_type","video/mp4"); put("is_pending",1)
                }))
                fixtures.add(uri)
                InstrumentationRegistry.getInstrumentation().context.assets.open("play.mp4").use { source ->
                    checkNotNull(resolver.openOutputStream(uri)).use { source.copyTo(it) }
                }
                resolver.update(uri,ContentValues().apply { put("is_pending",0) },null,null)
            }
            ui.activityRule.scenario.recreate()
            val movies = resolver.library().filter { it.name.startsWith("AutoTest") }
            ui.waitUntil(12000) { ui.onAllNodesWithContentDescription(movies[0].name).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription(movies[0].name).performClick()
            for (i in 0..1) {
                ui.waitUntil(15000) { ui.onAllNodesWithText(movies[i].name).fetchSemanticsNodes().isNotEmpty() }
                ui.waitUntil(15000) {
                    ui.runOnUiThread {
                        ui.activity.window.decorView.findViewWithTag<VideoView>("playing-video")?.let { it.isPlaying && it.currentPosition > 100 } == true
                    }
                }
                if (i == 0) ui.onNodeWithTag("movie").performTouchInput { swipeLeft() }
            }
        } finally { fixtures.forEach { resolver.delete(it,null,null) } }
    }
}
