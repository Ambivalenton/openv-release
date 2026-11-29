// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import dev.ambivalenton.openv.data.model.*
import org.junit.Assert.*
import org.junit.Test

/**
 * Build 138 · reported case: an earlier train caught, ten minutes on board, and the assistant still asked to board the
 * pinned one. Coarse fixes in a train or another line towards the same destination escape the strict recognition;
 * the passenger is asked instead ("Schon früher eingestiegen?").
 */
class Build138EarlyBoardingTest {
    private var savedLocale: java.util.Locale = java.util.Locale.getDefault()
    @org.junit.Before fun german() { savedLocale = java.util.Locale.getDefault(); java.util.Locale.setDefault(java.util.Locale.GERMANY) }
    @org.junit.After fun restoreLocale() { java.util.Locale.setDefault(savedLocale) }
    private val t0 = 1_800_000_000_000L
    private val minute = 60_000L
    /** Longitude 8.0 + x at latitude 50 (+ y): 0.01° of longitude is about 715 m, of latitude about 1.1 km. */
    private fun point(x: Double, y: Double = 0.0, name: String = "Ort") = Location(name = name, latitude = 50.0 + y, longitude = 8.0 + x)
    private val home = point(-.006, name = "Wohnung")
    private val a = point(0.0, name = "Hauptbahnhof")
    private val b = point(.015, name = "Stadtgarten")
    private val c = point(.03, name = "Museum")
    private val d = point(.045, name = "Endstation")

    private fun subway(start: Long, line: String = "U47", type: LineType = LineType.SUBWAY, id: String = "u-$start") =
        TripSegment(id, a, d, start, start + 12 * minute, type, line, plannedStartTime = start, plannedEndTime = start + 12 * minute,
            stops = listOf(Stopover(b, start + 4 * minute, start + 4 * minute, plannedArrivalTime = start + 4 * minute, plannedDepartureTime = start + 4 * minute),
                Stopover(c, start + 8 * minute, start + 8 * minute, plannedArrivalTime = start + 8 * minute, plannedDepartureTime = start + 8 * minute)))

    private val plannedDeparture = t0 + 20 * minute
    private fun pinned(): PinnedJourneySession {
        val ride = subway(plannedDeparture)
        val walk = TripSegment("walk", home, a, ride.plannedStartTime - 6 * minute, ride.plannedStartTime - minute, LineType.WALK, "Fußweg", distanceMeters = 430)
        val trip = Trip("pinned", listOf(walk, ride), "TEST", t0)
        return PinnedJourneySession(favorite = Favorite(label = "Ziel", location = d), query = JourneyQuery(home, d, t0), initialTrip = trip, routing = AppSettings())
    }
    private fun fix(location: Location, at: Long, accuracy: Float = 80f) = DevicePresence(location, at, accuracy)

    /** Two coarse fixes (150 m, as often inside a train) on the planned route, 40 s apart, at about 55 km/h – nine
     * minutes before the pinned train. The progress logic drops fixes this coarse. */
    private val onRoute = listOf(fix(point(.012), t0 + 11 * minute, 150f), fix(point(.0205), t0 + 11 * minute + 40_000, 150f))

    @Test fun anEarlierTrainOnThePlannedRouteIsAskedAbout() {
        val now = onRoute.last().capturedAt
        // The strict recognition stays silent with fixes this coarse …
        var s = pinned()
        for (f in onRoute) s = advanceAssistantJourney(s, f, onRoute.filter { it.capturedAt <= f.capturedAt }, null, f.capturedAt)
        assertNull("no automatic decision", confirmedRideDeviation(s, now))
        assertFalse("the ride does not count as boarded yet", s.gpsCursor?.departed == true && gpsCursorLeg(s)?.index == 1)
        // … the softer suspicion asks.
        val suspect = earlyBoardingSuspect(s, onRoute, now)
        assertNotNull(suspect)
        assertEquals(1, suspect!!.rideIndex)
        assertNotNull("on the ride's corridor", suspect.alongMeters)
    }

    @Test fun anotherLineTowardsTheDestinationIsAskedAboutToo() {
        // A kilometre north of the planned line, clearly closer to the destination than the boarding stop.
        val elsewhere = listOf(fix(point(.02, .01), t0 + 11 * minute, 50f), fix(point(.025, .01), t0 + 11 * minute + 30_000, 50f))
        val suspect = earlyBoardingSuspect(pinned(), elsewhere, elsewhere.last().capturedAt)
        assertNotNull(suspect)
        assertNull("off the planned corridor", suspect!!.alongMeters)
    }

