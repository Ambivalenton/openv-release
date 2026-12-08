// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalWallpaperStage
import dev.ambivalenton.openv.ui.theme.headingInk

/*
 * Build 174 · headings of one family with the loading wave. The word stands in the middle; behind it the app's wave
 * ([drawWave]) runs from the left edge to the right one, in the colour of the word ([headingInk]), low at both ends and
 * highest towards the middle. The word cuts the wave out with a clear contour around every letter, so the line flows
 * around it instead of through it. When the heading appears the wave grows out of the middle to both sides with a
 * gentle spring; afterwards it stands still (no animation runs). With reduced motion it simply stands there.
 * The bloom and the hairline of Build 173 are gone.
 */

/** Size of one heading wave. */
private class HeadingWave(val stroke: Dp, val wavelength: Dp, val height: Dp, val gap: Dp)

private val SectionWave = HeadingWave(stroke = 2.6.dp, wavelength = 26.dp, height = 6.dp, gap = 5.dp)
private val GroupWave = HeadingWave(stroke = 2.dp, wavelength = 22.dp, height = 4.dp, gap = 4.dp)

/** A heading that stands on the page itself ("Favoriten", "Häufig gesucht", "Anzeigetafel" …). */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleLarge) {
    WaveHeading(text, modifier.testTag("section-heading"), style.copy(fontWeight = FontWeight.SemiBold), SectionWave,
        textTag = "section-heading-text")
}

/** Build 173 · the heading of a group of settings ("Deine Daten & Hilfe" …), in the same language, smaller. */
@Composable
fun GroupHeading(text: String, modifier: Modifier = Modifier) {
    WaveHeading(text, modifier, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), GroupWave, textTag = null)
}

@Composable
private fun WaveHeading(text: String, modifier: Modifier, style: TextStyle, wave: HeadingWave, textTag: String?) {
    val scheme = MaterialTheme.colorScheme
    val ink = headingInk(scheme, LocalWallpaperStage.current?.average(scheme.background))
    val quiet = LocalAppSettings.current.reduceMotion
    val blend = if (quiet) snap() else tween<Color>(420)
    val fill by animateColorAsState(ink.fill, blend, label = "heading-fill")
    val halo by animateColorAsState(ink.outline, blend, label = "heading-halo")
    val glow = with(LocalDensity.current) { 9.dp.toPx() }
    val grown = remember { Animatable(if (quiet) 1f else 0f) }
    LaunchedEffect(quiet) { if (quiet) grown.snapTo(1f) else grown.animateTo(1f, spring(dampingRatio = .72f, stiffness = 170f)) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    // Where the text sits within the heading: both measured in the root, so padding does not shift the contour.
    var textRoot by remember { mutableStateOf(Offset.Zero) }
    var boxRoot by remember { mutableStateOf(Offset.Zero) }
    val path = remember { Path() }
    Box(modifier.fillMaxWidth().semantics { heading() }, contentAlignment = Alignment.Center) {
        // An offscreen layer, so the letters can clear the wave (and its shadow) around themselves.
        Canvas(Modifier.matchParentSize().onPlaced { boxRoot = it.positionInRoot() }
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)) {
            val text = layout ?: return@Canvas
            val textAt = textRoot - boxRoot
            val g = grown.value.coerceAtLeast(0f)
            if (g <= 0f) return@Canvas
            val stroke = wave.stroke.toPx()
            val mid = size.width / 2f
            val half = (size.width - stroke) / 2f
            val reach = half * g.coerceAtMost(1f)
            if (reach < 1f) return@Canvas
            val lambda = wave.wavelength.toPx()
            val amplitude = wave.height.toPx()
            val cy = textAt.y + (text.getLineTop(0) + text.getLineBottom(text.lineCount - 1)) / 2f
            val fade = minOf(lambda * .5f, reach * .3f).coerceAtLeast(1f)
            path.waveThrough(mid - reach, mid + reach, 1.5.dp.toPx()) { x ->
                val t = (x - (mid - half)) / (2f * half)
                cy + waveDisplacement(x, mid, lambda, amplitude, 0f, headingEnvelope(t) * waveEnds(x, mid - reach, 2f * reach, fade))
            }
            drawWave(path, fill, stroke)
            // The word's clear contour: every letter, widened by the gap, is cut out of the wave.
            drawText(text, Color.Black, textAt, shadow = Shadow.None, drawStyle = Stroke(wave.gap.toPx() * 2f, join = StrokeJoin.Round),
                blendMode = BlendMode.Clear)
            drawText(text, Color.Black, textAt, shadow = Shadow.None, drawStyle = Fill, blendMode = BlendMode.Clear)
        }
        FittedText(text, Modifier.padding(horizontal = wave.gap + wave.stroke, vertical = 2.dp)
            .onPlaced { textRoot = it.positionInRoot() }
            .then(if (textTag != null) Modifier.testTag(textTag) else Modifier), color = fill,
            style = style.copy(shadow = Shadow(halo.copy(alpha = .55f), Offset.Zero, glow)), textAlign = TextAlign.Center,
            onTextLayout = { layout = it }, maxLines = 2)
    }
}
