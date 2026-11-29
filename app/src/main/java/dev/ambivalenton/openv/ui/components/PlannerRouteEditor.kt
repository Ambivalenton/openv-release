// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

/** Build 133 · room between two fields of the planner; the plus button sits in its middle, clear of the next label. */
internal val PlannerSeam = 34.dp
/** Width of the turn-around arrow beside the fields. */
internal val PlannerArrowWidth = 32.dp
/** Quick stays at a stop, minutes; any other value can be typed. */
internal val plannerStayChoices = listOf(0, 5, 10, 15, 20, 30, 45, 60, 90, 120)

/**
 * What one field of the route gets from the editor: its place in the route, the role's colours and symbol number,
 * and [onRemove] for its clear button (Build 134: removes the whole row, the next one takes over start or destination).
 */
@Immutable class PlannerFieldSlot(val index: Int, val role: PlannerRole, val entry: PlannerPlace, val count: Int,
    val focusRequester: FocusRequester, val onFocusChange: (Boolean) -> Unit, val actions: List<CustomAccessibilityAction>,
    val colors: PlannerRoleColors, val number: Int, val onRemove: () -> Unit)

/** The TalkBack and button label for removing a row of [role]. */
internal fun plannerRemoveLabel(role: PlannerRole) = when (role) {
    PlannerRole.START -> tr("Start entfernen")
    PlannerRole.STOP -> tr("Zwischenstopp entfernen")
    PlannerRole.DESTINATION -> tr("Ziel entfernen")
}

/** Top of every row in [order], each [height] high, with [seam] between them. */
internal fun plannerSlots(order: List<Long>, height: (Long) -> Float, seam: Float): Map<Long, Float> {
    var y = 0f
    return buildMap { order.forEach { id -> put(id, y); y += height(id) + seam } }
}

/**
 * Where the dragged row [id] belongs: the place in the order whose slot is nearest to where the finger holds it
 * ([top] is the row's top as dragged).
 */
internal fun plannerDropIndex(order: List<Long>, id: Long, top: Float, height: (Long) -> Float, seam: Float): Int {
    val from = order.indexOf(id)
    if (from < 0) return -1
    return order.indices.minByOrNull { to ->
        val moved = order.toMutableList().apply { add(to, removeAt(from)) }
        abs(plannerSlots(moved, height, seam).getValue(id) - top)
    } ?: from
}

/**
 * Build 133 · the planner's route: start, stops and destination as fields one below the other.
 * - A plus in the middle of each seam opens a new stop there; the field grows out of it.
 * - Held down, any field lifts and can be moved up or down; the others make room with a spring.
 * - The arrow on the right edge points at start and destination; a tap turns the whole route around, every field
 *   circling to its new place.
 * - A stop carries its stay: a small clock below it opens quick choices and a minute field.
 * The fields themselves come from [field]; the editor only arranges and animates them.
 */
