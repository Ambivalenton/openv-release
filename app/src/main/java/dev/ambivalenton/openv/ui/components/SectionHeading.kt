// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalWallpaperStage
import dev.ambivalenton.openv.ui.theme.headingInk
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * Build 173 · headings that grow out of the page instead of being put on it. Neither a plate (until 170) nor a hard
 * outline (171/172): a small organic mark in the shape of a soft four-leaved bloom (one of the rounded "cookie" forms of
 * Material 3 Expressive), the title in the design colour that stands out most against the background behind it
 * ([headingInk]), a soft halo in the opposite colour that keeps every letter clear over pictures without drawing a
 * line around it, and a hairline that runs out to the right and fades, so the heading leads into its section. When it
 * appears the bloom unfolds with a little spring and the hairline flows out; with reduced motion it simply stands there.
 */

/** A heading that stands on the page itself ("Favoriten", "Häufig gesucht", "Anzeigetafel" …). */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleLarge) {
    OrganicHeading(text, modifier.testTag("section-heading"), style.copy(fontWeight = FontWeight.SemiBold), mark = 13.dp, trail = true,
        textTag = "section-heading-text")
}

/** Build 173 · the heading of a group of settings ("Deine Daten & Hilfe" …), in the same language, smaller. */
@Composable
fun GroupHeading(text: String, modifier: Modifier = Modifier) {
    OrganicHeading(text, modifier, MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), mark = 9.dp, trail = true,
        textTag = null)
}

@Composable
private fun OrganicHeading(text: String, modifier: Modifier, style: TextStyle, mark: Dp, trail: Boolean, textTag: String?) {
    val scheme = MaterialTheme.colorScheme
    val ink = headingInk(scheme, LocalWallpaperStage.current?.average(scheme.background))
    val quiet = LocalAppSettings.current.reduceMotion
    val blend = if (quiet) snap() else tween<Color>(420)
    val fill by animateColorAsState(ink.fill, blend, label = "heading-fill")
    val halo by animateColorAsState(ink.outline, blend, label = "heading-halo")
    val glow = with(LocalDensity.current) { 9.dp.toPx() }
    val grown = remember { Animatable(if (quiet) 1f else 0f) }
    LaunchedEffect(quiet) { if (quiet) grown.snapTo(1f) else grown.animateTo(1f, spring(dampingRatio = .5f, stiffness = 260f)) }
    Row(modifier.semantics { heading() }, verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Bloom(fill, mark, { grown.value })
        FittedText(text, Modifier.padding(vertical = 2.dp).then(if (textTag != null) Modifier.testTag(textTag) else Modifier), color = fill,
            style = style.copy(shadow = Shadow(halo.copy(alpha = .55f), Offset.Zero, glow)), maxLines = 2)
        if (trail) Trail(fill, { grown.value })
    }
}

/** The small bloom: four soft leaves, turned a little; it unfolds from its middle as [grown] rises. */
@Composable
private fun Bloom(colour: Color, size: Dp, grown: () -> Float) {
    val path = remember { Path() }
    Canvas(Modifier.size(size)) {
        val g = grown().coerceAtLeast(0f)
        if (g <= 0f) return@Canvas
        val r = this.size.minDimension / 2f * g
        val c = center
        path.reset()
        val steps = 72
        for (i in 0..steps) {
            val a = 2f * PI.toFloat() * i / steps
            // A rounded four-leaved form: radius swells gently on four sides.
            val rr = r * (.82f + .18f * cos(4f * a))
            val x = c.x + rr * cos(a); val y = c.y + rr * sin(a)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        rotate(45f - 35f * (1f - g.coerceAtMost(1f)), c) { drawPath(path, colour) }
    }
}

/** The hairline after the title: it runs out to the right and fades, as far as there is room (at most 160 dp). */
@Composable
private fun RowScope.Trail(colour: Color, grown: () -> Float) {
    Spacer(Modifier.weight(1f, fill = true).widthIn(max = 160.dp).height(2.dp).drawBehind {
        val g = grown().coerceIn(0f, 1f)
        if (g <= 0f) return@drawBehind
        val w = size.width * g
        drawRoundRect(Brush.horizontalGradient(0f to colour.copy(alpha = .5f), 1f to colour.copy(alpha = 0f), startX = 0f, endX = w.coerceAtLeast(1f)),
            Offset.Zero, Size(w, size.height), CornerRadius(size.height / 2f))
    })
}
