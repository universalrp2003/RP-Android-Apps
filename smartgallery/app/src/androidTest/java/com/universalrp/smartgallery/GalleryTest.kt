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
        ui.onNodeWithText("About Smart Gallery").performScrollTo().performClick()
        ui.onNodeWithText("No ads · No tracking",substring=true).assertExists()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Guide & all features").performScrollTo().performClick()
        ui.onNodeWithText("Photo studio and PDF").assertExists()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Our applications").performScrollTo().performClick()
        ui.onNodeWithText("Smart File Manager").assertExists()
        ui.onNodeWithText("Close").performClick()
        ui.onNodeWithText("Always white").performScrollTo().performClick()
        ui.onNodeWithText("Always dark").performScrollTo().performClick()
        ui.onNodeWithText("தமிழ்").performScrollTo()
        ui.onNodeWithText("தமிழ்").performClick()
        ui.onNodeWithText("English").performClick()
    }

    @Test fun binOptionsAndCalendar() {
        ui.onNodeWithContentDescription("Calendar").performClick()
        ui.onNodeWithText("Cancel").performClick()
        ui.onNodeWithText("Library").performClick()
        ui.onNodeWithText("Recycle bin").performScrollTo().performClick()
        ui.onNodeWithText("Empty bin", substring = true).assertIsDisplayed()
        ui.onNodeWithText("Auto-delete", substring = true).performClick()
        ui.onNodeWithText("Android default only").assertExists()
        ui.onNodeWithText("Cancel").performClick()
    }

    @Test fun compressionAndBrushes() {
        val image = Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888)
        image.setPixels(IntArray(512*512) { (it * 45201) or Color.BLACK },0,512,0,0,512,512)
        val points = listOf(androidx.compose.ui.geometry.Offset.Zero, androidx.compose.ui.geometry.Offset(1f,1f))
        for (mode in listOf(7,8)) {
            val result = Adjust(strokes = listOf(Stroke(points,Color.BLACK,.2f,mode))).render(image)
            Assert.assertFalse(result.sameAs(image))
            val bytes = java.io.ByteArrayOutputStream()
            result.jpeg(bytes,95,100)
            Assert.assertTrue(bytes.size() in 1..102400)
        }
    }

    @Test fun offlineTextAndPrint() {
        val image = Bitmap.createBitmap(1000,360,Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        android.graphics.Canvas(image).drawText("SMART GALLERY",50f,200f,android.graphics.Paint(1).apply { color=Color.BLACK; textSize=88f })
        val resolver = ui.activity.contentResolver
        val uri = resolver.saveCopy(image)
        try {
            val shot = resolver.library().first { it.name.startsWith("SmartGallery_") }
            val host = ui.activity
            kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                val pdf = host.photosPdf(listOf(shot,shot), true)
                try {
                    val fd = checkNotNull(resolver.openFileDescriptor(pdf,"r"))
                    val renderer = android.graphics.pdf.PdfRenderer(fd)
                    try { Assert.assertEquals(2,renderer.pageCount) } finally { renderer.close() }
                } finally { resolver.delete(pdf,null,null) }
                val sheet = host.composePrint(listOf(shot),LayoutSpec(mode=1))
                Assert.assertEquals(1200,sheet.width)
                Assert.assertEquals(1800,sheet.height)
                Assert.assertEquals(2400,host.composePrint(listOf(shot,shot),LayoutSpec(mode=2)).width)
            }
            ui.activityRule.scenario.recreate()
            ui.waitUntil(10000) { ui.onAllNodesWithContentDescription(shot.name).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription(shot.name).performClick()
            ui.onNodeWithContentDescription("Set wallpaper").performClick()
            ui.waitUntil(10000) { ui.onAllNodes(hasText("Copy text (OCR)") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("Copy text (OCR)").performClick()
            ui.waitUntil(60000) { ui.onAllNodesWithText("SMART GALLERY",substring=true,ignoreCase=true).fetchSemanticsNodes().isNotEmpty() }
        } finally { resolver.delete(uri,null,null) }
    }

    @Test fun cropCaptionAndScan() {
        val source = Bitmap.createBitmap(200, 160, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }
        val edited = Adjust(cropX = .25f..0.75f, cropY = 0f..0.5f, caption = "Test", ink = Color.RED, font = .3f).render(source)
        Assert.assertEquals(100, edited.width)
        Assert.assertEquals(80, edited.height)
        Assert.assertTrue((0 until 80).any { y -> (0 until 100).any { x -> Color.red(edited.getPixel(x,y)) > 100 } })
        Assert.assertEquals(0.0, fingerprint(source).second, .001)
        val resolver = ui.activity.contentResolver
        val first = resolver.saveCopy(edited)
        try {
            val second = resolver.saveCopy(edited)
            try {
                val shots = resolver.library().filter { it.name.startsWith("SmartGallery_") }
                kotlinx.coroutines.runBlocking {
                    Assert.assertTrue(resolver.scan(shots,6).size >= 2)
                    Assert.assertTrue(resolver.scan(shots,7).size >= 2)
                }
            } finally { resolver.delete(second, null, null) }
        } finally { resolver.delete(first, null, null) }
    }

    @Test fun swipeDetailsAndWallpaperChoices() {
        val resolver = ui.activity.contentResolver
        val image = Bitmap.createBitmap(320, 200, Bitmap.Config.ARGB_8888)
        val uris = mutableListOf<android.net.Uri>()
        try {
            for (color in listOf(Color.YELLOW, Color.BLUE, Color.GREEN)) {
                image.eraseColor(color)
                uris.add(resolver.saveCopy(image))
            }
            val shots = resolver.library().filter { it.name.startsWith("SmartGallery_") }
            ui.activityRule.scenario.recreate()
            ui.waitUntil(10000) { ui.onAllNodesWithContentDescription(shots[0].name).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription(shots[0].name).performClick()
            fun swipe(left: Boolean, name: String) {
                ui.waitUntil(10000) { ui.onAllNodesWithTag("photo").fetchSemanticsNodes().isNotEmpty() }
                ui.onNodeWithTag("photo").performTouchInput { if (left) swipeLeft() else swipeRight() }
                ui.waitUntil(10000) { ui.onAllNodesWithText(name).fetchSemanticsNodes().isNotEmpty() }
            }
            swipe(true, shots[1].name)
            swipe(false, shots[0].name)
            ui.onNodeWithContentDescription("Move to trash").assertIsDisplayed().assertIsEnabled()
            ui.onNodeWithContentDescription("Set wallpaper").performClick()
            ui.onNodeWithText("Home screen").assertExists()
            ui.onNodeWithText("Lock screen").assertExists()
            ui.onNodeWithText("Both screens").assertExists()
            androidx.test.espresso.Espresso.pressBack()
            ui.onNodeWithContentDescription("Details").performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText("File information").fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithText("image/jpeg").assertExists()
            ui.onNodeWithContentDescription("Next").performClick()
            ui.waitUntil(10000) { ui.onAllNodesWithText(shots[1].name).fetchSemanticsNodes().isNotEmpty() }
        } finally { uris.forEach { resolver.delete(it,null,null) } }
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
            ui.waitUntil(20000) { ui.onAllNodes(hasContentDescription("Edit") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
            ui.onNodeWithContentDescription("Edit").performClick()
            ui.waitUntil(10000) { ui.onNodeWithTag("cropFrame").isDisplayed() }
            ui.onNodeWithTag("cropFrame").assertIsDisplayed()
            ui.onNodeWithText("Transform").performClick()
            ui.onNodeWithText("Rotate").performClick()
            ui.onNodeWithText("Square crop").performClick()
            ui.onNodeWithText("Free crop").performClick()
            ui.onNodeWithTag("cropFrame").performTouchInput { swipe(topLeft + androidx.compose.ui.geometry.Offset(3f,3f), center, 500) }
            ui.onNodeWithText("Apply crop").performClick()
            ui.onNodeWithText("Text").performScrollTo().performClick()
            ui.onNode(hasSetTextAction()).performTextInput("Hello")
            ui.onNode(hasSetTextAction()).performTextReplacement("Edited")
            ui.onNodeWithText("Edited").assertExists()
            ui.onNodeWithContentDescription("Cancel").performClick()
            ui.onNodeWithContentDescription("Back").performClick()
            ui.onNodeWithText("Favourites").performClick()
            ui.onNodeWithContentDescription(shot.name).assertExists()
        } finally { resolver.delete(uri, null, null) }
    }
}
