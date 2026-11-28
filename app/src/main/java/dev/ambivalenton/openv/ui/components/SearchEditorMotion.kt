// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt

internal class SearchEditorMotion(
    val row: Animatable<Float, AnimationVector1D>,
    val paper: Animatable<Float, AnimationVector1D>,
)

/**
 * Both directions use the same paper pose for a given progress. A replacement sheet starts at the
 * current editor endpoint. A departing sheet keeps its last pose for the normal destination exit.
 */
@Composable
internal fun rememberSearchEditorMotion(
    editing: Boolean,
    sheetKey: Int?,
    mapWanted: Boolean,
    quiet: Boolean,
    /** Build 134: false where "Abfahrt/Ankunft" stays (the planner): the map folds at once, nothing waits for the row. */
    withRow: Boolean = true,
    sheetRevealed: () -> Boolean = { true },
): SearchEditorMotion {
    val target = if (editing) 1f else 0f
    val row = remember { Animatable(target) }
    val paper = remember(sheetKey) { Animatable(target) }
    val motion = remember(row, paper) { SearchEditorMotion(row, paper) }
    val revealed by rememberUpdatedState(sheetRevealed)
    LaunchedEffect(editing, mapWanted, paper, quiet, withRow) {
        if (quiet || !withRow) row.snapTo(target)
        if (quiet) {
            row.snapTo(target)
            paper.snapTo(target)
            return@LaunchedEffect
        }
        suspend fun slideRow() {
            if (row.value != target) row.animateTo(target, spring(
                dampingRatio = if (editing) .8f else .58f,
                stiffness = if (editing) 340f else 260f,
                visibilityThreshold = .001f,
            ))
        }
        suspend fun foldPaper() {
            if (!mapWanted || paper.value == target) return
            // Keep the horizontal destination reveal and the vertical editor fold on separate frames.
            snapshotFlow { revealed() }.first { it }
            val duration = (460 * abs(target - paper.value)).roundToInt().coerceAtLeast(1)
            paper.animateTo(target, tween(duration, easing = FastOutSlowInEasing))
        }
        // Build 134: one fluid motion. Opening, the map rises as soon as "Abfahrt/Ankunft" has left the screen (not
        // after its spring has settled); closing, the row slides back while the map is still settling.
        // Each waits for the other's progress or its end (a flag, as a finished job is not a state to observe).
        coroutineScope {
            if (editing) {
                val slid = mutableStateOf(false)
                launch { slideRow(); slid.value = true }
                snapshotFlow { row.value >= .82f || slid.value }.first { it }
                foldPaper()
            } else {
                val folded = mutableStateOf(false)
                launch { foldPaper(); folded.value = true }
                snapshotFlow { paper.value <= .45f || folded.value }.first { it }
                slideRow()
            }
        }
    }
    return motion
}

/** Smooth between key poses, with zero speed at a crease's deepest point and at rest. */
private fun easePose(fraction: Float) = ((1.0 - cos(PI * fraction.coerceIn(0f, 1f))) / 2.0).toFloat()

internal fun editorFold(progress: Float): Float = when {
    progress < .42f -> easePose(progress / .42f)
    progress < .74f -> 1f - 1.08f * easePose((progress - .42f) / .32f)
    else -> -.08f * (1f - easePose((progress - .74f) / .26f))
}

/** The button follows the contracting paper, carries on briefly, then rebounds past its seat. */
internal fun editorButtonTravel(progress: Float): Float = when {
    progress < .50f -> 1.04f * easePose(progress / .50f)
    progress < .78f -> 1.04f - 1.22f * easePose((progress - .50f) / .28f)
    else -> -.18f * (1f - easePose((progress - .78f) / .22f))
}
