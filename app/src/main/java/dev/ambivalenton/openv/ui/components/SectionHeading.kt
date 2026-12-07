// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.LocalWallpaperStage
import dev.ambivalenton.openv.ui.theme.headingInk

/**
 * Build 168/171 · a heading that stands on the page itself ("Favoriten", "Häufig gesucht", "Anzeigetafel" …). Since
 * 171 it stands free again, without a plate: its colour is the design colour that stands out most against the average
 * of the background behind it ([headingInk]), and a rounded outline in the opposite design colour keeps every letter
 * clear over pictures and patterns. A new background blends the colours over (at once with reduced motion).
 * [modifier] places the whole (e.g. `weight(1f)` beside a button).
 */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleLarge) {
    val scheme = MaterialTheme.colorScheme
    val ink = headingInk(scheme, LocalWallpaperStage.current?.average(scheme.background))
    val blend = if (LocalAppSettings.current.reduceMotion) snap() else tween<androidx.compose.ui.graphics.Color>(420)
    val fill by animateColorAsState(ink.fill, blend, label = "heading-fill")
    val outline by animateColorAsState(ink.outline, blend, label = "heading-outline")
    val stroke = with(LocalDensity.current) { Stroke(width = 3.2.dp.toPx(), join = StrokeJoin.Round) }
    // The outline is drawn under the letters (half of it lies outside them); a little padding keeps it unclipped.
    Box(modifier.testTag("section-heading").semantics { heading() }, contentAlignment = Alignment.CenterStart) {
        FittedText(text, Modifier.padding(horizontal = 4.dp, vertical = 2.dp).clearAndSetSemantics {}, color = outline.copy(alpha = .9f),
            style = style.copy(drawStyle = stroke), maxLines = 2)
        FittedText(text, Modifier.padding(horizontal = 4.dp, vertical = 2.dp).testTag("section-heading-text"), color = fill,
            style = style, maxLines = 2)
    }
}
