package com.universalrp.smartfiles

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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

    // Every look at the screen uses the unmerged tree: its nodes are complete when they are fetched
    // on the main thread, so this test thread never works anything out while the screen is drawing.
    private fun node(tag: String) = rule.onNodeWithTag(tag, useUnmergedTree = true)
    private fun exists(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun shows(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun await(tag: String) = rule.waitUntil(20_000) { exists(tag) }
    private fun awaitThat(what: () -> Boolean) = rule.waitUntil(20_000) { what() }
    private fun tap(tag: String) { await(tag); node(tag).performClick() }
    /** For a button inside something that scrolls and may lie outside the visible part. */
    private fun tapScrolled(tag: String) { await(tag); node(tag).performScrollTo().performClick() }
    private fun hold(tag: String) { await(tag); node(tag).performTouchInput { longClick() } }
    private fun type(tag: String, text: String) { await(tag); node(tag).performTextReplacement(text) }

    /** Waits until no task is running and the screen has taken in what the task changed. */
    private fun settle() {
        awaitThat { Hub.engine.jobs.all { it.finished } }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        rule.waitForIdle()
    }
    private fun open(path: File) = rule.runOnUiThread { ui.openFolder(path.path) }

    @Test fun aFolderIsMadeRenamedBinnedAndRestored() {
        open(dir)
        await("emptyFolder")
        tap("newFolder")
        type("nameField", "படங்கள் 2026")
        tap("nameOk")
        await("row:படங்கள் 2026")
        assertTrue(File(dir, "படங்கள் 2026").isDirectory)

        hold("row:படங்கள் 2026")
        tapScrolled("actRename")
        type("nameField", "Renamed")
        tap("nameOk")
        await("row:Renamed")
        assertFalse(File(dir, "படங்கள் 2026").exists())
        File(dir, "Renamed/inside.txt").writeText("kept")

        hold("row:Renamed")
        tap("actDelete")
        tap("deleteOk")
        awaitThat { !File(dir, "Renamed").exists() }
        awaitThat { Hub.trash.list().any { it.originalPath == File(dir, "Renamed").path } }
        settle()
        await("emptyFolder")

        rule.runOnUiThread { ui.push(Screen.Bin) }
        tap("row:Renamed")
        tap("binRestore")
        awaitThat { File(dir, "Renamed/inside.txt").isFile }
        settle()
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
        // The task stops at the name that is already there and waits for the answer.
        awaitThat { Hub.engine.jobs.any { it.question != null } }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        tap("keepBoth")
        awaitThat { File(dir, "sub/a (1).txt").isFile && File(dir, "sub/b.txt").isFile }
        settle()
        assertEquals("old", File(dir, "sub/a.txt").readText())
        assertEquals("new", File(dir, "sub/a (1).txt").readText())
        assertEquals("other", File(dir, "sub/b.txt").readText())
        assertEquals("the originals stay after a copy", "new", File(dir, "a.txt").readText())
        await("row:a (1).txt")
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
        tapScrolled("step:" + dir.name)
        await("row:inner")
        assertEquals(dir.path, ui.current!!.path)

        tap("search")
        type("searchField", "*.pdf")
        await("row:report-2026.pdf")
        assertFalse(exists("row:notes.txt"))
    }

    @Test fun anArchiveIsMadeLookedIntoAndExtracted() {
        File(dir, "Trip").mkdirs()
        File(dir, "Trip/day1.txt").writeText("first day")
        open(dir)
        hold("row:Trip")
        tapScrolled("actCompress")
        tap("archiveOk")
        awaitThat { File(dir, "Trip.zip").isFile }
        settle()
        File(dir, "Trip").deleteRecursively()
        rule.runOnUiThread { Hub.filesChanged() }
        tap("row:Trip.zip")
        tap("row:Trip")
        await("row:day1.txt")
        tap("extract")
        awaitThat { File(dir, "Trip/Trip/day1.txt").isFile || File(dir, "Trip/day1.txt").isFile }
        settle()
        val out = listOf(File(dir, "Trip/Trip/day1.txt"), File(dir, "Trip/day1.txt")).first { it.isFile }
        assertEquals("first day", out.readText())
    }

    @Test fun wifiTransferSwitchesOnShowsTheCodeAndSwitchesOff() {
        rule.runOnUiThread { ui.push(Screen.Wifi) }
        await("wifiWarning")
        tapScrolled("wifiStart")
        awaitThat { exists("wifiUrl") || exists("wifiFailed") }
        if (exists("wifiUrl")) {
            val server = Hub.wifi
            assertNotNull(server)
            assertTrue(server!!.url.startsWith("http://"))
            assertEquals(6, server.code.length)
            await("wifiCode")
            val before = server.code
            tapScrolled("wifiNewCode")
            awaitThat { Hub.wifi?.code != null }
            assertNotNull(before)
            tapScrolled("wifiStop")
            await("wifiStart")
            assertNull(Hub.wifi)
        } else {
            // This test device is on no local network; the screen must say so and start nothing.
            assertNull(Hub.wifi)
        }
    }

    @Test fun homeLanguageAboutGuideAndThePermissionPage() {
        await("volume:primary")
        assertTrue(shows("சேமிப்பகம்"))
        tap("language")
        awaitThat { shows("Storage") }
        tap("menu")
        tap("openAbout")
        await("aboutVersion")
        assertTrue(shows("Version 0.1"))
        await("aboutPermissions")
        tapScrolled("openGuide")
        awaitThat { shows("The permission it asks for") }
        rule.runOnUiThread { ui.home() }
        tap("volume:primary")
        await("pathBar")
        rule.runOnUiThread { ui.access = false }
        await("grant")
        rule.runOnUiThread { ui.access = true }
        await("pathBar")
    }
}
