package com.universalrp.smartgallery

import android.content.SharedPreferences
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

@Composable internal fun GridPreferences(prefs: SharedPreferences) {
    var zoom by remember { mutableFloatStateOf(prefs.getFloat("zoom",2.5f)) }
    Text(tr("Double-tap zoom", "இரட்டைத்தொடு அளவு") + " · ${(zoom*100).toInt()}%")
    Slider(zoom,{ zoom = it; prefs.edit().putFloat("zoom",it).apply() },valueRange = 1.5f..5f,steps = 6)
    for ((key,label) in listOf("awake" to tr("Keep screen awake in viewer","திரையை அணைக்க வேண்டாம்"),
        "resume" to tr("Remember timeline position","இடத்தை நினைவில் வை"))) {
        var value by remember { mutableStateOf(prefs.getBoolean(key,key == "resume")) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label,Modifier.weight(1f)); Switch(value,{ value = it; prefs.edit().putBoolean(key,it).apply() })
        }
    }
}

internal fun Modifier.pinchColumns(columns: Int, resize: (Int)->Unit) = pointerInput(columns) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var scale = 1f
        do {
            val e = awaitPointerEvent()
            if (e.changes.size >= 2) {
                scale *= e.calculateZoom()
                e.changes.forEach { it.consume() }
                if (scale > 1.18f || scale < .83f) {
                    resize((columns + if (scale > 1f) -1 else 1).coerceIn(2,6))
                    break
                }
            }
        } while (e.changes.any { it.pressed })
    }
}

@Composable internal fun BoxScope.DateRail(items: List<Shot>, state: LazyGridState) {
    val scope = rememberCoroutineScope()
    val dates = remember(items) {
        val format = DateTimeFormatter.ofPattern("MMM yyyy")
        var last = ""
        buildList {
            for (item in items) {
                val day = item.date.toString()
                if (last != day) add(format.format(item.date))
                add(format.format(item.date)); last = day
            }
        }
    }
    var hint by remember { mutableStateOf("") }
    if (hint.isNotEmpty()) Surface(Modifier.align(Alignment.CenterEnd).padding(end = 34.dp), shape = MaterialTheme.shapes.medium) {
        Text(hint,Modifier.padding(10.dp))
    }
    Canvas(Modifier.fillMaxHeight().width(22.dp).align(Alignment.CenterEnd).pointerInput(dates) {
        detectVerticalDragGestures(onDragEnd = { hint = "" }, onDragCancel = { hint = "" }) { change, _ ->
            change.consume()
            val index = ((change.position.y/size.height)*dates.size).toInt().coerceIn(0,dates.lastIndex)
            hint = dates[index]; scope.launch { state.scrollToItem(index) }
        }
    }) {
        val ratio = state.firstVisibleItemIndex.toFloat() / (dates.size - state.layoutInfo.visibleItemsInfo.size).coerceAtLeast(1)
        val h = 38.dp.toPx()
        drawRoundRect(androidx.compose.ui.graphics.Color(0xff8075d9), androidx.compose.ui.geometry.Offset(size.width-6.dp.toPx(), (size.height-h)*ratio.coerceIn(0f,1f)),
            androidx.compose.ui.geometry.Size(6.dp.toPx(),h),androidx.compose.ui.geometry.CornerRadius(12f))
    }
}

@Composable internal fun StorageReport(shots: List<Shot>) {
    val context = androidx.compose.ui.platform.LocalContext.current
    fun size(total: Long) = android.text.format.Formatter.formatFileSize(context,total)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        var estimate by remember(shots) { mutableStateOf<Long?>(null) }
        var busy by remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        Button({busy=true;scope.launch {
            estimate=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { context.contentResolver.scan(shots,6).filterNot { it.keep }.sumOf { it.bytes } }
            busy=false
        }},enabled=!busy) { Text(tr("Estimate duplicate savings","சேமிக்கக்கூடிய இடம்")) }
        if(busy) LinearProgressIndicator()
        estimate?.let { Text(tr("Potential savings: ","சேமிப்பு: ")+size(it)) }
        val total = shots.sumOf { it.bytes }
        Text("${shots.size} · ${size(total)}",style = MaterialTheme.typography.headlineMedium)
        for ((title, groups) in listOf(tr("By format","வகை") to shots.groupBy { it.type },tr("By album","ஆல்பம்") to shots.groupBy { it.album })) {
            Text(title,Modifier.padding(vertical = 14.dp),style = MaterialTheme.typography.titleLarge)
            groups.mapValues { it.value.sumOf(Shot::bytes) }.toList().sortedByDescending { it.second }.forEach { (label,n) ->
                Text("$label · ${size(n)}",Modifier.padding(vertical = 6.dp))
                LinearProgressIndicator({ n.toFloat()/total.coerceAtLeast(1) },Modifier.fillMaxWidth())
            }
        }
    }
}
