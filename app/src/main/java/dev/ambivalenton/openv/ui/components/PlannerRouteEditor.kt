// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import dev.ambivalenton.openv.ui.components.AppText as Text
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
import androidx.compose.ui.graphics.drawscope.clipPath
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

/** Build 142: how long the opened stay capsule waits after the last change before it folds back by itself. */
private const val STAY_CAPSULE_CLOSE_MILLIS = 2_400L

/** Build 142: the steps of a stay – five minutes up to half an hour, then ten, then a quarter of an hour, up to two hours. */
internal val plannerStaySteps = listOf(0, 5, 10, 15, 20, 25, 30, 40, 50, 60, 75, 90, 105, 120)

/** The step [by] steps away from [minutes] (a stay between steps moves to the neighbouring step first). */
internal fun plannerStayStep(minutes: Float, by: Int): Int {
    val value = normalizedWaypointStay(minutes)
    if (by == 0) return plannerStaySteps.minByOrNull { abs(it - value) } ?: 0
    val index = if (by > 0) plannerStaySteps.indexOfFirst { it > value + .01f }.let { if (it < 0) plannerStaySteps.lastIndex else it } + by - 1
        else plannerStaySteps.indexOfLast { it < value - .01f }.let { if (it < 0) 0 else it } + by + 1
    return plannerStaySteps[index.coerceIn(0, plannerStaySteps.lastIndex)]
}

/**
 * A stop's stay. Build 142: one capsule on the lower edge of the stop's field – "Aufenthalt" while there is none, the
 * stay in the stop's colour once set. A tap opens it in place (it only grows sideways, so nothing below moves): − and +
 * step through [plannerStaySteps], a sweep along the capsule scrubs through them with a tick each, the number rolls
 * and the capsule fills like a gauge up to two hours. × takes the stay away. After a short rest, or another tap on the
 * number, it folds back by itself.
 */
