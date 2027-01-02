package com.universalrp.sitekanakku.desktop

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.universalrp.sitekanakku.CashTransaction
import com.universalrp.sitekanakku.CashType
import com.universalrp.sitekanakku.L10n
import com.universalrp.sitekanakku.Money
import java.time.LocalDate

@Composable
fun DesktopCashScreen(controller: DesktopController) {
    var addingType by remember { mutableStateOf<CashType?>(null) }
    var editing by remember { mutableStateOf<CashTransaction?>(null) }
    var deleting by remember { mutableStateOf<CashTransaction?>(null) }
    val transactions = DesktopLedgerQueries.cash(controller.data, controller.filter())
    DesktopScreen(
        controller = controller,
        title = desktopText(controller, "Advances & settlements", "முன்பணம் & கணக்கு முடிப்பு"),
        subtitle = desktopText(controller, "Record and maintain cash advances and wage settlements.",
            "முன்பணம் மற்றும் கூலி கணக்கு முடிப்புகளைப் பதிவு செய்து பராமரிக்கவும்."),
        filters = true,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { addingType = CashType.ADVANCE }) {
                Text(L10n.get(controller.language, "giveAdvance"))
            }
            Button(onClick = { addingType = CashType.SETTLEMENT }) {
                Text(L10n.get(controller.language, "settlePay"))
            }
            OutlinedButton(onClick = { controller.exportCsv("cash") }) {
                Text(desktopText(controller, "Export cash CSV", "பண CSV ஏற்றுமதி"))
            }
        }
        if (transactions.isEmpty()) DesktopEmpty(desktopText(controller,
            "No cash transactions in this selection.", "இந்த தேர்வில் பணப் பரிவர்த்தனைகள் இல்லை."))
        transactions.forEach { transaction ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${transaction.date} · ${controller.data.maistry(transaction.maistryId)?.name ?: transaction.maistryId}",
                                style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(DesktopLedgerQueries.cashTypeLabel(transaction.type) +
                                (transaction.periodStart?.let { " · ${it} → ${transaction.periodEnd}" } ?: ""))
                        }
                        Text(Money.format(transaction.amount.toDouble()), style = MaterialTheme.typography.titleSmall)
                    }
                    transaction.note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { editing = transaction }) { Text(L10n.get(controller.language, "editSite")) }
                        TextButton(onClick = { deleting = transaction }) {
                            Text(desktopText(controller, "Delete", "அழி"), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
    addingType?.let { type ->
        CashEditorDialog(controller, null, type, onDismiss = { addingType = null })
    }
    editing?.let { transaction ->
        CashEditorDialog(controller, transaction, transaction.type, onDismiss = { editing = null })
    }
    deleting?.let { transaction ->
        DesktopConfirm(
            controller = controller,
            title = desktopText(controller, "Delete cash transaction", "பணப் பரிவர்த்தனையை நீக்க"),
            message = "${transaction.date} · ${Money.format(transaction.amount.toDouble())}",
            onDismiss = { deleting = null },
            onConfirm = {
                controller.update { DesktopLedgerActions.deleteCash(it, transaction.id) }
                deleting = null
            },
        )
    }
}

@Composable
private fun CashEditorDialog(
    controller: DesktopController,
    initial: CashTransaction?,
    initialType: CashType,
    onDismiss: () -> Unit,
) {
    val data = controller.data
    var dateText by remember(initial?.id) { mutableStateOf((initial?.date ?: LocalDate.now()).toString()) }
    var maistryId by remember(initial?.id) {
        mutableStateOf(initial?.maistryId ?: controller.selectedMaistryId ?: data.maistries.firstOrNull()?.id)
    }
    var type by remember(initial?.id) { mutableStateOf(initialType) }
    var amountText by remember(initial?.id) { mutableStateOf((initial?.amount ?: 0).toString()) }
    var periodStartText by remember(initial?.id) { mutableStateOf(initial?.periodStart?.toString().orEmpty()) }
    var periodEndText by remember(initial?.id) { mutableStateOf(initial?.periodEnd?.toString().orEmpty()) }
    var note by remember(initial?.id) { mutableStateOf(initial?.note.orEmpty()) }
    var formError by remember { mutableStateOf<String?>(null) }
    DesktopDialog(
        title = desktopText(controller,
            if (initial == null) "Add cash transaction" else "Edit cash transaction",
            if (initial == null) "பணப் பரிவர்த்தனை சேர்" else "பணப் பரிவர்த்தையைத் திருத்து"),
        onDismiss = onDismiss,
        onConfirm = {
            val date = runCatching { LocalDate.parse(dateText) }.getOrNull()
            val start = periodStartText.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val end = periodEndText.takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val amount = amountText.toIntOrNull()
            when {
                date == null || (periodStartText.isNotBlank() && start == null) ||
                    (periodEndText.isNotBlank() && end == null) ->
                    formError = desktopText(controller, "Enter valid dates (yyyy-mm-dd).", "சரியான தேதிகளை உள்ளிடவும்.")
                maistryId == null -> formError = L10n.get(controller.language, "selectMaistry")
                amount == null || amount <= 0 -> formError = L10n.get(controller.language, "invalidAmount")
                start != null && end != null && start.isAfter(end) ->
                    formError = desktopText(controller, "Period start must not be after period end.",
                        "காலத் தொடக்கத் தேதி முடிவுத் தேதிக்குப் பிறகு இருக்கக் கூடாது.")
                else -> {
                    controller.update {
                        if (initial == null) DesktopLedgerActions.addCash(
                            it, maistryId!!, date, type, amount, start, end, note,
                        ) else DesktopLedgerActions.updateCash(
                            it, initial.id, date, type, amount, start, end, note,
                            maistryId = maistryId!!,
                        )
                    }
                    if (controller.error == null) onDismiss()
                }
            }
        },
        confirmText = L10n.get(controller.language, "save"),
        cancelText = L10n.get(controller.language, "cancel"),
    ) {
        DesktopField(dateText, { dateText = it }, desktopText(controller, "Date (yyyy-mm-dd)", "தேதி (yyyy-mm-dd)"))
        DesktopDropdown(
            label = L10n.get(controller.language, "selectMaistry"), items = data.maistries,
            selected = data.maistry(maistryId.orEmpty()),
            onSelect = { maistryId = it.id }, text = { it.name }, modifier = Modifier.fillMaxWidth(),
        )
        DesktopDropdown(
            label = desktopText(controller, "Transaction type", "பரிவர்த்தனை வகை"),
            items = listOf(CashType.ADVANCE, CashType.SETTLEMENT), selected = type,
            onSelect = { type = it },
            text = { if (it == CashType.ADVANCE) L10n.get(controller.language, "advance")
            else L10n.get(controller.language, "settlement") }, modifier = Modifier.fillMaxWidth(),
        )
        DesktopField(amountText, { amountText = it }, L10n.get(controller.language, "amount"))
        DesktopField(periodStartText, { periodStartText = it },
            desktopText(controller, "Period start (optional)", "காலத் தொடக்கம் (விருப்பம்)"))
        DesktopField(periodEndText, { periodEndText = it },
            desktopText(controller, "Period end (optional)", "கால முடிவு (விருப்பம்)"))
        DesktopField(note, { note = it }, L10n.get(controller.language, "noteOptional"), singleLine = false)
        DesktopMessage(formError, error = true)
    }
}
