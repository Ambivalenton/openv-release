// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.network

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.NetworkCountdown
import dev.ambivalenton.openv.ui.NetworkCountdownChip
import dev.ambivalenton.openv.ui.components.AppIcon
import dev.ambivalenton.openv.ui.components.DesignPickerWindow
import dev.ambivalenton.openv.ui.components.FittedText
import dev.ambivalenton.openv.ui.components.ToggleRow
import java.time.ZonedDateTime

/*
 * Design & Darstellung → Netzplan-Design (build 70), built like the bar chart and board designs: a
 * card with a preview of the current design opens a window with the plan's options (build 162: vehicles' speed,
 * departure capsules, symbol size) and the list of designs, each with its own preview of the same small sample plan.
 */

private fun sampleFavorite(id: String, label: String, icon: FavoriteIcon, shape: IconStyle, accent: Long) =
    Favorite(id = id, label = label, location = Location(label, latitude = 51.5, longitude = 7.2, kind = LocationKind.COORDINATE),
        icon = icon, accentSeed = accent, shape = shape)

/** A fixed sample plan of five favourites on a 6 × 3 grid: the same for every design and every person. */
internal val networkPreviewStore: StoredState by lazy {
    val favorites = listOf(
        sampleFavorite("preview-home", tr("Zuhause"), FavoriteIcon.HOME, IconStyle.HEXAGON, 0xFF00897B),
        sampleFavorite("preview-work", tr("Arbeit"), FavoriteIcon.WORK, IconStyle.SQUIRCLE, 0xFF3949AB),
        sampleFavorite("preview-school", tr("Schule / Uni"), FavoriteIcon.SCHOOL, IconStyle.CIRCLE, 0xFFEF6C00),
        sampleFavorite("preview-fitness", tr("Fitness"), FavoriteIcon.FITNESS_CENTER, IconStyle.ROUNDED, 0xFFC62828),
        sampleFavorite("preview-cafe", tr("Café"), FavoriteIcon.COFFEE, IconStyle.PILL, 0xFF8E24AA),
    )
    // A small ring without crossings: every line, bend and vehicle stays visible even in a narrow card.
    val points = listOf(GridPoint(0, 1), GridPoint(5, 0), GridPoint(2, 0), GridPoint(2, 2), GridPoint(5, 2))
    StoredState(
        favorites = favorites,
        network = TransitNetwork(
            nodes = favorites.zip(points).map { (f, p) -> NetworkNode(f.id, p) },
            edges = listOf(
                NetworkEdge("preview-line-1", "preview-home", "preview-school"),
                NetworkEdge("preview-line-2", "preview-school", "preview-work"),
                NetworkEdge("preview-line-3", "preview-home", "preview-fitness"),
                NetworkEdge("preview-line-4", "preview-fitness", "preview-cafe"),
                NetworkEdge("preview-line-5", "preview-work", "preview-cafe", DirectionMode.A_TO_B),
            ),
            columns = 6, rows = 3,
        ),
    )
}

/**
 * Build 162 · two departures from "Zuhause" for the previews: the capsules show what "Abfahrtszeiten im Netzplan" does
 * (one with a forecast and a delay, one from the timetable only).
 */
internal fun networkPreviewCountdown(now: ZonedDateTime): NetworkCountdown {
    val start = now.toInstant().toEpochMilli()
    fun trip(id: String, line: String, type: LineType, minutes: Int, late: Int?, realtime: Boolean): Trip {
        val from = Location(tr("Zuhause"), "preview-home"); val to = Location(tr("Schule / Uni"), "preview-school")
        val planned = start + minutes * 60_000L
        val shown = planned + (late ?: 0) * 60_000L
        return Trip(id, listOf(TripSegment("$id-1", from, to, shown, shown + 12 * 60_000L, type, line, plannedStartTime = planned,
            plannedEndTime = planned + 12 * 60_000L, delay = DelayInfo(departureSeconds = late?.let { it * 60 }), realtimeDeparture = realtime)), "preview", start)
    }
    return NetworkCountdown("preview-home", chips = listOf(
        NetworkCountdownChip("preview-line-1", tr("Schule / Uni"), trip("preview-trip-1", "U35", LineType.SUBWAY, 4, 2, true)),
        NetworkCountdownChip("preview-line-3", tr("Fitness"), trip("preview-trip-3", "368", LineType.BUS, 11, null, false)),
    ))
}