@Composable private fun PlannerStayRow(entry: PlannerPlace, open: Boolean, index: Int, tone: PlannerRoleTone, onToggle: () -> Unit,
    onStay: (Float) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val haptics = LocalHapticFeedback.current
    val stay = normalizedWaypointStay(entry.stayMinutes)
    val quiet = plannerMotionCalm()
    val set = stay > 0f
    val latestOpen by rememberUpdatedState(open)
    val latestToggle by rememberUpdatedState(onToggle)
    val latestStay by rememberUpdatedState(stay)
    val latestOnStay by rememberUpdatedState(onStay)
    var touched by remember { mutableIntStateOf(0) }
    LaunchedEffect(touched, open) { if (open) { kotlinx.coroutines.delay(STAY_CAPSULE_CLOSE_MILLIS); if (latestOpen) latestToggle() } }
    fun step(by: Int) {
        val next = plannerStayStep(latestStay, by)
        if (next.toFloat() != latestStay) { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); latestOnStay(next.toFloat()) }
        touched++
    }
    val tint by animateColorAsStateCompat(if (set) tone.mark else scheme.surfaceContainerHighest)
    val ink by animateColorAsStateCompat(if (set) tone.onMark else scheme.onSurfaceVariant)
    val tick by animateFloatAsState(if (open) 1f else 0f, if (quiet) snap() else spring(dampingRatio = .45f, stiffness = 300f), label = "stay-clock")
    val gauge by animateFloatAsState((stay / 120f).coerceIn(0f, 1f), if (quiet) snap() else spring(dampingRatio = .6f, stiffness = 260f), label = "stay-gauge")
    val longer = tr("Aufenthalt verlängern"); val shorter = tr("Aufenthalt verkürzen")
    Layout(content = {
        // Build 147: no plain chip any more – the capsule is drawn as a liquid body. Opened, the "−" and "+" at its ends
        // swell it outwards like the capsule of the navigation pill; a tap pulls that bulge briefly in, and it springs back.
        val bulge by animateFloatAsState(if (open) 1f else 0f, if (quiet) snap() else spring(dampingRatio = .52f, stiffness = 260f), label = "stay-bulge")
        val lessPress = remember { Animatable(1f) }
        val morePress = remember { Animatable(1f) }
        val pressScope = rememberCoroutineScope()
        fun squeeze(press: Animatable<Float, AnimationVector1D>) {
            if (quiet) return
            pressScope.launch {
                press.animateTo(.15f, spring(dampingRatio = 1f, stiffness = 2200f))
                press.animateTo(1f, spring(dampingRatio = .32f, stiffness = 420f))
            }
        }
        val rim = scheme.background
        val gaugeInk = (if (set) tone.onMark else scheme.primary).copy(alpha = .14f)
        CompositionLocalProvider(LocalContentColor provides ink) {
        Box(Modifier.testTag("planner-stay-$index")
            .semantics {
                stateDescription = if (set) waypointMinutesLabel(stay) else tr("Ohne Aufenthalt")
                customActions = listOf(CustomAccessibilityAction(longer) { step(1); true }, CustomAccessibilityAction(shorter) { step(-1); true })
            }
            .drawBehind {
                val body = STAY_BODY_HEIGHT.toPx().coerceAtMost(size.height)
                val outline = stayCapsulePath(size.width, size.height, body,
                    bulge * lessPress.value.coerceAtLeast(0f), bulge * morePress.value.coerceAtLeast(0f))
                drawPath(outline, rim, style = Stroke(5.dp.toPx()))
                drawPath(outline, tint)
                // The gauge: how much of two hours the stay takes, as a lighter fill from the left.
                if (open) clipPath(outline) {
                    drawRect(gaugeInk, size = androidx.compose.ui.geometry.Size(size.width * gauge, size.height))
                }
            }
            // After the drawing: the liquid outline follows the animated width instead of being cut off by it.
            .animateContentSize(if (quiet) snap() else spring(dampingRatio = .62f, stiffness = 420f))) {
                Row(Modifier.heightIn(min = if (open) STAY_BUMP else 32.dp).padding(horizontal = if (open) 0.dp else 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (open) StayButton(R.drawable.ic_remove, shorter, "planner-stay-less-$index", ink, enabled = stay > 0f,
                        squeeze = lessPress.value) { squeeze(lessPress); step(-1) }
                    // The value: a tap opens (or folds back), a sweep scrubs through the steps.
                    Row(Modifier.clip(CircleShape)
                        .pointerInput(index) {
                            var carried = 0f
                            val stride = 22.dp.toPx()
                            detectHorizontalDragGestures(onDragStart = { carried = 0f; if (!latestOpen) latestToggle() }) { change, dx ->
                                change.consume(); carried += dx
                                while (carried >= stride) { carried -= stride; step(1) }
                                while (carried <= -stride) { carried += stride; step(-1) }
                            }
                        }
                        .clickable(role = Role.Button) { onToggle() }
                        .padding(horizontal = 6.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        AppIcon(R.drawable.ic_clock, null, Modifier.size(14.dp).graphicsLayer { rotationZ = 360f * tick })
                        androidx.compose.animation.AnimatedContent(stay.roundToInt(), transitionSpec = {
                            val up = targetState > initialState
                            if (quiet) fadeIn(snap()) togetherWith fadeOut(snap())
                            else (androidx.compose.animation.slideInVertically(spring(dampingRatio = .6f, stiffness = 520f)) { if (up) it else -it } + fadeIn()) togetherWith
                                (androidx.compose.animation.slideOutVertically(spring(stiffness = 700f)) { if (up) -it else it } + fadeOut())
                        }, label = "stay-value") { minutes ->
                            Text(when {
                                minutes > 0 && open -> waypointMinutesLabel(minutes.toFloat())
                                minutes > 0 -> tr("%1\$s Aufenthalt", waypointMinutesLabel(minutes.toFloat()))
                                else -> tr("Aufenthalt")
                            }, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
                        }
                    }
                    if (open && set) StayButton(R.drawable.ic_close, tr("Kein Aufenthalt"), "planner-stay-clear-$index", ink, small = true) {
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onStay(0f); touched++ }
                    if (open) StayButton(R.drawable.ic_add, longer, "planner-stay-more-$index", ink, enabled = stay < 120f,
                        squeeze = morePress.value) { squeeze(morePress); step(1) }
                }
        }
        }
    }, modifier = Modifier.fillMaxWidth()) { measurables, constraints ->
        val chip = measurables.first().measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity))
        // The capsule rests with its middle on the field's lower edge, centred under the field (Build 147);
        // it grows evenly to both sides.
        val lift = chip.height / 2
        layout(constraints.maxWidth, (chip.height - lift).coerceAtLeast(0)) {
            chip.placeRelative(((constraints.maxWidth - chip.width) / 2).coerceAtLeast(0), -lift, zIndex = 2f)
        }
    }
}

