// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import dev.ambivalenton.openv.ui.theme.cardElevation
import dev.ambivalenton.openv.ui.theme.appFrameShadow
import dev.ambivalenton.openv.ui.theme.appFrame
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import dev.ambivalenton.openv.ui.components.AppText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr

/** One font-scaled template owns every slot; source updates never replace its layout. */
/** With bubble mode on, the header order is: walking button, bubble button, close button. Child
 * buttons consume their own taps and never trigger the card. */
/** [headerActions] replaces the in-app buttons (the floating bubble uses the same card with its own
 * timeline button), so app and bubble share one design that follows the selected theme. */
@Composable fun PinnedJourneyCard(state:PinnedJourneyState,onOpen:()->Unit,onRemove:()->Unit,onBubble:(()->Unit)?=null,
    onCorrectAlighting:((alighted:Boolean)->Unit)?=null,modifier:Modifier=Modifier.fillMaxWidth(),
    testTag:String="pinned-journey-card",headerActions:(@Composable RowScope.()->Unit)?=null,
    focusTransform:((JourneyFocus,Long)->JourneyFocus)?=null,
    /** Build 102: false where the screen title already names the source (Übersicht). */
    showSource:Boolean=true,
    /** Build 116: the running journey fills the overview – larger type and room. */
    expanded:Boolean=false,
    /** Build 138: the answer to "Schon früher eingestiegen?" (true: already riding). */
    onEarlyBoarding:((boarded:Boolean)->Unit)?=null) {
    // Build 137: the card stays on top while the overview scrolls beneath it (and floats in the bubble): milky glass.
    dev.ambivalenton.openv.ui.theme.FrostedLayer {
        PinnedJourneyCardContent(state,onOpen,onRemove,onBubble,onCorrectAlighting,modifier,testTag,headerActions,focusTransform,showSource,expanded,onEarlyBoarding)
    }
}

