package com.universalrp.smartfiles

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Another app asks the person for files, the way a music player's "add songs" does. */
@RunWith(AndroidJUnit4::class)
class PickTest {
    @get:Rule(order = 0) val prepared = Prepared()
    @get:Rule(order = 1) val rule = createEmptyComposeRule()
    private lateinit var dir: File

    @Before fun start() { dir = Prepared.folder("pick") }
    @After fun finish() { Prepared.clean(dir) }

    private fun exists(tag: String) = rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun await(tag: String) = rule.waitUntil(20_000) { exists(tag) }
    private fun tap(tag: String) { await(tag); rule.onNodeWithTag(tag, useUnmergedTree = true).performClick() }
    private fun tapRow(name: String) {
        await("pickList")
        rule.onNodeWithTag("pickList", useUnmergedTree = true).performScrollToNode(hasTestTag("pickRow:$name"))
        tap("pickRow:$name")
    }

    private fun ask(many: Boolean): Intent {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return Intent(Intent.ACTION_GET_CONTENT).setClass(context, PickActivity::class.java).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*")).putExtra(Intent.EXTRA_ALLOW_MULTIPLE, many)
    }

    /** The chooser opens in Downloads; one step up is the top of the storage, where the test folder lies. */
    private fun goToTestFolder() {
        await("pickPath")
        if (Media.downloads().isDirectory) tap("back")
        tapRow(dir.name)
    }

    @Test fun theAskingAppGetsOnlyTheSongsThatWereTicked() {
        File(dir, "one.mp3").writeText("first song")
        File(dir, "two.mp3").writeText("second song")
        File(dir, "three.mp3").writeText("third song")
        File(dir, "notes.txt").writeText("not a song")
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        ActivityScenario.launchActivityForResult<PickActivity>(ask(many = true)).use { scenario ->
            goToTestFolder()
            await("pickRow:one.mp3")
            assertFalse("only sound files are offered to an app that asked for sound", exists("pickRow:notes.txt"))
            tap("pickRow:one.mp3")
            tap("pickRow:three.mp3")
            tap("pickDone")
            val result = scenario.result
            assertEquals(Activity.RESULT_OK, result.resultCode)
            val data = result.resultData
            assertNotNull(data)
            val clip = data!!.clipData
            assertNotNull(clip)
            assertEquals(2, clip!!.itemCount)
            val wanted = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            assertEquals("reading, and keeping that reading", wanted, data!!.flags and wanted)
            assertEquals("writing is never given", 0, data.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val read = (0 until clip.itemCount).map { index ->
                val address = clip.getItemAt(index).uri
                assertEquals(context.packageName + ".files", address.authority)
                context.contentResolver.openInputStream(address)!!.use { it.readBytes().toString(Charsets.UTF_8) }
            }
            assertEquals(listOf("first song", "third song"), read)
            assertEquals(clip.getItemAt(0).uri, data.data)
        }
    }

    @Test fun oneFileIsGivenWithOneTapAndBackGivesNothing() {
        File(dir, "only.mp3").writeText("the song")
        ActivityScenario.launchActivityForResult<PickActivity>(ask(many = false)).use { scenario ->
            goToTestFolder()
            assertFalse(exists("pickDone"))
            tap("pickRow:only.mp3")
            val result = scenario.result
            assertEquals(Activity.RESULT_OK, result.resultCode)
            assertTrue(result.resultData!!.data.toString().endsWith("only.mp3"))
        }
        ActivityScenario.launchActivityForResult<PickActivity>(ask(many = true)).use { scenario ->
            tap("pickCancel")
            assertEquals(Activity.RESULT_CANCELED, scenario.result.resultCode)
        }
    }
}
