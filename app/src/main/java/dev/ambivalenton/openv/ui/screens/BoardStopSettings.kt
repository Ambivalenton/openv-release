// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border

import dev.ambivalenton.openv.ui.components.AppModalBottomSheet as ModalBottomSheet

import dev.ambivalenton.openv.localization.tr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.components.*
import androidx.compose.ui.platform.LocalConfiguration
import dev.ambivalenton.openv.ui.theme.appCorner

/**
 * Build 160 · the Haltestellen-Liste as one calm, grouped list. The first group answers "what does the board show?":
 * the automatic choice or one fixed stop, picked like a radio button by tapping a row. The second group lists the
 * stops; a switch keeps a stop on the board or hides it (hidden stops gather in their own group below) and the bin
 * removes it from the board only. No colour marks, no icon puzzles: one tap selects, the switch hides, the bin removes.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BoardStopsSheet(
    state: StoredState,
    vm: AppViewModel,
    onPermission: () -> Unit,
    onDismiss: () -> Unit,
    /** M08: the picked stop becomes the fixed stop of the board (works without location access). */
    chooseFixed: Boolean = false,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        BoardStopsList(state, vm, onPermission, onDismiss, chooseFixed, Modifier.weight(1f, fill = false))
    }
}

/** The sheet's content (on its own, so it can be shown and tested without the sheet window). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BoardStopsList(
    state: StoredState,
    vm: AppViewModel,
    onPermission: () -> Unit,
    onDismiss: () -> Unit,
    chooseFixed: Boolean,
    modifier: Modifier = Modifier,
) {
    val locale = LocalConfiguration.current.locales[0]
    var searchVersion by rememberSaveable { mutableIntStateOf(0) }
    val focusManager = LocalFocusManager.current
    val clock = rememberWallClock().toInstant().toEpochMilli()
    val gps = state.presence?.takeIf { it.isFresh(clock) }?.location
    val places = remember(state.favorites, state.boardStops, state.boardExcludedKeys,
        state.boardDisabledKeys, state.settings.board, gps, locale) { sortedBoardPlaces(state, gps) }
    val shown = places.filter { boardLocationKey(it) !in state.boardDisabledKeys }
    val hidden = places.filter { boardLocationKey(it) in state.boardDisabledKeys }
    val fixedKey = activeBoardSelection(state, includeRotation = false)?.let(::boardLocationKey)
    fun label(place: Location) = state.favorites.firstOrNull {
        boardLocationKey(it.location) == boardLocationKey(place)
    }?.label ?: place.name
    fun select(place: Location?) {
        vm.selectBoardStop(place)
        if (chooseFixed && place != null) onDismiss()
    }
    @Composable fun StopRow(place: Location, index: Int, count: Int, enabled: Boolean, modifier: Modifier) {
        val key = boardLocationKey(place)
        val title = label(place)
        val favorite = state.favorites.any { boardLocationKey(it.location) == key }
        val distance = gps?.let { distanceMeters(it, place) }
        val details = listOfNotNull(
            if (enabled && key == fixedKey) tr("Fest gewählt") else null,
            if (favorite) tr("Favorit") else null,
            if (title != place.name) place.name else null,
            distance?.let { if (it < 1000) tr("%1\$s m Luftlinie", it.toInt()) else String.format(locale, tr("%.1f km Luftlinie"), it / 1000) },
        )
        StopListRow(
            shape = groupShape(index == 0, index == count - 1),
            selected = enabled && key == fixedKey,
            onSelect = if (enabled) ({ select(place) }) else null,
            selectLabel = tr("%1\$s auf der Anzeigetafel anzeigen", title),
            title = title,
            detail = details.joinToString(" · ").ifEmpty { null },
            modifier = modifier.testTag("board-stop-$key"),
        ) {
            Switch(enabled, { vm.setBoardStopEnabled(place, it) },
                Modifier.semantics { contentDescription = "$title: ${tr("Auf der Tafel")}" }.testTag("board-stop-switch"))
            IconButton({ vm.removeBoardStop(place) }, Modifier.testTag("board-stop-remove")) {
                AppIcon(R.drawable.ic_delete, tr("%1\$s nur aus der Anzeigetafel entfernen", title), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    LazyColumn(
        modifier.fillMaxWidth().imePadding().selectableGroup().testTag("board-stops-sheet"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        item(key = "heading") {
            Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                FittedText(tr("Haltestellen-Liste"), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
                IconButton(onDismiss) { AppIcon(R.drawable.ic_close, tr("Haltestellen-Liste schließen")) }
            }
        }
        item(key = "search") {
            key(searchVersion) {
                PlaceSearchField(
                    if (chooseFixed) tr("Feste Haltestelle wählen") else tr("Haltestelle hinzufügen"), null,
                    "board:${TimetableProfile.identity(state.settings)}",
                    vm::findBoardStops,
                    { stop ->
                        if (stop != null) {
                            if (chooseFixed) { vm.selectBoardStop(stop); onDismiss() } else vm.addBoardStop(stop)
                            focusManager.clearFocus()
                            searchVersion++
                        }
                    },
                    Modifier.padding(bottom = 6.dp),
                    expressive = true,
                    fastSearch = remember(vm) {dev.ambivalenton.openv.ui.components.PlaceSearchGateway(
                        {query->vm.localLocationMatches(query).filter {it.kind==LocationKind.STOP}},vm::boardStopSuggestions,startsImmediately=true)},
                )
            }
        }
        item(key = "show-label") { SectionLabel(tr("Die Tafel zeigt")) }
        item(key = "auto-selection") {
            // M08: the automatic choice only picks from this list; its reach is said in the row itself.
            StopListRow(
                shape = groupShape(true, true),
                selected = fixedKey == null,
                onSelect = { select(null) },
                selectLabel = tr("Nächstgelegene aus meiner Liste"),
                title = tr("Automatisch"),
                detail = if (shown.isEmpty()) tr("Noch leer: Füge Haltestellen hinzu, damit die Automatik eine davon wählen kann.")
                    else tr("Wählt die nächste aktive Haltestelle aus dieser Liste, nicht aus der Umgebung."),
                modifier = Modifier.animateItem().testTag("board-auto-selection"),
            ) {
                AppIcon(R.drawable.ic_nearest_stop, null, Modifier.padding(end = 14.dp).size(22.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item(key = "list-label") {
            FlowRow(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically) {
                SectionLabel(if (places.isEmpty()) tr("Deine Haltestellen") else "${tr("Deine Haltestellen")} · ${shown.size}", top = 0.dp)
                // The same switch as "Abfahrt/Ankunft": one capsule, tapped or swiped.
                if (shown.size > 1) ModeSwitch(BoardStopSort.entries.map { it.title }, state.settings.board.listSort.ordinal,
                    { index -> vm.settings { it.copy(board = it.board.copy(listSort = BoardStopSort.entries[index])) } },
                    tags = BoardStopSort.entries.map { "board-sort-${it.name.lowercase()}" }, pillTag = "board-sort", minHeight = 40.dp)
            }
        }
        if (state.settings.board.listSort == BoardStopSort.DISTANCE && gps == null && shown.size > 1) item(key = "gps-hint") {
            Column(Modifier.padding(horizontal = 4.dp)) {
                Text(tr("Für die Entfernung fehlt ein frischer GPS-Standort. Bis dahin ist die Liste alphabetisch sortiert."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onPermission) { Text(tr("Standort freigeben / aktualisieren")) }
            }
        }
        if (places.isEmpty()) item(key = "empty") {
            Text(tr("Füge eine Haltestelle hinzu oder speichere einen Favoriten."),
                Modifier.fillMaxWidth().clip(groupShape(true, true)).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 18.dp, vertical = 20.dp),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        itemsIndexed(shown, key = { _, place -> boardLocationKey(place) }) { index, place ->
            StopRow(place, index, shown.size, enabled = true, Modifier.animateItem())
        }
        if (hidden.isNotEmpty()) item(key = "hidden-label") { SectionLabel("${tr("Ausgeblendet")} · ${hidden.size}") }
        itemsIndexed(hidden, key = { _, place -> boardLocationKey(place) }) { index, place ->
            StopRow(place, index, hidden.size, enabled = false, Modifier.animateItem())
        }
    }
}

@Composable private fun SectionLabel(text: String, top: androidx.compose.ui.unit.Dp = 14.dp) {
    Text(text, Modifier.padding(start = 6.dp, top = top, bottom = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
}

/** One list group: the outer corners follow the theme, rows inside meet with small corners and a 2-dp gap. */
@Composable private fun groupShape(first: Boolean, last: Boolean): Shape {
    val outer = appCorner(22.dp)
    val inner = appCorner(5.dp)
    return outer.copy(
        topStart = if (first) outer.topStart else inner.topStart, topEnd = if (first) outer.topEnd else inner.topEnd,
        bottomEnd = if (last) outer.bottomEnd else inner.bottomEnd, bottomStart = if (last) outer.bottomStart else inner.bottomStart,
    )
}