@Composable private fun PinnedJourneyCardContent(state:PinnedJourneyState,onOpen:()->Unit,onRemove:()->Unit,onBubble:(()->Unit)?,
    onCorrectAlighting:((alighted:Boolean)->Unit)?,cardModifier:Modifier,testTag:String,headerActions:(@Composable RowScope.()->Unit)?,
    focusTransform:((JourneyFocus,Long)->JourneyFocus)?,showSource:Boolean,expanded:Boolean,onEarlyBoarding:((Boolean)->Unit)?) {
    val modifier=cardModifier
    val session=state.session?:return
    val now=rememberJourneyNow();val t=MaterialTheme.typography;val scheme=MaterialTheme.colorScheme
    // [focusTransform]: the bubble's mini card names the next change or destination (build 81).
    val focus=assistantDisplayFocus(state,now)?.let {focusTransform?.invoke(it,now)?:it}?:return
    val arrivalColor=session.favorite.accentSeed?.let {androidx.compose.ui.graphics.Color(it)}?:scheme.primary
    val nextColor=when(focus.nextPlace){session.favorite.counterpole?.name->session.favorite.originAccentSeed?.let {androidx.compose.ui.graphics.Color(it)}?:scheme.primary;session.favorite.location.name->arrivalColor;else->scheme.primary}
    val summary=assistantTravelSummary(session,now,focus)
    val alert=state.alert?.takeIf {state.status!=PinnedTrackingStatus.PAUSED}
    val imminent=alert!=null
    val mode=LocalWalkingNavigationMode.current;val context=androidx.compose.ui.platform.LocalContext.current
    val walking=if(session.routing.ignoreWalking)null else session.trip.segments.getOrNull(focus.legIndex?:-1)?.takeIf {it.isWalk}
    var navigationError by remember(session.id){mutableStateOf<String?>(null)}
    AppCard(onClick=onOpen,shape=dev.ambivalenton.openv.ui.theme.appCorner(24.dp),
        modifier=modifier.testTag(testTag),
        colors=CardDefaults.cardColors(containerColor=scheme.surfaceContainerHigh),
        // Shadow and background belong to the rounded card itself, never to a square parent.
        elevation=CardDefaults.cardElevation(defaultElevation=3.dp)) {
        Column(Modifier.then(if(expanded) Modifier.fillMaxSize() else Modifier).padding(start=18.dp,end=if(expanded)18.dp else 10.dp,top=8.dp,bottom=12.dp),
            verticalArrangement=Arrangement.spacedBy(if(expanded) 10.dp else 5.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=44.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    FittedText(session.favorite.label,style=t.labelLarge)
                    if(showSource) TransitSourceAttribution(compact=true)
                }
                if(headerActions!=null)headerActions()
                else if(walking!=null)FilledTonalIconButton({navigationError=if(openWalkingNavigation(context,walking,mode).isFailure)tr("Fußnavigation konnte nicht geöffnet werden.")else null},
                    modifier=Modifier.size(42.dp).testTag("pinned-walking-navigation"),shape=CircleShape,
                    colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=scheme.primaryContainer,contentColor=scheme.onPrimaryContainer)) {
                    AppIcon(R.drawable.ic_walk,mode.actionLabel)
                }else Spacer(Modifier.size(42.dp))
                if(headerActions==null && onBubble!=null && dev.ambivalenton.openv.ui.theme.LocalAppSettings.current.pinnedBubble)
                    IconButton(onBubble,Modifier.size(42.dp).testTag("pinned-bubble-button")) {AppIcon(R.drawable.ic_bubble,tr("Als schwebende Reisekarte anzeigen"))}
                if(headerActions==null)IconButton(onRemove,Modifier.size(42.dp).testTag("remove-pinned-card")){AppIcon(R.drawable.ic_close,tr("Reisebegleiter beenden"))}
            }
            val brief = pinnedJourneyBrief(session, focus, now, alert)
            val choices = if (choicePoint(brief)) visibleJourneyChoices(state, now) else emptyList()
            val nextStop = if (expanded && choices.isEmpty() && brief.stopsLeft > 1)
                focus.stops.getOrNull(focus.nextIndex)
                    ?.takeUnless { it.cancelled || it.key in focus.passedStopKeys }
                    ?.let { displayStopName(it.location, it.lineType) }
                    ?.takeUnless { it == brief.place }
                else null
            val body: @Composable ColumnScope.() -> Unit = {
                if (expanded) {
                    // A change of vehicle replaces the clock immediately; updates within one leg settle in place.
                    key(session.id, focus.legIndex, brief.kind, brief.place) {
                        ExpandedPinnedJourneyBrief(brief, nextColor, arrivalColor, now)
                    }
                } else {
                    PinnedJourneyBriefView(brief, nextColor, arrivalColor, expanded = false, now = now)
                }

                val quietStatus = navigationError ?: if (state.status == PinnedTrackingStatus.PAUSED)
                    tr("Reisebegleitung pausiert") else summary.notice?.takeIf { alert == null }
                if (!quietStatus.isNullOrBlank()) Text(quietStatus, Modifier.fillMaxWidth().testTag("card-status"),
                    style = t.bodySmall, color = scheme.onSurfaceVariant)

                if (!expanded && choicePoint(brief)) JourneyChoicesRow(state, choices, expanded = false)
                val early = state.earlyBoarding?.takeIf { onEarlyBoarding != null && it.rideIndex in session.trip.segments.indices }
                if (early != null && onEarlyBoarding != null) {
                    EarlyBoardingQuestion(session.trip.segments[early.rideIndex], onEarlyBoarding)
                }
                val correction = alightingCorrection(session, now)
                if (onCorrectAlighting != null && (correction.offerStillAboard || correction.offerAlighted)) {
                    val actions: @Composable () -> Unit = {
                        if (correction.offerStillAboard) TextButton({ onCorrectAlighting(false) }) { Text(tr("Ich bin noch im Fahrzeug")) }
                        if (correction.offerAlighted) TextButton({ onCorrectAlighting(true) }) { Text(tr("Ich bin ausgestiegen")) }
                    }
                    val group = Modifier.fillMaxWidth().testTag("alighting-correction")
                    if (expanded) Column(group, horizontalAlignment = Alignment.End) { actions() }
                    else Row(group, horizontalArrangement = Arrangement.End) { actions() }
                }

                val ride = session.trip.segments.getOrNull(focus.legIndex ?: -1)
                val askNow = brief.kind == BriefStepKind.BOARD || brief.stage == BriefStage.SOON
                if (expanded && askNow && ride != null && !ride.isWalk && (!focus.boarding || now >= ride.plannedStartTime) &&
                    stationRideKey(ride) !in session.completedRideKeys) {
                    RideFeedbackRow(session, ride)
                }
                if (expanded) {
                    if (choicePoint(brief)) JourneyChoicesRow(state, choices, expanded = true)
                    val shownRides = (if (ride?.isWalk == false) 1 else 0) + (if (brief.next != null) 1 else 0)
                    JourneyRemainingSteps(session, focus.legIndex ?: 0, skipRides = shownRides)
                    JourneyReliabilityLine(session, onlyWhenNotable = true)
                }
            }
            if (expanded) {
                // Keep the facts in the upper part of the card. Long content scrolls between the header
                // and progress, including the controls and any alternate connections.
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 8.dp)
                    .testTag("pinned-journey-body"),
                    verticalArrangement = Arrangement.spacedBy(14.dp, BiasAlignment.Vertical(-.66f)), content = body)
            } else {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(5.dp), content = body)
            }
            nextStop?.let {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    HorizontalDivider(Modifier.padding(bottom = 5.dp), color = scheme.outlineVariant.copy(alpha = .65f))
                    Text(tr("Nächster Halt"), style = t.labelLarge, color = scheme.onSurfaceVariant)
                    FittedText(it, Modifier.testTag("card-upcoming-stop"), style = t.titleMedium, fontWeight = FontWeight.SemiBold)
                }
            }
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                // Build 123: the wave in the mood of the moment (boarding, riding on time or late, walking, tight change …).
                JourneyWave(focus.progress,pinnedWaveMood(session,focus,brief,state.status,imminent,now),
                    Modifier.weight(1f).semantics{contentDescription=tr("Reisefortschritt")})
                if (!imminent || session.underWay(now)) {
                    Spacer(Modifier.width(8.dp))
                    AppIcon(R.drawable.ic_place,null,Modifier.size(18.dp))
                }
            }
        }
    }
}