@Composable fun PlannerRouteEditor(
    route: List<PlannerPlace>,
    onRoute: (List<PlannerPlace>) -> Unit,
    newId: () -> Long,
    requester: (PlannerRole, Long) -> FocusRequester,
    field: @Composable (PlannerFieldSlot, Modifier) -> Unit,
    modifier: Modifier = Modifier,
    /** The route with its stops in the order of travel, or null when there is no better one (offered as a button). */
    optimized: (List<PlannerPlace>) -> List<PlannerPlace>? = { null },
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val focus = LocalFocusManager.current
    val quiet = plannerMotionCalm()
    val seam = with(density) { PlannerSeam.toPx() }
    val sideways = with(density) { 22.dp.toPx() }
    val latestRoute by rememberUpdatedState(route)
    val latestOnRoute by rememberUpdatedState(onRoute)
    // Measured heights of the rows (also read by the arrow); the layout itself uses the heights of its own pass.
    val heights = remember { mutableStateMapOf<Long, Int>() }
    // A row's displacement from its slot while it moves to a new place (reorder, drop); 0 at rest.
    val deltas = remember { mutableMapOf<Long, Animatable<Float, AnimationVector1D>>() }
    fun delta(id: Long) = deltas.getOrPut(id) { Animatable(0f) }
    // How far a new stop has grown out of its plus (0..1); its room opens with it.
    val growth = remember { mutableMapOf<Long, Animatable<Float, AnimationVector1D>>() }
    fun grown(id: Long) = growth.getOrPut(id) { Animatable(1f) }
    // The turn-around: every row starts at its old place (turnFrom) and circles to the new one while turn runs 1 → 0.
    val turn = remember { Animatable(0f) }
    var turnFrom by remember { mutableStateOf<Map<Long, Float>>(emptyMap()) }
    var dragging by remember { mutableStateOf<Long?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var dragTarget by remember { mutableIntStateOf(-1) }
    val lift = remember { Animatable(0f) }
    var focused by remember { mutableStateOf<Long?>(null) }
    var stayOpen by rememberSaveable { mutableStateOf<Long?>(null) }
    var focusNext by remember { mutableStateOf<Long?>(null) }
    val canAdd = plannerCanAddStop(route)
    val plus by animateFloatAsState(if (dragging == null && canAdd) 1f else 0f,
        if (quiet) snap() else spring(dampingRatio = .55f, stiffness = 420f), label = "planner-plus")
    // Forget the motion state of rows that are gone.
    LaunchedEffect(route.map { it.id }.toSet()) {
        val ids = route.map { it.id }.toSet()
        deltas.keys.retainAll(ids); growth.keys.retainAll(ids); heights.keys.retainAll(ids)
        if (stayOpen != null && stayOpen !in ids) stayOpen = null
    }
    fun heightOf(id: Long) = (heights[id] ?: 0).toFloat() * (growth[id]?.value ?: 1f)

    /** Commit [next] so that nothing jumps: each row is first held where it is now, then springs to its new slot. */
    fun commit(next: List<PlannerPlace>, dropped: Long? = null, dropDy: Float = 0f) {
        val old = latestRoute.map { it.id }
        val now = plannerSlots(old, ::heightOf, seam)
        val after = plannerSlots(next.map { it.id }, ::heightOf, seam)
        scope.launch {
            for (id in old) if (id in after) {
                val visual = now.getValue(id) + delta(id).value + if (id == dropped) dropDy else 0f
                delta(id).snapTo(visual - after.getValue(id))
            }
            if (dropped != null) { dragging = null; dragDy = 0f; dragTarget = -1 }
            latestOnRoute(next)
            for (id in old) if (id in after) launch {
                if (quiet) delta(id).snapTo(0f)
                else delta(id).animateTo(0f, if (id == dropped) spring(dampingRatio = .52f, stiffness = 380f)
                    else spring(dampingRatio = .78f, stiffness = 480f))
            }
            if (dropped != null) launch { if (quiet) lift.snapTo(0f) else lift.animateTo(0f, spring(dampingRatio = .5f, stiffness = 520f)) }
        }
    }

    fun insert(at: Int) {
        if (!plannerCanAddStop(latestRoute) || dragging != null) return
        val id = newId()
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        growth[id] = Animatable(if (quiet) 1f else 0f)
        stayOpen = null
        latestOnRoute(plannerInserted(latestRoute, at, id))
        if (!quiet) scope.launch { grown(id).animateTo(1f, spring(dampingRatio = .58f, stiffness = 340f)) }
        focusNext = id
    }

    // Build 134: any row can go; without its start or destination the neighbouring stop takes over. With only two rows
    // the place is cleared and the row stays.
    fun remove(id: Long) {
        if (dragging != null) return
        haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        if (stayOpen == id) stayOpen = null
        focus.clearFocus()
        if (latestRoute.size <= 2) { latestOnRoute(plannerRemoved(latestRoute, id)); return }
        scope.launch {
            if (!quiet) grown(id).animateTo(0f, spring(dampingRatio = .9f, stiffness = 520f))
            latestOnRoute(plannerRemoved(latestRoute, id))
        }
    }

    fun reverse() {
        if (turn.isRunning || dragging != null || latestRoute.none { it.place != null }) return
        val old = latestRoute.map { it.id }
        val now = plannerSlots(old, ::heightOf, seam)
        val after = plannerSlots(old.reversed(), ::heightOf, seam)
        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        focus.clearFocus()
        scope.launch {
            val from = old.associateWith { now.getValue(it) + delta(it).value - after.getValue(it) }
            old.forEach { delta(it).snapTo(0f) }
            turnFrom = from
            turn.snapTo(if (quiet) 0f else 1f)
            latestOnRoute(plannerReversed(latestRoute))
            if (!quiet) turn.animateTo(0f, spring(dampingRatio = .5f, stiffness = 190f))
            turnFrom = emptyMap()
        }
    }

    fun move(index: Int, to: Int) {
        if (to !in latestRoute.indices || index == to) return
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        commit(plannerMoved(latestRoute, index, to))
    }

    fun pickUp(id: Long) {
        if (turn.isRunning || latestRoute.size < 2) return
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        focus.clearFocus()
        stayOpen = null
        dragging = id; dragDy = 0f; dragTarget = latestRoute.indexOfFirst { it.id == id }
        scope.launch { if (quiet) lift.snapTo(1f) else lift.animateTo(1f, spring(dampingRatio = .5f, stiffness = 600f)) }
    }

    fun drag(dy: Float) {
        val id = dragging ?: return
        val order = latestRoute.map { it.id }
        val from = order.indexOf(id)
        if (from < 0) return
        val slots = plannerSlots(order, ::heightOf, seam)
        // Not beyond the first and last place (with a little give).
        val firstTop = 0f; val lastTop = slots.getValue(order.last()) + heightOf(order.last()) - heightOf(id)
        val top = (slots.getValue(id) + dragDy + dy).coerceIn(firstTop - seam * 2, lastTop + seam * 2)
        dragDy = top - slots.getValue(id)
        val target = plannerDropIndex(order, id, top, ::heightOf, seam)
        if (target == dragTarget) return
        dragTarget = target
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        // The others make room: each to its slot in the order with the held row at [target].
        val hypothetical = plannerSlots(order.toMutableList().apply { add(target, removeAt(from)) }, ::heightOf, seam)
        for (other in order) if (other != id) scope.launch {
            val goal = hypothetical.getValue(other) - slots.getValue(other)
            if (quiet) delta(other).snapTo(goal) else delta(other).animateTo(goal, spring(dampingRatio = .72f, stiffness = 520f))
        }
    }

    fun drop() {
        val id = dragging ?: return
        val from = latestRoute.indexOfFirst { it.id == id }
        val to = dragTarget.takeIf { it >= 0 } ?: from
        if (from != to) haptics.performHapticFeedback(HapticFeedbackType.Confirm)
        commit(plannerMoved(latestRoute, from, to), dropped = id, dropDy = dragDy)
    }

    LaunchedEffect(focusNext) {
        val id = focusNext ?: return@LaunchedEffect
        val index = latestRoute.indexOfFirst { it.id == id }
        if (index >= 0) { withFrameNanos { }; runCatching { requester(plannerRole(index, latestRoute.size), id).requestFocus() } }
        focusNext = null
    }

    val rowShape = dev.ambivalenton.openv.ui.theme.appCorner(20.dp)
    val colors = plannerRoleColors()
    val order = route.map { it.id }
    val slotsForArrow = plannerSlots(order, { (heights[it] ?: 0).toFloat() }, seam)
    val better = remember(route) { optimized(route) }
    Column(modifier.fillMaxWidth()) {
    // The arrow reaches a little into the page's margin, so the fields keep their width for one-line labels.
    Row(Modifier.fillMaxWidth().layout { measurable, constraints ->
        val extra = if (constraints.hasBoundedWidth) 18.dp.roundToPx() else 0
        val placeable = measurable.measure(constraints.copy(minWidth = constraints.maxWidth + extra, maxWidth = constraints.maxWidth + extra))
        layout(constraints.maxWidth, placeable.height) { placeable.place(0, 0) }
    }.testTag("planner-fields")) {
        Layout(content = {
            route.forEachIndexed { index, entry ->
                key(entry.id) {
                    val role = plannerRole(index, route.size)
                    val moveUp = tr("Nach oben verschieben"); val moveDown = tr("Nach unten verschieben"); val removeLabel = plannerRemoveLabel(role)
                    val actions = buildList {
                        if (index > 0) add(CustomAccessibilityAction(moveUp) { move(index, index - 1); true })
                        if (index < route.lastIndex) add(CustomAccessibilityAction(moveDown) { move(index, index + 1); true })
                        if (route.size > 2 || entry.place != null) add(CustomAccessibilityAction(removeLabel) { remove(entry.id); true })
                    }
                    val slot = PlannerFieldSlot(index, role, entry, route.size, requester(role, entry.id),
                        { on -> focused = if (on) entry.id else if (focused == entry.id) null else focused }, actions,
                        colors, number = if (role == PlannerRole.STOP) index else 0, onRemove = { remove(entry.id) })
                    // A row keeps its gesture while its role changes (start, stop, destination); a tap opens its current input.
                    val currentRequester by rememberUpdatedState(slot.focusRequester)
                    Column(Modifier.fillMaxWidth().onSizeChanged { heights[entry.id] = it.height }.testTag("planner-row-$index")) {
                        Box(Modifier.fillMaxWidth()) {
                            field(slot, Modifier.fillMaxWidth())
                            // At rest a tap opens the field; held down, the field lifts and can be moved.
                            if (focused != entry.id) Box(Modifier.matchParentSize().padding(end = 52.dp).testTag("planner-hold-$index")
                                .pointerInput(entry.id) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(requireUnconsumed = false)
                                        val early: Boolean? = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                                            var result: Boolean? = null
                                            while (result == null) {
                                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                                result = when {
                                                    change == null || change.isConsumed -> false
                                                    !change.pressed -> true
                                                    (change.position - down.position).getDistance() > viewConfiguration.touchSlop -> false
                                                    else -> null
                                                }
                                            }
                                            result
                                        }
                                        when (early) {
                                            true -> runCatching { currentRequester.requestFocus() }
                                            false -> Unit
                                            null -> {
                                                pickUp(entry.id)
                                                while (true) {
                                                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                                                    if (!change.pressed) { change.consume(); break }
                                                    val dy = change.positionChange().y
                                                    change.consume()
                                                    if (dy != 0f) drag(dy)
                                                }
                                                drop()
                                            }
                                        }
                                    }
                                })
                        }
                        if (role == PlannerRole.STOP) PlannerStayRow(entry, open = stayOpen == entry.id, index = index,
                            tone = colors.stop,
                            onToggle = { stayOpen = if (stayOpen == entry.id) null else entry.id },
                            onStay = { latestOnRoute(plannerWithStay(latestRoute, entry.id, it)) })
                    }
                }
            }
            for (seamIndex in 0 until route.size - 1) key("seam-$seamIndex") {
                PlannerPlus(plus, enabled = canAdd && dragging == null, index = seamIndex, onClick = { insert(seamIndex + 1) })
            }
        }, modifier = Modifier.weight(1f)) { measurables, constraints ->
            val n = route.size
            val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
            val rows = measurables.take(n).map { it.measure(loose) }
            val pluses = measurables.drop(n).map { it.measure(loose.copy(minWidth = 0)) }
            val effective = route.mapIndexed { i, e -> rows[i].height * (growth[e.id]?.value ?: 1f) }
            val tops = FloatArray(n); var y = 0f
            for (i in 0 until n) { tops[i] = y; y += effective[i] + if (i < n - 1) seam else 0f }
            layout(constraints.maxWidth, y.roundToInt().coerceAtLeast(0)) {
                val t = turn.value; val arc = sin(PI * t.coerceIn(0f, 1f)).toFloat()
                route.forEachIndexed { i, e ->
                    val held = dragging == e.id
                    val from = turnFrom[e.id] ?: 0f
                    val downwards = from < -1f; val upwards = from > 1f
                    val g = growth[e.id]?.value ?: 1f
                    val dy = tops[i] + (deltas[e.id]?.value ?: 0f) + from * t + if (held) dragDy else 0f
                    val dx = when { downwards -> sideways * arc; upwards -> -sideways * arc; else -> 0f }
                    val z = when { held -> 4f; downwards -> 2f; upwards -> 1f; else -> 0f }
                    rows[i].placeRelativeWithLayer(dx.roundToInt(), dy.roundToInt(), zIndex = z) {
                        val l = if (held) lift.value else 0f
                        scaleX = when { downwards -> 1f + .05f * arc; upwards -> 1f - .07f * arc; else -> 1f } * (1f + .035f * l) * (.82f + .18f * g)
                        scaleY = scaleX
                        alpha = (if (upwards) 1f - .45f * arc else 1f) * g.coerceIn(0f, 1f)
                        rotationZ = if (held) (dragDy / 90f).coerceIn(-1.6f, 1.6f) * l else 0f
                        shadowElevation = 10.dp.toPx() * l
                        shape = rowShape
                        clip = false
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f, 0f)
                    }
                }
                pluses.forEachIndexed { k, p ->
                    val y0 = tops[k] + effective[k] + seam / 2 - p.height / 2f
                    p.placeRelative(((constraints.maxWidth - p.width) / 2f).roundToInt(), y0.roundToInt(), zIndex = 3f)
                }
            }
        }
        // The heads point at the middle of the start and destination inputs (below their labels).
        PlannerTurnArrow(
            top = slotsForArrow[order.first()]?.let { it + (heights[order.first()] ?: 0) * .62f } ?: 0f,
            bottom = slotsForArrow[order.last()]?.let { it + (heights[order.last()] ?: 0) * .62f } ?: 0f,
            turn = { turn.value }, enabled = route.any { it.place != null } && dragging == null,
            onClick = ::reverse)
    }
    // Build 133: with two or more stops, a shorter order of travel is offered (start and destination stay).
    androidx.compose.animation.AnimatedVisibility(better != null && dragging == null,
        enter = expandVertically(if (quiet) snap() else spring(dampingRatio = .65f, stiffness = 420f)) + fadeIn(),
        exit = shrinkVertically(if (quiet) snap() else spring(dampingRatio = 1f, stiffness = 520f)) + fadeOut()) {
        TextButton({ better?.let { haptics.performHapticFeedback(HapticFeedbackType.Confirm); commit(it) } },
            Modifier.padding(top = 4.dp).heightIn(min = 44.dp).testTag("planner-optimize")) {
            AppIcon(R.drawable.ic_reorder, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(tr("Stopps in Fahrtrichtung ordnen"), style = MaterialTheme.typography.labelLarge)
        }
    }
    }
}

