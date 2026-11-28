// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner
import dev.ambivalenton.openv.ui.tutorial.LocalTutorialSurfaceActive
import kotlinx.coroutines.*
import kotlin.math.*

/** Build 133 · one place of the planner's route on its map. [number] counts the stops (0 for start and destination). */
@Immutable data class PlannerMapPlace(val id: Long, val place: Location, val role: PlannerRole, val number: Int)

/**
 * The view that shows all [points] with room around them: [side] px left and right, [top] px above and [bottom] px
 * below (the search button lies there). A single place gets the destination map's 500 m around it.
 */
internal fun plannerMapCamera(points: List<MapPoint>, latitude: Double, width: Float, height: Float, density: Float,
    top: Float, bottom: Float, side: Float): DestinationMapCamera? {
    if (points.isEmpty() || width <= 0f || height <= 0f) return null
    val boxW = (width - 2 * side).coerceAtLeast(width * .4f)
    val boxH = (height - top - bottom).coerceAtLeast(height * .3f)
    val minX = points.minOf { it.x }; val maxX = points.maxOf { it.x }
    val minY = points.minOf { it.y }; val maxY = points.maxOf { it.y }
    // World units per metre at this latitude; at least 600 m stay in view.
    val perMeter = 1.0 / (EARTH_CIRCUMFERENCE_METERS * cos(Math.toRadians(latitude)))
    val least = 600.0 * perMeter
    val spanX = max(maxX - minX, least); val spanY = max(maxY - minY, least)
    val scale = min(boxW / spanX, boxH / spanY)
    val zoom = (ln(scale / (256.0 * density)) / ln(2.0)).roundToInt().coerceIn(3, 17)
    return DestinationMapCamera(MapPoint((minX + maxX) / 2, (minY + maxY) / 2), scale, zoom,
        focusX = side + boxW / 2, focusY = top + boxH / 2)
}

/** A gentle arc from [a] to [b], bending to the left of the way: the straight line between two places, not a route. */
internal fun plannerArc(a: Offset, b: Offset): Path = Path().apply {
    val mid = (a + b) / 2f; val d = b - a
    val bend = Offset(-d.y, d.x) * .16f
    moveTo(a.x, a.y); quadraticTo(mid.x + bend.x, mid.y + bend.y, b.x, b.y)
}

private class PlannerPin(val id: Long) {
    val elevation = Animatable(0f)
    val out = Animatable(PIN_REST_OUT)
    val squash = Animatable(1f)
    val ripple = Animatable(1f)
}

/**
 * Build 133 · the planner's map: every place of the route as a push pin and the way between them. A pin that is
 * added is knocked into the sheet; one that leaves pops out and falls off. Between the places a dashed arc grows
 * first (only the direction), and once the next connection of the route is known its real path is drawn from the
 * start to the destination, rides in their line's colour, walks dotted. The view glides to keep all of it in sight.
 * Folding and unfolding work like the destination map's.
 */
