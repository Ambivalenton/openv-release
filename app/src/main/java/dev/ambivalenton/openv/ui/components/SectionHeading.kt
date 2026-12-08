// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalWallpaperStage
import dev.ambivalenton.openv.ui.theme.headingInk
import kotlin.math.PI
import kotlin.math.abs

/*
 * Build 175 · the heading wave is a quiet ornament, no loading bar. The word stands in the middle of the screen; a wave
 * runs across the whole width behind it. It starts flat at both screen edges and grows towards the middle until, where
 * the word begins, it reaches a quarter of its original height. The word and the trailing button cut the wave out;
 * every piece keeps its rounded ends. The wave is mirror-symmetric about the middle, so with the cut-outs filled in it
 * would look the same on both sides; next to a button it is therefore already higher than at the same place on the
 * left edge. It drifts outwards very slowly (one wavelength in about 16 s); with reduced motion the line is straight.
 */

/** Size of one heading wave: line width, gap around the cut-outs, the smallest wavelength. */
private class HeadingWave(val stroke: Dp, val gap: Dp, val minWavelength: Dp)

private val SectionWave = HeadingWave(stroke = 2.4.dp, gap = 7.dp, minWavelength = 40.dp)
private val GroupWave = HeadingWave(stroke = 1.8.dp, gap = 6.dp, minWavelength = 32.dp)

/** Seconds for the wave to drift by one wavelength; the phase is written about 15 times a second. */
internal const val HEADING_WAVE_PERIOD_SECONDS = 16f
private const val HEADING_FRAME_NANOS = 66_000_000L

/**
 * Height of the heading wave at [x] (pure, never NaN): 0 at both edges of a row [width] wide, rising smoothly to 1 at
 * [reach] from the edge (where the word begins) and staying 1 beyond. Symmetric about the middle of the row.
 */
internal fun headingWaveEnvelope(x: Float, width: Float, reach: Float): Float {
    if (!(width > 0f) || !(reach > 0f)) return 0f
    val fromEdge = minOf(x, width - x).coerceAtLeast(0f)
    return smoothstep(0f, reach, fromEdge)
}

/** The parts of [0, width] that remain when every interval of [cuts] is taken out (pure). */
internal fun headingWavePieces(width: Float, cuts: List<ClosedFloatingPointRange<Float>>): List<ClosedFloatingPointRange<Float>> {
    var pieces = listOf(0f..width)
    for (cut in cuts) pieces = pieces.flatMap { p ->
        if (cut.endInclusive <= p.start || cut.start >= p.endInclusive) listOf(p)
        else listOfNotNull((p.start..cut.start).takeIf { cut.start > p.start }, (cut.endInclusive..p.endInclusive).takeIf { cut.endInclusive < p.endInclusive })
    }
    return pieces.filter { it.endInclusive - it.start >= 1f }
}

/**
 * A heading that stands on the page itself ("Favoriten", "Häufig gesucht", "Anzeigetafel" …). It spans the whole row
 * and centres its word on the screen. [trailing] is a control at the end of the row (a delete button, a filter): the
 * word stays clear of it and the wave is cut out there. [endReserve] does the same for a control that lies over the
 * heading from outside (the pencil of the favourites, which opens into a bar across the row).
 */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleLarge,
    endReserve: Dp = 0.dp, trailing: (@Composable () -> Unit)? = null) {
    WaveHeading(text, modifier.testTag("section-heading"), style.copy(fontWeight = FontWeight.SemiBold), SectionWave,
        textTag = "section-heading-text", endReserve = endReserve, trailing = trailing)
}

/** Build 173 · the heading of a group of settings ("Deine Daten & Hilfe" …), in the same language, smaller. */
@Composable
fun GroupHeading(text: String, modifier: Modifier = Modifier) {
    WaveHeading(text, modifier, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), GroupWave,
        textTag = null, endReserve = 0.dp, trailing = null)
}

