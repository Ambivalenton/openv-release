// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.localization.tr

/** Build 136 · a page whose blocks are all hidden in the "App-Baukasten" says so and where to change it. */
@Composable fun EmptyPageHint(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 12.dp).testTag("empty-page-hint"),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AppIcon(R.drawable.ic_reorder, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.primary)
        Text(tr("Alle Bausteine dieser Seite sind ausgeblendet."), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(tr("Unter Einstellungen → App-Baukasten blendest du sie wieder ein."), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
