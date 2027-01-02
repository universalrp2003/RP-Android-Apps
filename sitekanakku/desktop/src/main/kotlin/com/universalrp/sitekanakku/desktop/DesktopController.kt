package com.universalrp.sitekanakku.desktop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.universalrp.sitekanakku.AppLanguage
import com.universalrp.sitekanakku.DateRange
import com.universalrp.sitekanakku.LedgerActions
import com.universalrp.sitekanakku.LedgerData
import java.io.File
import java.time.LocalDate

enum class DesktopDestination { DASHBOARD, ATTENDANCE, CASH, SITES, SETUP, SETTINGS }

/** Desktop state holder; it is also usable by headless Compose screenshot tests. */
class DesktopController(
    val store: DesktopLedgerStore = DesktopLedgerStore(DesktopLedgerStore.ledgerFile()),
    initialData: LedgerData? = null,
) {
    private val persist = initialData == null
    var data by mutableStateOf(initialData ?: store.read())
        private set
    var destination by mutableStateOf(DesktopDestination.DASHBOARD)
    var query by mutableStateOf("")
    var rangeStartText by mutableStateOf("")
    var rangeEndText by mutableStateOf("")
    var selectedDate by mutableStateOf(LocalDate.now())
    var selectedSiteId by mutableStateOf<String?>(null)
    var selectedMaistryId by mutableStateOf<String?>(null)
    var notice by mutableStateOf<String?>(null)
    var error by mutableStateOf<String?>(null)

    val language: AppLanguage get() = data.settings.language
    val dark: Boolean get() = data.settings.darkTheme
    val tamil: Boolean get() = language == AppLanguage.TAMIL

    fun update(transform: (LedgerData) -> LedgerData) {
        try {
            val next = transform(data)
            if (persist) store.write(next)
            data = next
            error = null
        } catch (exception: Exception) {
            error = exception.message ?: exception.javaClass.simpleName
        }
    }

    fun setLanguage(value: AppLanguage) = update { LedgerActions.setLanguage(it, value) }
    fun setDark(value: Boolean) = update { LedgerActions.setDarkTheme(it, value) }

    fun range(): DateRange {
        val start = rangeStartText.trim().takeIf { it.isNotEmpty() }?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }
        val end = rangeEndText.trim().takeIf { it.isNotEmpty() }?.let {
            runCatching { LocalDate.parse(it) }.getOrNull()
        }
        return if (start != null && end != null && start.isAfter(end)) DateRange(end, start) else DateRange(start, end)
    }

    fun filter() = TransactionFilter(range(), query)

    fun clearFilters() {
        query = ""
        rangeStartText = ""
        rangeEndText = ""
    }

    fun backupJson() {
        val output = DesktopFileDialogs.saveJson(File("sitekanakku-backup.json"))
        if (output != null) runCatching {
            output.writeText(com.universalrp.sitekanakku.LedgerCodec.encode(data), Charsets.UTF_8)
            notice = "JSON backup saved."
            error = null
        }.onFailure { error = it.message ?: "Could not save backup" }
    }

    fun restoreJson() {
        val input = DesktopFileDialogs.openJson()
        if (input != null) runCatching {
            val restored = input.bufferedReader(Charsets.UTF_8).use {
                com.universalrp.sitekanakku.LedgerCodec.decode(it.readText())
            }
            update { restored }
            notice = "JSON backup restored."
        }.onFailure { error = it.message ?: "Could not restore backup" }
    }

    fun exportCsv(kind: String = "ledger") {
        val output = DesktopFileDialogs.saveCsv(File("site-ledger-$kind.csv"))
        if (output != null) runCatching {
            val text = when (kind) {
                "attendance" -> DesktopCsvExporter.attendanceCsv(data, filter())
                "cash" -> DesktopCsvExporter.cashCsv(data, filter())
                else -> DesktopCsvExporter.ledgerCsv(data, filter())
            }
            output.writeText(text, Charsets.UTF_8)
            notice = "CSV export saved."
            error = null
        }.onFailure { error = it.message ?: "Could not export CSV" }
    }

    fun exportPdf(title: String, text: String, initialName: String = "site-ledger-report") {
        val output = DesktopFileDialogs.savePdf(File("$initialName.pdf"))
        if (output != null) runCatching {
            DesktopPdfExporter().write(output, title, text)
            notice = "PDF report saved."
            error = null
        }.onFailure { error = it.message ?: "Could not export PDF" }
    }
}
