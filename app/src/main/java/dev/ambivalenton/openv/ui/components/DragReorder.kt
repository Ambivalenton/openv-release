// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** What [DragReorder] hands each item: how far it is lifted (0…1), its TalkBack moves and a ready-made drag handle. */
@Stable class ReorderItemScope internal constructor(val lifted: Float, val actions: List<CustomAccessibilityAction>, val handle: Modifier)

/**
 * Build 136 · items in a row or a column that are rearranged by holding and dragging. The held item follows the finger
 * and lifts; its neighbours make room with a spring as soon as it passes their middle; let go, it springs into its new
 * place. A tap is told by [onTap]; [ReorderItemScope.handle] drags without waiting for the long press. TalkBack moves
 * items with "earlier"/"later" actions. The new order is handed to [onOrder] once, on letting go.
 */
@Composable internal fun <T : Any> DragReorder(
    items: List<T>, key: (T) -> Any, vertical: Boolean, spacing: Dp, onOrder: (List<T>) -> Unit,
    earlierLabel: String, laterLabel: String, modifier: Modifier = Modifier, onTap: ((T) -> Unit)? = null,
    content: @Composable ReorderItemScope.(T) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val quiet = LocalAppSettings.current.reduceMotion
    val incoming = items.map(key)
    var order by remember { mutableStateOf(incoming) }
    var dragKey by remember { mutableStateOf<Any?>(null) }
    var dragPos by remember { mutableFloatStateOf(0f) }
    val offsets = remember { mutableStateMapOf<Any, Float>() }
    val jobs = remember { mutableMapOf<Any, Job>() }
    val sizes = remember { mutableMapOf<Any, Int>() }
    val gap = with(androidx.compose.ui.platform.LocalDensity.current) { spacing.toPx() }
    // Changes from outside (a reset, another device's backup) are taken over while nothing is held.
    LaunchedEffect(incoming) { if (dragKey == null) order = incoming.filter { it in incoming } }
    val byKey = items.associateBy(key)
    val latestItems by rememberUpdatedState(items)
    val latestOnOrder by rememberUpdatedState(onOrder)

    fun start(of: List<Any>, i: Int) = (0 until i).sumOf { (sizes[of[it]] ?: 0) } + i * gap
    fun settle(k: Any, spec: AnimationSpec<Float>) {
        jobs[k]?.cancel()
        if (quiet) { offsets[k] = 0f; return }
        jobs[k] = scope.launch { animate(offsets[k] ?: 0f, 0f, animationSpec = spec) { v, _ -> offsets[k] = v } }
    }
    fun commit() = latestOnOrder(order.mapNotNull { k -> latestItems.firstOrNull { key(it) == k } })
    fun begin(k: Any) {
        jobs[k]?.cancel()
        dragPos = start(order, order.indexOf(k)) + (offsets[k] ?: 0f)
        offsets[k] = 0f
        dragKey = k
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    fun move(delta: Float) {
        val k = dragKey ?: return
        val size = sizes[k] ?: 0
        val total = start(order, order.size)
        dragPos = (dragPos + delta).coerceIn(-size * .5f, total - size * .5f)
        val center = dragPos + size / 2f
        var swapped = true
        while (swapped) {
            swapped = false
            val i = order.indexOf(k)
            val next = order.getOrNull(i + 1)
            val prev = order.getOrNull(i - 1)
            if (next != null && center > start(order, i + 1) + (sizes[next] ?: 0) / 2f) {
                offsets[next] = (offsets[next] ?: 0f) + size + gap
                order = order.toMutableList().apply { set(i, next); set(i + 1, k) }
                settle(next, spring(dampingRatio = .72f, stiffness = 420f)); swapped = true
            } else if (prev != null && center < start(order, i - 1) + (sizes[prev] ?: 0) / 2f) {
                offsets[prev] = (offsets[prev] ?: 0f) - size - gap
                order = order.toMutableList().apply { set(i, prev); set(i - 1, k) }
                settle(prev, spring(dampingRatio = .72f, stiffness = 420f)); swapped = true
            }
            if (swapped) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    fun drop() {
        val k = dragKey ?: return
        offsets[k] = dragPos - start(order, order.indexOf(k))
        dragKey = null
        settle(k, spring(dampingRatio = .55f, stiffness = 380f))
        haptics.performHapticFeedback(HapticFeedbackType.GestureEnd)
        if (order != incoming) commit()
    }
    fun step(k: Any, by: Int): Boolean {
        val i = order.indexOf(k); val j = i + by
        if (i < 0 || j !in order.indices) return false
        order = order.toMutableList().apply { removeAt(i); add(j, k) }
        commit(); return true
    }

    Layout(content = {
        order.forEach { k ->
            val item = byKey[k] ?: return@forEach
            key(k) {
                val lifted by animateFloatAsState(if (dragKey == k) 1f else 0f,
                    if (quiet) snap() else spring(dampingRatio = .6f, stiffness = 500f), label = "reorder-lift")
                val gestures = Modifier.pointerInput(k) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val long = awaitLongPressOrCancellation(down.id)
                        if (long == null) {
                            // A tap: let go early, without a scroll or a child taking the touch.
                            val up = currentEvent.changes.firstOrNull { it.id == down.id }
                            if (up != null && up.changedToUp() && !up.isConsumed &&
                                (up.position - down.position).getDistance() < viewConfiguration.touchSlop)
                                onTap?.let { tap -> latestItems.firstOrNull { key(it) == k }?.let(tap) }
                            return@awaitEachGesture
                        }
                        begin(k)
                        try {
                            drag(long.id) { change -> move(if (vertical) change.positionChange().y else change.positionChange().x); change.consume() }
                        } finally { drop() }
                    }
                }
                val handle = Modifier.pointerInput(k) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        begin(k)
                        try {
                            drag(down.id) { change -> move(if (vertical) change.positionChange().y else change.positionChange().x); change.consume() }
                        } finally { drop() }
                    }
                }
                val actions = listOf(CustomAccessibilityAction(earlierLabel) { step(k, -1) }, CustomAccessibilityAction(laterLabel) { step(k, 1) })
                Box(Modifier.layoutId(k).zIndex(if (dragKey == k) 1f else lifted).then(gestures)) {
                    ReorderItemScope(lifted, actions, handle).content(item)
                }
            }
        }
    }, modifier = modifier) { measurables, constraints ->
        val n = measurables.size.coerceAtLeast(1)
        val placeables = measurables.map { m ->
            val k = m.layoutId!!
            val p = if (vertical) m.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
            else {
                val w = ((constraints.maxWidth - gap * (n - 1)) / n).toInt().coerceAtLeast(0)
                m.measure(Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = constraints.maxHeight))
            }
            sizes[k] = if (vertical) p.height else p.width
            k to p
        }
        val main = placeables.sumOf { if (vertical) it.second.height else it.second.width } + gap * (placeables.size - 1).coerceAtLeast(0)
        val cross = placeables.maxOfOrNull { if (vertical) it.second.width else it.second.height } ?: 0
        val width = if (vertical) constraints.maxWidth else main.toInt()
        val height = if (vertical) main.toInt() else cross
        layout(width.coerceAtLeast(0), height.coerceAtLeast(0)) {
            var at = 0f
            placeables.forEach { (k, p) ->
                val pos = if (k == dragKey) dragPos else at + (offsets[k] ?: 0f)
                if (vertical) p.place(0, pos.toInt()) else p.place(pos.toInt(), 0)
                at += (if (vertical) p.height else p.width) + gap
            }
        }
    }
}
