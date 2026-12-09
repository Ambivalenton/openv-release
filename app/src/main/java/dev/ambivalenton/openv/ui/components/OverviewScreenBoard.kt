// SPDX-License-Identifier: GPL-3.0-or-later

package dev.ambivalenton.openv.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.OverviewEntry
import dev.ambivalenton.openv.ui.theme.AppTypefaces

/**
 * Build 161 · the overview's connections as rows of a display (line, favourite, departure, delay, platform). Only
 * connections that were found get a row: a display shows no time it does not know (pure, unit-tested).
 */
internal fun overviewScreenRows(entries: List<OverviewEntry>, settings: OverviewSettings? = null): List<Departure> = entries.mapNotNull { entry ->
    val trip = entry.trip ?: return@mapNotNull null
    val first = trip.segments.firstOrNull() ?: return@mapNotNull null
    val ride = trip.segments.firstOrNull { !it.isWalk }
    // Build 162: the platform stands on the display only when it is one of the chosen details.
    val platform = (ride ?: first).departurePlatform.takeIf { settings?.showPlatforms != false }
    Departure("overview-${entry.favorite.id}", first.origin, ride?.lineName ?: tr("Fußweg"), ride?.lineType ?: LineType.WALK,
        entry.favorite.label, first.plannedStartTime, trip.startTime,
        if (trip.cancelled) DelayInfo(cancelled = true) else (ride ?: first).delay, platform)
}

/** Build 162 · the detail lines of one row and what TalkBack says about them. */
internal class OverviewScreenNotes(val lines: List<BoardNoteLine>, val spoken: String)

private fun OverviewSettings.showsWay() = showOriginStop || showTransport || showLineNames || showWalks || showWaitTimes
private fun OverviewSettings.showsFacts() = showTransfers || showDuration || showArrivalTime || showWeather

/**
 * Build 162 · how many detail lines each row of the screen view has: none when only departure, destination (and
 * platform) are chosen, which the row itself shows; one for the way or the key figures; two when both are chosen and
 * would not fit beside each other. It follows the settings only, so the display keeps its height while data arrives.
 */
internal fun overviewNoteLines(settings: OverviewSettings): Int {
    val way = settings.showsWay(); val facts = settings.showsFacts()
    if (!way && !facts) return 0
    if (!(way && facts)) return 1
    // About thirty characters fit beside each other on a phone; a typical way has two rides.
    val wayChars = (if (settings.showOriginStop) 14 else 0) + 2 * ((if (settings.showTransport) 2 else 0) + (if (settings.showLineNames) 5 else 0) + 2) +
        (if (settings.showWalks) 6 else 0) + (if (settings.showWaitTimes) 7 else 0)
    val factChars = (if (settings.showTransfers) 4 else 0) + (if (settings.showDuration) 8 else 0) +
        (if (settings.showArrivalTime) 8 else 0) + (if (settings.showWeather) 6 else 0)
    return if (wayChars + factChars <= 30) 1 else 2
}

private fun shortMinutes(duration: Long): String {
    val minutes = ((duration.coerceAtLeast(0) + 59_999) / 60_000).toInt()
    return if (minutes >= 60) tr("%1\$s h %2\$s min", minutes / 60, minutes % 60) else tr("%1\$s min", minutes)
}

private fun spokenMinutes(duration: Long): String {
    val minutes = ((duration.coerceAtLeast(0) + 59_999) / 60_000).toInt()
    return if (minutes == 1) tr("1 Minute") else tr("%1\$s Minuten", minutes)
}

/** The weather's pictogram on a display. */
internal fun weatherPictogram(weather: ArrivalWeather): BoardPictogram = when (weather.mood()) {
    ArrivalWeatherMood.THUNDER -> BoardPictogram.THUNDER
    ArrivalWeatherMood.SNOW, ArrivalWeatherMood.FREEZING_RAIN -> BoardPictogram.SNOW
    ArrivalWeatherMood.HEAVY_RAIN, ArrivalWeatherMood.RAIN, ArrivalWeatherMood.POSSIBLE_RAIN -> BoardPictogram.RAIN
    ArrivalWeatherMood.FOG -> BoardPictogram.FOG
    ArrivalWeatherMood.SUN, ArrivalWeatherMood.HOT -> BoardPictogram.SUN
    else -> if (weather.weatherCode in 0..2 && weather.isDay) BoardPictogram.SUN else BoardPictogram.CLOUD
}

/**
 * Build 162 · everything the text view would say about a connection, as a display shows it (pure, unit-tested): the way
 * (start stop, walks, each ride with its pictogram and line label, waits, joined by arrows) and the key figures
 * (transfers, duration, arrival, weather at the destination). Departure, destination, delay and platform are in the
 * row itself.
 */
