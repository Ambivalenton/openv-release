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
internal fun overviewScreenRows(entries: List<OverviewEntry>): List<Departure> = entries.mapNotNull { entry ->
    val trip = entry.trip ?: return@mapNotNull null
    val first = trip.segments.firstOrNull() ?: return@mapNotNull null
    val ride = trip.segments.firstOrNull { !it.isWalk }
    Departure("overview-${entry.favorite.id}", first.origin, ride?.lineName ?: tr("Fußweg"), ride?.lineType ?: LineType.WALK,
        entry.favorite.label, first.plannedStartTime, trip.startTime,
        if (trip.cancelled) DelayInfo(cancelled = true) else (ride ?: first).delay, (ride ?: first).departurePlatform)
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
    modifier: Modifier = Modifier) {
    val clock = rememberWallClock()
    val context = LocalContext.current
    val board = state.settings.board.copy(design = style.shownDesign)
    val base = boardPresentation(state.copy(settings = state.settings.copy(board = board)), MaterialTheme.colorScheme, inApp = false,
        now = clock.toInstant().toEpochMilli(),
        typeface = AppTypefaces.get(context, state.settings.fontId),
        themeTypeface = AppTypefaces.get(context, state.settings.appTheme?.bodyFace))
    val shown = remember(entries) { overviewScreenEntries(entries) }
    val rows = remember(shown) { overviewScreenRows(shown) }
    val title = shown.firstNotNullOfOrNull { it.trip?.segments?.firstOrNull()?.origin?.name } ?: tr("Übersicht")
    val searching = entries.any { it.loading && it.trip == null }
    // A destination still being looked up gets no row (and no time) yet; the caption says that more are coming.
    val model = base.copy(title = title, rows = rows, fitRows = true,
        caption = if (searching && rows.isNotEmpty()) tr("Weitere Verbindungen werden gesucht …") else tr("Deine Verbindungen"),
        emptyMessage = if (searching) tr("Verbindungen werden gesucht …") else tr("Keine Verbindung gefunden"))
    val density = LocalDensity.current
    val zoom = style.fontScale * density.fontScale.coerceIn(1f, 1.5f)
    val pixelDensity = density.density * zoom
    BoardDisplayFrame(androidx.compose.ui.graphics.Color(model.colors.background.toInt()), modifier.fillMaxWidth().testTag("overview-screen")) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // The display is drawn at a smaller size and shown enlarged at full sharpness (pixels per dp grow with it).
            val width = maxWidth.value / zoom
            val height = model.fittedHeight(width, 1f)
            val frame = remember(model, width, height, pixelDensity) {
                val (picture, cells) = BoardCellRecorder.capture { BoardRenderer.render(model, width, height, 1f, density = pixelDensity) }
                val l = model.layout(width, height, 1f)
                val px = picture.width / width
                BoardFrame(picture, cells, boardMotion(model),
                    listOf("overview", model.design, model.colors.background, width, height, pixelDensity, model.typeface),
                    model.colors.foreground.toInt(), model.colors.background.toInt(),
                    rowTop = (l.padding + l.header) * px, rowPitch = l.rowHeight * px, rowCount = minOf(rows.size, l.rows))
            }
            val tickers = rememberBoardTickers(frame, style.ticker && tickerMotion(model.design) != null) {
                BoardRenderer.render(model, width, height, 1f, density = pixelDensity)
            }
            Box {
                TransitioningBoardImage(frame, Modifier.fillMaxWidth().height((height * zoom).dp).clearAndSetSemantics {}, tickers)
                val l = model.layout(width, height, 1f)
                if (shown.isEmpty()) Box(Modifier.fillMaxWidth().height((height * zoom).dp).clearAndSetSemantics { contentDescription = model.emptyMessage })
                shown.take(l.rows).forEachIndexed { index, entry ->
                    val row = rows[index]
                    val said = tr("%1\$s: %2\$s um %3\$s", entry.favorite.label, row.lineName, clockTime(row.time)) +
                        (if (row.delay.cancelled) tr(", fällt aus") else row.delay.minutes?.takeIf { it > 0 }?.let { ", " + tr("plus %1\$s Minuten", it) } ?: "") +
                        (row.platform?.let { ", " + platformName(it, row.lineType) } ?: "")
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
