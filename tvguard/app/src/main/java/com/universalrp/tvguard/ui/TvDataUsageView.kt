package com.universalrp.tvguard.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.universalrp.tvguard.R
import com.universalrp.tvguard.network.DataUsageFormat
import com.universalrp.tvguard.network.DataUsageSnapshot
import com.universalrp.tvguard.network.DataUsageTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Today's and this month's data use, as two lines of plain text under the pill's position row.
 *
 * It is text only and cannot take focus, so the remote's path through the Tools screen is exactly
 * what it was. It reads the counters every five seconds, and only while the screen is showing.
 */
@Composable
fun TvDataUsageTotals(modifier: Modifier = Modifier) {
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
    val current = snapshot
    Column(modifier.fillMaxWidth()) {
        Text(
            text = when {
                current == null -> stringResource(R.string.data_usage_reading)
                !current.available -> stringResource(R.string.data_usage_unavailable)
                else -> stringResource(
                    R.string.data_usage_totals,
                    DataUsageFormat.pair(current.today),
                    DataUsageFormat.pair(current.month),
                )
            },
            color = Color(0xFFE2E8F0),
            fontSize = 13.sp,
            maxLines = 1,
            modifier = Modifier.testTag("data-usage-totals"),
        )
        Text(
            text = stringResource(R.string.data_usage_note),
            color = Color(0xFF94A3B8),
            fontSize = 11.sp,
            maxLines = 2,
        )
    }
}