internal fun overviewScreenNotes(entry: OverviewEntry, settings: OverviewSettings): OverviewScreenNotes {
    val lines = overviewNoteLines(settings)
    val trip = entry.trip
    if (lines == 0 || trip == null) return OverviewScreenNotes(List(lines) { BoardNoteLine(emptyList()) }, "")
    val spoken = ArrayList<String>()
    val way = ArrayList<BoardNote>()
    val first = trip.segments.firstOrNull { !it.isWalk } ?: trip.segments.firstOrNull()
    if (settings.showOriginStop && first != null) {
        way += BoardNote.Picto(BoardPictogram.STOP); way += BoardNote.Words(first.origin.name)
        spoken += tr("ab %1\$s", first.origin.name)
    }
    val parts = ArrayList<List<BoardNote>>()
    var lastRide: TripSegment? = null
    var walking = 0L
    trip.segments.forEach { segment ->
        val minutes = (segment.endTime - segment.startTime).coerceAtLeast(0)
        if (segment.isWalk) {
            walking += minutes
            if (settings.showWalks && minutes >= 60_000) {
                parts += listOf(BoardNote.Picto(BoardPictogram.WALK), BoardNote.Words(shortMinutes(minutes)))
                spoken += tr("%1\$s zu Fuß", spokenMinutes(minutes))
            }
            return@forEach
        }
        lastRide?.let { before ->
            val wait = (segment.startTime - before.endTime - walking).coerceAtLeast(0)
            if (settings.showWaitTimes && wait >= 60_000) {
                parts += listOf(BoardNote.Picto(BoardPictogram.WAIT), BoardNote.Words(shortMinutes(wait)))
                spoken += tr("%1\$s warten", spokenMinutes(wait))
            }
        }
        val ride = ArrayList<BoardNote>()
        if (settings.showTransport) ride += BoardNote.Picto(BoardPictogram.of(segment.lineType))
        if (settings.showLineNames) ride += BoardNote.Line(segment.lineName, segment.lineType)
        if (ride.isNotEmpty()) {
            parts += ride
            spoken += listOfNotNull(segment.lineType.label.takeIf { settings.showTransport },
                segment.lineName.takeIf { settings.showLineNames }).joinToString(" ")
        }
        lastRide = segment; walking = 0L
    }
    parts.forEachIndexed { index, part ->
        if (index > 0 || way.isNotEmpty()) way += BoardNote.Arrow
        way += part
    }
    val facts = ArrayList<BoardNote>()
    if (settings.showTransfers) {
        facts += BoardNote.Picto(BoardPictogram.TRANSFER)
        facts += BoardNote.Words(if (trip.transfers == 0) tr("direkt") else tr("%1\$s×", trip.transfers))
        spoken += if (trip.transfers == 0) tr("ohne Umstieg") else "${trip.transfers} ${if (trip.transfers == 1) tr("Umstieg") else tr("Umstiege")}"
    }
    if (settings.showDuration) {
        facts += BoardNote.Picto(BoardPictogram.DURATION); facts += BoardNote.Words(shortMinutes(trip.totalDuration))
        spoken += tr("Dauer %1\$s", spokenMinutes(trip.totalDuration))
    }
    if (settings.showArrivalTime) {
        facts += BoardNote.Picto(BoardPictogram.ARRIVAL); facts += BoardNote.Words(clockTime(trip.endTime))
        spoken += tr("Ankunft %1\$s", clockTime(trip.endTime))
    }
    if (settings.showWeather) entry.weather?.takeIf { it.covers(trip.endTime) }?.let { weather ->
        val degrees = kotlin.math.round(weather.temperatureC).toInt()
        facts += BoardNote.Picto(weatherPictogram(weather)); facts += BoardNote.Words("$degrees°")
        spoken += tr("%1\$s Grad am Ziel", degrees)
    }
    val noteLines = when {
        lines == 2 -> listOf(BoardNoteLine(way), BoardNoteLine(facts))
        settings.showsWay() -> listOf(BoardNoteLine(way, facts))
        else -> listOf(BoardNoteLine(facts))
    }
    return OverviewScreenNotes(noteLines, spoken.filter { it.isNotBlank() }.joinToString(", "))
}

/**
 * Build 164 · the overview has nothing to show yet and is looking for it. A check in the background while connections
 * are on screen is not "searching": it changes the screen only when its answer differs (pure, unit-tested).
 */
internal fun overviewSearching(ui: dev.ambivalenton.openv.ui.OverviewUiState): Boolean = ui.loading && ui.entries.none { it.trip != null }

/**
 * Build 164 · the display's heading: the start without the parts the person knows anyway (the place named again after a
 * comma, the address after the stop), so it fits the line and needs no running text (pure, unit-tested).
 */
internal fun overviewScreenTitle(start: dev.ambivalenton.openv.data.model.Location): String {
    val name = start.name.trim()
    val city = start.city?.trim()?.takeIf { it.isNotBlank() }
    val parts = name.split(", ").map { it.trim() }.filter { it.isNotBlank() }
    val kept = parts.filterNot { city != null && it.equals(city, ignoreCase = true) }.ifEmpty { parts }
    return kept.firstOrNull() ?: name
}

/** Build 161 · the entries that have a row on the display, in the order of [overviewScreenRows]. */
internal fun overviewScreenEntries(entries: List<OverviewEntry>): List<OverviewEntry> =
    entries.filter { it.trip?.segments?.isNotEmpty() == true }

