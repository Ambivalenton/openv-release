// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.rendering.iconResource
import dev.ambivalenton.openv.ui.OverviewEntry
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlin.math.ceil

/*
 * Build 173 · five more layouts for the card view of the overview. All of them show the same facts as the others (the
 * predicted times the rest of the app shows, the chosen details, the weather source) and keep the card of the design;
 * they differ in what they put first:
 *  - Countdown: how many minutes are left until it is time to go.
 *  - Fahrkarte: a ticket with departure on the stub and destination behind the perforation (real notches in the card).
 *  - Stationen: every place where the journey starts, changes and ends, on a line in the colours of the rides.
 *  - Plakat: the destination as a headline on the favourite's colour, the favourite's symbol as a large watermark.
 *  - Linienschilder: each ride as a line sign with its departure, walks in between.
 */

/** The layouts that draw their own card content (the three earlier ones stay in [OverviewConnectionCard]). */
internal val DESIGNED_CARD_LAYOUTS = setOf(OverviewCardLayout.COUNTDOWN, OverviewCardLayout.TICKET, OverviewCardLayout.STATIONS,
    OverviewCardLayout.POSTER, OverviewCardLayout.SIGNS)

/** Share of the ticket's width taken by the stub; the notches sit exactly at its edge. */
private const val TICKET_STUB = .36f

/** Build 173 · a card with two half-round notches on its upper and lower edge, where the ticket's perforation runs. */
internal class TicketShape(private val corner: Dp = 22.dp, private val notch: Dp = 9.dp, private val at: Float = TICKET_STUB) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { corner.toPx() }.coerceAtMost(minOf(size.width, size.height) / 2f)
        val n = with(density) { notch.toPx() }
        val x = size.width * (if (layoutDirection == LayoutDirection.Rtl) 1f - at else at)
        val body = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r))) }
        val holes = Path().apply {
            addOval(Rect(Offset(x, 0f), n)); addOval(Rect(Offset(x, size.height), n))
        }
        return Outline.Generic(Path().apply { op(body, holes, PathOperation.Difference) })
    }
}

/** The card's content in one of the [DESIGNED_CARD_LAYOUTS]. */
@Composable internal fun DesignedCardContent(layout: OverviewCardLayout, entry: OverviewEntry, trip: Trip, fields: List<OverviewCardField>,
    style: OverviewCardStyle, accent: Color, originAccent: Color) {
    val title = fields.firstOrNull { it.id == "destination" }?.value ?: entry.favorite.label
    when (layout) {
        OverviewCardLayout.COUNTDOWN -> CountdownCard(entry, trip, fields, style, title, accent, originAccent)
        OverviewCardLayout.TICKET -> TicketCard(entry, trip, fields, style, title, accent, originAccent)
        OverviewCardLayout.STATIONS -> StationsCard(entry, trip, fields, style, title, accent, originAccent)
        OverviewCardLayout.POSTER -> PosterCard(entry, trip, fields, style, title, accent, originAccent)
        else -> SignsCard(entry, trip, fields, style, title, accent, originAccent)
    }
}

/** Countdown: the minutes until it is time to go (to walk, if the journey starts on foot), counted every 15 seconds. */
@Composable private fun CountdownCard(entry: OverviewEntry, trip: Trip, fields: List<OverviewCardField>, style: OverviewCardStyle,
    title: String, accent: Color, originAccent: Color) {
    val now = rememberWallClock(tickMillis = 15_000).toInstant().toEpochMilli()
    val walkFirst = trip.segments.firstOrNull()?.isWalk == true && trip.segments.any { !it.isWalk }
    val minutes = ceil((trip.startTime - now) / 60_000.0).toInt().coerceAtLeast(0)
    // A departure more than a minute ago (an example, or a journey under way) has no countdown: its time stands there.
    val past = trip.startTime < now - 60_000
    val quiet = LocalAppSettings.current.reduceMotion
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(18.dp).testTag("overview-card-countdown"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.widthIn(min = 76.dp).semantics(mergeDescendants = true) {
                contentDescription = when {
                    trip.cancelled -> tr("Fällt aus")
                    past -> tr(if (walkFirst) "Losgehen um %1\$s" else "Abfahrt um %1\$s", clockTime(trip.startTime))
                    walkFirst -> tr("Losgehen in %1\$s Min.", minutes)
                    else -> tr("Abfahrt in %1\$s Min.", minutes)
                }
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (trip.cancelled) Text(tr("Fällt aus"), style = MaterialTheme.typography.titleLarge, color = colors.error)
                else if (past) Text(clockTime(trip.startTime), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                    color = originAccent, maxLines = 1, softWrap = false)
                else {
                    // Each new minute rolls in from below, like a counter.
                    AnimatedContent(minutes, transitionSpec = {
                        if (quiet) fadeIn(snap()) togetherWith fadeOut(snap())
                        else (slideInVertically(spring(dampingRatio = .62f, stiffness = 380f)) { it / 2 } + fadeIn()) togetherWith
                            (slideOutVertically(spring(dampingRatio = 1f, stiffness = 520f)) { -it / 2 } + fadeOut()) using SizeTransform(clip = false)
                    }, label = "overview-countdown") { m ->
                        Text(if (m == 0) tr("jetzt") else "$m", style = MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Black),
                            color = originAccent, maxLines = 1, softWrap = false)
                    }
                    if (minutes > 0) Text(tr("Min."), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
                }
            }
            Box(Modifier.width(3.dp).height(64.dp).background(accent.copy(alpha = .32f), CircleShape))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                CardTitle(entry, style, title, accent, MaterialTheme.typography.titleLarge, 30.dp)
                Text(tr(if (walkFirst) "Losgehen um %1\$s" else "Abfahrt um %1\$s", clockTime(trip.startTime)) + " · " + tr("an %1\$s", clockTime(trip.endTime)),
                    style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                LineBadges(trip)
            }
        }
        ExtraFacts(fields, setOf("destination", "departure", "arrival", "lines", "transport"))
    }
}

