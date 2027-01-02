@file:OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)

package com.universalrp.rpastrology.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.focusable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.isShiftPressed
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.universalrp.rpastrology.engine.SkyProjectionEngine
import com.universalrp.rpastrology.engine.SolarBody
import com.universalrp.rpastrology.engine.SolarSystemEngine
import com.universalrp.rpastrology.kp.Graha
import com.universalrp.rpastrology.kp.Names
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private data class ProjectedLabel(val text: String, val x: Float, val y: Float, val color: Color, val body: Any? = null)

@Composable
fun DesktopSkyScreen(controller: DesktopController) {
    val scope = rememberCoroutineScope()
    var width by remember { mutableFloatStateOf(1000f) }
    var height by remember { mutableFloatStateOf(700f) }
    var speedMenu by remember { mutableStateOf(false) }
    val solar = controller.destination == DesktopDestination.SOLAR
    val view = if (solar) DesktopCamera.View.SOLAR else DesktopCamera.View.SKY

    LaunchedEffect(controller.playing) {
        if (controller.playing) {
            var previous = System.nanoTime()
            while (isActive) {
                delay(250)
                val now = System.nanoTime()
                controller.advancePlayback((now - previous) / 1_000_000_000.0)
                previous = now
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { controller.destination = DesktopDestination.SKY }) {
                        Text(if (!solar) "● Sky" else "Sky")
                    }
                    Button(onClick = { controller.destination = DesktopDestination.SOLAR }) {
                        Text(if (solar) "● Solar System" else "Solar System")
                    }
                    TextButton(onClick = { controller.openSkyDateDialog() }) {
                        Text(DesktopAstrology.formatSkyChip(controller.skyInstant, ZoneId.of(controller.skyPlace.zoneId)),
                            style = MaterialTheme.typography.labelLarge)
                    }
                    TextButton(onClick = { controller.showSkyPlaceDialog = true }) {
                        Text(controller.skyPlace.name(controller.tamil), style = MaterialTheme.typography.labelLarge)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { controller.playing = !controller.playing }) {
                        Text(if (controller.playing) "❚❚ Pause" else "▶ Play")
                    }
                    Box {
                        OutlinedButton(onClick = { speedMenu = true }) { Text("${controller.playbackSpeed.toInt()}d/s ▾") }
                        DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false }) {
                            DesktopCamera.PLAYBACK_SPEEDS_DAYS_PER_SECOND.forEach { speed ->
                                DropdownMenuItem(text = { Text("${speed.toInt()}d/s") }, onClick = {
                                    controller.playbackSpeed = speed; speedMenu = false
                                })
                            }
                        }
                    }
                    OutlinedButton(onClick = {
                        controller.focusedSkyGraha = controller.sky?.planets?.firstOrNull()?.graha
                        controller.focusedSolarBody = controller.solar?.states?.keys?.firstOrNull()
                        controller.follow = true
                    }) { Text("Focus") }
                    OutlinedButton(onClick = { controller.follow = !controller.follow }) {
                        Text(if (controller.follow) "Following ✓" else "Follow")
                    }
                    OutlinedButton(onClick = { controller.resetCamera(view) }) { Text("↺ Reset") }
                }
                Text(L(controller.tamil,
                    "Drag rotate/pan · wheel zoom · click a body to Focus/Follow · arrows rotate · +/- zoom · Home resets",
                    "இழுப்பு சுழற்று/நகர்த்து · சக்கர zoom · உடல் கிளிக் Focus/Follow · அம்புக்குறி rotate · +/- zoom · Home reset"),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val skyLabels = if (!solar) projectSkyLabels(controller, width, height) else emptyList()
            val solarLabels = if (solar) projectSolarLabels(controller, width, height) else emptyList()
            Canvas(modifier = Modifier.fillMaxSize()
                .focusable()
                .onKeyEvent { event ->
                    if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                    val action = when (event.key) {
                        Key.DirectionLeft -> KeyboardCameraAction.ROTATE_LEFT
                        Key.DirectionRight -> KeyboardCameraAction.ROTATE_RIGHT
                        Key.DirectionUp -> KeyboardCameraAction.ROTATE_UP
                        Key.DirectionDown -> KeyboardCameraAction.ROTATE_DOWN
                        Key.Plus, Key.Equals -> KeyboardCameraAction.ZOOM_IN
                        Key.Minus -> KeyboardCameraAction.ZOOM_OUT
                        Key.MoveHome -> KeyboardCameraAction.RESET
                        else -> return@onKeyEvent false
                    }
                    controller.camera.keyboardAction(view, action)
                    controller.cameraChanged()
                    true
                }
                .onSizeChanged { width = it.width.toFloat(); height = it.height.toFloat() }
                .pointerInput(view) {
                    coroutineScope {
                        launch { skyDragGestures(controller, view) }
                        launch { skyWheelGestures(controller, view) }
                    }
                }
                .pointerInput(view) {
                    detectTapGestures(onDoubleTap = { offset ->
                        val labels = if (solar) solarLabels else skyLabels
                        val hit = labels.filter { it.body != null }.minByOrNull {
                            sqrt((it.x - offset.x) * (it.x - offset.x) + (it.y - offset.y) * (it.y - offset.y))
                        }
                        if (hit != null && sqrt((hit.x - offset.x) * (hit.x - offset.x) + (hit.y - offset.y) * (hit.y - offset.y)) < 45f) {
                            when (val body = hit.body) {
                                is Graha -> controller.focusedSkyGraha = body
                                is SolarBody -> controller.focusedSolarBody = body
                            }
                            controller.follow = true
                        }
                    })
                }) {
                if (solar) drawSolarSystem(this, controller, width, height) else drawSkyDome(this, controller, width, height)
            }
            skyLabels.forEach { label ->
                Text(label.text, modifier = Modifier.offset { IntOffset(label.x.roundToInt(), label.y.roundToInt()) },
                    color = label.color, fontSize = 11.sp)
            }
            solarLabels.forEach { label ->
                Text(label.text, modifier = Modifier.offset { IntOffset(label.x.roundToInt(), label.y.roundToInt()) },
                    color = label.color, fontSize = 11.sp)
            }
            if (controller.sky == null && !solar || controller.solar == null && solar) {
                Text(L(controller.tamil, "Calculating live Swiss Ephemeris positions…", "நேரடி Swiss Ephemeris நிலைகளை கணக்கிடுகிறது…"),
                    modifier = Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }

    if (controller.showSkyDateDialog) {
        AlertDialog(onDismissRequest = { controller.showSkyDateDialog = false },
            title = { Text(L(controller.tamil, "Date / Time", "தேதி / நேரம்")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = controller.skyDateText, onValueChange = { controller.skyDateText = it },
                        label = { Text("Date (yyyy-mm-dd)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = controller.skyTimeText, onValueChange = { controller.skyTimeText = it },
                        label = { Text("Time (HH:mm:ss)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { Button(onClick = { controller.setSkyDateTime() }) { Text(L(controller.tamil, "Set", "செட்")) } },
            dismissButton = { TextButton(onClick = { controller.showSkyDateDialog = false }) { Text("Cancel") } })
    }
    if (controller.showSkyPlaceDialog) {
        AlertDialog(onDismissRequest = { controller.showSkyPlaceDialog = false },
            title = { Text(L(controller.tamil, "Place", "இடம்")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    OutlinedTextField(value = controller.skyPlaceQuery, onValueChange = {
                        controller.skyPlaceQuery = it; controller.searchPlaces(it, sky = true)
                    }, label = { Text(L(controller.tamil, "Search places_extended.tsv", "places_extended.tsv ஐத் தேடு")) },
                        singleLine = true, modifier = Modifier.fillMaxWidth())
                    controller.skyPlaceResults.forEach { place ->
                        TextButton(onClick = {
                            controller.selectPlace(place, sky = true)
                            controller.showSkyPlaceDialog = false
                        }) { Text("${place.name(controller.tamil)} · ${place.lat}, ${place.lon}") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { controller.showSkyPlaceDialog = false }) { Text("Done") } })
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.skyDragGestures(
    controller: DesktopController, view: DesktopCamera.View
) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val secondary = currentEvent.buttons.isSecondaryPressed ||
            currentEvent.keyboardModifiers.isShiftPressed
        var previous = down.position
        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            val delta = change.position - previous
            if (delta != Offset.Zero) {
                if (secondary) controller.camera.pan(view, delta.x, delta.y, size.width.toFloat(), size.height.toFloat())
                else controller.camera.rotate(view, delta.x, delta.y)
                controller.cameraChanged()
                previous = change.position
            }
        }
    }
}

private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.skyWheelGestures(
    controller: DesktopController, view: DesktopCamera.View
) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            if (event.type == PointerEventType.Scroll) {
                val change = event.changes.firstOrNull() ?: continue
                controller.camera.zoomAt(view, change.position.x, change.position.y,
                    size.width.toFloat(), size.height.toFloat(), change.scrollDelta.y)
                controller.cameraChanged()
            }
        }
    }
}

private fun projectSkyLabels(controller: DesktopController, width: Float, height: Float): List<ProjectedLabel> {
    val snapshot = controller.sky ?: return emptyList()
    val basis = controller.camera.skyBasis()
    val scale = minOf(width, height) * 0.38f * controller.camera.skyZoom
    val centerX = width / 2f + controller.camera.skyPanX * width
    val centerY = height / 2f + controller.camera.skyPanY * height
    return snapshot.planets.map { planet ->
        val v = planet.dome
        val right = (v.x * basis.first.x + v.y * basis.first.y + v.z * basis.first.z).toFloat()
        val up = (v.x * basis.second.x + v.y * basis.second.y + v.z * basis.second.z).toFloat()
        val forward = v.x * basis.third.x + v.y * basis.third.y + v.z * basis.third.z
        val perspective = (3.4 / (3.4 - forward).coerceAtLeast(0.45)).toFloat()
        ProjectedLabel(
            planet.graha.name(controller.tamil), centerX + right * perspective * scale,
            centerY - up * perspective * scale,
            if (planet.aboveHorizon) Color(0xFFFFD580) else Color(0xFF9EB0D0), planet.graha
        )
    }
}

private data class SolarPoint(val x: Float, val y: Float, val depth: Float)

private fun solarPoint(
    point: SkyProjectionEngine.Vec3,
    controller: DesktopController,
    width: Float,
    height: Float,
    compress: Boolean = true
): SolarPoint {
    var p = point
    if (compress) {
        val distance = sqrt(p.x * p.x + p.y * p.y + p.z * p.z)
        val k = SolarSystemEngine.radialCompressK(distance, SolarSystemEngine.ScaleMode.COMPACT)
        p = SkyProjectionEngine.Vec3((p.x * k).toFloat().toDouble(), (p.y * k).toFloat().toDouble(), (p.z * k).toFloat().toDouble())
    }
    val projected = SolarSystemEngine.projectTilted(p, controller.camera.solarYaw, controller.camera.solarTilt)
    val base = (minOf(width, height) / (2.15 * SolarSystemEngine.RING_OUTER_AU)).toFloat()
    val zoom = controller.camera.solarZoom
    val screenX = projected.first.toFloat() * base * zoom
    val screenY = projected.second.toFloat() * base * zoom
    return SolarPoint(
        width / 2f + screenX + controller.camera.solarPanX * width,
        height / 2f - screenY - controller.camera.solarPanY * height,
        projected.third.toFloat()
    )
}

private fun projectSolarLabels(controller: DesktopController, width: Float, height: Float): List<ProjectedLabel> {
    val frame = controller.solar ?: return emptyList()
    val labels = frame.states.map { (body, state) ->
        val point = solarPoint(state.posAu, controller, width, height)
        val selected = controller.focusedSolarBody == body
        ProjectedLabel(body.name(controller.tamil) + if (selected) " ◎" else "", point.x + 8f, point.y - 8f,
            if (selected) Color(0xFFFFD580) else Color(0xFFF4F7FF), body)
    }.toMutableList()
    // The outer KP ring is labelled in the active language, independently of
    // the planet labels so it remains readable at the fit-all zoom.
    for (sign in 0 until 12) {
        val angle = Math.toRadians(sign * 30.0)
        val p = SkyProjectionEngine.Vec3(
            (SolarSystemEngine.RING_INNER_AU * cos(angle)).toFloat().toDouble(),
            (SolarSystemEngine.RING_INNER_AU * sin(angle)).toFloat().toDouble(), 0.0
        )
        val point = solarPoint(p, controller, width, height, compress = false)
        labels += ProjectedLabel(Names.sign(sign, controller.tamil), point.x, point.y, Color(0xFFFFD580))
    }
    return labels
}

private fun drawSkyDome(scope: androidx.compose.ui.graphics.drawscope.DrawScope, controller: DesktopController, width: Float, height: Float) {
    with(scope) {
        drawRect(Color(0xFF071225))
        val stars = (0 until 150).map { index ->
            Star(((index * 47) % 997) / 997f, ((index * 83 + 17) % 991) / 991f, 0.18f + (index % 7) * 0.07f)
        }
        stars.forEach { star ->
            drawCircle(Color(0xFFC2D0E8).copy(alpha = star.alpha),
                center = Offset(star.x * width, star.y * height), radius = 1.2f)
        }
        val center = Offset(width / 2f, height / 2f)
        drawOval(color = Color(0xFF4D638E), topLeft = Offset(center.x - width * 0.43f, center.y - height * 0.32f),
            size = Size(width * 0.86f, height * 0.64f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
        drawLine(Color(0xFF4D638E), Offset(center.x - width * 0.43f, center.y), Offset(center.x + width * 0.43f, center.y), strokeWidth = 1f)
        drawLine(Color(0xFF4D638E), Offset(center.x, center.y - height * 0.32f), Offset(center.x, center.y + height * 0.32f), strokeWidth = 1f)
        controller.sky?.planets?.forEach { planet ->
            val label = projectSkyLabels(controller, width, height).firstOrNull { it.body == planet.graha } ?: return@forEach
            val color = when (planet.graha) {
                Graha.SUN -> Color(0xFFFFD580); Graha.MOON -> Color(0xFFF4F7FF)
                Graha.MARS -> Color(0xFFFFB4A9); Graha.VENUS -> Color(0xFFFFE3B3)
                else -> Color(0xFF8FD8FF)
            }
            val radius = if (planet.graha == Graha.SUN || planet.graha == Graha.MOON) 10f else 7f
            drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0.15f)), center = Offset(label.x, label.y), radius = radius * 2.5f),
                center = Offset(label.x, label.y), radius = radius * 2.5f)
            drawCircle(color, center = Offset(label.x, label.y), radius = radius)
            if (controller.focusedSkyGraha == planet.graha) {
                drawCircle(Color(0xFFFFD580), center = Offset(label.x, label.y), radius = radius + 7f,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
            }
        }
    }
}

private data class Star(val x: Float, val y: Float, val alpha: Float)

private fun drawSolarSystem(scope: androidx.compose.ui.graphics.drawscope.DrawScope, controller: DesktopController, width: Float, height: Float) {
    with(scope) {
        drawRect(Color(0xFF071225))
        val frame = controller.solar ?: return
        val center = Offset(
            width / 2f + controller.camera.solarPanX * width,
            height / 2f - controller.camera.solarPanY * height
        )
        val base = (minOf(width, height) / (2.15 * SolarSystemEngine.RING_OUTER_AU)).toFloat()
        val ringRadius = (SolarSystemEngine.RING_INNER_AU.toFloat() * base * controller.camera.solarZoom).toFloat()
        drawCircle(Color(0xFFFFD580).copy(alpha = 0.65f), center = center, radius = ringRadius,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
        drawCircle(Color(0xFF4D638E), center = center, radius = ringRadius * 1.09f,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
        // Orbits are true projected 3D polylines, not flat decorative circles.
        frame.orbits.forEach { (body, orbit) ->
            val path = Path()
            orbit.points.forEachIndexed { index, point ->
                val p = solarPoint(point, controller, width, height)
                if (index == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
            path.close()
            drawPath(path, color = when (body) {
                SolarBody.MARS -> Color(0xFFFFB4A9); SolarBody.JUPITER -> Color(0xFFFFE3B3)
                SolarBody.SATURN -> Color(0xFFFFD580); else -> Color(0xFF4D638E)
            }.copy(alpha = 0.55f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.2f))
        }
        val earth = frame.states.getValue(SolarBody.EARTH)
        val earthPoint = solarPoint(earth.posAu, controller, width, height)
        frame.states.filterKeys { it != SolarBody.EARTH }.forEach { (body, state) ->
            val point = solarPoint(state.posAu, controller, width, height)
            drawLine(Color(0xFF8FD8FF).copy(alpha = 0.38f), Offset(earthPoint.x, earthPoint.y), Offset(point.x, point.y), strokeWidth = 1f)
        }
        val moonPath = Path()
        frame.moonOrbit.forEachIndexed { index, point ->
            val p = solarPoint(point, controller, width, height)
            if (index == 0) moonPath.moveTo(p.x, p.y) else moonPath.lineTo(p.x, p.y)
        }
        moonPath.close()
        drawPath(moonPath, Color(0xFF9EB0D0).copy(alpha = 0.65f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
        // Procedural Sun with a radial glow.
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF3C4), Color(0xFFFFD580).copy(alpha = 0.1f)),
            center = center, radius = 55f), center = center, radius = 55f)
        drawCircle(Color(0xFFFFD580), center = center, radius = 18f)
        frame.states.forEach { (body, state) ->
            if (body == SolarBody.EARTH) return@forEach
            val p = solarPoint(state.posAu, controller, width, height)
            val label = projectSolarLabels(controller, width, height).firstOrNull { it.body == body }
            val at = Offset(label?.x?.minus(8f) ?: p.x, label?.y?.plus(8f) ?: p.y)
            val selected = controller.focusedSolarBody == body
            val radius = when (body) {
                SolarBody.JUPITER -> 13f; SolarBody.SATURN -> 12f; SolarBody.MARS -> 8f
                SolarBody.MOON -> 5f; else -> 6f
            }
            when (body) {
                SolarBody.SATURN -> {
                    withTransform({ rotate(degrees = -18f, pivot = at) }) {
                        drawOval(Color(0xFFFFD580), topLeft = Offset(at.x - radius * 2.1f, at.y - radius * 0.65f),
                            size = Size(radius * 4.2f, radius * 1.3f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f))
                    }
                }
                else -> Unit
            }
            val color = when (body) {
                SolarBody.MERCURY -> Color(0xFF9EB0D0); SolarBody.VENUS -> Color(0xFFFFE3B3)
                SolarBody.MARS -> Color(0xFFFFB4A9); SolarBody.JUPITER -> Color(0xFFD8B58A)
                SolarBody.SATURN -> Color(0xFFFFD580); SolarBody.MOON -> Color(0xFFF4F7FF)
                else -> Color.White
            }
            if (body == SolarBody.MOON) {
                val phase = controller.sky?.moonPhaseDeg ?: 0.0
                val illumination = SkyProjectionEngine.moonIllumination(phase).toFloat()
                drawCircle(Color(0xFF35497A), center = at, radius = radius)
                drawArc(color = Color(0xFFF4F7FF), startAngle = -90f, sweepAngle = 360f * illumination,
                    useCenter = true, topLeft = Offset(at.x - radius, at.y - radius), size = Size(radius * 2, radius * 2))
            } else {
                drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0.25f)), center = at, radius = radius * 2.4f),
                    center = at, radius = radius * 2.4f)
                drawCircle(color, center = at, radius = radius)
                if (body == SolarBody.JUPITER) {
                    drawLine(Color(0xFF9A6200).copy(alpha = 0.65f), Offset(at.x - radius, at.y - 2f), Offset(at.x + radius, at.y - 2f), strokeWidth = 2f)
                    drawLine(Color(0xFF9A6200).copy(alpha = 0.65f), Offset(at.x - radius, at.y + 3f), Offset(at.x + radius, at.y + 3f), strokeWidth = 1.5f)
                }
            }
            if (selected) drawCircle(Color(0xFFFFD580), center = at, radius = radius + 7f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
        }
        // Earth is drawn last so its live-phase Moon remains visible.
        val earthAt = Offset(earthPoint.x, earthPoint.y)
        drawCircle(Color(0xFF8FD8FF), center = earthAt, radius = 10f)
        drawCircle(Color(0xFF7BE0B8).copy(alpha = 0.8f), center = earthAt + Offset(-3f, -2f), radius = 4f)
        val moonState = frame.states.getValue(SolarBody.MOON)
        val moonPoint = solarPoint(moonState.posAu, controller, width, height)
        val moonAt = Offset(moonPoint.x, moonPoint.y)
        val phase = controller.sky?.moonPhaseDeg ?: 0.0
        val illumination = SkyProjectionEngine.moonIllumination(phase).toFloat()
        drawCircle(Color(0xFF35497A), center = moonAt, radius = 6f)
        drawArc(Color(0xFFF4F7FF), startAngle = -90f, sweepAngle = 360f * illumination, useCenter = true,
            topLeft = Offset(moonAt.x - 6f, moonAt.y - 6f), size = Size(12f, 12f))
        if (controller.focusedSolarBody == SolarBody.EARTH) {
            drawCircle(Color(0xFFFFD580), center = earthAt, radius = 18f, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f))
        }
    }
}
