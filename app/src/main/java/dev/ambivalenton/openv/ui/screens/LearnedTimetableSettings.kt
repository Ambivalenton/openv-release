// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.components.ToggleRow

/**
 * Build 131 · "Fahrpläne merken": the remembered timetable in Einstellungen → Fahrplandienst. It says what is kept
 * (only what was loaded anyway, only planned times, only on this device), how much is confirmed, and deletes it.
 */
@Composable internal fun LearnedTimetableSettings(enabled: Boolean, onEnabled: (Boolean) -> Unit, onClear: () -> Unit,
    counts: suspend () -> Pair<Int, Int>) {
    var known by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    LaunchedEffect(enabled, refresh) { if (refresh > 0 || !enabled) kotlinx.coroutines.delay(400); known = counts() }
    var confirm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).testTag("learned-timetable"), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.testTag("learned-timetable-switch")) {
            ToggleRow(tr("Fahrpläne merken"),
                tr("Merkt sich die Sollzeiten von Abfahrten und Verbindungen, die du geladen hast, und zeigt sie ohne Internet. Nur auf diesem Gerät."),
                enabled, onEnabled)
        }
        val (departures, connections) = known ?: (0 to 0)
        if (enabled) Text(
            if (departures + connections == 0) tr("Noch nichts gemerkt: Eine Abfahrt oder Verbindung erscheint, sobald du sie an zwei Tagen geladen hast.")
            else tr("Gemerkt: %1\$s Abfahrten und %2\$s Verbindungen", departures, connections),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({ confirm = true }, Modifier.testTag("learned-timetable-clear")) { Text(tr("Gemerkten Fahrplan löschen")) }
    }
    if (confirm) dev.ambivalenton.openv.ui.components.AppAlertDialog(onDismissRequest = { confirm = false },
        title = { Text(tr("Gemerkten Fahrplan löschen?")) },
        text = { Text(tr("Alle gemerkten Abfahrten und Verbindungen werden entfernt. Ohne Internet zeigt Öpen-V dann nur noch den VRR-Sollfahrplan.")) },
        confirmButton = { TextButton({ confirm = false; onClear(); refresh++ }, Modifier.testTag("learned-timetable-clear-confirm")) {
            Text(tr("Löschen"), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ confirm = false }) { Text(tr("Behalten")) } })
}
