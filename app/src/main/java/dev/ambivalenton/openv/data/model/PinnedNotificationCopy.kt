// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.localization.tr

data class CompactPinnedNotification(val title: String,val text: String)

/**
 * The notification tells the same step as the card: same focus, same projected times, the boarding platform
 * (a changed one as such). Build 170: a carried or local estimate gets the card's "ca." and old live data is
 * named with its receipt time, so the notification never looks more certain than the card.
 */
fun compactPinnedNotification(session:PinnedJourneySession,now:Long,presence:DevicePresence?=session.lastTrackedPresence,
    display:JourneyFocus?=null):CompactPinnedNotification {
    val focus=display?:assistantDisplayFocus(PinnedJourneyState(session=session,presence=presence),now)!!
    val place=pinnedStopLabel(focus,session.trip).first
    val approximate=if(focusTimeApproximate(session,focus,now))tr("ca.")+" " else ""
    val earlier = earlierConnectionAlert(session, now, presence)?.let { "${it.title} · ${it.message}" }.orEmpty()
    return CompactPinnedNotification(focus.line.ifBlank {session.favorite.label}+" · "+place,
        listOf(earlier,focus.heading(),tr("%1\$s %2\$s",focus.timeLabel,approximate+clockTime(focus.nextTime)),
            nextBoardingInstruction(session,focus),assistantStepDetail(focus),focus.delay.orEmpty(),
            staleRealtimeSince(session,now)?.let {tr("Live-Stand %1\$s",clockTime(it))}.orEmpty())
            .filter {it.isNotBlank()}.joinToString(" · "))
}

/** The projected event behind the focus time (a ride's departure or arrival, or the final arrival) is an estimate. */
internal fun focusTimeApproximate(session:PinnedJourneySession,focus:JourneyFocus,now:Long):Boolean {
    val projection=projectSessionTimes(session,now)
    val events=listOf(projection.finalArrival)+projection.legs.flatMap {listOf(it.departure,it.arrival)}
    return events.firstOrNull {it.time==focus.nextTime}?.approximate==true
}
