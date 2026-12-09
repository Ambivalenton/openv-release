// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
// Modified for the Öpen-V 1.0 FOSS release (2026-10-27).

package dev.ambivalenton.openv.ui.components

import dev.ambivalenton.openv.ui.theme.cardElevation
import dev.ambivalenton.openv.ui.theme.appFrameShadow
import dev.ambivalenton.openv.ui.theme.appFrame
import dev.ambivalenton.openv.localization.tr

import androidx.compose.foundation.clickable
import androidx.compose.animation.togetherWith
import dev.ambivalenton.openv.data.model.reduceMotion
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.ui.draw.clip
import dev.ambivalenton.openv.ui.theme.appPanelDecoration
import dev.ambivalenton.openv.ui.theme.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.semantics.*
import dev.ambivalenton.openv.data.model.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.StoredState
import dev.ambivalenton.openv.rendering.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SharedDepartureBoard(state: StoredState, onStops: () -> Unit, onNearest: () -> Unit,modifier:Modifier=Modifier,fillHeight:Boolean=false,onJourney:(JourneyQuery,Trip)->Unit={_,_->},onComparison:(JourneyQuery,List<Trip>)->Unit={_,_->},onRowsRequired:(Int)->Unit={},
    /** Build 159: "In der Nähe" – while set, the board shows the nearest stop instead of the list's board. */
    nearest:NearestBoard?=null,
    /** Build 160: "Design" in the pencil's bar opens the board's design picker. */
    onDesign:()->Unit={},
    /** Build 171: "In der Nähe" is the source (the switch under the board), also while the rotation shows a list stop. */
    nearbySource:Boolean=nearest!=null) {
    val clock = rememberWallClock()
    val fresh =
        boardPresentation(
            state,
            MaterialTheme.colorScheme,
            inApp = true,
            typeface=dev.ambivalenton.openv.ui.theme.AppTypefaces.get(androidx.compose.ui.platform.LocalContext.current,state.settings.fontId),
            themeTypeface=dev.ambivalenton.openv.ui.theme.AppTypefaces.get(androidx.compose.ui.platform.LocalContext.current,state.settings.appTheme?.bodyFace),
            now = clock.toInstant().toEpochMilli(),
            nearest = nearest?.board,
        )
    // Build 160: while the nearest stop is still being found (no rows yet), the display keeps its picture for a moment
    // instead of going blank and building everything up again; remembered rows usually arrive within milliseconds.
    // After the grace the honest "is being loaded" shows.
    // Build 171: the same for the list's board when it turns to another stop (the rotation, a changed list): between the
    // old stop and the new one's rows it has nothing to show for a moment. Showing "is being loaded" there would swap the
    // whole picture twice; holding the old one lets the board move only the cells that change, straight to the new stop.
    val listBoard = state.departureBoard
    val settling = if (nearest != null) nearest.loading && nearest.board.departures.isEmpty() && nearest.board.error == null
        else listBoard.departures.isEmpty() && listBoard.error == null && listBoard.fetchedAt == 0L
    var graceOver by remember(nearest?.startedAt) { mutableStateOf(false) }
    LaunchedEffect(nearest?.startedAt, settling) {
        graceOver = false
        if (settling) { kotlinx.coroutines.delay(if (nearest != null) NEAREST_SETTLE_MILLIS else LIST_SETTLE_MILLIS); graceOver = true }
    }
    val held = remember { mutableStateOf<BoardPresentation?>(null) }
    val holding = settling && !graceOver && held.value != null
    // Rows keep their pitch: once a board had journey links, the room for them stays (switching does not shift every row).
    val linkRoom = remember { mutableStateOf(false) }
    val model = if (holding) held.value!! else fresh.copy(journeyRows = linkRoom.value)
    SideEffect {
        if (!holding) held.value = model
        if (fresh.rows.any { it.journey != null }) linkRoom.value = true
    }
    val fontScale = LocalDensity.current.fontScale
    val pixelDensity = LocalDensity.current.density
    // H11: every row compares with its own query (destination and filter); the board as a whole only
    // when all linked rows belong to one clearly named group.
    val groups=remember(model.rows) {boardComparisonGroups(model.rows)}
    fun compare(row:Departure) {
        val query=row.journeyQuery ?: return
        val gallery=boardJourneyGallery(model.rows,query)
        if(gallery.isNotEmpty()) onComparison(query,gallery)
    }
    val single=groups.singleOrNull()
    // "App-Theme" is part of the screen, not a picture of a board: a real card of the app.
    // Build 160: the bar (pencil and "Haltestellen-Liste | In der Nähe") stands free under the board, so its switch can
    // slide out to the edge of the screen; the board itself is a display in a housing of the theme with a drop shadow.
    Column(modifier) {
    if(model.design==BoardDesign.APP_INTEGRATED) {
        IntegratedDepartureBoard(model,Modifier.fillMaxWidth().then(if(fillHeight)Modifier.weight(1f) else Modifier),fillHeight,onJourney,groups,::compare,onRowsRequired)
    } else BoardDisplayFrame(androidx.compose.ui.graphics.Color(model.colors.background.toInt()),
        Modifier.fillMaxWidth().then(if(fillHeight)Modifier.weight(1f) else Modifier).testTag("shared-departure-board").then(if(single!=null)Modifier.combinedClickable(
        onClick={},onLongClickLabel=single.label,onLongClick={compare(single.first)}) else Modifier)) {
        BoxWithConstraints(Modifier.fillMaxWidth().then(if(fillHeight)Modifier.fillMaxHeight() else Modifier)) {
            val boardWidth=maxWidth
            // Build 162: the screen's black border follows the frame's corners.
            val corner=boardFrameCorner()
            val standard=304f * fontScale.coerceIn(1f,1.6f)
            val sample=model.layout(boardWidth.value,standard,fontScale)
            val linked=model.rows.count {it.journey!=null && it.journeyQuery!=null}
            val needed=if(linked>3)(sample.padding*2+sample.header+sample.footer+sample.rowHeight*minOf(6,linked)+1f) else standard
            // Build 160: the board does not shrink while it is shown (another stop with fewer linked rows keeps the size,
            // so its rows change in place instead of the whole picture being swapped).
            val tallest=remember(boardWidth,fontScale,fillHeight) {mutableFloatStateOf(0f)}
            val height=if(fillHeight)maxOf(needed,maxHeight.value.coerceAtLeast(40f)) else maxOf(standard,needed,tallest.floatValue)
            SideEffect {if(!fillHeight) tallest.floatValue=height}
            val capacity=boardLayout(boardWidth.value,height,fontScale,journeyRows=true).rows.coerceIn(6,30)
            LaunchedEffect(capacity) {onRowsRequired((capacity+2).coerceAtMost(30))}
            Column(Modifier.then(if(fillHeight && linked>0)Modifier.verticalScroll(rememberScrollState()) else Modifier)) {
            Box {
            // Build 159: the picture with the cells it is made of, so a change moves like the display it imitates.
            val frame =
                remember(model, boardWidth, height, fontScale, pixelDensity, corner) {
                    val (picture, cells) = BoardCellRecorder.capture {
                        BoardRenderer.render(model, boardWidth.value, height, fontScale, density = pixelDensity, corner = corner)
                    }
                    // Where the rows lie in the picture's pixels, so a change can tell kept rows from new ones.
                    val rows = model.layout(boardWidth.value, height, fontScale)
                    val px = picture.width / boardWidth.value
                    BoardFrame(picture, cells, boardMotion(model),
                        listOf(model.design, model.appStyle, model.colors.background, boardWidth.value, height, fontScale, pixelDensity,
                            model.typeface, model.themeTypeface, model.appPalette, model.appRoles, corner),
                        model.colors.foreground.toInt(), model.colors.background.toInt(),
                        rowTop = (rows.padding + rows.header) * px, rowPitch = rows.rowHeight * px,
                        rowCount = minOf(model.rows.size, rows.rows))
                }
            // Build 161: texts too long for their field run through it, the way this display type does it.
            val tickers = rememberBoardTickers(frame, tickerMotion(model.design) != null) {
                BoardRenderer.render(model, boardWidth.value, height, fontScale, density = pixelDensity, corner = corner)
            }
            // M09: the picture is decoration; the rows on top of it carry one readable focus each.
            TransitioningBoardImage(frame,
                Modifier.fillMaxWidth().height(height.dp).testTag("shared-departure-board-image").clearAndSetSemantics {}, tickers)
            val layout=model.layout(boardWidth.value,height,fontScale)
            model.rows.take(layout.rows).forEachIndexed {index,row->
                val described=boardRowDescription(row)
                val opens=row.journey!=null && row.journeyQuery!=null
                val group=groups.firstOrNull {it.matches(row)}
                Box(
                    Modifier.offset(y=(layout.padding+layout.header+index*layout.rowHeight).dp)
                        .fillMaxWidth().height(layout.rowHeight.dp.coerceAtLeast(48.dp))
                        .then(if(opens) Modifier.testTag("board-journey-$index")
                            .combinedClickable(role=Role.Button,onClickLabel=tr("Zeitstrahl öffnen"),onClick={onJourney(row.journeyQuery!!,row.journey!!)},
                                onLongClickLabel=group?.label,onLongClick=group?.let {{compare(row)}})
                        else Modifier.testTag("board-row-$index"))
                        .clearAndSetSemantics {
                            contentDescription=described
                            if(group!=null) customActions=listOf(CustomAccessibilityAction(group.label) {compare(row);true})
                        })
            }
        }
            }
            }
    }
        // Build 102: the source stands once, under the screen title ("Fahrplandaten: VRR").
        // H11/M09: the comparison of each group named in words, and the list view of the same rows.
        BoardGroupActions(groups,::compare)
        DeparturesFooter(onStops,onDesign,nearbySource,onNearest,Modifier.padding(top=6.dp))
    }
}

