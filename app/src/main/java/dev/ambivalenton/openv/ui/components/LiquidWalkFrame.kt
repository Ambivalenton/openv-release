// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.ui.theme.LocalAppVisuals
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Build 175: walks in the comparison chart are no longer footprints or a wave line but the time frame
 * itself, "liquefied". The frame keeps the chip's look (surface, contour, corners of the theme); only its
 * outline breathes as a calm wave that runs around its rounding. One phase drives every frame of the
 * chart, it runs only while frames are shown and never with "Bewegung reduzieren" (the wave then stands).
 */

/** Height of the wave on the frame outline, and its length along the outline. */
internal val LIQUID_AMPLITUDE = 1.1.dp
internal val LIQUID_WAVELENGTH = 26.dp
/** Seconds for one wavelength to pass: calm, but visibly alive. */
internal const val LIQUID_PERIOD_SECONDS = 4.2f
/** The phase is written at most this often (about 30 frames per second are plenty for this motion). */
private const val LIQUID_FRAME_NANOS = 33_000_000L

/** The shared phase (radians) of all liquid frames; it only advances while [running]. */
@Composable internal fun rememberLiquidPhase(running: Boolean): FloatState {
    val phase = remember { mutableFloatStateOf(0f) }
    if (running) LaunchedEffect(Unit) {
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            if (now - last < LIQUID_FRAME_NANOS) continue
            val seconds = ((now - last) / 1e9f).coerceAtMost(.1f); last = now
            phase.floatValue = (phase.floatValue + seconds * 2f * PI.toFloat() / LIQUID_PERIOD_SECONDS) % (2f * PI.toFloat())
        }
    }
    return phase
}

/**
 * Points and outward normals along an outline, sampled evenly. The wave is laid out with a whole number
 * of wavelengths around it, so it closes without a seam wherever the outline starts.
 */
internal class LiquidOutline(path: Path, private val wavelength: Float) {
    private val count: Int
    private val xs: FloatArray; private val ys: FloatArray
    private val nx: FloatArray; private val ny: FloatArray
    val waves: Int
    init {
        val measure = PathMeasure().apply { setPath(path, true) }
        val length = measure.length
        val bounds = path.getBounds()
        count = max(24, (length / 1.5f).roundToInt()).coerceAtMost(720)
        waves = max(1, (length / wavelength.coerceAtLeast(1f)).roundToInt())
        xs = FloatArray(count); ys = FloatArray(count); nx = FloatArray(count); ny = FloatArray(count)
        for (k in 0 until count) {
            val at = length * k / count
            val p = measure.getPosition(at)
            val t = measure.getTangent(at)
            val norm = hypot(t.x, t.y).takeIf { it > 1e-4f } ?: 1f
            var ox = t.y / norm; var oy = -t.x / norm
            // The outline is convex: the outward normal points away from its centre.
            if (ox * (p.x - bounds.center.x) + oy * (p.y - bounds.center.y) < 0f) { ox = -ox; oy = -oy }
            xs[k] = p.x; ys[k] = p.y; nx[k] = ox; ny[k] = oy
        }
    }
    /** The outline moved along its normals by a wave of [amplitude] at [phase]. */
    fun wavy(amplitude: Float, phase: Float, into: Path = Path()): Path {
        into.reset()
        for (k in 0 until count) {
            val offset = amplitude * sin(2f * PI.toFloat() * waves * k / count - phase)
            val x = xs[k] + nx[k] * offset; val y = ys[k] + ny[k] * offset
            if (k == 0) into.moveTo(x, y) else into.lineTo(x, y)
        }
        into.close()
        return into
    }
}

/** The chip's shape with every corner of the free kind, for a frame that may be welded at both ends. */
private fun frameShape(visuals: dev.ambivalenton.openv.ui.theme.AppVisuals): Shape =
    timelineClockChipShape(visuals, TimelineClockPlacement.WALK_TOP, tucked = true)

/** Width of a walk frame: two digits, a colon and two digits in the chip type plus the chip's padding. */
@Composable internal fun rememberWalkFrameWidth(maxWidth: Dp): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 2)
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
    val density = androidx.compose.ui.platform.LocalDensity.current
    return remember(style, density, maxWidth) {
        val text = measurer.measure("88:88", style)
        with(density) { (text.size.width.toDp() + 12.dp + 2.dp).coerceAtMost(maxWidth) }
    }
}

/**
 * The frame of one walk. [modifier] gives its box (column width, live top and height); the frame is
 * centred in it at [width] and drawn behind whatever the box holds. [tuckTop] and [tuckBottom] let it continue under a filled bar it is welded
 * to; [cut] (bars in the box's coordinates) keeps it from shining through a translucent bar. [accent] is
 * the welded bar's line colour for the contour, as the vehicle chips use it; null for a free walk.
 */
@Composable internal fun LiquidWalkFrame(
    accent: Color?,
    width: Dp,
    phase: () -> Float,
    modifier: Modifier = Modifier,
    tuckTop: Dp = 0.dp,
    tuckBottom: Dp = 0.dp,
    cut: ChipBarCut? = null,
) {
    val colors = timelineChipColors(accent)
    val visuals = LocalAppVisuals.current
    val shape = remember(visuals) { frameShape(visuals) }
    Box(modifier.drawWithCache {
        val frameWidth = width.toPx().coerceAtMost(size.width)
        val left = (size.width - frameWidth) / 2f
        val above = tuckTop.toPx(); val below = tuckBottom.toPx()
        val stroke = colors.border.toPx()
        val outline = liquidOutlineOf(shape, Size(frameWidth - stroke, size.height + above + below - stroke), layoutDirection, this)
        val amplitude = LIQUID_AMPLITUDE.toPx()
        val wave = Path()
        val bars = cut?.let { c ->
            Path().apply {
                c.bars.forEach { bar ->
                    addPath(Path().apply { addOutline(c.shape.createOutline(bar.size, layoutDirection, this@drawWithCache)) }, bar.topLeft)
                }
            }
        }?.takeIf { !it.isEmpty }
        onDrawBehind {
            outline.wavy(amplitude, phase(), wave)
            fun frame() = translate(left + stroke / 2f, stroke / 2f - above) {
                drawPath(wave, colors.container)
                drawPath(wave, colors.contour, style = Stroke(stroke))
            }
            if (bars == null) frame() else clipPath(bars, ClipOp.Difference) { frame() }
        }
    })
}

private fun liquidOutlineOf(shape: Shape, size: Size, direction: LayoutDirection, density: Density): LiquidOutline {
    val path = Path().apply { addOutline(shape.createOutline(Size(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f)), direction, density)) }
    return LiquidOutline(path, with(density) { LIQUID_WAVELENGTH.toPx() })
}

/** Text style of a time written into a frame: the chip's type, bold for vehicle times. */
@Composable internal fun walkFrameClockStyle(vehicle: Boolean): TextStyle =
    MaterialTheme.typography.labelMedium.copy(fontWeight = if (vehicle) FontWeight.Bold else FontWeight.SemiBold)