/**
 * Build 161 · "Bildschirmansicht": the overview on one of the app's real display types, with its transitions and – where
 * the display can – running texts. The display is exactly as tall as its rows; its size step (and a large system font)
 * enlarges the whole display like a closer look, so letters, dots and segments grow together and longer names run.
 * Each row opens its connection; TalkBack reads the sentence of the row.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OverviewScreenBoard(state: StoredState, entries: List<OverviewEntry>, style: OverviewScreenStyle, onOpen: (OverviewEntry) -> Unit,
    searching: Boolean = entries.any { it.loading && it.trip == null }, modifier: Modifier = Modifier) {
    val clock = rememberWallClock()
    val context = LocalContext.current
    val board = state.settings.board.copy(design = style.shownDesign)
    val base = boardPresentation(state.copy(settings = state.settings.copy(board = board)), MaterialTheme.colorScheme, inApp = false,
        now = clock.toInstant().toEpochMilli(),
        typeface = AppTypefaces.get(context, state.settings.fontId),
        themeTypeface = AppTypefaces.get(context, state.settings.appTheme?.bodyFace))
    val details = state.settings.overview
    val shown = remember(entries) { overviewScreenEntries(entries) }
    val rows = remember(shown, details) { overviewScreenRows(shown, details) }
    // Build 162: every chosen detail of the text view is on the display, in detail lines under each row.
    val notes = remember(shown, details) { shown.map { overviewScreenNotes(it, details) } }
    val title = shown.firstNotNullOfOrNull { it.trip?.segments?.firstOrNull()?.origin }?.let(::overviewScreenTitle) ?: tr("Übersicht")
    // A destination still being looked up gets no row (and no time) yet. Build 162: no caption under the rows
    // (the former caption said nothing), so the display ends with its last row.
    val model = base.copy(title = title, rows = rows, fitRows = true, caption = "",
        notes = notes.map { it.lines }, noteLines = overviewNoteLines(details),
        emptyMessage = if (searching) tr("Verbindungen werden gesucht …") else tr("Keine Verbindung gefunden"))
    val density = LocalDensity.current
    val zoom = style.fontScale * density.fontScale.coerceIn(1f, 1.5f)
    val pixelDensity = density.density * zoom
    // Build 162: the screen's black border follows the frame's corners.
    val corner = boardFrameCorner(zoom)
    BoardDisplayFrame(androidx.compose.ui.graphics.Color(model.colors.background.toInt()), modifier.fillMaxWidth().testTag("overview-screen")) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The display is drawn at a smaller size and shown enlarged at full sharpness (pixels per dp grow with it).
            val width = maxWidth.value / zoom
            val height = model.fittedHeight(width, 1f)
            val frame = remember(model, width, height, pixelDensity, corner) {
                val (picture, cells) = BoardCellRecorder.capture { BoardRenderer.render(model, width, height, 1f, density = pixelDensity, corner = corner) }
                val l = model.layout(width, height, 1f)
                val px = picture.width / width
                BoardFrame(picture, cells, boardMotion(model),
                    listOf("overview", model.design, model.colors.background, width, height, pixelDensity, model.typeface, corner),
                    model.colors.foreground.toInt(), model.colors.background.toInt(),
                    rowTop = (l.padding + l.header) * px, rowPitch = l.rowHeight * px, rowCount = minOf(rows.size, l.rows))
            }
            val tickers = rememberBoardTickers(frame, style.ticker && tickerMotion(model.design) != null) {
                BoardRenderer.render(model, width, height, 1f, density = pixelDensity, corner = corner)
            }
            Box {
                TransitioningBoardImage(frame, Modifier.fillMaxWidth().height((height * zoom).dp).clearAndSetSemantics {}, tickers)
                val l = model.layout(width, height, 1f)
                if (shown.isEmpty()) Box(Modifier.fillMaxWidth().height((height * zoom).dp).clearAndSetSemantics { contentDescription = model.emptyMessage })
                shown.take(l.rows).forEachIndexed { index, entry ->
                    val row = rows[index]
                    val said = tr("%1\$s: %2\$s um %3\$s", entry.favorite.label, row.lineName, clockTime(row.time)) +
                        (if (row.delay.cancelled) tr(", fällt aus") else row.delay.minutes?.takeIf { it > 0 }?.let { ", " + tr("plus %1\$s Minuten", it) } ?: "") +
                        (row.platform?.let { ", " + platformName(it, row.lineType) } ?: "") +
                        (notes.getOrNull(index)?.spoken?.takeIf { it.isNotBlank() }?.let { ", $it" } ?: "")
                    Box(Modifier.offset(y = ((l.padding + l.header + index * l.rowHeight) * zoom).dp).fillMaxWidth().height((l.rowHeight * zoom).dp)
                        .testTag("overview-screen-row-${entry.favorite.id}")
                        .combinedClickable(role = Role.Button, onClickLabel = tr("Verbindungen zu %1\$s öffnen", entry.favorite.label),
                            onClick = { onOpen(entry) })
                        .clearAndSetSemantics { contentDescription = said })
                }
            }
        }
    }
}