/** H11: one comparison group of the board: the rows with the same query (destination and filter). */
data class BoardComparisonGroup(val query:JourneyQuery,val destination:String,val first:Departure) {
    val label:String get()=tr("Weitere Fahrten nach %1\$s",destination)
    fun matches(row:Departure)=row.journeyQuery?.copy(time=query.time)==query
}

/** H11: the distinct groups in board order (pure, unit-tested). */
fun boardComparisonGroups(rows:List<Departure>):List<BoardComparisonGroup> {
    val groups=mutableListOf<BoardComparisonGroup>()
    for(row in rows) {
        val query=row.journeyQuery ?: continue
        if(row.journey==null || groups.any {it.matches(row)}) continue
        if(boardJourneyGallery(rows,query).isEmpty()) continue
        groups+=BoardComparisonGroup(query,query.destination.name,row)
    }
    return groups
}

/** M09: what TalkBack reads for one departure: time or status, line, destination, platform and delay. */
fun boardRowDescription(row:Departure):String {
    val time=if(row.delay.cancelled) tr("Fällt aus") else clockTime(row.time)
    val late=row.delay.minutes?.takeIf {it>0 && !row.delay.cancelled}?.let {tr("%1\$s Minuten später",it)}
    return listOfNotNull(time,tr("%1\$s nach %2\$s",row.lineName,row.destination),platformName(row.platform,row.lineType),late,
        if(row.delay.cancelled) tr("planmäßig %1\$s",clockTime(row.plannedTime)) else null).joinToString(", ")
}

