package com.universalrp.dailycollection

import android.content.Context
import android.view.WindowManager
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Disposable emulator only. No owner notebook or real biometric credential. */
@RunWith(AndroidJUnit4::class)
class OwnerBookTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun waitFor(tag: String) {
        ui.waitUntil(20_000) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun enter(tag: String, value: String) {
        ui.onNodeWithTag(tag).performScrollTo().performTextInput(value)
    }

    private fun unlock() {
        ui.onNodeWithTag("unlockContinue").assertIsEnabled()
            .performSemanticsAction(SemanticsActions.OnClick) { it() }
    }

    @Test fun createTamilBookReopenAndCheckEncryptedStorage() {
        val password = "synthetic-only-passphrase"
        ui.runOnIdle {
            assertTrue(ui.activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
            ui.activity.getSharedPreferences("preferences", Context.MODE_PRIVATE).edit()
                .putBoolean("biometricWanted", false).commit()
        }
        waitFor("understandPasswordHelp")
        ui.onNodeWithTag("understandPasswordHelp").performClick()
        enter("ownerName", "Synthetic Business")
        enter("unlockPassword", password)
        enter("confirmPassword", password)
        unlock()
        waitFor("newBook")
        ui.onNodeWithTag("newBook").performClick()
        waitFor("bookNumber")
        enter("bookNumber", "Test ௧")
        ui.onNodeWithTag("bookSave").performClick()
        waitFor("bookHeader")
        val file = File(ui.activity.filesDir, "notebooks.dvb")
        val bytes = file.readBytes()
        assertArrayEquals(byteArrayOf(0x44, 0x43, 0x42, 1), bytes.copyOfRange(0, 4))
        val notebook = NotebookState.decode(BackupCrypto.open(bytes, password.toCharArray()))
        assertEquals("Test ௧", notebook.books.single().number)
        val weekly = bytes.copyOf().apply { this[0] = 0x56; this[1] = 0x56 }
        assertTrue(runCatching { BackupCrypto.open(weekly, password.toCharArray()) }.exceptionOrNull() is IllegalArgumentException)
        ui.activityRule.scenario.recreate()
        waitFor("unlockPassword")
        ui.onNodeWithTag("ownerName").assertDoesNotExist()
        enter("unlockPassword", password)
        unlock()
        waitFor("notebookOwnerName")
        ui.onNodeWithTag("notebookOwnerName").assertTextContains("Synthetic Business", substring = true)
        assertArrayEquals(bytes, file.readBytes())
    }
}
