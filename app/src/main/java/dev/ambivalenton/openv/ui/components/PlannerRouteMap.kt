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
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import kotlinx.coroutines.flow.first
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

/** How long a dashed arc takes to reach the next place, ms; the place appears when it arrives. */
private const val PLANNER_ARC_MILLIS = 420L

/** A place's symbol: how far it has grown in (0..1, springing past 1) and the ring it sends out on landing. */
private class PlannerMarkerMotion {
    val appear = Animatable(0f)
    val ripple = Animatable(1f)
}

/** A symbol leaving the map (its place removed or moved): it shrinks away where it stood. */
private class PlannerLeaving(val place: PlannerMapPlace, val shrink: Animatable<Float, AnimationVector1D>)

/** A dashed arc that is no longer part of the route, fading where it was. */
private class PlannerFadingArc(val from: MapPoint, val to: MapPoint, val alpha: Animatable<Float, AnimationVector1D>)

/**
 * Build 133/134 · the planner's map. Start, stops and destination have their own symbols (a ringed dot, numbered dots,
 * a drop with a flag) in the same colours as their fields. The route builds up piece by piece along its order: a
 * symbol springs up and sends out a ring, a dashed arc grows to the next place, which appears when the arc arrives;
 * a new stop does the same between its neighbours. Once the next connection of the route is known, its real path is
 * drawn from the start to the destination behind a glowing head, rides in their line's colour, walks dotted. The view
 * glides to keep all of it in sight. Folding and unfolding work like the destination map's.
 */
