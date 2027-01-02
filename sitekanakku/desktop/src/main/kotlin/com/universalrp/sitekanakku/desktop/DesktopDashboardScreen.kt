package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.Money

@Composable
fun DesktopDashboardScreen(controller: DesktopController) {
    val language = controller.language
    val range = controller.range()
    val totals = DesktopLedgerQueries.totals(controller.data, range)
    val workers = DesktopLedgerQueries.workers(controller.data, range)
    val attendance = DesktopLedgerQueries.attendance(controller.data, controller.filter())
    val cash = DesktopLedgerQueries.cash(controller.data, controller.filter())
    DesktopScreen(
        controller = controller,
        title = controller.data.businessName ?: desktopText(controller, "Ledger dashboard", "கணக்கு டாஷ்போர்டு"),
        subtitle = desktopText(controller,
            "Live totals from the same Android ledger calculations.",
            "Android கணக்கீட்டு இயந்திரத்திலிருந்து நேரடி மொத்தங்கள்."),
        filters = true,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            DesktopMetric(desktopText(controller, "Gross wages", "மொத்த கூலி"), Money.format(totals.grossWages), Modifier.weight(1f))
            DesktopMetric(desktopText(controller, "Advances", "முன்பணம்"), Money.format(totals.advances.toDouble()), Modifier.weight(1f))
            DesktopMetric(desktopText(controller, "Settlements", "கணக்கு முடிப்பு"), Money.format(totals.settlements.toDouble()), Modifier.weight(1f))
            DesktopMetric(desktopText(controller, "Net balance", "நிகர மீதி"), Money.format(totals.balance), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                controller.exportPdf(
                    desktopText(controller, "Site Ledger report", "சைட் கணக்கு அறிக்கை"),
                    DesktopReportText.ledger(controller.data, range, language),
                )
            }) { Text(desktopText(controller, "Export PDF report", "PDF அறிக்கை ஏற்றுமதி")) }
            Button(onClick = { controller.exportCsv("ledger") }) {
                Text(desktopText(controller, "Export CSV", "CSV ஏற்றுமதி"))
            }
        }
        DesktopSection(desktopText(controller, "Crew & work-role summaries", "மேஸ்திரிகள் & வேலை வகை சுருக்கம்")) {
            if (workers.isEmpty()) DesktopEmpty(desktopText(controller,
                "Add a site, maistry and attendance to see worker-day totals.",
                "ஆள் நாட்கள் மற்றும் கூலி சுருக்கம் காண சைட், மேஸ்திரி மற்றும் வருகையைச் சேர்க்கவும்."))
            workers.forEach { worker ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(worker.maistryName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("${Money.formatCount(worker.workerDays)} ${L10n.get(language, "days")} · " +
                            Money.format(worker.laborCost), style = MaterialTheme.typography.bodySmall)
                        worker.roles.forEach { role ->
                            Text("  ${role.displayName(language, controller.data.roles)}: " +
                                "${Money.formatCount(role.workerDays)} = ${Money.format(role.laborCost)}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
        DesktopSection(desktopText(controller, "Filtered attendance", "வடிகட்டிய வருகை")) {
            if (attendance.isEmpty()) DesktopEmpty(L10n.get(language, "noEntries"))
            attendance.take(10).forEach { entry ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${entry.date} · ${controller.data.site(entry.siteId)?.name} · " +
                        entry.displayName(language, controller.data.roles), modifier = Modifier.weight(1f))
                    Text("${Money.formatCount(entry.count)} × ${Money.format(entry.rateSnapshot.toDouble())} = " +
                        Money.format(entry.laborCost))
                }
                entry.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            if (attendance.size > 10) Text("+ ${attendance.size - 10} ${desktopText(controller, "more", "மேலும்")}")
        }
        DesktopSection(desktopText(controller, "Filtered advances & settlements", "வடிகட்டிய முன்பணம் & கணக்கு முடிப்பு")) {
            if (cash.isEmpty()) DesktopEmpty(desktopText(controller, "No cash transactions in this selection.",
                "இந்த தேர்வில் பணப் பரிவர்த்தனைகள் இல்லை."))
            cash.take(10).forEach { transaction ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${transaction.date} · ${controller.data.maistry(transaction.maistryId)?.name} · " +
                        DesktopLedgerQueries.cashTypeLabel(transaction.type), modifier = Modifier.weight(1f))
                    Text(Money.format(transaction.amount.toDouble()))
                }
                transaction.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
}

@Composable
private fun DesktopMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(label, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary)
        }
    }
}
