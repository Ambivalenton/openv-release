// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.localization.tr
import kotlinx.serialization.Serializable

/*
 * Build 138 · "Schon früher eingestiegen?"
 *
 * Reported case: the passenger caught an earlier train, had been riding for ten minutes, and the assistant still asked
 * them to board the pinned one. The automatic recognition (RideTimingDeviation.kt) is deliberately strict – an accurate
 * fix on the planned ride's own corridor, the same kind of vehicle – and stays silent with the coarse fixes typical
 * inside a train or on another line towards the same destination.
 *
 * This is the softer, correctable step in between (a suspicion, never a decision): while the pinned ride is still
 * ahead (or just due, then only off its corridor), two fixes at least 15 s apart – also coarse ones up to 250 m, which
 * the progress logic drops – show vehicle travel clearly away from its boarding stop: on that ride's corridor, or
 * clearly closer to the destination than the boarding stop is. Then the passenger is asked, like
 * "Ich bin noch im Fahrzeug". "Ja" turns the observation into a confirmed deviation (the ride counts as boarded at
 * once, and the provider is asked for the service that passes this position now – any line from that stop); "Nein"
 * keeps the plan and stays quiet for this ride for ten minutes. Walking, standing or a single outlier never ask.
 */

@Serializable data class EarlyBoardingDecline(val rideKey: String, val until: Long)

object EarlyBoardingPolicy {
    /** Until this close to the pinned departure any vehicle travel away from the stop counts … */
    const val AHEAD_MILLIS = 60_000L
    /** … afterwards, up to this long after it, only travel off the pinned ride's corridor (on it, the usual logic decides). */
    const val LATE_MILLIS = 5 * 60_000L
    /** Fixes inside a train are often coarse; the progress logic drops them above 100 m. Asking may use them. */
    const val MAX_ACCURACY_METERS = 250f
    const val MIN_AWAY_METERS = 600.0
    const val MIN_ALONG_METERS = 300.0
    /** On another route: this much closer to the destination than the boarding stop is. */
    const val MIN_GAIN_METERS = 400.0
    /** Average between two fixes; walking and cycling stay below. */
    const val VEHICLE_SPEED = 5.0
    const val SPACING_MILLIS = 15_000L
    const val WINDOW_MILLIS = 120_000L
    const val DECLINE_MILLIS = 10 * 60_000L
    /** Typical average speed of a local vehicle, for the boarding estimate off the planned route. */
    const val ESTIMATE_SPEED = 9.0
}

data class EarlyBoardingSuspect(val rideIndex: Int, val rideKey: String, val fix: DevicePresence, val alongMeters: Double?)

/** The next ride the GPS has not seen boarded yet. */
private fun nextUnboardedRide(session: PinnedJourneySession): IndexedValue<TripSegment>? {
    val ride = session.trip.segments.withIndex().firstOrNull { (_, leg) ->
        !leg.isWalk && !leg.delay.cancelled && stationRideKey(leg) !in session.completedRideKeys } ?: return null
    return ride.takeUnless { session.gpsCursor?.departed == true && gpsCursorLeg(session)?.index == ride.index }
}

/** Where along [ride] the fix lies, if it is inside the ride's corridor. */
private fun alongRide(session: PinnedJourneySession, ride: IndexedValue<TripSegment>, fix: DevicePresence): Double? {
    val stops = rideStops(session.trip, ride.index)
    if (stops.size < 2) return null
    val projection = projectOntoJourneyLeg(ride.value, stops, fix.location) ?: return null
    return projection.along.takeIf { projection.cross <= rideCorridorMeters(ride.value, stops, fix.accuracyMeters) }
}

