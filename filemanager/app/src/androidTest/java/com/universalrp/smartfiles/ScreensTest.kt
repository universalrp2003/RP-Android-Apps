package com.universalrp.smartfiles

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.universalrp.updates.AppLanguage
import com.universalrp.updates.AppLanguageState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** The screens, driven the way a person would: taps, long presses and typed names, on real files. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    @get:Rule(order = 0) val prepared = Prepared()
    @get:Rule(order = 1) val rule = createAndroidComposeRule<MainActivity>()
    private lateinit var dir: File

    @Before fun start() {
        dir = Prepared.folder("ui")
        rule.runOnUiThread {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            AppLanguageState.set(context, AppLanguage.TAMIL)
            ui.access = Device.hasAccess(context)
            ui.home()
            ui.tabs.clear()
            ui.tab = 0
            ui.clip = null
            ui.message = null
            ui.showHidden = false
            ui.sortKey = SortKey.NAME
            ui.sortDescending = false
            ui.bookmarks = emptyList()
            Hub.engine.clearFinished()
        }
    }

    @After fun finish() {
        Hub.stopWifi()
        Prepared.clean(dir)
    }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun await(tag: String) = rule.waitUntil(20_000) { exists(tag) }
    private fun awaitThat(what: () -> Boolean) = rule.waitUntil(20_000) { what() }
    private fun tap(tag: String) {
        await(tag)
        val node = rule.onNodeWithTag(tag)
        // Bring it into view when it sits in something that scrolls; most buttons do not.
        try { node.performScrollTo() } catch (e: AssertionError) { }
        node.performClick()
    }
    private fun hold(tag: String) { await(tag); rule.onNodeWithTag(tag).performTouchInput { longClick() } }
    private fun open(path: File) = rule.runOnUiThread { ui.openFolder(path.path) }

    @Test fun aFolderIsMadeRenamedBinnedAndRestored() {
        open(dir)
        await("emptyFolder")
        tap("newFolder")
        await("nameField")
        rule.onNodeWithTag("nameField").performTextInput("படங்கள் 2026")
        tap("nameOk")
        await("row:படங்கள் 2026")
        assertTrue(File(dir, "படங்கள் 2026").isDirectory)

        hold("row:படங்கள் 2026")
        tap("actRename")
        await("nameField")
        rule.onNodeWithTag("nameField").performTextReplacement("Renamed")
        tap("nameOk")
        await("row:Renamed")
        assertFalse(File(dir, "படங்கள் 2026").exists())
        File(dir, "Renamed/inside.txt").writeText("kept")

        hold("row:Renamed")
        tap("actDelete")
        tap("deleteOk")
        awaitThat { !File(dir, "Renamed").exists() }
        awaitThat { Hub.trash.list().any { it.originalPath == File(dir, "Renamed").path } }
        await("emptyFolder")

        rule.runOnUiThread { ui.push(Screen.Bin) }
        tap("row:Renamed")
        tap("binRestore")
        awaitThat { File(dir, "Renamed/inside.txt").isFile }
        assertEquals("kept", File(dir, "Renamed/inside.txt").readText())
    }

    @Test fun aCopyIntoAFolderThatHasTheNameAsksAndKeepsBoth() {
        File(dir, "a.txt").writeText("new")
        File(dir, "b.txt").writeText("other")
        File(dir, "sub").mkdirs()
        File(dir, "sub/a.txt").writeText("old")
        open(dir)
        hold("row:a.txt")
        tap("row:b.txt")
        tap("actCopy")
        tap("row:sub")
        await("row:a.txt")
        tap("paste")
        tap("keepBoth")
        awaitThat { File(dir, "sub/a (1).txt").isFile && File(dir, "sub/b.txt").isFile }
        assertEquals("old", File(dir, "sub/a.txt").readText())
        assertEquals("new", File(dir, "sub/a (1).txt").readText())
        assertEquals("other", File(dir, "sub/b.txt").readText())
        assertEquals("the originals stay after a copy", "new", File(dir, "a.txt").readText())
        await("row:a (1).txt")
        awaitThat { Hub.engine.jobs.all { it.finished } }
        rule.runOnUiThread { ui.push(Screen.Tasks) }
        await("taskList")
        assertEquals(0, Hub.engine.jobs.sumOf { it.problemCount })
        assertEquals(0, File(dir, "sub").list()!!.count { it.endsWith(".part") })
    }

    @Test fun searchFindsByPatternAndThePathBarJumpsBack() {
        File(dir, "inner/deeper").mkdirs()
        File(dir, "inner/deeper/report-2026.pdf").writeText("pdf")
        File(dir, "inner/notes.txt").writeText("txt")
        open(dir)
        tap("row:inner")
        tap("row:deeper")
        await("row:report-2026.pdf")
        tap("step:" + dir.name)
        await("row:inner")
        assertEquals(dir.path, ui.current!!.path)

        tap("search")
        await("searchField")
        rule.onNodeWithTag("searchField").performTextInput("*.pdf")
        await("row:report-2026.pdf")
        assertFalse(exists("row:notes.txt"))
    }

    @Test fun anArchiveIsMadeLookedIntoAndExtracted() {
        File(dir, "Trip").mkdirs()
        File(dir, "Trip/day1.txt").writeText("first day")
        open(dir)
        hold("row:Trip")
        tap("actCompress")
        tap("archiveOk")
        awaitThat { File(dir, "Trip.zip").isFile }
        File(dir, "Trip").deleteRecursively()
        rule.runOnUiThread { Hub.filesChanged() }
        tap("row:Trip.zip")
        tap("row:Trip")
        await("row:day1.txt")
        tap("extract")
        awaitThat { File(dir, "Trip/Trip/day1.txt").isFile || File(dir, "Trip/day1.txt").isFile }
        val out = listOf(File(dir, "Trip/Trip/day1.txt"), File(dir, "Trip/day1.txt")).first { it.isFile }
        assertEquals("first day", out.readText())
    }

    @Test fun wifiTransferSwitchesOnShowsTheCodeAndSwitchesOff() {
        rule.runOnUiThread { ui.push(Screen.Wifi) }
        await("wifiWarning")
        rule.onNodeWithTag("wifiStart").performScrollTo().performClick()
        awaitThat { exists("wifiUrl") || exists("wifiFailed") }
        if (exists("wifiUrl")) {
            val server = Hub.wifi
            assertNotNull(server)
            assertTrue(server!!.url.startsWith("http://"))
            assertEquals(6, server.code.length)
            await("wifiCode")
            val before = server.code
            tap("wifiNewCode")
            awaitThat { Hub.wifi?.code != null }
            assertNotNull(before)
            rule.onNodeWithTag("wifiStop").performScrollTo().performClick()
            await("wifiStart")
            assertNull(Hub.wifi)
        } else {
            // This test device is on no local network; the screen must say so and start nothing.
            assertNull(Hub.wifi)
        }
    }

    @Test fun homeLanguageAboutGuideAndThePermissionPage() {
        await("volume:primary")
        assertTrue(rule.onAllNodesWithText("சேமிப்பகம்").fetchSemanticsNodes().isNotEmpty())
        tap("language")
        awaitThat { rule.onAllNodesWithText("Storage").fetchSemanticsNodes().isNotEmpty() }
        tap("menu")
        tap("openAbout")
        await("aboutVersion")
        assertTrue(rule.onAllNodesWithText("Version 0.1").fetchSemanticsNodes().isNotEmpty())
        await("aboutPermissions")
        tap("openGuide")
        awaitThat { rule.onAllNodesWithText("The permission it asks for", substring = true).fetchSemanticsNodes().isNotEmpty() }
        rule.runOnUiThread { ui.home() }
        tap("volume:primary")
        await("pathBar")
        rule.runOnUiThread { ui.access = false }
        await("grant")
        rule.runOnUiThread { ui.access = true }
        await("pathBar")
    }
}
