// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import dev.ambivalenton.openv.ui.theme.cardElevation
import dev.ambivalenton.openv.ui.theme.appFrameShadow
import dev.ambivalenton.openv.ui.theme.appFrame
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.OverviewEntry
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import dev.ambivalenton.openv.ui.theme.appCorner

@OptIn(ExperimentalLayoutApi::class)
@Composable fun OverviewConnectionCard(entry:OverviewEntry,settings:OverviewSettings,onOpen:()->Unit,modifier:Modifier=Modifier,
    onSearchConnections:()->Unit=onOpen) {
    val appSettings=LocalAppSettings.current
    val trip=entry.trip?.let {if(appSettings.ignoreWalking)assembleTimeline(it,appSettings).trip else it}
    val fields=trip?.let {overviewCardFields(entry.favorite.forDestination(entry.query?.destination),it,settings,entry.weather)}.orEmpty()
    // Build 161: the card view's own options – layout, colours and symbol.
    val style=settings.card
    val ink=MaterialTheme.colorScheme.onSurface
    val accent=if(!style.colored)ink else entry.favorite.accentSeed?.let {Color(it)}?:MaterialTheme.colorScheme.primary
    val originAccent=if(!style.colored)ink else (if(entry.favorite.counterpole!=null)entry.favorite.originAccentSeed else entry.favorite.accentSeed)?.let {Color(it)}?:MaterialTheme.colorScheme.primary
    val compact=style.layout==OverviewCardLayout.COMPACT
    // Build 173: five more layouts draw their own content; the ticket has real notches, the poster the favourite's colour.
    val designed=trip!=null && style.layout in DESIGNED_CARD_LAYOUTS
    val ticket=designed && style.layout==OverviewCardLayout.TICKET
    val cardShape=if(ticket) androidx.compose.runtime.remember {TicketShape()} else appCorner(28.dp)
    val surface=MaterialTheme.colorScheme.surfaceContainerLow
    val container=if(designed && style.layout==OverviewCardLayout.POSTER && style.colored)
        androidx.compose.ui.graphics.lerp(surface,accent.copy(alpha=surface.alpha),.16f) else surface
    AppCard(shape=cardShape,elevation=CardDefaults.cardElevation(defaultElevation=3.dp),
        colors=CardDefaults.cardColors(containerColor=container),
        modifier=modifier.fillMaxWidth().testTag("overview-card-${entry.favorite.id}")
            .combinedClickable(enabled=trip!=null,role=androidx.compose.ui.semantics.Role.Button,
                onLongClickLabel=tr("Weitere Verbindungen suchen"),onLongClick=onSearchConnections,onClick=onOpen)) {
        if(designed && trip!=null) {DesignedCardContent(style.layout,entry,trip,fields,style,accent,originAccent);return@AppCard}
        Column(Modifier.padding(if(compact)14.dp else 20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                if(style.icon)FavoriteBadge(entry.favorite,size=(if(compact)34.dp else 42.dp)*dev.ambivalenton.openv.ui.theme.LocalAppSettings.current.shownFavoriteIconScale,singleShape=true,shadow=true)
                Column(Modifier.weight(1f)) {
                    FittedText(fields.firstOrNull {it.id=="destination"}?.value?:entry.favorite.label,Modifier.fillMaxWidth(),color=accent,
                        style=if(compact)MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge)
                    if(compact && trip!=null)Text(overviewCardLines(trip),style=MaterialTheme.typography.bodySmall,
                        color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                }
                // Kompakt: departure and arrival at the end of the line, the departure large.
                if(compact && trip!=null)Column(horizontalAlignment=Alignment.End,modifier=Modifier.testTag("overview-card-compact-times")) {
                    Text(if(trip.cancelled)tr("Fällt aus") else clockTime(trip.startTime),style=MaterialTheme.typography.titleLarge,
                        color=if(trip.cancelled)MaterialTheme.colorScheme.error else originAccent)
                    Text(tr("an %1\$s",clockTime(trip.endTime)),style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if(trip==null)Text(tr(if(entry.loading)"Verbindung wird gesucht …" else "Keine Verbindung verfügbar."),style=MaterialTheme.typography.bodyMedium)
            else if(!compact) {
                if(style.layout==OverviewCardLayout.TIMELINE)OverviewCardTimeline(trip,originAccent,accent)
                if(trip.cancelled)Text(tr("Fällt aus"),color=MaterialTheme.colorScheme.error,style=MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    fields.filterNot {it.id=="destination" || (style.layout==OverviewCardLayout.TIMELINE && it.id in setOf("departure","arrival","lines"))}.forEach {field->
                        Surface(shape=appCorner(12.dp),color=MaterialTheme.colorScheme.surfaceContainer,
                            modifier=Modifier.widthIn(min=90.dp,max=260.dp).testTag("overview-card-${field.id}")) {
                            Column(Modifier.padding(horizontal=12.dp,vertical=8.dp)) {
                                FittedText(field.label,style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(field.value,style=if(field.id in setOf("departure","arrival"))MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyMedium,
                                    color=when(field.id){"departure","origin","platforms"->originAccent;"arrival","destination"->accent;else->MaterialTheme.colorScheme.onSurface})
                            }
                        }
                    }
                }
                if(fields.any {it.id=="weather"}) {
                    val uri=LocalUriHandler.current
                    TextButton({uri.openUri("https://open-meteo.com/")}){Text(tr("Wetter: Open-Meteo"),style=MaterialTheme.typography.labelSmall)}
                }
            }
        }
    }
}

/** Build 161 · the lines of a connection, as the compact card names them ("RE 1 · 390"). */
internal fun overviewCardLines(trip:Trip):String=trip.segments.filterNot {it.isWalk}.map {it.lineName}.distinct().joinToString(" · ").ifBlank {tr("Fußweg")}

/**
 * Build 161 · "Zeitleiste": the journey as one bar from departure to arrival, each ride in the colour of its kind of
 * transport and as long as it takes, walks and waits as thin gaps; the times stand at both ends.
 */
@Composable private fun OverviewCardTimeline(trip:Trip,start:Color,end:Color) {
    val total=(trip.endTime-trip.startTime).coerceAtLeast(60_000L).toFloat()
    val track=MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.fillMaxWidth().testTag("overview-card-timeline"),verticalArrangement=Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom) {
            Text(clockTime(trip.startTime),style=MaterialTheme.typography.titleMedium,color=start)
            Spacer(Modifier.weight(1f))
            Text(clockTime(trip.endTime),style=MaterialTheme.typography.titleMedium,color=end)
        }
        Row(Modifier.fillMaxWidth().height(22.dp),verticalAlignment=Alignment.CenterVertically) {
            var cursor=trip.startTime
            trip.segments.forEach {leg->
                val gap=(leg.startTime-cursor).coerceAtLeast(0L)
                if(gap>0)Box(Modifier.weight(gap/total).height(2.dp).background(track))
                val span=(leg.endTime-leg.startTime).coerceAtLeast(1L)/total
                if(leg.isWalk)Box(Modifier.weight(span.coerceAtLeast(.001f)).height(2.dp).background(track))
                else Box(Modifier.weight(span.coerceAtLeast(.02f)).height(22.dp).padding(horizontal=1.dp)
                    .background(Color(leg.lineType.argb.toInt()),RoundedCornerShape(50)),contentAlignment=Alignment.Center) {
                    Text(leg.lineName,style=MaterialTheme.typography.labelSmall,color=Color(leg.lineType.contentArgb.toInt()),maxLines=1,softWrap=false,
                        overflow=androidx.compose.ui.text.style.TextOverflow.Clip)
                }
                cursor=maxOf(cursor,leg.endTime)
            }
        }
    }
}
