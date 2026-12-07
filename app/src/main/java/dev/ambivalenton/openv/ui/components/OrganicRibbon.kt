// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.sqrt

/*
 * Build 171 · the organic ribbon behind the journey wave and the loading wave. A wave is not stroked with one fixed
 * width any more: it is one closed shape around a centre line y(x) whose half width h(x) may change along the way –
 * it swells, thins out and ends in true half circles at both ends. Being one filled outline, it can carry a
 * gradient and transparency without the seams that overlapping strokes and caps would leave.
 */

/**
 * Hermite smoothstep: 0 at [edge0], 1 at [edge1], with a level start and end in between. With [edge1] before [edge0]
 * it falls instead (1 before [edge1], 0 from [edge0] on).
 */
internal fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    if (edge1 < edge0) return 1f - smoothstep(edge1, edge0, x)
    if (edge1 == edge0) return if (x < edge0) 0f else 1f
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Fills [into] (reset first) with the outline of a ribbon from [from] to [to] (px along x): centre line [y], half
 * width [half] (both in px), sampled every [step] px. The edges follow the normal of the centre line, so a steep
 * part of the wave keeps its width; both ends are half circles around the end points.
 */
internal fun organicRibbon(into: Path, from: Float, to: Float, step: Float, y: (Float) -> Float, half: (Float) -> Float): Path {
    into.reset()
    val length = to - from
    if (length < .5f) {
        val r = half(from).coerceAtLeast(0f)
        if (r > 0f) into.addOval(Rect(from - r, y(from) - r, from + r, y(from) + r))
        return into
    }
    val n = ceil(length / step.coerceAtLeast(.5f)).toInt().coerceAtLeast(2) + 1
    val px = FloatArray(n); val py = FloatArray(n); val nx = FloatArray(n); val ny = FloatArray(n); val h = FloatArray(n)
    val e = (length / (n - 1)) * .5f
    for (i in 0 until n) {
        val x = from + length * i / (n - 1)
        val slope = (y(x + e) - y(x - e)) / (2f * e)
        val norm = 1f / sqrt(1f + slope * slope)
        px[i] = x; py[i] = y(x); nx[i] = -slope * norm; ny[i] = norm; h[i] = half(x).coerceAtLeast(0f)
    }
    // Upper edge forward, a half circle round the end, lower edge back, a half circle round the start.
    into.moveTo(px[0] - nx[0] * h[0], py[0] - ny[0] * h[0])
    for (i in 1 until n) into.lineTo(px[i] - nx[i] * h[i], py[i] - ny[i] * h[i])
    fun cap(i: Int, fromUpper: Boolean) {
        val r = h[i]
        if (r <= 0f) return
        val dx = if (fromUpper) -nx[i] else nx[i]; val dy = if (fromUpper) -ny[i] else ny[i]
        val start = Math.toDegrees(atan2(dy, dx).toDouble()).toFloat()
        into.arcTo(Rect(px[i] - r, py[i] - r, px[i] + r, py[i] + r), start, 180f, false)
    }
    cap(n - 1, fromUpper = true)
    for (i in n - 1 downTo 0) into.lineTo(px[i] + nx[i] * h[i], py[i] + ny[i] * h[i])
    cap(0, fromUpper = false)
    into.close()
    return into
}
