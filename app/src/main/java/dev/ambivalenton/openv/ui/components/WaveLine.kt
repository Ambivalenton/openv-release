// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/*
 * The loading wave, headings and walking links in the route timeline share these wave drawing primitives.
 */

private const val TWO_PI = 2f * PI.toFloat()

/**
 * Height of the wave at [x] relative to its middle line (pure; screen y grows downwards). [mid] is where the wave is
 * anchored, [wavelength] and [amplitude] are in pixels, [phase] runs the wave along. [envelope] (0..1) shapes the height.
 */
internal fun waveDisplacement(x: Float, mid: Float, wavelength: Float, amplitude: Float, phase: Float, envelope: Float): Float =
    envelope * amplitude * sin((x - mid) * TWO_PI / wavelength - phase)

/** The ends of a wave: rise from 0 to 1 over [fade] from both ends of [left]..[left]+[span]. */
internal fun waveEnds(x: Float, left: Float, span: Float, fade: Float): Float {
    val d = x - left
    return smoothstep(0f, fade, d) * smoothstep(span, span - fade, d)
}

/** Fills [path] with the polyline of [y] between [x0] and [x1], one point every [step] pixels. */
internal inline fun Path.waveThrough(x0: Float, x1: Float, step: Float, y: (Float) -> Float) {
    reset()
    val n = ceil((x1 - x0) / step.coerceAtLeast(.5f)).toInt().coerceAtLeast(2)
    moveTo(x0, y(x0))
    for (i in 1..n) { val x = x0 + (x1 - x0) * i / n; lineTo(x, y(x)) }
}

/**
 * Draws a wave [path] in [colour] with rounded ends and, when [shadow] is set, the soft drop shadow of the app's waves:
 * two dark, wider strokes a little below it. [blendMode] lets a layer cut it out again.
 */
internal fun DrawScope.drawWave(path: Path, colour: Color, width: Float, shadow: Boolean = true, blendMode: BlendMode = BlendMode.SrcOver) {
    if (shadow && colour.alpha > 0f) {
        val fall = width * .3f + 1.2.dp.toPx()
        translate(top = fall) {
            drawPath(path, Color.Black.copy(alpha = .07f * colour.alpha), style = Stroke(width + 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(path, Color.Black.copy(alpha = .13f * colour.alpha), style = Stroke(width + 1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
    drawPath(path, colour, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = blendMode)
}

/** The still wave from build 174, drawn along a walking link in the route timeline. */
@Composable
internal fun WalkWave(colour: Color, modifier: Modifier = Modifier, horizontal: Boolean = false) {
    Spacer(modifier.drawWithCache {
        val main = if (horizontal) size.width else size.height
        val cross = if (horizontal) size.height else size.width
        val stroke = minOf(3.4.dp.toPx(), main, cross)
        val start = stroke / 2f
        val length = main - stroke
        val centre = cross / 2f
        val wavelength = 20.dp.toPx()
        val amplitude = minOf(cross * .2f, 4.5.dp.toPx())
        val fade = minOf(wavelength * .5f, length * .3f).coerceAtLeast(1f)
        fun point(along: Float, across: Float) = if (horizontal) Offset(along, across) else Offset(across, along)
        val path = Path()
        if (length >= 1f) {
            val samples = ceil(length / 1.5.dp.toPx()).toInt().coerceAtLeast(2)
            for (i in 0..samples) {
                val distance = start + length * i / samples
                val offset = waveDisplacement(distance, start, wavelength, amplitude, 0f, waveEnds(distance, start, length, fade))
                val p = point(distance, centre + offset)
                if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
            }
        }
        onDrawBehind {
            if (stroke <= 0f) return@onDrawBehind
            if (length < 1f) drawCircle(colour, stroke / 2f, point(main / 2f, centre))
            else drawWave(path, colour, stroke)
        }
    })
}