/** Fahrkarte: stub with the departure, perforation, then destination, arrival and lines. */
@Composable private fun TicketCard(entry: OverviewEntry, trip: Trip, fields: List<OverviewCardField>, style: OverviewCardStyle,
    title: String, accent: Color, originAccent: Color) {
    val colors = MaterialTheme.colorScheme
    val first = trip.segments.firstOrNull { !it.isWalk } ?: trip.segments.first()
    val caps = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold)
    val perforation = colors.outline.copy(alpha = .55f)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).testTag("overview-card-ticket")) {
        Column(Modifier.weight(TICKET_STUB).fillMaxHeight()
            .drawBehind {
                // The perforation along the stub's inner edge, between the two notches.
                val x = if (layoutDirection == LayoutDirection.Rtl) 0f else size.width
                drawLine(perforation, Offset(x, 14.dp.toPx()), Offset(x, size.height - 14.dp.toPx()), 1.5.dp.toPx(),
                    StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            }
            .padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tr("Abfahrt").uppercase(), style = caps, color = colors.onSurfaceVariant, maxLines = 1)
            FittedText(if (trip.cancelled) tr("Fällt aus") else clockTime(first.startTime), Modifier.fillMaxWidth(),
                color = if (trip.cancelled) colors.error else originAccent,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
            Text(first.origin.name, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 2,
                overflow = TextOverflow.Ellipsis)
            platformName(first.departurePlatform, first.lineType)?.takeIf { fields.any { it.id == "platforms" } }?.let {
                Text(it, style = MaterialTheme.typography.labelMedium, color = originAccent, maxLines = 1)
            }
        }
        Column(Modifier.weight(1f - TICKET_STUB).padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(tr("Ziel").uppercase(), style = caps, color = colors.onSurfaceVariant, maxLines = 1)
            CardTitle(entry, style, title, accent, MaterialTheme.typography.titleLarge, 28.dp)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(tr("an %1\$s", clockTime(trip.endTime)), style = MaterialTheme.typography.titleMedium, color = accent)
                Text(tr("%1\$s Min.", ceil(trip.totalDuration / 60_000.0).toInt()), style = MaterialTheme.typography.labelMedium,
                    color = colors.onSurfaceVariant, modifier = Modifier.padding(bottom = 2.dp))
            }
            LineBadges(trip)
            ExtraFacts(fields, setOf("destination", "departure", "arrival", "lines", "transport", "origin", "platforms", "duration"))
        }
    }
}

/** One place on the way: when the journey leaves it (or arrives, at the end), and the ride that leaves from it. */
private class Station(val time: Long, val name: String, val leaving: TripSegment?, val arriving: TripSegment?, val walkBefore: Boolean)

private fun stationsOf(trip: Trip): List<Station> {
    val rides = trip.segments.filterNot { it.isWalk }
    if (rides.isEmpty()) {
        val walk = trip.segments.first()
        return listOf(Station(walk.startTime, walk.origin.name, walk, null, false),
            Station(trip.endTime, trip.segments.last().destination.name, null, walk, false))
    }
    return buildList {
        rides.forEachIndexed { index, ride ->
            val before = rides.getOrNull(index - 1)
            val walked = before != null && trip.segments.indexOf(ride) - trip.segments.indexOf(before) > 1
            add(Station(ride.startTime, ride.origin.name, ride, before, walked))
        }
        val last = rides.last()
        add(Station(last.endTime, last.destination.name, null, last, false))
    }
}

