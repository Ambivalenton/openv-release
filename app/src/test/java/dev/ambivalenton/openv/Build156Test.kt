// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.location.CurrentPositionSource
import dev.ambivalenton.openv.ui.components.SteadyWave
import dev.ambivalenton.openv.ui.components.WAVE_MOOD_HOLD_MILLIS
import dev.ambivalenton.openv.ui.components.WaveMood
import dev.ambivalenton.openv.ui.components.steadyWaveMood
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Build 156 · 1.2.3.4: the wave never shows the internal estimate flickering against the live data (weighted mean +
 * steady mood), a missed boarding is followed at once by the best connection from where the passenger is, and
 * alighting and arrival are recognised without detected steps.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class Build156Test {
    private var savedLocale: java.util.Locale = java.util.Locale.getDefault()
    @org.junit.Before fun german() { savedLocale = java.util.Locale.getDefault(); java.util.Locale.setDefault(java.util.Locale.GERMANY) }
    @org.junit.After fun restoreLocale() { java.util.Locale.setDefault(savedLocale) }

    private val t0 = 1_800_000_000_000L
    private val minute = 60_000L
    /** Longitude 8.0 + x at latitude 50: 0.01° is about 715 m. */
    private fun point(x: Double, name: String = "Ort", id: String? = null) = Location(name = name, id = id, latitude = 50.0, longitude = 8.0 + x)
    private val a = point(0.0, "Hauptbahnhof", "a")
    private val b = point(.015, "Stadtgarten", "b")
    private val c = point(.03, "Museum", "c")
    private val d = point(.045, "Endstation", "d")
    private fun fix(location: Location, at: Long, speed: Float? = 0f, accuracy: Float = 15f) = DevicePresence(location, at, accuracy, speed)

    // ---- the wave: a weighted mean, then a steady mood ----

    @Test fun smallDeviationsKeepTheLiveTimeLargeOnesLetTheLocationLead() {
        val live = t0 + 30 * minute
        val threshold = 2 * minute
        // Up to the position uncertainty the live data weigh 85 %.
        assertEquals(live + 18_000, blendedArrival(live, live + 2 * minute, threshold, true))
        // Far apart (8 min and more beyond it) the location weighs 85 %.
        assertEquals(live + 8_500 * 60, blendedArrival(live, live + 10 * minute, threshold, true))
        // Continuous in between: no limit where the shown time could jump.
        var previous = live
        for (seconds in 0..900 step 5) {
            val shown = blendedArrival(live, live + seconds * 1000L, threshold, true)
            assertTrue("monotone at $seconds s", shown >= previous)
            assertTrue("no jump at $seconds s", shown - previous <= 10_000)
            previous = shown
        }
        // A live prognosis is never made earlier by the own estimate.
        assertEquals(live, blendedArrival(live, live - 6 * minute, threshold, false))
    }

    @Test fun aSlightInternalDelayAgainstPunctualLiveDataStaysInvisible() {
        val live = t0 + 30 * minute
        val threshold = 2 * minute
        var held: LocalArrivalHold? = null
        // The own estimate wavers between on time and three minutes late (GPS on a train): nothing of it is shown.
        for ((i, local) in listOf(0L, 150_000L, 60_000L, 180_000L, 30_000L, 170_000L).withIndex()) {
            held = decideLocalArrivalHold(held, "k", live + local, live, threshold, false, t0 + i * 10_000L)
            assertNull("shown at step $i", held.time)
        }
        // A real, large delay is shown – as the weighted mean, never as the raw estimate.
        held = decideLocalArrivalHold(held, "k", live + 10 * minute, live, threshold, false, t0 + minute)
        assertEquals(live + 8_500 * 60, held.time)
        // Small wobbles around it do not move it.
        held = decideLocalArrivalHold(held, "k", live + 9 * minute, live, threshold, false, t0 + 2 * minute)
        assertEquals(live + 8_500 * 60, held.time)
    }

    @Test fun theWaveDoesNotFlipBetweenGreenAndAmber() {
        var steady: SteadyWave? = null
        var shown = mutableListOf<WaveMood>()
        // Every ten seconds the mood candidate flips: the wave keeps its first colour.
        for (i in 0..20) {
            steady = steadyWaveMood(steady, if (i % 2 == 0) WaveMood.RIDING else WaveMood.RIDING_LATE, t0 + i * 10_000L)
            shown += steady.shown
        }
        assertTrue(shown.toString(), shown.all { it == WaveMood.RIDING })
        // A delay that holds for a minute is shown.
        val start = t0 + 300_000
        steady = steadyWaveMood(steady, WaveMood.RIDING_LATE, start)
        assertEquals(WaveMood.RIDING, steady.shown)
        steady = steadyWaveMood(steady, WaveMood.RIDING_LATE, start + WAVE_MOOD_HOLD_MILLIS)
        assertEquals(WaveMood.RIDING_LATE, steady.shown)
        // Real events show at once.
        assertEquals(WaveMood.DISRUPTED, steadyWaveMood(steady, WaveMood.DISRUPTED, start + WAVE_MOOD_HOLD_MILLIS + 1).shown)
        assertEquals(WaveMood.BOARD_NOW, steadyWaveMood(SteadyWave(WaveMood.WAITING, WaveMood.WAITING, start), WaveMood.BOARD_NOW, start + 1).shown)
    }

    // ---- missed boarding ----

    private fun bus(id: String, from: Location, to: Location, start: Long, minutes: Int, line: String, realtime: Boolean = true) =
        TripSegment(id, from, to, start, start + minutes * minute, LineType.BUS, line, plannedStartTime = start, plannedEndTime = start + minutes * minute,
            delay = if (realtime) DelayInfo(departureSeconds = 0, arrivalSeconds = 0) else DelayInfo(),
            stops = listOf(Stopover(b, start + minutes * minute / 3, start + minutes * minute / 3), Stopover(c, start + 2 * minutes * minute / 3, start + 2 * minutes * minute / 3)),
            realtimeDeparture = realtime, departureSource = if (realtime) TimeSource.PROGNOSIS else TimeSource.PLANNED,
            arrivalSource = if (realtime) TimeSource.PROGNOSIS else TimeSource.PLANNED)

    private val departure = t0 + 10 * minute
    private val pinnedTrip = Trip("pinned", listOf(bus("b1", a, d, departure, 15, "B1")), "TEST", t0, refreshToken = "token")
    private val query = JourneyQuery(point(-.02, "Wohnung"), d, t0)
    private fun session(trip: Trip = pinnedTrip) = PinnedJourneySession(favorite = Favorite(label = "Ziel", location = d), query = query,
        initialTrip = trip, routing = AppSettings())
    private val away = point(-.02, "Weg")

    @Test fun farFromTheStopAfterTheDepartureTheBusIsMissed() {
        val s = session()
        assertNull("the bus may still be there", missedBoardingRide(s, departure + 30_000, fix(away, departure + 30_000)))
        assertEquals(0, missedBoardingRide(s, departure + 70_000, fix(away, departure + 70_000))?.index)
        // Riding along its own route in a vehicle is a ride under way (perhaps the next bus of the line), not a miss.
        val riding = s.copy(movement = JourneyMovementState(JourneyMovementMode.VEHICLE, 9f, departure + 70_000))
        assertNull(missedBoardingRide(riding, departure + 70_000, fix(point(.02), departure + 70_000, 9f)))
        // Without a forecast six minutes must pass – a late bus may still come.
        val planned = session(Trip("p", listOf(bus("b1", a, d, departure, 15, "B1", realtime = false)), "TEST", t0))
        assertNull(missedBoardingRide(planned, departure + 3 * minute, fix(away, departure + 3 * minute)))
        assertEquals(0, missedBoardingRide(planned, departure + 7 * minute, fix(away, departure + 7 * minute))?.index)
    }

    @Test fun theNewSearchStartsWhereThePassengerIsNotAtTheMissedBusDestination() {
        val at = departure + 90_000
        val missed = session().copy(missedBoarding = MissedBoardingObservation(stationRideKey(pinnedTrip.segments[0]), at, at, 1))
        // By the timetable the bus is under way; it was missed, so nobody is riding it.
        assertNull(assistantCurrentRide(missed, at))
        val recovery = pinnedRecoveryQuery(missed, at, fix(away, at))
        assertTrue(recovery.origin.toString(), (distanceMeters(recovery.origin, away) ?: 1e9) < 1.0)
        assertEquals(d, recovery.destination)
    }

    private inner class Positions : CurrentPositionSource {
        var presence: DevicePresence? = null
        override fun hasPermission() = true
        override val lastPresence: DevicePresence? get() = presence
        override val continuousTracking = true
        override suspend fun current(): Location = presence!!.location
    }

    private val nearStop = point(-.017, "Am Weg", "e")
    private inner class Engine(val clock: () -> Long) : TransitRepository {
        override val name = "Test"
        var searches = 0
        override suspend fun locations(query: String) = emptyList<Location>()
        override suspend fun nearby(latitude: Double, longitude: Double, radiusMeters: Int) = emptyList<Location>()
        override suspend fun departures(stop: Location) = emptyList<Departure>()
        override suspend fun refresh(trip: Trip): Trip = pinnedTrip.copy(fetchedAt = clock())
        override suspend fun journeyPage(query: JourneyQuery, cursor: String?): JourneyPage {
            searches++
            val now = clock()
            val walk = TripSegment("w", query.origin, nearStop, now, now + 3 * minute, LineType.WALK, "Fußweg", distanceMeters = 215)
            val ride = bus("b2", nearStop, d, now + 8 * minute, 25, "B2")
            return JourneyPage(listOf(Trip("alt", listOf(walk, ride), "TEST", now)))
        }
    }

    @Test fun aConfirmedMissedBoardingReplacesTheJourneyAtOnce() = runTest {
        var clock = departure + 90_000
        val positions = Positions()
        val engine = Engine { clock }
        val controller = PinnedJourneyController(RuntimeEnvironment.getApplication(), { engine }, positions, now = { clock })
        controller.close()
        controller.pin(Favorite(label = "Ziel", location = d), query, pinnedTrip, AppSettings())
        positions.presence = fix(away, clock)
        controller.refreshOnce()
        // First observation: searched at once, not yet replaced.
        assertNotNull(controller.state.value.session!!.missedBoarding)
        assertEquals("B1", controller.state.value.session!!.trip.segments.single { !it.isWalk }.lineName)
        assertTrue(engine.searches > 0)
        val before = controller.state.value.session!!
        // Confirmed by a second fresh check 25 s later: the new connection takes over without a tap.
        clock += 25_000
        positions.presence = fix(away, clock)
        controller.refreshOnce()
        val after = controller.state.value.session!!
        assertNotEquals(before.id, after.id)
        assertEquals("B2", after.trip.segments.first { !it.isWalk }.lineName)
        assertNull(after.missedBoarding)
        assertEquals(query, after.query)
        assertTrue(after.assistantNotice?.message.orEmpty(), after.assistantNotice?.message.orEmpty().startsWith("Nicht eingestiegen"))
        // The old journey stays restorable.
        assertTrue(controller.recoverable.value.any { samePinnedJourney(it.session.trip, pinnedTrip) })
        controller.close()
    }

    // ---- alighting and arrival ----

    @Test fun standingStillAtTheAlightingStopEndsTheRideWithoutSteps() {
        val start = t0
        val first = bus("r1", a, d, start, 12, "R1")
        val track = point(.046, "Gleis 4")
        val walk = TripSegment("walk", d, track, start + 13 * minute, start + 15 * minute, LineType.WALK, "Fußweg", distanceMeters = 80)
        val second = TripSegment("r2", track, point(.08, "Ziel"), start + 18 * minute, start + 26 * minute, LineType.BUS, "R2",
            plannedStartTime = start + 18 * minute, plannedEndTime = start + 26 * minute)
        val trip = Trip("t", listOf(first, walk, second), "TEST", start)
        val total = journeyStopDistances(first, focusStops(trip).filter { it.legId == "0:r1" }).last()
        val s = session(trip).copy(gpsCursor = GpsRouteCursor(stationRideKey(first), 0, total - 50, true, start + 12 * minute),
            activeLegAnchor = ActiveJourneyAnchor(stationRideKey(first), 0, start))
        val platform = point(.0452)
        val at = start + 14 * minute
        val earlier = fix(platform, at - 20_000, .2f)
        val now = fix(platform, at, .1f)
        // Too early: the bus is only just due – standing still may be a stop on the way.
        val due = advanceGpsJourney(s, now.copy(capturedAt = start + 12 * minute + 20_000), listOf(earlier.copy(capturedAt = start + 12 * minute),
            now.copy(capturedAt = start + 12 * minute + 20_000)), start + 12 * minute + 20_000)
        assertEquals(0, gpsCursorLeg(due)?.index)
        val after = advanceGpsJourney(s, now, listOf(earlier, now), at)
        assertEquals("the ride is over", 1, gpsCursorLeg(after)?.index)
        assertTrue(stationRideKey(first) in after.completedRideKeys)
    }

    @Test fun ridingTheNextTrainAfterAnUnnoticedTransferMovesTheCursorOn() {
        val start = t0
        val first = TripSegment("r1", point(-.03), a, start, start + 10 * minute, LineType.BUS, "R1")
        val walk = TripSegment("walk", a, point(.0005, "Gleis 2"), start + 10 * minute, start + 12 * minute, LineType.WALK, "Fußweg", distanceMeters = 40)
        val second = TripSegment("r2", point(.0005, "Gleis 2"), d, start + 14 * minute, start + 30 * minute, LineType.REGIONAL, "RE2",
            plannedStartTime = start + 14 * minute, plannedEndTime = start + 30 * minute,
            stops = listOf(Stopover(b, start + 19 * minute, start + 19 * minute), Stopover(c, start + 24 * minute, start + 24 * minute)))
        val trip = Trip("t", listOf(first, walk, second), "TEST", start)
        val s = session(trip).copy(gpsCursor = GpsRouteCursor(stationRideKey(first), 0, 1_400.0, true, start + 9 * minute),
            movement = JourneyMovementState(JourneyMovementMode.VEHICLE, 15f, start + 17 * minute))
        val fixes = (0..2).map { k -> fix(point(.012 + k * .001), start + 17 * minute + k * 5_000, 15f, 10f) }
        var next = s
        for (k in fixes.indices) next = advanceGpsJourney(next, fixes[k], fixes.take(k + 1), fixes[k].capturedAt)
        assertEquals(2, gpsCursorLeg(next)?.index)
        assertTrue(next.gpsCursor!!.departed)
        assertTrue(stationRideKey(first) in next.completedRideKeys)
    }

    @Test fun arrivalIsConfirmedAtTheDoorEvenWhenTheCursorLagsBehind() {
        val start = t0
        val ride = bus("r1", a, c, start, 12, "R1")
        val home = point(.0313, "Zuhause")
        val walk = TripSegment("walk", c, home, start + 12 * minute, start + 15 * minute, LineType.WALK, "Fußweg", distanceMeters = 90)
        val trip = Trip("t", listOf(ride, walk), "TEST", start)
        // No steps were detected at the stop: the cursor still stands on the ride.
        val s = PinnedJourneySession(favorite = Favorite(label = "Zuhause", location = home), query = JourneyQuery(point(-.03), home, start),
            initialTrip = trip, routing = AppSettings()).copy(gpsCursor = GpsRouteCursor(stationRideKey(ride), 0, 2_000.0, true, start + 11 * minute),
            leftDestinationFence = true)
        val at = start + 16 * minute
        // Indoors: 55 m accuracy, within the 100 m fence of the address.
        val fixes = listOf(fix(point(.03125), at - 10_000, .3f, 40f), fix(point(.0313), at, .2f, 40f))
        assertEquals(ArrivalPhase.CONFIRMED, pinnedArrivalPhase(s, at, fixes))
        // Before the ride has even left, being near the destination proves nothing.
        assertEquals(ArrivalPhase.TRACKING, pinnedArrivalPhase(s.copy(trip = trip), start - minute, fixes.map { it.copy(capturedAt = start - minute) }))
    }
}
