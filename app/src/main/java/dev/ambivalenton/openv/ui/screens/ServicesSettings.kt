// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.Engine
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.components.AppAlertDialog
import dev.ambivalenton.openv.ui.components.ProviderNotice
import dev.ambivalenton.openv.ui.components.TransitSourceAttribution

/** Build 169 · what one delete action in "Daten & Sicherung" removes; each says its scope before anything goes. */
enum class LocalDataScope { HISTORY, CACHE }

/**
 * Build 169 · "Daten & Sicherung" (until 1.2.4.7 "Dienste & Daten"): where the timetable comes from and how far it reaches (one fixed service per build,
 * so no choice is offered), the own servers, and the local data – search history, cached journeys, the remembered
 * timetable and own punctuality reports – each deleted on its own and only after saying what goes and what stays.
 */
@Composable internal fun ServicesSettings(
    engine: Engine,
    historyCount: Int,
    cachedCount: Int,
    learnTimetable: Boolean,
    onLearnTimetable: (Boolean) -> Unit,
    onClearLearned: () -> Unit,
    learnedCounts: suspend () -> Pair<Int, Int>,
    punctualityReports: Int,
    onClearPunctuality: () -> Unit,
    onServices: () -> Unit,
    onClear: (LocalDataScope) -> Unit,
) {
    var confirm by remember { mutableStateOf<LocalDataScope?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsFrame(tr("Fahrplandaten & Reichweite"), "services-coverage") {
            ProviderNotice(engine)
            TransitSourceAttribution()
            TextButton(onServices, Modifier.testTag("services-own")) { Text(tr("Server, Ortssuche & Karten")) }
        }
        SettingsFrame(tr("Lokale Daten"), "services-local-data",
            subtitle = tr("Alles hier liegt nur auf diesem Gerät. Favoriten, vorgemerkte Fahrten und Sicherungen bleiben beim Löschen erhalten.")) {
            TextButton({ confirm = LocalDataScope.HISTORY }, Modifier.testTag("clear-history"), enabled = historyCount > 0) {
                Text(if (historyCount > 0) tr("Suchverlauf löschen (%1\$s)", historyCount) else tr("Kein Suchverlauf gespeichert"))
            }
            TextButton({ confirm = LocalDataScope.CACHE }, Modifier.testTag("clear-cache"), enabled = cachedCount > 0) {
                Text(if (cachedCount > 0) tr("Zwischengespeicherte Fahrten löschen (%1\$s)", cachedCount)
                    else tr("Keine zwischengespeicherten Fahrten"))
            }
            // Build 131: the remembered timetable – on/off, what it holds, delete.
            LearnedTimetableSettings(learnTimetable, onLearnTimetable, onClearLearned, learnedCounts)
            // Build 117: own punctuality reports (reliability estimate), local only.
            if (punctualityReports > 0) TextButton(onClearPunctuality, Modifier.testTag("clear-punctuality")) {
                Text(tr("Eigene Pünktlichkeitsangaben löschen (%1\$s)", punctualityReports))
            }
        }
    }
    confirm?.let { scope ->
        AppAlertDialog(onDismissRequest = { confirm = null }, modifier = Modifier.testTag("clear-local-data-dialog"),
            title = { Text(when (scope) {
                LocalDataScope.HISTORY -> tr("Suchverlauf löschen?")
                LocalDataScope.CACHE -> tr("Zwischengespeicherte Fahrten löschen?")
            }) },
            text = { Text(when (scope) {
                LocalDataScope.HISTORY -> tr("Entfernt die Strecken unter „Häufig gesucht“ und die bereits gesuchten Orte in den Vorschlägen. Zwischengespeicherte Fahrten und der gemerkte Fahrplan bleiben erhalten.")
                LocalDataScope.CACHE -> tr("Entfernt die Fahrten unter „Zuletzt gesucht“ und die gespeicherten Verbindungen und Abfahrten, die Übersicht und Anzeigetafel ohne Internet zeigen. Suchverlauf, gemerkter Fahrplan und Wetter bleiben erhalten.")
            }) },
            confirmButton = { TextButton({ confirm = null; onClear(scope) }, Modifier.testTag("clear-local-data-confirm")) {
                Text(tr("Löschen"), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton({ confirm = null }) { Text(tr("Behalten")) } })
    }
}
