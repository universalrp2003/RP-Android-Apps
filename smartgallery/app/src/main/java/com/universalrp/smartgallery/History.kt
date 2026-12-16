package com.universalrp.smartgallery

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.reflect.KProperty

internal class History {
    private val past = mutableStateListOf<Adjust>()
    private val future = mutableStateListOf<Adjust>()
    private var current by mutableStateOf(Adjust())
    private var previous = 0L
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()
    operator fun getValue(owner: Any?, property: KProperty<*>) = current
    operator fun setValue(owner: Any?, property: KProperty<*>, value: Adjust) {
        if (current == value) return
        val now = System.nanoTime()
        val newMark = value.strokes.size != current.strokes.size
        val discrete = value.turns != current.turns || value.flip != current.flip || value.square != current.square || value == Adjust()
        if (newMark || discrete || past.isEmpty() || now-previous > 250000000L) {
            if (past.size >= 40) past.removeAt(0)
            past.add(current)
        }
        previous = if (discrete) 0 else now
        future.clear(); current = value
    }
    fun undo() { if (canUndo) { future.add(current); current=past.removeAt(past.lastIndex); previous=0 } }
    fun redo() { if (canRedo) { past.add(current); current=future.removeAt(future.lastIndex); previous=0 } }
}

internal val corners = listOf(Offset.Zero,Offset(1f,0f),Offset(1f,1f),Offset(0f,1f))

@Composable internal fun Quad(modifier: Modifier, points: List<Offset>, update: (List<Offset>) -> Unit) {
    val latest by rememberUpdatedState(points)
    Canvas(modifier.pointerInput(Unit) {
        var index = 0
        detectDragGestures(onDragStart = { p ->
            index = latest.indices.minBy { (Offset(latest[it].x*size.width,latest[it].y*size.height)-p).getDistance() }
        }) { change, _ ->
            change.consume()
            val next = latest.toMutableList()
            next[index] = Offset((change.position.x/size.width).coerceIn(0f,1f),(change.position.y/size.height).coerceIn(0f,1f))
            if (next.indices.all { i ->
                val a=next[(i+1)%4]-next[i]; val b=next[(i+2)%4]-next[(i+1)%4]
                a.x*b.y-a.y*b.x > .015f
            }) update(next)
        }
    }) {
        val p = points.map { Offset(it.x*size.width,it.y*size.height) }
        for (i in p.indices) {
            drawLine(Color.Cyan,p[i],p[(i+1)%4],2.dp.toPx()); drawCircle(Color.White,6.dp.toPx(),p[i])
        }
    }
}