@Composable internal fun PlannerRouteMap(
    places: List<PlannerMapPlace>,
    lines: List<PlannerRouteLine>?,
    caption: String?,
    unfold: () -> Float,
    visibleHeight: () -> Float,
    closing: Boolean,
    modifier: Modifier = Modifier,
    /** Room the search button takes at the bottom of the map. */
    bottomInset: Dp = 0.dp,
    editorCreasePx: () -> Float = { 0f },
) {
    val density = LocalDensity.current; val d = density.density
    val settings = LocalAppSettings.current
    val source = LocalWalkingMapTiles.current; val template = settings.mapTileTemplate
    val quiet = settings.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val surfaceActive = LocalTutorialSurfaceActive.current
    val haptics = LocalHapticFeedback.current
    val window = LocalWindowInfo.current
    val uri = LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    val shape = appCorner(28.dp)
    val dark = scheme.background.luminance() < .3f
    val measurer = rememberTextMeasurer()
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    var topInWindow by remember { mutableFloatStateOf(0f) }
    val w = mapSize.width.toFloat(); val h = mapSize.height.toFloat()

    // The view: fitted to the places and the drawn path, gliding to a new fit.
    val mercator = remember(places) { places.mapNotNull { p -> mercatorPoint(p.place)?.let { p.id to it } }.toMap() }
    val linePoints = remember(lines) { lines.orEmpty().map { line -> line.points.mapNotNull { (lat, lon) -> mercatorPoint(Location("", latitude = lat, longitude = lon)) } } }
    val target = remember(mercator, linePoints, mapSize, d, bottomInset) {
        val all = mercator.values + linePoints.flatten()
        val latitude = places.firstOrNull()?.place?.latitude ?: 51.0
        plannerMapCamera(all, latitude, w, h, d, top = 44 * d, bottom = bottomInset.value * d + 26 * d, side = 30 * d)
    }
    // The glide between two views: centre and scale interpolated in full precision (a float would be pixels off).
    var camFrom by remember { mutableStateOf<DestinationMapCamera?>(null) }
    var camTo by remember { mutableStateOf<DestinationMapCamera?>(null) }
    val glide = remember { Animatable(1f) }
    fun camera(): DestinationMapCamera? {
        val to = camTo ?: return target
        val from = camFrom ?: to
        val p = glide.value.toDouble()
        val scale = exp(ln(from.scale) + (ln(to.scale) - ln(from.scale)) * p)
        val zoom = (ln(scale / (256.0 * d)) / ln(2.0)).roundToInt().coerceIn(3, 17)
        return DestinationMapCamera(MapPoint(from.center.x + (to.center.x - from.center.x) * p, from.center.y + (to.center.y - from.center.y) * p),
            scale, zoom, to.focusX, to.focusY)
    }
    LaunchedEffect(target) {
        val t = target ?: return@LaunchedEffect
        val current = if (camTo == null) null else camera()
        if (current == null || quiet) { camFrom = t; camTo = t; glide.snapTo(1f); return@LaunchedEffect }
        camFrom = current; camTo = t
        glide.snapTo(0f)
        glide.animateTo(1f, spring(dampingRatio = .86f, stiffness = 90f))
    }

    // Tiles of the view the camera glides to; tiles of earlier views stay drawn (scaled) until they are covered.
    val tiles = remember(template) { mutableStateMapOf<MapTileId, ImageBitmap>() }
    val requested = remember(target, mapSize) { target?.tiles(w, h).orEmpty() }
    var failed by remember(template) { mutableStateOf(false) }
    LaunchedEffect(source, template, requested, surfaceActive) {
        if (!surfaceActive || source == null || requested.isEmpty()) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            failed = false
            coroutineScope {
                requested.filterNot { it in tiles }.forEach { id -> launch {
                    try { tiles[id] = source.tile(id, template) }
                    catch (e: CancellationException) { throw e } catch (_: Exception) { failed = true }
                } }
            }
            // Bounded: what the current view does not use goes once there are many.
            if (tiles.size > 96) tiles.keys.filter { it !in requested }.forEach { tiles.remove(it) }
            awaitCancellation()
        }
    }

    // Pins: knocked in when a place arrives, falling off when it leaves.
    val pins = remember { mutableStateMapOf<Long, PlannerPin>() }
    val known = remember { mutableMapOf<Long, PlannerMapPlace>() }
    val fallers = remember { mutableStateListOf<Pair<FallingPin, Color>>() }
    var frame by remember { mutableLongStateOf(0L) }
    val roleColor = { role: PlannerRole -> when (role) { PlannerRole.START -> scheme.tertiary; PlannerRole.STOP -> scheme.secondary; PlannerRole.DESTINATION -> scheme.primary } }
    val latestCamera by rememberUpdatedState(::camera)
    LaunchedEffect(places) {
        val ids = places.map { it.id }.toSet()
        // Gone or moved elsewhere: the old pin pops out and falls.
        for ((id, old) in known.toMap()) {
            val now = places.firstOrNull { it.id == id }?.place
            if (now == null || mercatorPoint(now) != mercatorPoint(old.place)) {
                val cam = latestCamera(); val at = mercatorPoint(old.place)?.let { cam?.toPx(it, w, h) }
                if (!quiet && at != null) fallers += FallingPin(at, -1L, if (id % 2 == 0L) 1f else -1f, if (id % 2 == 0L) 1f else -1f, PIN_TILT) to
                    roleColor(old.role)
                known.remove(id); if (now == null) pins.remove(id)
            }
        }
        var order = 0
        for (p in places) {
            if (known[p.id] != null) { known[p.id] = p; continue }
            known[p.id] = p
            val pin = pins.getOrPut(p.id) { PlannerPin(p.id) }
            if (quiet) continue
            val delayMillis = 90L * order++
            launch {
                delay(delayMillis)
                pin.elevation.snapTo(PIN_STRIKE_HEIGHT); pin.out.snapTo(PIN_PULLED_OUT); pin.squash.snapTo(1f)
                pin.elevation.animateTo(0f, tween(170, easing = CubicBezierEasing(.55f, 0f, 1f, .45f)))
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                coroutineScope {
                    launch { pin.ripple.snapTo(0f); pin.ripple.animateTo(1f, tween(520, easing = LinearOutSlowInEasing)) }
                    launch { pin.squash.snapTo(.74f); pin.squash.animateTo(1f, spring(dampingRatio = .32f, stiffness = 720f)) }
                    pin.out.animateTo(PIN_REST_OUT - 2.2f, tween(60, easing = LinearEasing))
                    pin.out.animateTo(PIN_REST_OUT, spring(dampingRatio = .38f, stiffness = 900f))
                }
            }
        }
        pins.keys.retainAll(ids)
    }
    LaunchedEffect(fallers.size) {
        while (fallers.isNotEmpty()) {
            withFrameNanos { now ->
                frame = now
                for (i in fallers.indices) if (fallers[i].first.startNanos < 0) fallers[i] = fallers[i].copy(first = fallers[i].first.copy(startNanos = now))
            }
            val limit = window.containerSize.height - topInWindow + 140 * d
            fallers.removeAll { fallerAt(it.first, frame, d).first.y > limit }
        }
    }

    // The arcs between neighbours grow when a pair is new; the real path is drawn from start to destination.
    val pairs = remember(places) { places.zipWithNext().map { (a, b) -> a.id to b.id } }
    val arcGrowth = remember { mutableMapOf<Pair<Long, Long>, Animatable<Float, AnimationVector1D>>() }
    LaunchedEffect(pairs) {
        arcGrowth.keys.retainAll(pairs.toSet())
        pairs.forEachIndexed { i, pair ->
            if (pair !in arcGrowth) {
                val grow = Animatable(if (quiet) 1f else 0f).also { arcGrowth[pair] = it }
                if (!quiet) launch { delay(120L + 70L * i); grow.animateTo(1f, spring(dampingRatio = .9f, stiffness = 110f)) }
            }
        }
    }
    val drawn = remember(lines) { Animatable(if (quiet || lines.isNullOrEmpty()) 1f else 0f) }
    LaunchedEffect(lines) { if (!lines.isNullOrEmpty() && !quiet) drawn.animateTo(1f, tween(1300, easing = FastOutSlowInEasing)) }
    val arcFade by animateFloatAsState(if (lines.isNullOrEmpty()) 1f else 0f, if (quiet) snap() else tween(500), label = "planner-arcs")

    val fullyRevealed = { !closing && abs(unfold() - 1f) < .004f && visibleHeight() >= h - .5f }
    val described = places.joinToString(", ") { p -> when (p.role) {
        PlannerRole.START -> tr("Start %1\$s", p.place.name)
        PlannerRole.STOP -> tr("Zwischenstopp %1\$s", p.place.name)
        PlannerRole.DESTINATION -> tr("Ziel %1\$s", p.place.name)
    } }
    val description = tr("Karte der Route: %1\$s", described) + (caption?.let { ". $it" }.orEmpty())
    val ink = scheme.onSurface
    val walkInk = scheme.onSurfaceVariant
    val casing = scheme.surface
    val numberStyle = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White)
    Box(modifier
        .onSizeChanged { mapSize = it }
        .onGloballyPositioned { topInWindow = it.positionInWindow().y }
        .testTag("planner-map")
        .semantics { contentDescription = description }) {
        val paper = scheme.surfaceContainer; val grid = scheme.outlineVariant.copy(alpha = .35f)
        val rim = scheme.outlineVariant.copy(alpha = .6f)
        Canvas(Modifier.matchParentSize()) {
            val cam = camera() ?: return@Canvas
            val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@Canvas)) }
            fun DrawScope.route() {
                // Dashed arcs: only the order and direction of the places.
                if (arcFade > .01f) for ((a, b) in pairs) {
                    val pa = mercator[a]?.let { cam.toPx(it, size.width, size.height) } ?: continue
                    val pb = mercator[b]?.let { cam.toPx(it, size.width, size.height) } ?: continue
                    val g = arcGrowth[a to b]?.value ?: 1f
                    if (g <= .001f) continue
                    val full = plannerArc(pa, pb)
                    val measure = PathMeasure().apply { setPath(full, false) }
                    val part = Path(); measure.getSegment(0f, measure.length * g, part, true)
                    drawPath(part, ink.copy(alpha = .55f * arcFade), style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 7.dp.toPx()))))
                }
                // The real path, drawn along from the start.
                val paths = linePoints.map { pts -> Path().apply { pts.forEachIndexed { i, p -> val o = cam.toPx(p, size.width, size.height); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } } }
                val lengths = paths.map { PathMeasure().apply { setPath(it, false) }.length }
                var left = lengths.sum() * drawn.value
                lines.orEmpty().forEachIndexed { i, line ->
                    if (left <= 0f) return@forEachIndexed
                    val measure = PathMeasure().apply { setPath(paths[i], false) }
                    val part = Path(); measure.getSegment(0f, min(left, lengths[i]), part, true)
                    left -= lengths[i]
                    if (line.walk) drawPath(part, walkInk, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(.1f, 6.dp.toPx()))))
                    else {
                        drawPath(part, casing, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(part, Color(line.lineType.argb), style = Stroke(4.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
            }
            fun DrawScope.content() { drawPlannerTiles(cam, tiles, paper, grid, dark); route() }
            val visible = visibleHeight().coerceIn(0f, size.height)
            val u = unfold(); val crease = editorCreasePx()
            val flat = abs(u - 1f) < .004f
            if (visible <= .5f) return@Canvas
            when {
                closing || (flat && abs(crease) > .5f) -> {
                    val share = (visible / size.height) * (1f - crease / size.height)
                    if (share <= .015f) return@Canvas
                    if (share > 1f) { scale(1f, share, Offset.Zero) { clipPath(outline) { content() }; drawPath(outline, rim, style = Stroke(1.dp.toPx())) }; return@Canvas }
                    val distance = size.height * 1.3f
                    val k = sqrt(1 - share * share) * size.height / MAP_ROWS / 2 / distance
                    val cosA = (share * (1 - k * k)).coerceIn(0f, 1f)
                    drawFolded(MAP_ROWS, size.height, size.width / 2, cosA, sqrt(1 - cosA * cosA), 1f, distance,
                        alongX = false, centred = false, outline = outline) { content() }
                }
                flat -> clipRect(bottom = visible) { clipPath(outline) { content() }; drawPath(outline, rim, style = Stroke(1.dp.toPx())) }
                else -> clipRect(bottom = visible) {
                    val angle = (1f - u).coerceIn(0f, 1f) * 84f * PI.toFloat() / 180f
                    val stretch = 1f + (u - 1f).coerceAtLeast(0f) * .55f
                    drawFolded(MAP_PANELS, size.width, size.height / 2, cos(angle), sin(angle), stretch, size.width * .5f,
                        alongX = true, centred = true, outline = outline) { content() }
                }
            }
        }
        // The pins above the sheet (a falling one may leave the map downwards).
        Canvas(Modifier.matchParentSize()) {
            @Suppress("UNUSED_VARIABLE") val tick = frame
            val cam = camera() ?: return@Canvas
            if (fullyRevealed()) for (p in places) {
                val at = mercator[p.id]?.let { cam.toPx(it, size.width, size.height) } ?: continue
                val pin = pins[p.id]
                val color = roleColor(p.role)
                val r = pin?.ripple?.value ?: 1f
                if (r < 1f) drawCircle(color.copy(alpha = .38f * (1 - r)), (4 + 22 * r) * d, at, style = Stroke((2.2f * (1 - r) + .6f) * d))
                val elevation = pin?.elevation?.value ?: 0f
                drawPushPin(at, pin?.out?.value ?: PIN_REST_OUT, elevation, pin?.squash?.value ?: 1f, color, PIN_TILT, d)
                if (p.role == PlannerRole.STOP && p.number > 0) {
                    // The stop's number on the pin's head.
                    val grow = 1f + elevation / 80f
                    val axis = Offset(sin(PIN_TILT), -cos(PIN_TILT))
                    val head = at - Offset(0f, elevation * .55f * d) + axis * ((pin?.out?.value ?: PIN_REST_OUT) * d * grow + 10.5f * d * grow * .78f)
                    val text = measurer.measure(p.number.toString(), numberStyle.copy(color = if (color.luminance() > .45f) Color(0xFF1B1B1F) else Color.White))
                    drawText(text, topLeft = head - Offset(text.size.width / 2f, text.size.height / 2f))
                }
            }
            for ((f, color) in fallers) {
                val (at, motion) = fallerAt(f, frame, d)
                drawPushPin(at, motion.out, motion.elevation, 1f, color, motion.tilt, d, scale = motion.scale, shadow = motion.shadow)
            }
        }
        if (failed && tiles.isEmpty()) Text(tr("Kartenhintergrund nicht verfügbar"), Modifier.align(Alignment.Center).graphicsLayer { alpha = if (fullyRevealed()) 1f else 0f },
            style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        caption?.let {
            Text(it, Modifier.align(Alignment.TopStart).padding(top = 7.dp, start = 12.dp, end = 120.dp)
                .graphicsLayer { alpha = if (fullyRevealed()) 1f else 0f }
                .background(scheme.surface.copy(alpha = .92f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp)
                .testTag("planner-map-caption"),
                style = MaterialTheme.typography.labelSmall, color = scheme.onSurface, maxLines = 2)
        }
        OutlinedMapAttribution(Modifier.align(Alignment.TopEnd).padding(top = 7.dp, end = 12.dp)
            .graphicsLayer { alpha = if (fullyRevealed()) 1f else 0f }
            .background(scheme.surface.copy(alpha = .9f), RoundedCornerShape(50))
            .clickable { uri.openUri("https://www.openstreetmap.org/copyright") }.padding(horizontal = 5.dp, vertical = 1.dp),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, lineHeight = 11.sp))
    }
}

/** The sheet with every loaded tile at its own zoom, coarse ones first: a gliding view never shows a hole. */
private fun DrawScope.drawPlannerTiles(cam: DestinationMapCamera, tiles: Map<MapTileId, ImageBitmap>, paper: Color, grid: Color, dark: Boolean) {
    drawRect(paper)
    val step = 32.dp.toPx(); var x = step
    while (x < size.width) { drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
    var y = step
    while (y < size.height) { drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f); y += step }
    val ordered = tiles.entries.sortedBy { (id, _) -> if (id.z == cam.zoom) Int.MAX_VALUE else id.z }
    for ((id, bitmap) in ordered) {
        val count = (1 shl id.z).toDouble()
        val a = cam.toPx(MapPoint(id.x / count, id.y / count), size.width, size.height)
        val b = cam.toPx(MapPoint((id.x + 1) / count, (id.y + 1) / count), size.width, size.height)
        if (b.x < 0 || b.y < 0 || a.x > size.width || a.y > size.height) continue
        val side = b.x - a.x
        if (side < 8f || side > size.width * 6) continue
        drawImage(bitmap, srcSize = IntSize(bitmap.width, bitmap.height), dstOffset = IntOffset(floor(a.x).toInt(), floor(a.y).toInt()),
            dstSize = IntSize(ceil(b.x - a.x).toInt() + 1, ceil(b.y - a.y).toInt() + 1), filterQuality = FilterQuality.Medium)
    }
    if (dark) drawRect(Color.Black.copy(alpha = .2f))
}
