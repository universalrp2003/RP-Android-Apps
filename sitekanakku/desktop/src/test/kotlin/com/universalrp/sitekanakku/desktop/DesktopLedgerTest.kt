package com.universalrp.sitekanakku.desktop

import com.universalrp.sitekanakku.CashType
import com.universalrp.sitekanakku.LedgerCodec
import com.universalrp.sitekanakku.LedgerTestFixtures
import com.universalrp.sitekanakku.LedgerActions
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DesktopLedgerTest {
    @Test
    fun androidJsonSchemaAndDesktopPathsRoundTrip() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.5)
        data = LedgerActions.recordCash(data, "maistry-1", LedgerTestFixtures.start,
            CashType.ADVANCE, 500, note = "morning, \"Tamil\"")
        data = LedgerActions.updateBusinessProfile(data, "Acme Constructions", "9999999999 · Trichy")
        val encoded = LedgerCodec.encode(data)
        assertEquals(data, LedgerCodec.decode(encoded))
        assertTrue(encoded.contains("\"app\": \"sitekanakku\""))
        assertTrue(encoded.contains("\"schemaVersion\": 1"))
        assertFalse(encoded.contains("desktopOnly"))
        assertTrue(DesktopLedgerStore.ledgerFile(
            osName = "Windows 11", appData = "C:\\Users\\Test\\AppData\\Roaming", home = "C:\\Users\\Test",
        ).path.replace('\\', '/').endsWith("/AppData/Roaming/Site Ledger/ledger.json"))
        assertTrue(DesktopLedgerStore.ledgerFile(
            osName = "Linux", home = "/home/test", xdgConfigHome = null,
        ).path.replace('\\', '/').endsWith("/.config/site-ledger/ledger.json"))
        assertTrue(DesktopLedgerStore.ledgerFile(
            osName = "Linux", home = "/home/test", xdgConfigHome = "/tmp/xdg",
        ).path.replace('\\', '/').endsWith("/tmp/xdg/site-ledger/ledger.json"))
    }

    @Test
    fun storeAndDesktopMutationsPreserveHistoryAndDeleteSafely() {
        val directory = Files.createTempDirectory("site-ledger-store").toFile()
        val store = DesktopLedgerStore(File(directory, "ledger.json"))
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.0)
        store.write(data)
        assertEquals(data, store.read())
        val entry = data.attendanceEntries.single()
        data = store.update { DesktopLedgerActions.updateAttendance(it, entry.id, 3.5, "edited") }
        assertEquals(3.5, store.read().attendanceEntries.single().count, 0.001)
        assertEquals(1100, store.read().attendanceEntries.single().rateSnapshot)
        data = store.update { DesktopLedgerActions.addCash(it, "maistry-1", LedgerTestFixtures.start,
            CashType.SETTLEMENT, 700) }
        val cash = data.cashTransactions.single()
        data = store.update { DesktopLedgerActions.updateCash(it, cash.id, cash.date, CashType.ADVANCE,
            800, null, null, "changed") }
        assertEquals(CashType.ADVANCE, store.read().cashTransactions.single().type)
        assertEquals(800, store.read().cashTransactions.single().amount)
        data = store.update { DesktopLedgerActions.deleteCash(it, cash.id) }
        assertTrue(data.cashTransactions.isEmpty())
        data = store.update { DesktopLedgerActions.deleteAttendance(it, entry.id) }
        assertTrue(data.attendanceEntries.isEmpty())
        data = store.update { DesktopLedgerActions.deleteSite(it, "site-a") }
        assertEquals(1, data.sites.size)
        store.write(data)
        assertEquals(data, store.read())
    }

    @Test
    fun csvIsUtf8QuotedSearchableAndFiltered() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.0)
        data = LedgerActions.recordCash(data, "maistry-1", LedgerTestFixtures.start,
            CashType.ADVANCE, 500, note = "morning, \"Tamil\"")
        val csv = DesktopCsvExporter.ledgerCsv(data)
        assertTrue(csv.startsWith("\uFEFF"))
        assertTrue(csv.contains("\"morning, \"\"Tamil\"\"\""))
        assertTrue(csv.contains("attendance"))
        assertTrue(csv.contains("cash"))
        val filtered = DesktopCsvExporter.ledgerCsv(data, TransactionFilter(query = "no-such-row"))
        assertFalse(filtered.contains("attendance"))
        assertFalse(filtered.contains("cash"))
        val attendance = DesktopCsvExporter.attendanceCsv(data, TransactionFilter(siteId = "site-a"))
        assertTrue(attendance.contains("Siddiq Site"))
        val cash = DesktopCsvExporter.cashCsv(data, TransactionFilter(maistryId = "maistry-1"))
        assertTrue(cash.contains("Advance"))
    }

    @Test
    fun desktopEditsApplySelectedDimensionsAndValidateReferences() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.0)
        val original = data.attendanceEntries.single()
        val newRole = data.rolesFor("maistry-2").first()
        data = DesktopLedgerActions.updateAttendance(
            data, original.id, 3.0, "moved",
            date = LedgerTestFixtures.start.plusDays(1), siteId = "site-b",
            maistryId = "maistry-2", roleId = newRole.id,
        )
        val moved = data.attendanceEntries.single()
        assertEquals("site-b", moved.siteId)
        assertEquals("maistry-2", moved.maistryId)
        assertEquals(newRole.id, moved.roleId)
        assertEquals(newRole.dailyRate, moved.rateSnapshot)
        assertEquals(newRole.nameTamil, moved.roleNameSnapshotTamil)

        data = DesktopLedgerActions.addCash(data, "maistry-1", LedgerTestFixtures.start,
            CashType.ADVANCE, 500)
        val cash = data.cashTransactions.single()
        data = DesktopLedgerActions.updateCash(data, cash.id, cash.date, CashType.SETTLEMENT,
            700, null, null, "moved", maistryId = "maistry-2")
        assertEquals("maistry-2", data.cashTransactions.single().maistryId)
        assertEquals(CashType.SETTLEMENT, data.cashTransactions.single().type)
    }

    @Test
    fun totalsAndWorkerSummariesUseAndroidRateSnapshots() {
        var data = LedgerTestFixtures.baseData()
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start, 2.0)
        data = LedgerActions.updateRole(data, "maistry-1-mason", "புதிய", "Senior Mason", 1500)
        data = LedgerTestFixtures.attendance(data, LedgerTestFixtures.start.plusDays(1), 1.0)
        data = LedgerActions.recordCash(data, "maistry-1", LedgerTestFixtures.start,
            CashType.ADVANCE, 500)
        val range = com.universalrp.sitekanakku.DateRange(LedgerTestFixtures.start,
            LedgerTestFixtures.start.plusDays(6))
        val totals = DesktopLedgerQueries.totals(data, range)
        assertEquals(3700.0, totals.grossWages, 0.001)
        assertEquals(500, totals.advances)
        assertEquals(3200.0, totals.balance, 0.001)
        val workers = DesktopLedgerQueries.workers(data, range)
        assertEquals(1, workers.size)
        assertEquals(3.0, workers.single().workerDays, 0.001)
        assertEquals(2, workers.single().roles.size)
    }
}