fun earlyBoardingSuspect(session: PinnedJourneySession, observations: List<DevicePresence>, now: Long): EarlyBoardingSuspect? {
    if (session.usesServerProgress) return null
    val ride = nextUnboardedRide(session) ?: return null
    val key = stationRideKey(ride.value)
    val untilDeparture = ride.value.effectiveDeparture() - now
    if (untilDeparture < -EarlyBoardingPolicy.LATE_MILLIS) return null
    val nearDeparture = untilDeparture < EarlyBoardingPolicy.AHEAD_MILLIS
    if (session.earlyBoardingDeclined?.let { it.rideKey == key && now < it.until } == true) return null
    // The strict recognition already holds this ride: nothing to ask.
    if (confirmedRideDeviation(session, now)?.rideKey == key) return null
    val fixes = observations.filter { now - it.capturedAt in 0..EarlyBoardingPolicy.WINDOW_MILLIS && it.location.hasCoordinates &&
        it.accuracyMeters.isFinite() && it.accuracyMeters in 0f..EarlyBoardingPolicy.MAX_ACCURACY_METERS }.sortedBy { it.capturedAt }
    val last = fixes.lastOrNull() ?: return null
    val earlier = fixes.lastOrNull { last.capturedAt - it.capturedAt >= EarlyBoardingPolicy.SPACING_MILLIS } ?: return null
    val origin = ride.value.origin
    val destination = session.trip.segments.lastOrNull()?.destination ?: session.query.destination
    val originToDestination = distanceMeters(origin, destination)
    fun away(fix: DevicePresence): Boolean {
        val distance = distanceMeters(fix.location, origin) ?: return false
        if (distance < maxOf(EarlyBoardingPolicy.MIN_AWAY_METERS, fix.accuracyMeters * 3.0)) return false
        val along = alongRide(session, ride, fix)
        if (nearDeparture && along != null) return false
        if (along != null && along >= EarlyBoardingPolicy.MIN_ALONG_METERS) return true
        val closer = originToDestination?.let { full -> distanceMeters(fix.location, destination)?.let { full - it } }
        return closer != null && closer >= EarlyBoardingPolicy.MIN_GAIN_METERS
    }
    if (!away(earlier) || !away(last)) return null
    val seconds = (last.capturedAt - earlier.capturedAt) / 1000.0
    val moved = distanceMeters(earlier.location, last.location) ?: return null
    // Coarse fixes can fake a jump: the distance has to exceed both their uncertainties clearly.
    if (moved / seconds < EarlyBoardingPolicy.VEHICLE_SPEED || moved < maxOf(250.0, 1.5 * (earlier.accuracyMeters + last.accuracyMeters))) return null
    // Still leaving the boarding stop, not coming back to it.
    val before = distanceMeters(earlier.location, origin) ?: return null
    val after = distanceMeters(last.location, origin) ?: return null
    if (after <= before) return null
    return EarlyBoardingSuspect(ride.index, key, last, alongRide(session, ride, last))
}

/** "Nein, ich warte noch": the plan stays; this ride is not asked about again for a while. */
fun declineEarlyBoarding(session: PinnedJourneySession, rideKey: String, now: Long): PinnedJourneySession =
    session.copy(earlyBoardingDeclined = EarlyBoardingDecline(rideKey, now + EarlyBoardingPolicy.DECLINE_MILLIS))

/**
 * "Ja, ich fahre schon": the ride counts as boarded now, and a confirmed, manual EARLIER observation asks the provider
 * for the service that passes this position at this time (see [matchObservedRide]). Its departure is estimated from
 * the timetable along the ride or, off the planned route, from the distance travelled.
 */
fun confirmEarlyBoarding(session: PinnedJourneySession, suspect: EarlyBoardingSuspect, now: Long): PinnedJourneySession {
    val ride = session.trip.segments.getOrNull(suspect.rideIndex)?.takeIf { stationRideKey(it) == suspect.rideKey } ?: return session
    val stops = rideStops(session.trip, suspect.rideIndex)
    val fix = suspect.fix
    val along = suspect.alongMeters
    val travelled = along?.let { a -> plannedTimeAlong(ride, stops, a)?.let { it - ride.plannedStartTime } }
        ?: distanceMeters(ride.origin, fix.location)?.let { (it / EarlyBoardingPolicy.ESTIMATE_SPEED * 1000).toLong() } ?: 0L
    val boardedAt = fix.capturedAt - travelled.coerceAtLeast(0)
    val observation = RideDeviationObservation(suspect.rideKey, RideDeviationKind.EARLIER, boardedAt, fix.capturedAt, 2,
        along ?: 0.0, fix.location, fix.accuracyMeters, fix.capturedAt - (along?.let { expectedVehicleTimeAlong(ride, stops, it) } ?: ride.effectiveDeparture()),
        manual = true)
    val legKey = journeyLegKey(suspect.rideIndex, ride)
    val distances = journeyStopDistances(ride, stops)
    val passed = session.gpsCursor?.passedStopKeys.orEmpty() +
        focusStops(session.trip).filter { it.legId.substringBefore(':').toIntOrNull()?.let { i -> i < suspect.rideIndex } == true }.map { it.key } +
        (if (along == null) emptyList() else stops.filterIndexed { i, _ -> i < stops.lastIndex && (distances.getOrNull(i) ?: Double.MAX_VALUE) + 35.0 < along }.map { it.key })
    return session.copy(rideDeviation = observation, earlyBoardingDeclined = null,
        gpsCursor = GpsRouteCursor(legKey, suspect.rideIndex, along ?: 0.0, true, fix.capturedAt, passed.take(256).toSet()),
        completedRideKeys = session.completedRideKeys + session.trip.segments.take(suspect.rideIndex).filterNot { it.isWalk }.map(::stationRideKey),
        // The passenger's answer confirms riding at this position. Inside a train the fix is often coarser than the
        // progress logic accepts; as the remembered position its uncertainty is capped at that limit, so a signal gap
        // replays this place on the ride – not the boarding stop, which would ask to board again.
        stationArrival = null, missedBoarding = null, lastTrackedPresence = fix.copy(accuracyMeters = fix.accuracyMeters.coerceAtMost(100f)),
        activeLegAnchor = ActiveJourneyAnchor(legKey, suspect.rideIndex, now),
        assistantNotice = AssistantNotice(tr("Du fährst schon · die frühere Fahrt wird gesucht"), now))
}
