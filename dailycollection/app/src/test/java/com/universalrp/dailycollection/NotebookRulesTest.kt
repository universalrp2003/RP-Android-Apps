package com.universalrp.dailycollection

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import java.time.DayOfWeek
import java.time.Instant

class NotebookRulesTest {
    private val date = LocalDate.of(2025, 1, 1)
    private val book = Book("b", "1", DayOfWeek.WEDNESDAY, date)
    private val empty = NotebookState(Actor("o", "Owner", Role.OWNER), listOf(book))
    private val loan = empty.nextLoan(book, "P", "F", "N", "1000", date)
    private val base = empty.copy(loans = listOf(loan))

    @Test fun dailyScheduleStartsTomorrowAndIncludesAllWeekdays() {
        assertNull(base.collectionWeek(loan, date))
        (1..160).forEach { day ->
            assertEquals(date.plusDays(day.toLong()), base.dueDate(loan, day))
            assertEquals(day, base.collectionWeek(loan, date.plusDays(day.toLong())))
        }
        assertEquals(7, (1..7).map { base.dueDate(loan, it).dayOfWeek }.toSet().size)
    }
    @Test fun eightyDaysThenRedCarryForwardWithoutDuplicateDebt() {
        val day80 = date.plusDays(80)
        val day81 = date.plusDays(81)
        val first = NotebookPage(date.plusDays(1))
        val next = NotebookPage(day81)
        assertEquals(listOf(first), base.weekButtonTargets(book, day80)[80])
        assertEquals(listOf(next), base.weekButtonTargets(book, day81)[1])
        assertEquals(first, base.previousPage(loan, 1))
        val paid = base.withReceipts(loan, listOf(ReceiptDraft(80, "100", day80)))
        val line = paid.pageLines(book.id, next, day81).single()
        assertEquals(1, line.cycle)
        assertTrue(line.isRed)
        assertEquals(90000L, line.opening)
        assertEquals(1, paid.loans.size)
        assertEquals(paid, NotebookState.decode(paid.encode()))
    }
    @Test fun holidayOnAnyWeekdayDoesNotConsumeDaySlot() {
        val holiday = date.plusDays(2)
        val skipped = base.changeCollectionDay(book, holiday, true, "Holiday")
        assertNull(skipped.collectionWeek(loan, holiday))
        assertEquals(date.plusDays(3), skipped.dueDate(loan, 2))
        assertEquals(date.plusDays(3), skipped.nextCollectionForButtons(book, holiday))
        assertEquals(base.audits, skipped.audits)
        assertEquals(skipped, NotebookState.decode(skipped.encode()))
        assertEquals(date.plusDays(2), skipped.changeCollectionDay(book, holiday, false, "Reopened").dueDate(loan, 2))
    }
    @Test fun finishingCollectionOnlyMarksTodaysBlanksAndIsIdempotent() {
        val other = base.nextLoan(book, "P", "F", "Other", "100", date)
        val future = base.nextLoan(book, "P", "F", "Future", "100", date.plusDays(90))
        val today = date.plusDays(3)
        val paid = base.copy(loans = listOf(loan, other, future))
            .withReceipts(loan, listOf(ReceiptDraft(3, "10", today)))
        val finished = paid.finishCollection(book, today)
        assertEquals(paid.audits.size + 1, finished.audits.size)
        assertNull(finished.ledger().latest().single { it.loanId == other.id }.amountPaise)
        assertEquals(3, finished.ledger().latest().single { it.loanId == other.id }.week)
        assertFalse(finished.ledger().latest().any { it.loanId == future.id })
        assertEquals(finished, finished.finishCollection(book, today))
    }
    @Test fun additionalReceiptAndCorrectionRetainAuditAndBalances() {
        val today = date.plusDays(1)
        val once = base.withTodayReceipt(loan, "10", today)
        val twice = once.withTodayReceipt(loan, "20", today)
        assertEquals(3000L, twice.ledger().latest().single().amountPaise)
        assertEquals(2, twice.audits.size)
        val corrected = twice.withReceipts(loan, listOf(ReceiptDraft(1, "25", today)))
        assertEquals(97500L, corrected.ledger().balance(loan.id).remainingPaise)
        assertEquals(3, corrected.audits.size)
    }
    @Test fun archivedBookRejectsCorrectionsAndReceipts() {
        val archived = base.copy(archiveHistory = base.archiveHistory + BookArchiveEvent("a1", book.id, true, "o", Instant.now()))
        val correction = assertThrows(IllegalArgumentException::class.java) { archived.correctLoan(loan, loan.copy()) }
        assertTrue(correction.message!!.contains("Archived book"))
        val receipt = assertThrows(IllegalArgumentException::class.java) { archived.withReceipts(loan, listOf(ReceiptDraft(1, "10", date.plusDays(1)))) }
        assertTrue(receipt.message!!.contains("Archived book"))
    }
}