/** The plus on a seam: a small, quiet round button that turns and pops when a stop grows out of it. */
@Composable private fun PlannerPlus(shown: Float, enabled: Boolean, index: Int, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = tr("Zwischenstopp hier einfügen")
    var spun by remember { mutableIntStateOf(0) }
    val spin by animateFloatAsState(spun * 90f, spring(dampingRatio = .42f, stiffness = 360f), label = "plus-spin")
    Box(Modifier.size(44.dp).graphicsLayer { alpha = shown.coerceIn(0f, 1f); scaleX = .4f + .6f * shown; scaleY = scaleX }
        .testTag("planner-plus-$index"), contentAlignment = Alignment.Center) {
        if (shown > .05f) Surface({ spun++; onClick() }, Modifier.size(26.dp).semantics { contentDescription = label },
            enabled = enabled, shape = CircleShape, color = scheme.surfaceContainerHighest, contentColor = scheme.primary,
            border = BorderStroke(1.5.dp, scheme.background)) {
            Box(contentAlignment = Alignment.Center) {
                AppIcon(R.drawable.ic_add, null, Modifier.size(16.dp).graphicsLayer { rotationZ = spin })
            }
        }
    }
}

/**
 * The arrow on the right edge, from the start field down to the destination field. Build 137: neutral and plain – one
 * hairline bow with rounded ends, open chevrons pointing into both fields and a quiet round knob in the middle (no
 * colour run any more; the role colours stay with the fields). While the route turns around, the bow swells softly,
 * the knob turns half around with a spring and a small light runs along.
 */
