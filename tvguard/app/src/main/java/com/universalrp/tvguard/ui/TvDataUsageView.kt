package com.universalrp.tvguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.universalrp.tvguard.R
import com.universalrp.tvguard.network.DataBytes
import com.universalrp.tvguard.network.DataUsageFormat
import com.universalrp.tvguard.network.DataUsageSnapshot
import com.universalrp.tvguard.network.DataUsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Today's and this month's totals, read every five seconds and only while the screen is showing.
 * Null until the first reading has come back.
 */
@Composable
fun rememberDataUsage(): DataUsageSnapshot? {
    val context = LocalContext.current.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    var snapshot by remember { mutableStateOf<DataUsageSnapshot?>(null) }
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                snapshot = withContext(Dispatchers.IO) { DataUsageTracker.sample(context) }
                delay(5_000L)
            }
        }
    }
    return snapshot
}

/** The one line under "Data usage" on its Tools card: today's figure, as on the pill. */
@Composable
fun dataUsageCardSubtitle(snapshot: DataUsageSnapshot?): String = when {
    snapshot == null -> stringResource(R.string.data_usage_reading)
    !snapshot.available -> stringResource(R.string.data_usage_card_unavailable)
    else -> stringResource(R.string.data_usage_card_today, DataUsageFormat.pair(snapshot.today))
}

/**
 * The Data usage screen: today on the left, this month on the right, each with download, upload
 * and their sum.
 *
 * The first test build only had one small grey line for this under the pill's position row, and
 * the owner could not find it on the TV. It is now a card in Tools that opens this screen.
 *
 * A plain scrolling column rather than a lazy list: there are four things on it, and every one
 * must exist for the remote's Down and Right to have somewhere to go.
 */
@Composable
fun TvDataUsageView(onBack: () -> Unit) {
    val snapshot = rememberDataUsage()
    val back = remember { FocusRequester() }
    val today = remember { FocusRequester() }
    val month = remember { FocusRequester() }
    val note = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusWhenReady(back) }

    val scrollState = rememberScrollState()
    PageScrollFrame(Modifier.fillMaxSize().testTag("data-usage-screen"), scrollState) { child ->
    Column(
        modifier = child.verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row {
            TvFocusButton(
                text = stringResource(R.string.back_to_tools),
                onClick = onBack,
                modifier = Modifier.focusRequester(back).testTag("data-usage-back")
                    .focusProperties { down = today },
            )
        }
        Text(stringResource(R.string.data_usage_title), color = Color.White, fontSize = 24.sp)
        if (snapshot != null && !snapshot.available) {
            Text(stringResource(R.string.data_usage_unavailable), color = Color(0xFFFFD600), fontSize = 14.sp)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DataUsagePanel(
                title = stringResource(R.string.data_usage_today),
                hint = stringResource(R.string.data_usage_today_hint),
                bytes = snapshot?.takeIf { it.available }?.today,
                reading = snapshot == null,
                modifier = Modifier.weight(1f).focusRequester(today).testTag("data-usage-today")
                    .focusProperties { up = back; right = month; down = note },
            )
            DataUsagePanel(
                title = stringResource(R.string.data_usage_month),
                hint = stringResource(R.string.data_usage_month_hint),
                bytes = snapshot?.takeIf { it.available }?.month,
                reading = snapshot == null,
                modifier = Modifier.weight(1f).focusRequester(month).testTag("data-usage-month")
                    .focusProperties { up = back; left = today; down = note },
            )
        }
        // Focusable only so that Down can bring it into view on a small or zoomed TV screen.
        var noteFocused by remember { mutableStateOf(false) }
        Box(
            Modifier.fillMaxWidth().focusRequester(note).testTag("data-usage-note")
                .focusProperties { up = today; down = FocusRequester.Cancel }
                .background(Color(0xFF111827), RoundedCornerShape(10.dp))
                .border(
                    if (noteFocused) 3.dp else 1.dp,
                    if (noteFocused) Color(0xFF00E5FF) else Color(0xFF1F2937),
                    RoundedCornerShape(10.dp),
                )
                .onFocusChanged { noteFocused = it.isFocused }
                .focusable()
                .padding(14.dp),
        ) {
            Text(stringResource(R.string.data_usage_note), color = Color(0xFFCBD5E1), fontSize = 13.sp)
        }
    }
    }
}

/** One total: download, upload and their sum. [bytes] is null while reading or when unsupported. */
@Composable
private fun DataUsagePanel(
    title: String,
    hint: String,
    bytes: DataBytes?,
    reading: Boolean,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val missing = if (reading) "…" else "--"
    Column(
        modifier
            .background(if (focused) Color(0xFF0F2B48) else Color(0xFF111827), RoundedCornerShape(12.dp))
            .border(
                if (focused) 3.dp else 1.dp,
                if (focused) Color(0xFF00E5FF) else Color(0xFF1F2937),
                RoundedCornerShape(12.dp),
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .padding(16.dp),
    ) {
        Text(title, color = Color(0xFF00E5FF), fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Text(hint, color = Color(0xFF94A3B8), fontSize = 11.sp)
        Spacer(Modifier.height(10.dp))
        DataUsageLine(
            stringResource(R.string.data_usage_download),
            bytes?.let { DataUsageFormat.amount(it.down) } ?: missing,
        )
        DataUsageLine(
            stringResource(R.string.data_usage_upload),
            bytes?.let { DataUsageFormat.amount(it.up) } ?: missing,
        )
        Spacer(Modifier.height(6.dp))
        DataUsageLine(
            stringResource(R.string.data_usage_total),
            bytes?.let { DataUsageFormat.amount(it.total) } ?: missing,
            emphasised = true,
        )
    }
}

@Composable
private fun DataUsageLine(label: String, value: String, emphasised: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = Color(0xFFCBD5E1), fontSize = if (emphasised) 16.sp else 14.sp, maxLines = 1)
        Text(
            value,
            color = if (emphasised) Color(0xFF34D399) else Color.White,
            fontSize = if (emphasised) 22.sp else 18.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
        )
    }
}