/**
 * The sample plan in [design]; vehicles move only when [animate] (and the motion settings allow it). Symbol size,
 * capsules and the vehicles' speed come from the settings in use, so a draft shown around the preview appears at once.
 */
@Composable fun NetworkPlanDesignPreview(design: NetworkPlanDesign, vehicles: Boolean, animate: Boolean, modifier: Modifier = Modifier) {
    val now = remember { ZonedDateTime.now() }
    val settings = dev.ambivalenton.openv.ui.theme.LocalAppSettings.current
    val countdown = remember(now, settings.networkTimeChips) { if (settings.networkTimeChips) networkPreviewCountdown(now) else NetworkCountdown() }
    // The sheet reaches 6 dp beyond the plan; the padding keeps it inside the card.
    Box(modifier.fillMaxWidth().padding(6.dp).testTag("network-design-preview-${design.name}"), contentAlignment = Alignment.Center) {
        NetworkPlan(networkPreviewStore, now, editing = false, anchorId = null, countdown = countdown, trayPick = null,
            actions = NetworkPlanActions(), preview = NetworkPlanPreview(design, vehicles, animate))
    }
}

/** First entry of Design & Darstellung for the plan: the whole card opens the design window. */
@Composable fun NetworkPlanDesignSelector(settings: AppSettings, onClick: () -> Unit) {
    Surface(onClick = onClick, modifier = Modifier.fillMaxWidth().testTag("network-design-selector"), shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = .35f))) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AppIcon(R.drawable.ic_subway, null, Modifier.size(24.dp))
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    FittedText(tr("Netzplan-Design"), style = MaterialTheme.typography.titleMedium)
                    Text(settings.networkPlanDesign.title, style = MaterialTheme.typography.bodySmall)
                }
                AppIcon(R.drawable.ic_chevron_right, tr("Design-Auswahl öffnen"))
            }
            NetworkPlanDesignPreview(settings.networkPlanDesign, settings.networkVehicles, animate = false)
        }
    }
}

@Composable fun NetworkPlanDesignSettings(settings: AppSettings, options: Boolean = false, update: ((AppSettings) -> AppSettings) -> Unit) {
    var picker by rememberSaveable { mutableStateOf(false) }
    // Build 162: the options frame stands on the plan's own page and atop its design window, not on the design overview.
    if (options) NetworkPlanOptionsFrame(settings, update)
    NetworkPlanDesignSelector(settings) { picker = true }
    if (picker) NetworkPlanDesignPicker(settings, update) { picker = false }
}

/** Words for the vehicles' speed (build 162); the slider itself moves freely. */
internal fun vehicleSpeedName(speed: Float?): String = when {
    speed == null -> tr("Aus")
    speed < .3f -> tr("Gemächlich")
    speed < .7f -> tr("Ruhig")
    speed < 1.15f -> tr("Normal")
    speed < 1.4f -> tr("Zügig")
    else -> tr("Schnell")
}

/**
 * Build 162 · the plan's options in one frame above the designs: the vehicles' speed (a separate dot switches them off,
 * the track moves freely), the departure capsules, and the size of the favourites' symbols (moved here from the
 * favourite settings). [onDraft] shows a change in the previews while a slider is still held.
 */