    @Test fun walkingStandingOrASingleFixNeverAsks() {
        val walking = listOf(fix(point(.003), t0 + 11 * minute, 20f), fix(point(.0032), t0 + 11 * minute + 30_000, 20f))
        assertNull("walking near the stop", earlyBoardingSuspect(pinned(), walking, walking.last().capturedAt))
        assertNull("one fix is not enough", earlyBoardingSuspect(pinned(), onRoute.takeLast(1), onRoute.last().capturedAt))
        // From the planned departure on, travel on the planned corridor is the pinned train itself: not asked …
        val late = onRoute.map { it.copy(capturedAt = it.capturedAt + 9 * minute) }
        assertNull(earlyBoardingSuspect(pinned(), late, late.last().capturedAt))
        // … off it, towards the destination, still asked shortly after the departure, no longer five minutes later.
        val elsewhere = listOf(fix(point(.02, .01), t0 + 21 * minute, 50f), fix(point(.025, .01), t0 + 21 * minute + 30_000, 50f))
        assertNotNull(earlyBoardingSuspect(pinned(), elsewhere, elsewhere.last().capturedAt))
        val muchLater = elsewhere.map { it.copy(capturedAt = it.capturedAt + 5 * minute) }
        assertNull(earlyBoardingSuspect(pinned(), muchLater, muchLater.last().capturedAt))
        // Two coarse fixes whose jump stays inside their uncertainty.
        val jitter = listOf(fix(point(.012), t0 + 11 * minute, 240f), fix(point(.0165), t0 + 11 * minute + 20_000, 240f))
        assertNull(earlyBoardingSuspect(pinned(), jitter, jitter.last().capturedAt))
        // Away from the destination (another errand) is no early boarding.
        val away = listOf(fix(point(-.02, -.01), t0 + 11 * minute, 30f), fix(point(-.026, -.012), t0 + 11 * minute + 30_000, 30f))
        assertNull(earlyBoardingSuspect(pinned(), away, away.last().capturedAt))
    }

    @Test fun noKeepsThePlanAndStaysQuietForThisRide() {
        val now = onRoute.last().capturedAt
        val suspect = earlyBoardingSuspect(pinned(), onRoute, now)!!
        val declined = declineEarlyBoarding(pinned(), suspect.rideKey, now)
        assertNull(earlyBoardingSuspect(declined, onRoute, now))
        assertNull("the ride is still to be boarded", gpsCursorLeg(declined))
        val later = onRoute.map { it.copy(capturedAt = it.capturedAt + EarlyBoardingPolicy.DECLINE_MILLIS - 9 * minute + 1) }
        // Ten minutes later the planned train has left; the question does not come back for it either.
        assertNull(earlyBoardingSuspect(declined, later, later.last().capturedAt))
    }

    @Test fun yesMarksTheRideAsBoardedAndLooksForAnyServiceFromThatStop() {
        val now = onRoute.last().capturedAt
        val session = pinned()
        val suspect = earlyBoardingSuspect(session, onRoute, now)!!
        val confirmed = confirmEarlyBoarding(session, suspect, now)
        assertEquals("the ride counts as boarded", 1, gpsCursorLeg(confirmed)?.index)
        assertTrue(confirmed.gpsCursor!!.departed)
        assertNull("no boarding instruction any more", resolvedJourneyProgress(confirmed, now, onRoute.last()).boardingLegId)
        assertEquals("Du fährst schon · die frühere Fahrt wird gesucht", assistantNotice(confirmed, now))
        val observation = confirmedRideDeviation(confirmed, now)
        assertNotNull(observation); assertTrue(observation!!.manual)
        // The search starts before the estimated boarding, not at the position's time.
        val query = observedRideQuery(confirmed, observation)!!
        assertTrue("searched from ${query.time}", query.time <= t0 + 8 * minute)
        assertEquals(a, query.origin)
        // A bus of another line from the same stop that passes here now is taken; the pinned train itself is not.
        val bus = Trip("bus", listOf(subway(t0 + 8 * minute, "SB20", LineType.BUS, "sb-1")), "TEST", now)
        val match = matchObservedRide(confirmed, observation, listOf(Trip("same", listOf(subway(plannedDeparture)), "TEST", now), bus))
        assertNotNull(match)
        assertEquals("SB20", match!!.trip.segments.first().lineName)
        val adopted = adoptObservedRide(confirmed, match, now)
        assertTrue(adopted.gpsCursor!!.departed)
        assertTrue(adopted.trip.effectiveArrival() < session.trip.effectiveArrival())
    }

    @Test fun theStrictRecognitionStillRequiresTheSameKindOfVehicle() {
        val observation = RideDeviationObservation("x", RideDeviationKind.EARLIER, t0, t0 + minute, 2, 500.0, b, 20f, -5 * minute)
        assertFalse(observation.manual)
    }
}