/** H11: "Weitere Fahrten nach [Ziel]" as labelled actions (at most three groups). */
@Composable internal fun BoardGroupActions(groups:List<BoardComparisonGroup>,onCompare:(Departure)->Unit) {
    if(groups.isEmpty()) return
    Column(Modifier.fillMaxWidth().padding(horizontal=8.dp).testTag("board-group-actions")) {
        groups.take(3).forEach {group->
            TextButton({onCompare(group.first)},Modifier.heightIn(min=48.dp)) {Text(group.label,maxLines=2)}
        }
    }
}


/** Rows the card shows outside the full-height board (the former picture showed six as well). */
internal const val INTEGRATED_BOARD_ROWS=6

/**
 * "App-Theme" board in the app's own components: the same card, corners, panel material,
 * typography and colour roles as the "In deiner Nähe" cards, crisp at every density. Line badges
 * take tones of the theme instead of the transport colours, so nothing looks attached.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun IntegratedDepartureBoard(model:BoardPresentation,modifier:Modifier,
    fillHeight:Boolean,onJourney:(JourneyQuery,Trip)->Unit,groups:List<BoardComparisonGroup>,onCompare:(Departure)->Unit,onRowsRequired:(Int)->Unit) {
    val cardShape=dev.ambivalenton.openv.ui.theme.appCorner(28.dp)
    val rows=if(fillHeight) model.rows else model.rows.take(INTEGRATED_BOARD_ROWS)
    LaunchedEffect(fillHeight) {onRowsRequired(if(fillHeight) 30 else INTEGRATED_BOARD_ROWS+2)}
    val single=groups.singleOrNull()
    AppCard(modifier=modifier.testTag("shared-departure-board")
        .then(if(single!=null)Modifier.combinedClickable(onClick={},onLongClickLabel=single.label,onLongClick={onCompare(single.first)}) else Modifier),
        shape=cardShape,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().then(if(fillHeight) Modifier.weight(1f) else Modifier).appPanelDecoration(cardShape)) {
            Column(Modifier.fillMaxWidth().then(if(fillHeight) Modifier.weight(1f).verticalScroll(rememberScrollState()) else Modifier)
                .padding(start=16.dp,end=16.dp,top=16.dp,bottom=4.dp).testTag("shared-departure-board-rows"),
                verticalArrangement=Arrangement.spacedBy(4.dp)) {
                // Build 159: another stop (the list's next one, "In der Nähe" and back) glides in on a spring.
                val quiet=dev.ambivalenton.openv.ui.theme.LocalAppSettings.current.reduceMotion
                androidx.compose.animation.AnimatedContent(model.title to rows,contentKey={it.first},label="integrated-board-stop",
                    transitionSpec={integratedStopSwap(quiet)}) {(title,shownRows)->
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth().heightIn(min=40.dp).padding(bottom=4.dp),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    AppIcon(R.drawable.ic_train,null,tint=MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    FittedText(title,Modifier.weight(1f).semantics {heading()},style=MaterialTheme.typography.titleMedium)
                }
                if(shownRows.isEmpty()) Text(model.emptyMessage,Modifier.padding(vertical=8.dp),style=MaterialTheme.typography.bodyMedium,
                    color=MaterialTheme.colorScheme.onSurfaceVariant)
                shownRows.forEachIndexed {index,row->IntegratedBoardRow(row,index,onJourney,groups.firstOrNull {it.matches(row)}?.let {group->group to {onCompare(row)}})}
                }
                }
                Text(model.caption,Modifier.padding(top=6.dp),style=MaterialTheme.typography.labelSmall,
                    color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun IntegratedBoardRow(row:Departure,index:Int,onJourney:(JourneyQuery,Trip)->Unit,compare:Pair<BoardComparisonGroup,()->Unit>?) {
    val scheme=MaterialTheme.colorScheme
    val rowShape=dev.ambivalenton.openv.ui.theme.appCorner(16.dp)
    val opens=row.journey!=null && row.journeyQuery!=null
    val cancelled=row.delay.cancelled
    val late=row.delay.minutes?.takeIf {it>0 && !cancelled}
    val detail=row.platform?.let {platformName(it,row.lineType)} ?: row.lineType.label
    val described=boardRowDescription(row)
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clip(rowShape)
        .then(if(opens) Modifier.testTag("board-journey-$index").combinedClickable(role=Role.Button,
            onClickLabel=tr("Zeitstrahl öffnen"),onClick={onJourney(row.journeyQuery!!,row.journey!!)},
            onLongClickLabel=compare?.first?.label,onLongClick=compare?.second) else Modifier.testTag("board-row-$index"))
        // M09: one focus per row with time, destination, platform and status.
        .clearAndSetSemantics {
            contentDescription=described
            compare?.let {(group,action)->customActions=listOf(CustomAccessibilityAction(group.label) {action();true})}
        }
        .padding(horizontal=4.dp,vertical=6.dp),
        verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
        IntegratedLineBadge(row.lineName,row.lineType)
        Column(Modifier.weight(1f)) {
            Text(row.destination,style=MaterialTheme.typography.bodyLarge,fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold,
                maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Text(detail,style=MaterialTheme.typography.labelMedium,color=scheme.onSurfaceVariant,maxLines=1,
                overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment=androidx.compose.ui.Alignment.End,verticalArrangement=Arrangement.spacedBy(2.dp)) {
            // Build 159: a changed time (a delay, a recovered one) rolls like a counter instead of jumping.
            val quiet=dev.ambivalenton.openv.ui.theme.LocalAppSettings.current.reduceMotion
            androidx.compose.animation.AnimatedContent(if(cancelled) tr("Fällt aus") else clockTime(row.time),label="integrated-board-time",
                transitionSpec={integratedTimeRoll(quiet)}) {time->
            Text(time,style=MaterialTheme.typography.titleMedium,
                fontWeight=androidx.compose.ui.text.font.FontWeight.SemiBold,color=if(cancelled) scheme.error else scheme.primary,maxLines=1)
            }
            if(late!=null) Surface(color=scheme.errorContainer,contentColor=scheme.onErrorContainer,shape=dev.ambivalenton.openv.ui.theme.appCorner(8.dp)) {
                Text(tr("+%1\$s Min.",late),Modifier.padding(horizontal=6.dp,vertical=1.dp),style=MaterialTheme.typography.labelSmall,maxLines=1)
            }
        }
        if(opens) AppIcon(R.drawable.ic_chevron_right,null,Modifier.size(18.dp),tint=scheme.onSurfaceVariant)
    }
}

private fun integratedStopSwap(quiet:Boolean):androidx.compose.animation.ContentTransform {
    if(quiet) return androidx.compose.animation.fadeIn(androidx.compose.animation.core.snap()) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.snap())
    return (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio=.7f,stiffness=380f)) {it/6}+
        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220,delayMillis=70))) togetherWith
        (androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.spring(dampingRatio=1f,stiffness=600f)) {-it/10}+
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)))
}

private fun integratedTimeRoll(quiet:Boolean):androidx.compose.animation.ContentTransform {
    if(quiet) return androidx.compose.animation.fadeIn(androidx.compose.animation.core.snap()) togetherWith androidx.compose.animation.fadeOut(androidx.compose.animation.core.snap())
    return (androidx.compose.animation.slideInVertically(androidx.compose.animation.core.spring(dampingRatio=.55f,stiffness=500f)) {it}+
        androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(120))) togetherWith
        (androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.spring(dampingRatio=1f,stiffness=700f)) {-it}+
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(100)))
}

/** Theme tones per kind of transport: rail, urban rail, road and water stay distinguishable. */
internal enum class BoardBadgeTone {PRIMARY,SECONDARY,TERTIARY,NEUTRAL}
internal fun boardBadgeTone(type:LineType):BoardBadgeTone=when(type) {
    LineType.ICE,LineType.REGIONAL,LineType.SUBURBAN->BoardBadgeTone.PRIMARY
    LineType.SUBWAY,LineType.TRAM->BoardBadgeTone.SECONDARY
    LineType.BUS,LineType.FERRY->BoardBadgeTone.TERTIARY
    LineType.WALK,LineType.OTHER->BoardBadgeTone.NEUTRAL
}

