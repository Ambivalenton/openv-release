// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.repository

import dev.ambivalenton.openv.data.model.*
import kotlinx.coroutines.*

data class AlternativeSearchResult(val query:JourneyQuery,val trip:Trip?,val requests:Int,val incomplete:Boolean,val board:List<Departure> = emptyList(),
    /** Build 117: the reachable connections found, earliest arrival first (at most three). */
    val choices:List<Trip> = emptyList(), val boardReceivedAt: Long? = null)

/** Search current and delayed earlier departures without loading another six-hour window.
 * A departure board supplies targeted planned times; bounded lookback probes fill provider gaps. */
suspend fun TransitRepository.findReachableAlternative(session:PinnedJourneySession,now:() -> Long,presence:DevicePresence?,
    query:JourneyQuery=pinnedRecoveryQuery(session,now(),presence),pauseMillis:Long=600,
    maxRequests:Int=6):AlternativeSearchResult {
    val budget=maxRequests.coerceIn(1,8)
    val found = linkedMapOf<String, Trip>()
    val anchors = linkedSetOf(query.time)
    var calls = 0
    var failures = 0
    var board = emptyList<Departure>()
    var boardReceivedAt: Long? = null
    suspend fun request(anchor:Long,cursor:String?=null):JourneyPage? {
        if(calls>=budget) return null
        if(calls>0) delay(pauseMillis.coerceAtLeast(0))
        calls++
        return try {
            journeyPage(query.copy(time=anchor),cursor).also { page ->
                for (candidate in page.trips) {
                    if (candidate.segments.isEmpty() || samePinnedJourney(candidate, session.trip)) continue
                    val key = historicalIdentity(candidate)
                    if (candidate.fetchedAt >= (found[key]?.fetchedAt ?: Long.MIN_VALUE)) found[key] = candidate
                }
            }
        } catch(e:CancellationException) {throw e} catch(_:Exception) {failures++;null}
    }
    val finished=withTimeoutOrNull(18_000) {
        request(query.time)
        val boardStop = alternativeBoardStop(session, query, now(), presence)
        if (calls < budget - 1 && boardStop != null) {
            delay(pauseMillis.coerceAtLeast(0))
            calls++
            try {
                board = departures(boardStop, 30)
                boardReceivedAt = now()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failures++
            }
        }
        val ready = maxOf(now(), query.time)
        val delayed = board.asSequence().filter { row ->
            !row.delay.cancelled && row.lineType in query.products &&
                row.time >= ready && row.time > row.plannedTime && ready - row.plannedTime <= 6 * 60 * 60_000L
        }.sortedWith(compareBy<Departure> { it.plannedTime >= query.time }.thenBy { it.time })
            .map { (it.plannedTime - 2 * 60_000).coerceAtLeast(0) }.distinct().take(2).toList()
        val times = delayed + listOf(query.time - 15 * 60_000, query.time - 45 * 60_000, query.time - 90 * 60_000)
        for(time in times) {
            if(calls>=budget) break
            if(anchors.add(time)) {
                val page=request(time)
                // A native cursor can expose another simultaneous delayed service on the same page.
                if(!page?.nextCursor.isNullOrBlank() && calls<budget && delayed.contains(time)) request(time,page!!.nextCursor)
            }
        }
        true
    }==true
    // Trip pages stamp their receipt during I/O. Evaluate both freshness and boarding against the
    // clock after those requests, and apply the same confirmed boarding times as the results chart.
    val checkedAt = now()
    val received = boardReceivedAt
    val ranked = found.values.mapNotNull { trip ->
        val live = if (received == null) trip else trip.withBoardDepartures(board, received)
        reachableAssistantAlternative(session, query, live, checkedAt, presence)
    }.sortedWith(compareBy<Trip> {it.effectiveArrival()}.thenBy {it.transfers}
        .thenBy {it.segments.filter {leg->leg.isWalk}.sumOf {leg->leg.endTime-leg.startTime}})
    return AlternativeSearchResult(query,ranked.firstOrNull(),calls,!finished || failures>0,board,ranked.take(3),received)
}

/** Reuse the known station board during a transfer even when routing starts at a GPS coordinate.
 * The journey query still keeps the actual origin and the approach must fit before departure. */
private fun alternativeBoardStop(
    session: PinnedJourneySession, query: JourneyQuery, now: Long, presence: DevicePresence?,
): Location? {
    val originStop = query.origin.takeIf { it.kind == LocationKind.STOP && !it.id.isNullOrBlank() }
    val station = (upcomingAssistantTransfer(session, now) ?: stationArrivalRide(session, now)?.value)?.origin
        ?.takeIf { it.kind == LocationKind.STOP && !it.id.isNullOrBlank() } ?: return originStop
    // The alighting stop and onward boarding stop can have separate boards at the same interchange.
    if (originStop != null) return station
    val fix = currentJourneyGps(presence, now) ?: return null
    return station.takeIf { (distanceMeters(fix.location, it) ?: Double.POSITIVE_INFINITY) <= STATION_ENTER_METERS }
}