/** Stationen: start, changes and destination on a line in the colours of the rides; at a change the time to change. */
@Composable private fun StationsCard(entry: OverviewEntry, trip: Trip, fields: List<OverviewCardField>, style: OverviewCardStyle,
    title: String, accent: Color, originAccent: Color) {
    val colors = MaterialTheme.colorScheme
    val all = remember(trip) { stationsOf(trip) }
    // Long journeys keep start, first change, the last two places and say how many changes lie between.
    val hidden = (all.size - 5).coerceAtLeast(0)
    val shown = if (hidden == 0) all else all.take(2) + all.takeLast(3)
    Column(Modifier.padding(18.dp).testTag("overview-card-stations"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        CardTitle(entry, style, title, accent, MaterialTheme.typography.titleLarge, 34.dp)
        Column {
            shown.forEachIndexed { index, station ->
                val firstRow = index == 0
                val lastRow = index == shown.lastIndex
                val upColour = station.arriving?.let { Color(it.lineType.argb.toInt()) } ?: colors.outlineVariant
                val downColour = station.leaving?.let { if (it.isWalk) colors.outline else Color(it.lineType.argb.toInt()) } ?: colors.outlineVariant
                val gapAfter = hidden > 0 && index == 1
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(clockTime(station.time), Modifier.width(48.dp).padding(top = 1.dp),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (firstRow || lastRow) FontWeight.Bold else FontWeight.Medium),
                        color = when { firstRow -> originAccent; lastRow -> accent; else -> colors.onSurface }, maxLines = 1, softWrap = false)
                    Canvas(Modifier.width(16.dp).fillMaxHeight()) {
                        val cx = size.width / 2f
                        val cy = 9.dp.toPx()
                        val r = 4.5.dp.toPx()
                        val w = 4.dp.toPx()
                        val gap = 2.dp.toPx()
                        val dots = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx()))
                        // The line stops short of the ring on both sides, so it never shows through a translucent card.
                        if (!firstRow) drawLine(upColour, Offset(cx, 0f), Offset(cx, cy - r - gap), w, StrokeCap.Butt,
                            if (station.walkBefore) dots else null)
                        if (!lastRow) drawLine(downColour, Offset(cx, cy + r + gap), Offset(cx, size.height), w, StrokeCap.Butt,
                            if (gapAfter || station.leaving?.isWalk == true) dots else null)
                        val ring = if (firstRow) originAccent else if (lastRow) accent else colors.onSurface
                        drawCircle(ring, r, Offset(cx, cy), style = Stroke(2.5.dp.toPx()))
                        if (firstRow || lastRow) drawCircle(ring, r / 2f, Offset(cx, cy))
                    }
                    Column(Modifier.weight(1f).padding(bottom = if (lastRow) 0.dp else 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(station.name, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = if (firstRow || lastRow) FontWeight.SemiBold else FontWeight.Normal),
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val arriving = station.arriving
                        if (!firstRow && !lastRow && arriving != null) Text(tr("%1\$s Min. Umstieg", ceil((station.time - arriving.endTime).coerceAtLeast(0) / 60_000.0).toInt()),
                            style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                        station.leaving?.takeIf { !it.isWalk }?.let { LineBadge(it, Modifier) }
                        if (gapAfter) Text(tr("%1\$s weitere Umstiege", hidden), style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        ExtraFacts(fields, setOf("destination", "departure", "arrival", "lines", "transport", "origin", "transfers"))
    }
}

/** Plakat: a headline on the favourite's colour, the symbol as a big tilted watermark, the times large below. */
@Composable private fun PosterCard(entry: OverviewEntry, trip: Trip, fields: List<OverviewCardField>, style: OverviewCardStyle,
    title: String, accent: Color, originAccent: Color) {
    val colors = MaterialTheme.colorScheme
    val caps = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.SemiBold)
    Box(Modifier.fillMaxWidth().testTag("overview-card-poster")) {
        if (style.icon) FavoriteBadge(entry.favorite, Modifier.align(Alignment.TopEnd).offset(x = 22.dp, y = (-18).dp)
            .graphicsLayer { alpha = .2f; rotationZ = -14f }.clearAndSetSemantics {}, size = 128.dp, singleShape = true)
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(title, Modifier.padding(end = if (style.icon) 56.dp else 0.dp),
                style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Black, lineHeight = 36.sp),
                color = accent, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(tr("Abfahrt").uppercase(), style = caps, color = colors.onSurfaceVariant)
                    FittedText(if (trip.cancelled) tr("Fällt aus") else clockTime(trip.segments.firstOrNull { !it.isWalk }?.startTime ?: trip.startTime),
                        Modifier.fillMaxWidth(), color = if (trip.cancelled) colors.error else originAccent,
                        style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(tr("Ankunft").uppercase(), style = caps, color = colors.onSurfaceVariant)
                    Text(clockTime(trip.endTime), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.SemiBold), color = accent)
                }
            }
            LineBadges(trip)
            ExtraFacts(fields, setOf("destination", "departure", "arrival", "lines", "transport"))
        }
    }
}