@Composable private fun IntegratedLineBadge(name:String,type:LineType) {
    val scheme=MaterialTheme.colorScheme
    val (fill,ink)=when(boardBadgeTone(type)) {
        BoardBadgeTone.PRIMARY->scheme.primaryContainer to scheme.onPrimaryContainer
        BoardBadgeTone.SECONDARY->scheme.secondaryContainer to scheme.onSecondaryContainer
        BoardBadgeTone.TERTIARY->scheme.tertiaryContainer to scheme.onTertiaryContainer
        BoardBadgeTone.NEUTRAL->scheme.surfaceContainerHighest to scheme.onSurface
    }
    val lang=dev.ambivalenton.openv.ui.theme.languageInk()
    Surface(color=fill,contentColor=ink,shape=dev.ambivalenton.openv.ui.theme.appCorner(10.dp),border=with(lang) {border()}) {
        Text(name,Modifier.widthIn(min=46.dp,max=84.dp).padding(horizontal=8.dp,vertical=6.dp),style=MaterialTheme.typography.labelLarge,
            fontWeight=androidx.compose.ui.text.font.FontWeight.Bold,maxLines=1,overflow=androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** Build 160 · how long the display keeps its picture while the nearest stop is still being found. */
internal const val NEAREST_SETTLE_MILLIS = 900L

/** Build 171: how long the list's board keeps its picture while another stop's rows are on their way. */
internal const val LIST_SETTLE_MILLIS = 4_000L
