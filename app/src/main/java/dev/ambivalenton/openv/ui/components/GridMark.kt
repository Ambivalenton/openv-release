// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp

internal const val GRID_MARK_ENTRY_MILLIS = 460

/** The edit grid and the paging indicator grow their marks from the same rounded points. */
internal fun DrawScope.drawGrowingGridMark(center: Offset, ink: Color, reach: Float, progress: Float, diagonal: Boolean = false) {
    val dots = (progress / .4f).coerceIn(0f, 1f)
    val arms = ((progress - .4f) / .6f).coerceIn(0f, 1f)
    val arm = reach * arms
    val color = ink.copy(alpha = ink.alpha * dots)
    if (arm < .75f) {
        drawCircle(color, (1f + .6f * dots).dp.toPx(), center)
        return
    }
    val stroke = (1.6f + .2f * arms).dp.toPx()
    val first = if (diagonal) Offset(arm, arm) else Offset(arm, 0f)
    val second = if (diagonal) Offset(arm, -arm) else Offset(0f, arm)
    drawLine(color, center - first, center + first, stroke, StrokeCap.Round)
    drawLine(color, center - second, center + second, stroke, StrokeCap.Round)
}