@Composable private fun StayButton(icon: Int, label: String, tag: String, ink: Color, enabled: Boolean = true, small: Boolean = false,
    squeeze: Float = 1f, onClick: () -> Unit) {
    val alpha by animateFloatAsState(if (enabled) 1f else .35f, label = "stay-button")
    Box(Modifier.size(if (small) 32.dp else STAY_BUMP).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClickLabel = label) { onClick() }
        .semantics { contentDescription = label }.testTag(tag), contentAlignment = Alignment.Center) {
        AppIcon(icon, null, Modifier.size(if (small) 16.dp else 22.dp).graphicsLayer {
            this.alpha = alpha
            // The symbol rides the bulge: it shrinks a little with it and springs back.
            val s = .78f + .22f * squeeze.coerceIn(0f, 1.3f); scaleX = s; scaleY = s
        }, tint = ink)
    }
}

/** Build 147 · the stay capsule's height between its ends, and the size of the "−"/"+" bumps that swell it. */
private val STAY_BODY_HEIGHT = 32.dp
private val STAY_BUMP = 48.dp

/**
 * The liquid outline of the stay capsule: a body of height [body] whose two ends swell into round bumps of the full
 * height ([left]/[right] = 0 … 1, 0 = a plain capsule end). The necks between bump and body are smooth S-curves with
 * horizontal tangents, so the outline flows like the drop of the navigation pill.
 */
internal fun stayCapsulePath(width: Float, height: Float, body: Float, left: Float, right: Float): Path {
    val cy = height / 2f
    val m = body / 2f
    val rl = m + (height / 2f - m) * left.coerceIn(0f, 1.25f)
    val rr = m + (height / 2f - m) * right.coerceIn(0f, 1.25f)
    val lx = (height / 2f).coerceAtMost(width / 2f)
    val rx = (width - height / 2f).coerceAtLeast(width / 2f)
    val mid = width / 2f
    val kl = (mid - lx) * .55f
    val kr = (rx - mid) * .55f
    return Path().apply {
        moveTo(lx, cy + rl)
        arcTo(androidx.compose.ui.geometry.Rect(Offset(lx, cy), rl), 90f, 180f, false)
        cubicTo(lx + kl, cy - rl, mid - kl, cy - m, mid, cy - m)
        cubicTo(mid + kr, cy - m, rx - kr, cy - rr, rx, cy - rr)
        arcTo(androidx.compose.ui.geometry.Rect(Offset(rx, cy), rr), 270f, 180f, false)
        cubicTo(rx - kr, cy + rr, mid + kr, cy + m, mid, cy + m)
        cubicTo(mid - kl, cy + m, lx + kl, cy + rl, lx, cy + rl)
        close()
    }
}

@Composable private fun animateColorAsStateCompat(target: Color) =
    androidx.compose.animation.animateColorAsState(target, spring(stiffness = 500f), label = "planner-stay-tint")