/** Linienschilder: each ride as a sign with its departure below; walks as a small figure with their minutes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun SignsCard(entry: OverviewEntry, trip: Trip, fields: List<OverviewCardField>, style: OverviewCardStyle,
    title: String, accent: Color, originAccent: Color) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(18.dp).testTag("overview-card-signs"), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { CardTitle(entry, style, title, accent, MaterialTheme.typography.titleMedium, 28.dp) }
            Text(tr("%1\$s Min.", ceil(trip.totalDuration / 60_000.0).toInt()), style = MaterialTheme.typography.labelLarge, color = colors.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            itemVerticalAlignment = Alignment.Top) {
            trip.segments.forEachIndexed { index, leg ->
                if (index > 0) AppIcon(dev.ambivalenton.openv.R.drawable.ic_chevron_right, null, Modifier.padding(top = 8.dp).size(18.dp),
                    tint = colors.onSurfaceVariant)
                if (leg.isWalk) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    AppIcon(dev.ambivalenton.openv.R.drawable.ic_walk, tr("Fußweg"), Modifier.padding(top = 4.dp).size(26.dp), tint = colors.onSurfaceVariant)
                    Text(tr("%1\$s Min.", ceil((leg.endTime - leg.startTime).coerceAtLeast(0) / 60_000.0).toInt()),
                        style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LineSign(leg)
                    Text(clockTime(leg.startTime), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (leg === trip.segments.firstOrNull { !it.isWalk }) originAccent else colors.onSurface)
                }
            }
        }
        Text(if (trip.cancelled) tr("Fällt aus") else tr("%1\$s – %2\$s", clockTime(trip.startTime), clockTime(trip.endTime)),
            style = MaterialTheme.typography.titleMedium, color = if (trip.cancelled) colors.error else accent)
        ExtraFacts(fields, setOf("destination", "departure", "arrival", "lines", "transport", "duration", "walking"))
    }
}

/** Symbol (if chosen) and destination, in the favourite's colour. */
@Composable private fun CardTitle(entry: OverviewEntry, style: OverviewCardStyle, title: String, accent: Color,
    textStyle: androidx.compose.ui.text.TextStyle, iconSize: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (style.icon) FavoriteBadge(entry.favorite, size = iconSize * LocalAppSettings.current.shownFavoriteIconScale, singleShape = true, shadow = true)
        FittedText(title, Modifier.weight(1f), color = accent, style = textStyle)
    }
}

/** The lines of the rides as small coloured pills (at most four, then "+n"). */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun LineBadges(trip: Trip) {
    val rides = trip.segments.filterNot { it.isWalk }.distinctBy { it.lineName to it.lineType }
    if (rides.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rides.take(4).forEach { LineBadge(it, Modifier) }
        if (rides.size > 4) Text("+${rides.size - 4}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable private fun LineBadge(leg: TripSegment, modifier: Modifier) {
    val content = Color(leg.lineType.contentArgb.toInt())
    Row(modifier.background(Color(leg.lineType.argb.toInt()), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AppIcon(leg.lineType.iconResource(), null, Modifier.size(14.dp), tint = content)
        Text(leg.lineName, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = content, maxLines = 1, softWrap = false)
    }
}

/** A line sign: the kind of transport and the line in the line type's colours, as on a stop pole. */
@Composable private fun LineSign(leg: TripSegment) {
    val content = Color(leg.lineType.contentArgb.toInt())
    Row(Modifier.background(Color(leg.lineType.argb.toInt()), RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AppIcon(leg.lineType.iconResource(), leg.lineType.label, Modifier.size(20.dp), tint = content)
        Text(leg.lineName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = content, maxLines = 1, softWrap = false)
    }
}

/** The other chosen details as one quiet line; the weather keeps its source. */
@Composable private fun ExtraFacts(fields: List<OverviewCardField>, shownElsewhere: Set<String>) {
    val rest = fields.filterNot { it.id in shownElsewhere }
    if (rest.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(rest.joinToString("  ·  ") { "${it.label} ${it.value}" }, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        if (rest.any { it.id == "weather" }) {
            val uri = LocalUriHandler.current
            TextButton({ uri.openUri("https://open-meteo.com/") }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(tr("Wetter: Open-Meteo"), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
