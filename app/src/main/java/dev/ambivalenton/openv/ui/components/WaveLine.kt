// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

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
 * Build 174 · the one wave of the app. The loading wave, the section headings and the walks of the bar chart all draw
 * the same line: a sine of even wavelength around a middle line whose height is shaped by an envelope (small at the
 * ends, full in the middle), with rounded ends and a soft drop shadow beneath it. Only size, colour and envelope differ.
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

/**
 * The envelope of a heading wave (pure): small at both ends of [t] (0..1), highest in the middle. [floor] is the share
 * of the full height that remains at the ends.
 */
internal fun headingEnvelope(t: Float, floor: Float = .18f): Float {
    val s = sin(PI.toFloat() * t.coerceIn(0f, 1f))
    return floor + (1f - floor) * s * kotlin.math.sqrt(s)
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

/**
 * Build 174 · a walk drawn as the app's wave, running from the top of its box to the bottom: rounded ends, the soft
 * drop shadow, still (it never animates). Used by the bar chart and the timeline while the footprints are switched off.
 */
@androidx.compose.runtime.Composable
fun WalkWave(colour: Color, modifier: androidx.compose.ui.Modifier = androidx.compose.ui.Modifier) {
    val path = androidx.compose.runtime.remember { Path() }
    androidx.compose.foundation.Canvas(modifier) {
        val stroke = 3.4.dp.toPx()
        val top = stroke / 2f
        val bottom = size.height - stroke / 2f
        val cx = size.width / 2f
        if (bottom - top < 1f) { drawCircle(colour, stroke / 2f, androidx.compose.ui.geometry.Offset(cx, size.height / 2f)); return@Canvas }
        val lambda = 20.dp.toPx()
        val amplitude = minOf(size.width * .2f, 4.5.dp.toPx())
        val length = bottom - top
        val fade = minOf(lambda * .5f, length * .3f).coerceAtLeast(1f)
        path.reset()
        val step = 1.5.dp.toPx()
        val n = ceil(length / step).toInt().coerceAtLeast(2)
        for (i in 0..n) {
            val y = top + length * i / n
            val x = cx + waveDisplacement(y, top, lambda, amplitude, 0f, waveEnds(y, top, length, fade))
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawWave(path, colour, stroke)
    }
}
