// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.ui.theme.appCorner

/**
 * Build 168 · a heading that stands on the page itself ("Favoriten", "Häufig gesucht", "Anzeigetafel" …) lies on a
 * small plate in the look of the cards below it, so it stays readable on any background, picture or pattern. The plate
 * hugs the text; [modifier] places the whole (e.g. `weight(1f)` beside a button).
 */
@Composable
fun SectionHeading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleLarge) {
    Box(modifier, contentAlignment = Alignment.CenterStart) {
        AppCard(
            Modifier.testTag("section-heading").semantics { heading() },
            shape = appCorner(18.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        ) {
            FittedText(text, Modifier.padding(horizontal = 16.dp, vertical = 7.dp), style = style, maxLines = 2)
        }
    }
}