@Composable fun NetworkPlanOptionsFrame(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit,
                                        onDraft: ((AppSettings) -> Unit)? = null) {
    val sizes = listOf(tr("Klein"), tr("Kompakt"), tr("Normal"), tr("Groß"), tr("Sehr groß"))
    val sizeIndex = favoriteIconScales.indexOfFirst { kotlin.math.abs(it - settings.shownFavoriteIconScale) < .01f }.takeIf { it >= 0 } ?: 2
    dev.ambivalenton.openv.ui.components.SettingsCard(Modifier.testTag("network-options")) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                dev.ambivalenton.openv.ui.components.OffDotSlider(
                    title = tr("Fahrzeuge im Netzplan"),
                    value = if (settings.networkVehicles) settings.shownVehicleSpeed else null,
                    range = NETWORK_VEHICLE_SPEEDS,
                    onChange = { speed -> update { it.copy(networkVehicles = speed != null, networkVehicleSpeed = speed ?: it.networkVehicleSpeed) } },
                    tag = "network-vehicle-speed",
                    valueLabel = ::vehicleSpeedName,
                    offLabel = tr("Aus"), startLabel = tr("Langsam"), endLabel = tr("Schnell"),
                    onDraft = onDraft?.let { draft -> { speed -> draft(settings.copy(networkVehicles = speed != null,
                        networkVehicleSpeed = speed ?: settings.networkVehicleSpeed)) } },
                )
                Text(tr("Kleine Züge und Busse fahren über die Linien. Sie sind Schmuck, keine echten Fahrzeugpositionen."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
            Box(Modifier.testTag("network-time-chips")) {
                ToggleRow(tr("Abfahrtszeiten im Netzplan"),
                    tr("Kapseln mit den nächsten Abfahrten an den Linien des Favoriten in deiner Nähe."),
                    settings.networkTimeChips) { on -> update { it.copy(networkTimeChips = on) } }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .6f))
            // Build 170: a search hit for the symbol size scrolls straight to this slider.
            dev.ambivalenton.openv.ui.screens.SettingsAnchor("favorite-icon-size") {
            dev.ambivalenton.openv.ui.components.OffDotSlider(
                title = tr("Größe der Favoriten-Symbole"),
                value = sizeIndex.toFloat(),
                range = 0f..favoriteIconScales.lastIndex.toFloat(),
                onChange = { index -> index?.let { i -> update { it.copy(favoriteIconScale = favoriteIconScales[i.toInt().coerceIn(favoriteIconScales.indices)]) } } },
                tag = "favorite-icon-size",
                valueLabel = { index -> sizes[(index ?: 2f).toInt().coerceIn(sizes.indices)] },
                stops = favoriteIconScales.indices.map { it.toFloat() },
                startLabel = sizes.first(), endLabel = sizes.last(),
                onDraft = onDraft?.let { draft -> { index -> index?.let { i ->
                    draft(settings.copy(favoriteIconScale = favoriteIconScales[i.toInt().coerceIn(favoriteIconScales.indices)])) } } },
            )
            }
        }
    }
}

/** The design window: the plan's options on top, below them the list of designs with previews. */
@Composable fun NetworkPlanDesignPicker(settings: AppSettings, update: ((AppSettings) -> AppSettings) -> Unit, onDismiss: () -> Unit) {
    // What a held slider would change: the previews below show it before it is kept.
    var draft by remember(settings) { mutableStateOf(settings) }
    val base = dev.ambivalenton.openv.ui.theme.LocalAppSettings.current
    val shown = base.copy(networkVehicles = draft.networkVehicles, networkVehicleSpeed = draft.networkVehicleSpeed,
        networkTimeChips = draft.networkTimeChips, favoriteIconScale = draft.favoriteIconScale)
    DesignPickerWindow(tr("Netzplan-Design wählen"), "network-design-picker", onDismiss, false, null) {
        item(key = "network-options") { NetworkPlanOptionsFrame(settings, update) { draft = it } }
        item(key = "network-design-heading") {
            FittedText(tr("Netzplan-Design"), Modifier.padding(top = 6.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        }
        // Build 166: the designs in their groups (own, world cities, unusual maps, Germany), each with a heading.
        NetworkPlanDesign.entries.groupBy { it.group }.forEach { (group, designs) ->
            group.title?.let { title ->
                item(key = "network-design-group-${group.name}") {
                    FittedText(title, Modifier.padding(top = 10.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            items(designs, key = { it.name }) { design ->
                val selected = settings.networkPlanDesign == design
                Surface(Modifier.fillMaxWidth().testTag("network-design-${design.name}")
                    .selectable(selected, role = Role.RadioButton, onClick = { update { it.copy(networkPlanDesign = design) } }),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FittedText(design.title, style = MaterialTheme.typography.titleMedium)
                        // Only the chosen design moves its vehicles: the slider above shows its effect there.
                        CompositionLocalProvider(dev.ambivalenton.openv.ui.theme.LocalAppSettings provides shown) {
                            NetworkPlanDesignPreview(design, shown.networkVehicles, animate = selected)
                        }
                        Text(design.description, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