@Composable
private fun WaveHeading(text: String, modifier: Modifier, style: TextStyle, wave: HeadingWave, textTag: String?, endReserve: Dp,
    trailing: (@Composable () -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val ink = headingInk(scheme, LocalWallpaperStage.current?.average(scheme.background))
    val quiet = LocalAppSettings.current.reduceMotion
    val blend = if (quiet) snap() else tween<Color>(420)
    val fill by animateColorAsState(ink.fill, blend, label = "heading-fill")
    val halo by animateColorAsState(ink.outline, blend, label = "heading-halo")
    val glow = with(LocalDensity.current) { 9.dp.toPx() }
    val phase = remember { mutableFloatStateOf(0f) }
    if (!quiet) LaunchedEffect(Unit) {
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            if (now - last < HEADING_FRAME_NANOS) continue
            val seconds = ((now - last) / 1e9f).coerceAtMost(.2f); last = now
            phase.floatValue = (phase.floatValue + seconds * 2f * PI.toFloat() / HEADING_WAVE_PERIOD_SECONDS) % (2f * PI.toFloat())
        }
    }
    // The word's block within the heading: where the text sits and how wide its longest line really is.
    var placed by remember { mutableStateOf<Rect?>(null) }
    var lineSpan by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    val path = remember { Path() }
    // The width of the trailing control, measured; the word keeps the same distance from both screen edges.
    var trailingWidth by remember { mutableStateOf(0.dp) }
    val density = LocalDensity.current
    val reserve = maxOf(endReserve, trailingWidth)
    Box(modifier.fillMaxWidth().semantics { heading() }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val box = placed ?: return@Canvas
            val (inkLeft, inkRight) = lineSpan ?: return@Canvas
            val word = Rect(box.left + inkLeft, box.top, box.left + inkRight, box.bottom)
            val stroke = wave.stroke.toPx()
            val gap = wave.gap.toPx()
            val width = size.width
            if (width < 2f) return@Canvas
            val cy = word.center.y
            val amplitude = ((word.height - stroke) / 2f).coerceIn(0f, 16.dp.toPx()) * .25f
            val wavelength = maxOf(wave.minWavelength.toPx(), word.height * 1.9f)
            val mid = width / 2f
            // Symmetric about the middle: the word's half-width decides where the full height is reached on both sides.
            val reach = (mid - word.width / 2f - gap).coerceAtLeast(1f)
            val cuts = buildList {
                add((mid - word.width / 2f - gap)..(mid + word.width / 2f + gap))
                if (reserve > 0.dp) add((width - reserve.toPx() - gap)..width)
            }
            val k = 2f * PI.toFloat() / wavelength
            val shift = if (quiet) 0f else phase.floatValue
            for (piece in headingWavePieces(width, cuts)) {
                // Round caps reach half a line beyond the ends; pull the ends in so each cap ends at the cut.
                val x0 = piece.start + if (piece.start > 0f) stroke / 2f else 0f
                val x1 = piece.endInclusive - if (piece.endInclusive < width) stroke / 2f else 0f
                if (x1 - x0 < 1f) continue
                if (quiet) {
                    path.reset()
                    path.moveTo(x0, cy)
                    path.lineTo(x1, cy)
                } else path.waveThrough(x0, x1, 1.5.dp.toPx()) { x ->
                    // Ripples run outwards from the middle, the same on both sides.
                    cy + amplitude * headingWaveEnvelope(x, width, reach) * kotlin.math.sin(abs(x - mid) * k - shift)
                }
                drawWave(path, fill, stroke, shadow = !quiet)
            }
        }
        FittedText(text, Modifier.padding(horizontal = reserve + wave.gap + wave.stroke, vertical = 2.dp)
            .onPlaced { coordinates ->
                val bounds = coordinates.boundsInParent()
                if (placed != bounds) placed = bounds
            }
            .then(if (textTag != null) Modifier.testTag(textTag) else Modifier), color = fill,
            style = style.copy(shadow = Shadow(halo.copy(alpha = .55f), Offset.Zero, glow)), textAlign = TextAlign.Center,
            onTextLayout = { layout ->
                val lines = (0 until layout.lineCount)
                val extent = if (lines.isEmpty()) null
                    else lines.minOf { layout.getLineLeft(it) } to lines.maxOf { layout.getLineRight(it) }
                if (lineSpan != extent) lineSpan = extent
            }, maxLines = 2)
        if (trailing != null) Box(Modifier.align(Alignment.CenterEnd).onPlaced { coordinates ->
            val measured = with(density) { coordinates.size.width.toDp() }
            if (measured != trailingWidth) trailingWidth = measured
        }) { trailing() }
    }
}