@Composable internal fun PlannerRouteMap(
    places: List<PlannerMapPlace>,
    lines: List<PlannerRouteLine>?,
    caption: String?,
    unfold: () -> Float,
    visibleHeight: () -> Float,
    closing: Boolean,
    modifier: Modifier = Modifier,
    /** Build 137: what TalkBack reads for the caption (the map itself shows only the times). */
    spokenCaption: String? = caption,
    /** Room kept free at the bottom of the map (for a button lying on it). */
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
    val uri = LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    val colors = plannerRoleColors()
    val shape = appCorner(28.dp)
    val dark = scheme.background.luminance() < .3f
    val measurer = rememberTextMeasurer()
    // The symbols' motions run here: a change of the route while one is growing must not leave it half grown.
    val motionScope = rememberCoroutineScope()
    var mapSize by remember { mutableStateOf(IntSize.Zero) }
    val w = mapSize.width.toFloat(); val h = mapSize.height.toFloat()
    val fullyRevealed = { !closing && abs(unfold() - 1f) < .004f && visibleHeight() >= h - .5f }

    // The view: fitted to the places and the drawn path, gliding to a new fit.
    val mercator = remember(places) { places.mapNotNull { p -> mercatorPoint(p.place)?.let { p.id to it } }.toMap() }
    val linePoints = remember(lines) { lines.orEmpty().map { line -> line.points.mapNotNull { (lat, lon) -> mercatorPoint(Location("", latitude = lat, longitude = lon)) } } }
    val target = remember(mercator, linePoints, mapSize, d, bottomInset) {
        val all = mercator.values + linePoints.flatten()
        val latitude = places.firstOrNull()?.place?.latitude ?: 51.0
        plannerMapCamera(all, latitude, w, h, d, top = 56 * d, bottom = bottomInset.value * d + 30 * d, side = 30 * d)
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

    // The route builds up along its order: each new place appears when the arc from its predecessor arrives.
    val markers = remember { mutableStateMapOf<Long, PlannerMarkerMotion>() }
    val known = remember { mutableMapOf<Long, PlannerMapPlace>() }
    val leaving = remember { mutableStateListOf<PlannerLeaving>() }
    val arcs = remember { mutableStateMapOf<Pair<Long, Long>, Animatable<Float, AnimationVector1D>>() }
    val fading = remember { mutableStateListOf<PlannerFadingArc>() }
    var built by remember { mutableStateOf(false) }
    val latestRevealed by rememberUpdatedState(fullyRevealed)
    LaunchedEffect(places) {
        // The first build waits until the map has unfolded, so it is seen.
        if (!built && !quiet) snapshotFlow { latestRevealed() }.first { it }
        built = true
        // Places gone or moved: their symbols shrink away, arcs that no longer belong fade out.
        for ((id, old) in known.toMap()) {
            val now = places.firstOrNull { it.id == id }
            if (now != null && mercatorPoint(now.place) == mercatorPoint(old.place)) {
                known[id] = now
                // A stop that became start or destination (or back) changes its symbol with a small hop and a ring.
                val motion = markers[id]
                if (now.role != old.role && motion != null && !quiet) motionScope.launch {
                    launch { motion.ripple.snapTo(0f); motion.ripple.animateTo(1f, tween(620, easing = LinearOutSlowInEasing)) }
                    motion.appear.snapTo(.55f)
                    motion.appear.animateTo(1f, spring(dampingRatio = .42f, stiffness = 420f))
                }
                continue
            }
            known.remove(id)
            val motion = markers.remove(id)
            if (!quiet) {
                val shrink = Animatable(motion?.appear?.value?.coerceIn(0f, 1f) ?: 1f)
                val gone = PlannerLeaving(old, shrink).also { leaving += it }
                motionScope.launch { shrink.animateTo(0f, tween(240, easing = FastOutLinearInEasing)); leaving.remove(gone) }
            }
        }
        val pairs = places.zipWithNext().map { (a, b) -> a.id to b.id }
        for (pair in arcs.keys.toList()) if (pair !in pairs || pair.first !in known || pair.second !in known) {
            val grown = arcs.remove(pair) ?: continue
            val a = known[pair.first]?.place?.let(::mercatorPoint); val b = known[pair.second]?.place?.let(::mercatorPoint)
            if (!quiet && a != null && b != null && grown.value > .05f) {
                val alpha = Animatable(1f)
                val arc = PlannerFadingArc(a, b, alpha).also { fading += it }
                motionScope.launch { alpha.animateTo(0f, tween(260)); fading.remove(arc) }
            }
        }
        // Along the route: symbols spring up, arcs grow on to the next place.
        var clock = 0L
        places.forEachIndexed { i, place ->
            if (place.id !in known) {
                known[place.id] = place
                val motion = PlannerMarkerMotion().also { markers[place.id] = it }
                if (quiet) motionScope.launch { motion.appear.snapTo(1f) }
                else {
                    val at = clock
                    motionScope.launch {
                        delay(at)
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        launch { motion.ripple.snapTo(0f); motion.ripple.animateTo(1f, tween(720, easing = LinearOutSlowInEasing)) }
                        motion.appear.animateTo(1f, spring(dampingRatio = .42f, stiffness = 420f))
                    }
                    clock = at + 150
                }
            }
            val next = places.getOrNull(i + 1) ?: return@forEachIndexed
            val pair = place.id to next.id
            if (pair !in arcs) {
                val grow = Animatable(if (quiet) 1f else 0f).also { arcs[pair] = it }
                if (!quiet) {
                    val at = clock
                    motionScope.launch { delay(at); grow.animateTo(1f, tween(PLANNER_ARC_MILLIS.toInt(), easing = FastOutSlowInEasing)) }
                    clock = at + PLANNER_ARC_MILLIS
                }
            }
        }
    }
    // The real path: drawn from the start to the destination behind a glowing head.
    val drawn = remember(lines) { Animatable(if (quiet || lines.isNullOrEmpty()) 1f else 0f) }
    LaunchedEffect(lines) { if (!lines.isNullOrEmpty() && !quiet) drawn.animateTo(1f, tween(1500, easing = FastOutSlowInEasing)) }
    val arcFade by animateFloatAsState(if (lines.isNullOrEmpty()) 1f else 0f, if (quiet) snap() else tween(500), label = "planner-arcs")

    val described = places.joinToString(", ") { p -> when (p.role) {
        PlannerRole.START -> tr("Start %1\$s", p.place.name)
        PlannerRole.STOP -> tr("Zwischenstopp %1\$s", p.place.name)
        PlannerRole.DESTINATION -> tr("Ziel %1\$s", p.place.name)
    } }
    val description = tr("Karte der Route: %1\$s", described) + (spokenCaption?.let { ". $it" }.orEmpty())
    val ink = scheme.onSurface
    val walkInk = scheme.onSurfaceVariant
    val casing = scheme.surface
    val ring = scheme.surface
    Box(modifier
        .onSizeChanged { mapSize = it }
        .testTag("planner-map")
        .semantics { contentDescription = description }) {
        val paper = scheme.surfaceContainer; val grid = scheme.outlineVariant.copy(alpha = .35f)
        val rim = scheme.outlineVariant.copy(alpha = .6f)
        Canvas(Modifier.matchParentSize()) {
            val cam = camera() ?: return@Canvas
            val outline = Path().apply { addOutline(shape.createOutline(size, layoutDirection, this@Canvas)) }
            fun DrawScope.route() {
                // Dashed arcs: only the order and direction of the places; they grow along and fade for the real path.
                val dash = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))
                fun arc(pa: Offset, pb: Offset, grown: Float, alpha: Float, from: Color, to: Color) {
                    if (grown <= .001f || alpha <= .01f) return
                    val full = plannerArc(pa, pb)
                    val measure = PathMeasure().apply { setPath(full, false) }
                    val part = Path(); measure.getSegment(0f, measure.length * grown, part, true)
                    drawPath(part, casing.copy(alpha = .7f * alpha), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                    drawPath(part, Brush.linearGradient(listOf(from.copy(alpha = alpha), to.copy(alpha = alpha)), pa, pb),
                        style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, pathEffect = dash))
                }
                for (fade in fading) arc(cam.toPx(fade.from, size.width, size.height), cam.toPx(fade.to, size.width, size.height),
                    1f, fade.alpha.value * arcFade, ink, ink)
                for (i in 0 until places.size - 1) {
                    val a = places[i]; val b = places[i + 1]
                    val pa = mercator[a.id]?.let { cam.toPx(it, size.width, size.height) } ?: continue
                    val pb = mercator[b.id]?.let { cam.toPx(it, size.width, size.height) } ?: continue
                    arc(pa, pb, arcs[a.id to b.id]?.value ?: 0f, arcFade, colors.of(a.role).mark, colors.of(b.role).mark)
                }
                // The real path, drawn along from the start behind a glowing head.
                val paths = linePoints.map { pts -> Path().apply { pts.forEachIndexed { i, p -> val o = cam.toPx(p, size.width, size.height); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } } }
                val measures = paths.map { PathMeasure().apply { setPath(it, false) } }
                val lengths = measures.map { it.length }
                var left = lengths.sum() * drawn.value
                var head: Pair<Offset, Color>? = null
                lines.orEmpty().forEachIndexed { i, line ->
                    if (left <= 0f) return@forEachIndexed
                    val shown = min(left, lengths[i])
                    val part = Path(); measures[i].getSegment(0f, shown, part, true)
                    left -= lengths[i]
                    val tone = if (line.walk) walkInk else Color(line.lineType.argb)
                    if (line.walk) drawPath(part, walkInk, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(.1f, 6.dp.toPx()))))
                    else {
                        drawPath(part, casing, style = Stroke(7.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(part, tone, style = Stroke(4.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                    if (shown < lengths[i] || i == lines.orEmpty().lastIndex) head = measures[i].getPosition(shown) to tone
                }
                val (tip, tone) = head ?: return
                if (drawn.value < 1f && tip.x.isFinite() && tip.y.isFinite()) {
                    val fadeOut = ((1f - drawn.value) * 6f).coerceIn(0f, 1f)
                    drawCircle(Brush.radialGradient(listOf(tone.copy(alpha = .55f * fadeOut), Color.Transparent), tip, 16.dp.toPx()), 16.dp.toPx(), tip)
                    drawCircle(Color.White.copy(alpha = .95f * fadeOut), 3.dp.toPx(), tip)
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
        // The symbols above the sheet: stops first, start and destination on top.
        Canvas(Modifier.matchParentSize()) {
            val cam = camera() ?: return@Canvas
            if (!fullyRevealed()) return@Canvas
            fun symbol(place: PlannerMapPlace, at: Offset, scale: Float, ripple: Float) {
                val tone = colors.of(place.role)
                if (ripple < 1f) drawCircle(tone.mark.copy(alpha = .45f * (1 - ripple)), (8f + 22f * ripple) * d,
                    if (place.role == PlannerRole.DESTINATION) at - Offset(0f, DESTINATION_HEAD_LIFT * d) else at, style = Stroke((2.4f * (1 - ripple) + .6f) * d))
                when (place.role) {
                    PlannerRole.START -> drawPlannerStart(at, tone, ring, scale)
                    PlannerRole.STOP -> drawPlannerStop(at, tone, ring, place.number, measurer, scale)
                    PlannerRole.DESTINATION -> drawPlannerDestination(at, tone, ring, scale)
                }
            }
            for (gone in leaving) {
                val at = mercatorPoint(gone.place.place)?.let { cam.toPx(it, size.width, size.height) } ?: continue
                symbol(gone.place, at, gone.shrink.value, 1f)
            }
            for (layer in listOf(PlannerRole.STOP, PlannerRole.START, PlannerRole.DESTINATION)) for (p in places) {
                if (p.role != layer) continue
                val at = mercator[p.id]?.let { cam.toPx(it, size.width, size.height) } ?: continue
                val motion = markers[p.id] ?: continue
                symbol(p, at, motion.appear.value, motion.ripple.value)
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
