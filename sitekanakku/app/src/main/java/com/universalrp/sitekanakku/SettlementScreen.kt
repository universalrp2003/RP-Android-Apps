package com.universalrp.sitekanakku

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.LocalDate

@Composable
fun SettlementScreen(data: LedgerData, onDataChange: (LedgerData) -> Unit) {
    val language = data.settings.language
    val context = LocalContext.current
    val today = LocalDate.now()
    var selectedMaistryId by remember { mutableStateOf<String?>(null) }
    val selected = data.maistries.firstOrNull { it.active && it.id == selectedMaistryId }

    if (selected == null) {
        val activeMaistries = data.maistries.filter { it.active }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { ScreenHeader(L10n.get(language, "settlementTab")) }
            if (activeMaistries.isEmpty()) {
                item { Text(L10n.get(language, "noMaistries")) }
            }
            items(activeMaistries, key = { it.id }) { maistry ->
                val balance = SettlementCalculator.currentWeek(data, maistry, today)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(maistry.name, style = MaterialTheme.typography.titleMedium)
                        Text(L10n.get(language, "settlementDay") + ": " + L10n.day(language, maistry.settlementDay))
                        Spacer(Modifier.height(6.dp))
                        Text(
                            L10n.get(language, "netPayable") + ": " + Money.format(balance.netPayable),
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        TextButton(onClick = { selectedMaistryId = maistry.id }) {
                            Text(L10n.get(language, "report"))
                        }
                    }
                }
            }
        }
    } else {
        val currentMaistry = selected
        var preset by remember { mutableStateOf(SettlementRangePreset.THIS_WEEK) }
        var customStart by remember { mutableStateOf(today.minusDays(6)) }
        var customEnd by remember { mutableStateOf(today) }
        var showAdvance by remember { mutableStateOf(false) }
        var showSettlement by remember { mutableStateOf(false) }
        val range = SettlementCalculator.rangeFor(
            preset = preset,
            maistry = currentMaistry,
            today = today,
            customStart = customStart,
            customEnd = customEnd,
        )
        val result = SettlementCalculator.calculate(data, currentMaistry.id, range)

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { selectedMaistryId = null }) { Text("<") }
                    Text(currentMaistry.name, style = MaterialTheme.typography.headlineSmall)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(SettlementRangePreset.values().toList(), key = { it.name }) { item ->
                        FilterChip(
                            selected = preset == item,
                            onClick = { preset = item },
                            label = {
                                Text(L10n.get(language, presetKey(item)), maxLines = 1, softWrap = false)
                            },
                        )
                    }
                }
            }
            if (preset == SettlementRangePreset.CUSTOM) {
                item {
                    DatePickerButton(
                        L10n.get(language, "from"),
                        customStart,
                        {
                            customStart = it
                            if (customStart.isAfter(customEnd)) customEnd = customStart
                        },
                        Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(6.dp))
                    DatePickerButton(
                        L10n.get(language, "to"),
                        customEnd,
                        {
                            customEnd = it
                            if (customEnd.isBefore(customStart)) customStart = customEnd
                        },
                        Modifier.fillMaxWidth(),
                    )
                }
            }
            item {
                SectionCard(L10n.get(language, "report")) {
                    Text(L10n.get(language, "grossWages") + ": " + Money.format(result.grossWages))
                    Text(L10n.get(language, "previousCarryForward") + ": " + Money.format(result.previousCarryForward))
                    Text(L10n.get(language, "advancesInPeriod") + ": " + Money.format(result.advancesInPeriod.toDouble()))
                    Text(L10n.get(language, "settlementsInPeriod") + ": " + Money.format(result.settlementsInPeriod.toDouble()))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        L10n.get(language, "netPayable") + ": " + Money.format(result.netPayable),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            item {
                SectionCard(L10n.get(language, "siteWise")) {
                    if (result.siteBreakdowns.isEmpty()) Text(L10n.get(language, "noEntries"))
                    result.siteBreakdowns.forEach { site ->
                        Text(site.siteName, style = MaterialTheme.typography.titleSmall)
                        site.roles.forEach { role ->
                            Text(roleLine(data, role, language))
                        }
                    }
                }
            }
            item {
                SectionCard(L10n.get(language, "roleWise")) {
                    if (result.roleBreakdowns.isEmpty()) Text(L10n.get(language, "noEntries"))
                    result.roleBreakdowns.forEach { role -> Text(roleLine(data, role, language)) }
                }
            }
            item {
                SectionCard(L10n.get(language, "advancesInPeriod")) {
                    Text(Money.format(result.advancesInPeriod.toDouble()))
                    result.advances.forEach { transaction ->
                        Text(transaction.date.toString() + " · " + Money.format(transaction.amount.toDouble()) + (transaction.note?.let { " · " + it } ?: ""))
                    }
                }
            }
            item {
                SectionCard(L10n.get(language, "settlementsInPeriod")) {
                    Text(Money.format(result.settlementsInPeriod.toDouble()))
                    result.settlements.forEach { transaction ->
                        Text(transaction.date.toString() + " · " + Money.format(transaction.amount.toDouble()) + (transaction.note?.let { " · " + it } ?: ""))
                    }
                }
            }
            item {
                Button(
                    onClick = { showAdvance = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(L10n.get(language, "giveAdvance")) }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = { showSettlement = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(L10n.get(language, "settlePay")) }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        ExportShare.shareText(
                            context,
                            ExportText.settlementText(data, currentMaistry, range, language),
                            language,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(L10n.get(language, "shareWhatsApp")) }
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        ExportShare.sharePdf(
                            context,
                            "maistry-settlement.pdf",
                            ExportText.settlementPdfText(data, currentMaistry, range, language),
                            language,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(L10n.get(language, "exportPdf")) }
            }
        }

        if (showAdvance) {
            CashDialog(
                title = L10n.get(language, "advanceTitle"),
                initialAmount = 0,
                initialDate = today,
                language = language,
                onDismiss = { showAdvance = false },
                onConfirm = { date, amount, note ->
                    onDataChange(
                        LedgerActions.recordCash(
                            data = data,
                            maistryId = currentMaistry.id,
                            date = date,
                            type = CashType.ADVANCE,
                            amount = amount,
                            periodStart = range.start,
                            periodEnd = range.end,
                            note = note,
                        ),
                    )
                    showAdvance = false
                },
            )
        }
        if (showSettlement) {
            CashDialog(
                title = L10n.get(language, "settlementTitle"),
                initialAmount = result.netPayableRounded.coerceAtLeast(0),
                initialDate = today,
                language = language,
                helperText = L10n.get(language, "fullOrPartial"),
                onDismiss = { showSettlement = false },
                onConfirm = { date, amount, note ->
                    onDataChange(
                        LedgerActions.recordCash(
                            data = data,
                            maistryId = currentMaistry.id,
                            date = date,
                            type = CashType.SETTLEMENT,
                            amount = amount,
                            periodStart = range.start,
                            periodEnd = range.end,
                            note = note,
                        ),
                    )
                    showSettlement = false
                },
            )
        }
    }
}

private fun presetKey(preset: SettlementRangePreset): String = when (preset) {
    SettlementRangePreset.THIS_WEEK -> "thisWeek"
    SettlementRangePreset.LAST_WEEK -> "lastWeek"
    SettlementRangePreset.THIS_MONTH -> "thisMonth"
    SettlementRangePreset.ALL_UNSETTLED -> "allUnsettled"
    SettlementRangePreset.CUSTOM -> "customRange"
}

private fun roleLine(data: LedgerData, role: RoleTotal, language: AppLanguage): String {
    val rates = role.rateSnapshots.joinToString("/") { Money.format(it.toDouble()) }
    return role.displayName(language, data.roles) + ": " + Money.formatCount(role.workerDays) +
        " × " + rates + " = " + Money.format(role.laborCost)
}