@Composable private fun PlannerTurnArrow(top: Float, bottom: Float, turn: () -> Float, enabled: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val label = tr("Start und Ziel tauschen")
    val faint = scheme.onSurfaceVariant.copy(alpha = .38f)
    val ink = if (enabled) scheme.onSurfaceVariant else faint
    val line = ink.copy(alpha = ink.alpha * .7f)
    val knobFill = scheme.surfaceContainerHigh
    val rim = scheme.outlineVariant
    val glyph = if (enabled) scheme.onSurface else faint
    val halo = scheme.background
    Box(Modifier.width(PlannerArrowWidth).fillMaxHeight()) {
        val density = LocalDensity.current
        val hit = with(density) { Modifier.offset(y = top.toDp()).height(((bottom - top).coerceAtLeast(0f)).toDp()) }
        // The drawing is not clipped by the tap area's rounded corners (the arrow ends sit right in them).
        Box(hit.fillMaxWidth()) {
            Canvas(Modifier.matchParentSize()) {
                val t = turn(); val arc = sin(PI * t.coerceIn(0f, 1f)).toFloat()
                val stroke = 1.6.dp.toPx(); val head = 5.dp.toPx()
                val tip = 3.dp.toPx(); val bow = size.width * (.6f + .1f * arc)
                val r = minOf(8.dp.toPx(), size.height / 4f)
                val path = Path().apply {
                    moveTo(tip, 0f)
                    lineTo(bow - r, 0f)
                    quadraticTo(bow, 0f, bow, r)
                    lineTo(bow, size.height - r)
                    quadraticTo(bow, size.height, bow - r, size.height)
                    lineTo(tip, size.height)
                }
                val round = Stroke(stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                drawPath(path, line, style = round)
                // Open chevrons pointing into the fields.
                for (y in listOf(0f, size.height)) drawPath(Path().apply {
                    moveTo(tip + head, y - head); lineTo(tip, y); lineTo(tip + head, y + head)
                }, ink, style = round)
                // The knob: quiet, round, with the swap glyph; it turns half around with the route.
                val knob = 12.dp.toPx() * (1f + .08f * arc)
                val c = Offset(bow, size.height / 2f)
                drawCircle(halo, knob + 3.dp.toPx(), c)
                drawCircle(knobFill, knob, c)
                drawCircle(rim, knob, c, style = Stroke(1.dp.toPx()))
                rotate(180f * t, c) { drawSwapGlyph(c, knob * .92f, glyph) }
                // A small light running along the bow while the places change sides.
                if (t > .01f) drawCircle(glyph.copy(alpha = .7f * arc), stroke * 1.6f, Offset(bow, size.height * (1f - t)))
            }
            Surface(onClick, Modifier.matchParentSize().semantics { contentDescription = label }.testTag("planner-swap"), enabled = enabled,
                color = Color.Transparent, shape = dev.ambivalenton.openv.ui.theme.appCorner(14.dp)) {}
        }
    }
}

/** Build 137: how long a quick choice stays visible before the tray folds back by itself. */
private const val STAY_TRAY_CLOSE_MILLIS = 650L

/**
 * A stop's stay. Build 137: a small tab sits on the lower edge of the stop's field, in the stop's colour once a stay is
 * set ("15 Min Aufenthalt"). A tap pulls a tray out from under it: a track of quick choices whose bright thumb springs
 * from one to the next – tapped or swept along with the finger – and a minute field for any other stay up to two
 * hours. After a quick choice the tray folds back by itself. Half of the tab rests on the field, so the stop row grows
 * only a little.
 */
@Composable private fun PlannerStayRow(entry: PlannerPlace, open: Boolean, index: Int, tone: PlannerRoleTone, onToggle: () -> Unit,
    onStay: (Float) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val stay = normalizedWaypointStay(entry.stayMinutes)
    val quiet = plannerMotionCalm()
    val set = stay > 0f
    val latestOpen by rememberUpdatedState(open)
    val latestToggle by rememberUpdatedState(onToggle)
    var picked by remember { mutableIntStateOf(0) }
    LaunchedEffect(picked) { if (picked > 0) { kotlinx.coroutines.delay(STAY_TRAY_CLOSE_MILLIS); if (latestOpen) latestToggle() } }
    Layout(content = {
        // The tab on the field's lower edge.
        val tint by animateColorAsStateCompat(if (set) tone.mark else scheme.surfaceContainerHighest)
        val ink by animateColorAsStateCompat(if (set) tone.onMark else scheme.onSurfaceVariant)
        val tick by animateFloatAsState(if (open) 1f else 0f, if (quiet) snap() else spring(dampingRatio = .45f, stiffness = 300f), label = "stay-clock")
        Surface(onToggle, Modifier.padding(start = 16.dp).testTag("planner-stay-$index").semantics {
            stateDescription = if (set) waypointMinutesLabel(stay) else tr("Ohne Aufenthalt") },
            shape = CircleShape, color = tint, contentColor = ink, border = BorderStroke(2.5.dp, scheme.background)) {
            Row(Modifier.heightIn(min = 28.dp).padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                AppIcon(R.drawable.ic_clock, null, Modifier.size(14.dp).graphicsLayer { rotationZ = 360f * tick })
                Text(if (set) tr("%1\$s Aufenthalt", waypointMinutesLabel(stay)) else tr("Aufenthalt"), style = MaterialTheme.typography.labelMedium)
            }
        }
        // Opposite the tab, on the same edge: any other stay, typed in minutes.
        AnimatedVisibility(open, Modifier.layoutId("minutes"),
            enter = fadeIn() + androidx.compose.animation.scaleIn(if (quiet) snap() else spring(dampingRatio = .5f, stiffness = 420f), initialScale = .6f),
            exit = fadeOut() + androidx.compose.animation.scaleOut(if (quiet) snap() else spring(stiffness = 600f), targetScale = .8f)) {
            var typed by remember(stay) { mutableStateOf(if (stay.roundToInt() in plannerStayChoices) "" else stay.roundToInt().toString()) }
            Surface(Modifier.padding(end = 16.dp), shape = CircleShape, color = scheme.surfaceContainerHighest,
                border = BorderStroke(2.5.dp, scheme.background)) {
                Row(Modifier.heightIn(min = 32.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicTextField(typed, { text ->
                        typed = text.filter(Char::isDigit).take(3)
                        typed.toIntOrNull()?.let { onStay(normalizedWaypointStay(it.toFloat())) }
                    }, Modifier.width(30.dp).testTag("planner-stay-minutes-$index").semantics { contentDescription = tr("Aufenthalt in Minuten") },
                        singleLine = true, textStyle = MaterialTheme.typography.labelLarge.copy(color = scheme.onSurface,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End),
                        cursorBrush = SolidColor(scheme.primary),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        decorationBox = { inner -> Box(contentAlignment = Alignment.CenterEnd) {
                            if (typed.isEmpty()) Text("…", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant); inner() } })
                    Spacer(Modifier.width(4.dp))
                    Text(tr("Min"), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                }
            }
        }
        // The tray pulled out from under the tab: the quick choices.
        AnimatedVisibility(open, Modifier.layoutId("tray"),
            enter = expandVertically(if (quiet) snap() else spring(dampingRatio = .66f, stiffness = 380f), expandFrom = Alignment.Top) +
                fadeIn() + androidx.compose.animation.scaleIn(if (quiet) snap() else spring(dampingRatio = .6f, stiffness = 420f), initialScale = .94f,
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.12f, 0f)),
            exit = shrinkVertically(if (quiet) snap() else spring(dampingRatio = 1f, stiffness = 560f)) + fadeOut()) {
            Surface(Modifier.fillMaxWidth().testTag("planner-stay-choices-$index"),
                shape = dev.ambivalenton.openv.ui.theme.appCorner(22.dp),
                color = androidx.compose.ui.graphics.lerp(scheme.surfaceContainerHigh, tone.tint, .22f)) {
                Box(Modifier.padding(6.dp)) {
                    PlannerStayTrack(stay, index, tone, quiet) { minutes -> onStay(minutes.toFloat()); picked++ }
                }
            }
        }
    }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val loose = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val tab = measurables.first { it.layoutId == null }.measure(loose.copy(minWidth = 0))
        // The minute field and the tray are only there while open (or folding).
        val minutes = measurables.firstOrNull { it.layoutId == "minutes" }?.measure(loose.copy(minWidth = 0))
        val tray = measurables.firstOrNull { it.layoutId == "tray" }?.measure(loose)
        // Both chips rest with their middle on the field's lower edge; the tray starts right below the tab's face.
        val lift = tab.height / 2
        val face = 14.dp.roundToPx()
        val trayTop = face + 6.dp.roundToPx()
        val height = maxOf(tab.height - lift, if (tray != null) trayTop + tray.height else 0, (minutes?.height ?: 0) / 2)
        layout(constraints.maxWidth, height.coerceAtLeast(0)) {
            tray?.placeRelative(0, trayTop)
            minutes?.placeRelative(constraints.maxWidth - minutes.width, -minutes.height / 2, zIndex = 1f)
            tab.placeRelative(0, -lift, zIndex = 2f)
        }
    }
}

/**
 * The quick stays side by side on one track; a bright thumb in the stop's colour springs to the chosen one. Tap a
 * value or sweep along the track – every value passed ticks. A stay typed by hand that is none of them leaves the
 * thumb away.
 */
@Composable private fun PlannerStayTrack(stay: Float, index: Int, tone: PlannerRoleTone, quiet: Boolean, onPick: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val chosenIndex = plannerStayChoices.indexOf(stay.roundToInt()).takeIf { stay % 1f == 0f }
    val thumb = remember { Animatable((chosenIndex ?: 0).toFloat()) }
    val shown by animateFloatAsState(if (chosenIndex != null) 1f else 0f, if (quiet) snap() else spring(stiffness = 500f), label = "stay-thumb")
    LaunchedEffect(chosenIndex) {
        chosenIndex?.let { if (quiet) thumb.snapTo(it.toFloat()) else thumb.animateTo(it.toFloat(), spring(dampingRatio = .52f, stiffness = 480f)) }
    }
    var sweeping by remember { mutableStateOf<Int?>(null) }
    val latestPick by rememberUpdatedState(onPick)
    BoxWithConstraints(Modifier.fillMaxWidth().height(40.dp)) {
        val count = plannerStayChoices.size
        val cell = maxWidth / count
        val cellPx = with(LocalDensity.current) { cell.toPx() }
        // The track and the thumb.
        Canvas(Modifier.matchParentSize()) {
            val r = size.height / 2f
            drawRoundRect(scheme.surfaceContainerHighest, cornerRadius = androidx.compose.ui.geometry.CornerRadius(r, r))
            val at = (sweeping?.toFloat() ?: thumb.value) * cellPx
            val inset = 2.dp.toPx()
            drawRoundRect(tone.mark.copy(alpha = shown), Offset(at + inset, inset),
                androidx.compose.ui.geometry.Size(cellPx - 2 * inset, size.height - 2 * inset),
                androidx.compose.ui.geometry.CornerRadius(r - inset, r - inset))
        }
        Row(Modifier.matchParentSize().selectableGroup()
            .pointerInput(count) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun cellAt(x: Float) = (x / cellPx).toInt().coerceIn(0, count - 1)
                    var last = cellAt(down.position.x)
                    var moved = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (!moved && abs(change.position.x - down.position.x) > viewConfiguration.touchSlop) moved = true
                        if (moved) {
                            change.consume()
                            val now = cellAt(change.position.x)
                            if (now != last || sweeping == null) {
                                if (now != last) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                last = now; sweeping = now
                            }
                        }
                    }
                    if (moved) { sweeping = null; latestPick(plannerStayChoices[last]) }
                }
            }) {
            plannerStayChoices.forEachIndexed { i, minutes ->
                val chosen = chosenIndex == i
                val near = 1f - abs((sweeping?.toFloat() ?: thumb.value) - i).coerceAtMost(1f)
                val label = if (minutes == 0) tr("Kein Aufenthalt") else waypointMinutesLabel(minutes.toFloat())
                Box(Modifier.weight(1f).fillMaxHeight()
                    .selectable(chosen, role = androidx.compose.ui.semantics.Role.RadioButton) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); latestPick(minutes) }
                    .semantics { contentDescription = label }
                    .testTag("planner-stay-$index-$minutes"), contentAlignment = Alignment.Center) {
                    Text(if (minutes == 0) "0" else minutes.toString(),
                        Modifier.graphicsLayer { val s = 1f + .12f * near * shown; scaleX = s; scaleY = s },
                        style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false,
                        color = androidx.compose.ui.graphics.lerp(scheme.onSurface, tone.onMark, (near * shown).coerceIn(0f, 1f)))
                }
            }
        }
    }
}

@Composable private fun animateColorAsStateCompat(target: Color) =
    androidx.compose.animation.animateColorAsState(target, spring(stiffness = 500f), label = "planner-stay-tint")