/** A row of the list: a radio mark for "the board shows this", the name and quiet details, and its own controls. */
@Composable private fun StopListRow(
    shape: Shape, selected: Boolean, onSelect: (() -> Unit)?, selectLabel: String, title: String, detail: String?,
    modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    // A light wash of the accent, so the text keeps the surface's own contrast in every theme.
    val fill by animateColorAsState(if (selected) scheme.primary.copy(alpha = .14f).compositeOver(scheme.surfaceContainerHigh)
        else scheme.surfaceContainerHigh, label = "stop-row")
    val edge by animateColorAsState(if (selected) scheme.primary.copy(alpha = .55f) else Color.Transparent, label = "stop-row-edge")
    val ink = scheme.onSurface
    Row(modifier.fillMaxWidth().heightIn(min = 64.dp).clip(shape).background(fill).border(1.5.dp, edge, shape),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).heightIn(min = 64.dp)
            .then(if (onSelect != null) Modifier.selectable(selected, role = Role.RadioButton, onClick = onSelect)
                .semantics { contentDescription = selectLabel } else Modifier)
            .padding(start = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            RadioButton(selected, null, Modifier.padding(horizontal = 6.dp), enabled = onSelect != null)
            Column(Modifier.weight(1f).padding(start = 4.dp, end = 8.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (onSelect == null) ink.copy(alpha = .62f) else ink)
                if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}
