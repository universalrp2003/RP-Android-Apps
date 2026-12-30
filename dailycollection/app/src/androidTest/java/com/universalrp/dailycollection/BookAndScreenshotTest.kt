package com.universalrp.dailycollection

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.window.DialogProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

/** Invented daily loan: verifies the last column of an 80-day receipt page. */
@RunWith(AndroidJUnit4::class)
class BookAndScreenshotTest {
    @get:Rule val ui = createComposeRule()
    @Test fun eightyDayReceiptOverviewAndSave() {
        val started = LocalDate.now().minusDays(80)
        val book = Book("b", "Daily", started.dayOfWeek, started)
        val empty = NotebookState(Actor("o", "Synthetic owner", Role.OWNER), listOf(book))
        val loan = empty.nextLoan(book, "P", "F", "Synthetic customer", "1000", started)
        val original = empty.copy(loans = listOf(loan))
        var saved: NotebookState? = null
        ui.setContent {
            MaterialTheme { Column {
                WeeklyDialog(original, loan, initialWeek = 80, allInitially = false, auditInitially = false,
                    busy = false, privacy = DialogProperties(), allowed = false, historyEnabled = true,
                    dismiss = {}, commit = { next, done -> saved = next; done(null) }, editDetails = {}, renew = {})
            } }
        }
        ui.onNodeWithTag("dueDate-80").performScrollTo().assertExists()
        ui.onNodeWithTag("receiptAmount-80").performScrollTo().performTextReplacement("100")
        ui.onNodeWithTag("receiptSave").performClick()
        ui.runOnIdle {
            val result = requireNotNull(saved)
            assertEquals(80, result.ledger().latest().single().week)
            assertEquals(90000L, result.ledger().balance(loan.id).remainingPaise)
            assertTrue(original.audits.isEmpty())
        }
    }
}