/**
 * Build 138 · "Schon früher eingestiegen?" – the passenger moves like a vehicle away from the boarding stop while the
 * pinned ride is still ahead. Asked in the card's own words, answered with one tap; nothing changes without an answer.
 */
@Composable internal fun EarlyBoardingQuestion(ride:TripSegment,onAnswer:(Boolean)->Unit) {
    val scheme=MaterialTheme.colorScheme
    Surface(Modifier.fillMaxWidth().testTag("early-boarding-question"),shape=dev.ambivalenton.openv.ui.theme.appCorner(18.dp),
        color=scheme.secondaryContainer,contentColor=scheme.onSecondaryContainer) {
        Column(Modifier.padding(start=14.dp,end=6.dp,top=10.dp,bottom=4.dp)) {
            Text(tr("Schon früher eingestiegen?"),style=MaterialTheme.typography.titleSmall)
            Text(tr("Du scheinst schon unterwegs zu sein, bevor %1\$s um %2\$s abfährt.",ride.lineName,clockTime(ride.effectiveDeparture())),
                style=MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.End) {
                TextButton({onAnswer(false)},Modifier.testTag("early-boarding-no")) {Text(tr("Nein, ich warte noch"))}
                TextButton({onAnswer(true)},Modifier.testTag("early-boarding-yes")) {Text(tr("Ja, ich fahre schon"))}
            }
        }
    }
}
