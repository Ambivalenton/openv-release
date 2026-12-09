// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.location.CurrentPositionSource
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@OptIn(ExperimentalCoroutinesApi::class)
class PinnedJourneyControllerTest {
    private val now = 1_800_000_000_000L
    private val a = Location("Start", "a", 51.5, 7.2, "Test")
    private val b = Location("Ziel", "b", 51.6, 7.3, "Test")
    private val trip = Trip("original", listOf(TripSegment("leg", a, b, now + 600_000,
        now + 1_200_000, LineType.BUS, "312")), "Test", now, refreshToken = "token")
    private val favorite = Favorite("favorite", "Zuhause", b)
    private val query = JourneyQuery(a, b, now)
    private val positions = object : CurrentPositionSource {
        override fun hasPermission() = false
        override val lastPresence: DevicePresence? = null
        override suspend fun current(): Location = error("Location was not granted")
    }
    private open class Engine(private val original: Trip) : TransitRepository {
        override val name = "Test"
        var refreshes = 0
        var pages = 0
        var fail = false
        var response: suspend (JourneyQuery) -> List<Trip> = { listOf(original) }
        override suspend fun locations(query: String) = emptyList<Location>()
        override suspend fun nearby(latitude: Double, longitude: Double, radiusMeters: Int) = emptyList<Location>()
        override suspend fun departures(stop: Location) = emptyList<Departure>()
        override suspend fun journeyPage(query: JourneyQuery, cursor: String?): JourneyPage {
            pages++
            return JourneyPage(response(query))
        }
        override suspend fun refresh(trip: Trip): Trip {
            refreshes++
            if (fail) throw java.io.IOException("offline")
            return original.copy(fetchedAt = original.fetchedAt + 1_000)
        }
    }

    @Test fun savedJourneySurvivesControllerRecreationAndCloseRemovesIt() = runTest {
        val context = RuntimeEnvironment.getApplication()
        val engine = Engine(trip)
        val controller = PinnedJourneyController(context, { engine }, positions, now = { now })
        controller.close()
        controller.pin(favorite, query, trip, AppSettings())
        controller.refreshOnce()
        val restored = PinnedJourneyController(context, { engine }, positions, now = { now })
        restored.restore()
        assertEquals(controller.state.value.session, restored.state.value.session)
        assertEquals(PinnedTrackingStatus.PAUSED, restored.state.value.status)
        restored.close()
        val empty = PinnedJourneyController(context, { engine }, positions)
        empty.restore()
        assertNull(empty.state.value.session)
    }

    @Test fun unavailableLiveDataNeverReplacesThePinnedVehicleWithAnUnrelatedSearchResult() = runTest {
        val engine = Engine(trip).apply { fail = true }
        val controller = PinnedJourneyController(RuntimeEnvironment.getApplication(), { engine }, positions, now = { now })
        controller.close()
        controller.pin(favorite, query, trip, AppSettings())
        controller.refreshOnce()
        assertEquals(trip, controller.state.value.session!!.trip)
        assertEquals(now, controller.state.value.session!!.lastSuccessAt)
        assertNull(controller.state.value.error)
        controller.close()
    }

    @Test fun closingDuringAnInFlightRefreshCannotResurrectTheJourney() = runTest {
        val pending = CompletableDeferred<Trip>()
        val entered = CompletableDeferred<Unit>()
        val engine = object : Engine(trip) {
            override suspend fun refresh(trip: Trip): Trip { entered.complete(Unit); return pending.await() }
        }
        val controller = PinnedJourneyController(RuntimeEnvironment.getApplication(), { engine }, positions, now = { now })
        controller.close()
        controller.pin(favorite, query, trip, AppSettings())
        val refresh = launch { controller.refreshOnce() }
        entered.await()
        controller.close()
        pending.complete(trip)
        refresh.join()
        assertNull(controller.state.value.session)
        assertFalse(controller.hasSession)
    }

    @Test fun efaFallbackMatchesTheOriginalChainAndOffersAnAlternativeWithoutSilentlyReplacingIt() = runTest {
        val efa = trip.copy(refreshToken = null,segments=trip.segments.map {it.copy(startTime=now+299_000,plannedStartTime=now+299_000)})
        val cancelled = efa.copy(id = "changed-provider-id", segments = efa.segments.map {
            it.copy(delay = DelayInfo(cancelled = true))
        })
        val alternative = efa.copy(id = "alternative", segments = efa.segments.map {
            it.copy(id = "alt", lineName = "390", startTime = now + 900_000,
                plannedStartTime = now + 900_000, endTime = now + 1_500_000)
        })
        val engine = Engine(efa).apply {
            response = { if (pages == 1) listOf(alternative, cancelled) else listOf(alternative) }
        }
        val controller = PinnedJourneyController(RuntimeEnvironment.getApplication(), { engine }, positions, now = { now })
        controller.close()
        controller.pin(favorite, query, efa, AppSettings())
        controller.refreshOnce()
        val before = controller.state.value.session!!
        assertTrue(before.trip.cancelled)
        assertEquals("312", before.trip.segments.single().lineName)
        assertEquals(alternative, before.alternative)
        controller.adoptAlternative()
        val after = controller.state.value.session!!
        assertNotEquals(before.id, after.id)
        assertEquals(alternative, after.trip)
        assertNull(after.alternative)
        controller.close()
    }

    @Test fun pollingStartsEveryMinuteEvenIfTheProviderTakesFiveSeconds() = runTest {
        val engine = object : Engine(trip) {
            override suspend fun refresh(trip: Trip): Trip { refreshes++; delay(5_000); return trip }
        }
        val controller = PinnedJourneyController(RuntimeEnvironment.getApplication(), { engine }, positions,
            now = { now + testScheduler.currentTime }, elapsed = { testScheduler.currentTime }, ioDispatcher = StandardTestDispatcher(testScheduler))
        controller.close()
        controller.pin(favorite, query, trip, AppSettings())
        val tracking = launch { controller.track() }
        // Let real atomic file I/O finish before advancing the virtual service clock.
        while (engine.refreshes == 0) { runCurrent(); yield() }
        advanceTimeBy(59_999); runCurrent()
        assertEquals(1, engine.refreshes)
        advanceTimeBy(1); runCurrent()
        assertEquals(2, engine.refreshes)
        tracking.cancelAndJoin()
        controller.close()
    }
    @Test fun minimizedSessionSurvivesRestartAndCanReopenWithoutChangingIdentity() = runTest {
        val context=RuntimeEnvironment.getApplication()
        val engine=Engine(trip)
        val controller=PinnedJourneyController(context,{engine},positions,now={now})
        controller.close();controller.pin(favorite,query,trip,AppSettings())
        val id=controller.state.value.session!!.id
        assertTrue(controller.focusIsOpen)
        controller.setMinimized(true)
        assertFalse(controller.focusIsOpen)
        val restored=PinnedJourneyController(context,{engine},positions,now={now})
        restored.restore()
        assertTrue(restored.state.value.session!!.minimized)
        assertEquals(id,restored.state.value.session!!.id)
        restored.setMinimized(false)
        assertFalse(restored.state.value.session!!.minimized)
        assertTrue(restored.focusIsOpen)
        assertEquals(id,restored.state.value.session!!.id)
        restored.close()
    }

    @Test fun minimizingDuringRefreshCannotBeOverwrittenByTheNetworkResponse() = runTest {
        val entered=CompletableDeferred<Unit>();val pending=CompletableDeferred<Trip>()
        val engine=object : Engine(trip) {
            override suspend fun refresh(trip: Trip): Trip { entered.complete(Unit);return pending.await() }
        }
        val context=RuntimeEnvironment.getApplication()
        val controller=PinnedJourneyController(context,{engine},positions,now={now})
        controller.close();controller.pin(favorite,query,trip,AppSettings())
        val refresh=launch { controller.refreshOnce() };entered.await()
        controller.setMinimized(true);pending.complete(trip);refresh.join()
        assertTrue(controller.state.value.session!!.minimized)
        val restored=PinnedJourneyController(context,{engine},positions,now={now})
        restored.restore();assertTrue(restored.state.value.session!!.minimized);restored.close()
    }

    @Test fun staleRemovalConfirmationCannotDeleteAReplacementSession() = runTest {
        val controller=PinnedJourneyController(RuntimeEnvironment.getApplication(),{Engine(trip)},positions,now={now})
        controller.close();controller.pin(favorite,query,trip,AppSettings())
        val old=controller.state.value.session!!.id
        val replacement=trip.copy(id="replacement",segments=trip.segments.map {it.copy(lineName="391")})
        controller.pin(favorite,query,replacement,AppSettings())
        assertFalse(controller.close(old))
        assertNotNull(controller.state.value.session)
        assertTrue(controller.close(controller.state.value.session!!.id))
        assertNull(controller.state.value.session)
    }

    @Test fun anAlternativeReceivedDuringTheRequestIsFreshWhenItIsEvaluated() = runTest {
        var clock = now
        val faster = trip.copy(id = "faster", segments = listOf(
            TripSegment("fast-leg", a, b, now + 720_000L, now + 960_000L, LineType.BUS, "391"),
        ))
        val engine = object : Engine(trip) {
            override suspend fun journeyPage(query: JourneyQuery, cursor: String?): JourneyPage {
                clock += 1_000L
                return JourneyPage(listOf(faster.copy(fetchedAt = clock)))
            }
        }
        val controller = PinnedJourneyController(RuntimeEnvironment.getApplication(), { engine }, positions, now = { clock })
        controller.close()
        controller.pin(favorite, query, trip, AppSettings())
        controller.refreshOnce()
        assertEquals("faster", controller.state.value.session!!.alternative?.id)
        assertEquals("original", controller.state.value.session!!.trip.id)
        controller.close()
    }

    @Test fun aDelayedEarlierTrainAppearsOnTheNextTransferCheckAndDisappearsWhenCancelled() = runTest {
        val minute = 60_000L
        val arrival = java.time.Instant.parse("2026-12-08T16:30:00Z").toEpochMilli()
        val subwayStop = Location("Hauptbahnhof U", "subway", 51.55, 7.25, "Test")
        val railStop = Location("Hauptbahnhof", "rail", 51.5506, 7.25, "Test")
        val subway = TripSegment("subway", a, subwayStop, arrival - 12 * minute, arrival, LineType.SUBWAY, "U1")
        val walk = TripSegment("walk", subwayStop, railStop, arrival, arrival + 3 * minute, LineType.WALK, "Fußweg")
        val later = TripSegment("later", railStop, b, arrival + 15 * minute, arrival + 50 * minute,
            LineType.REGIONAL, "RE 2", direction = b.name, departureSource = TimeSource.PLANNED, arrivalSource = TimeSource.PLANNED)
        val earlier = later.copy(id = "earlier", lineName = "RE 1", startTime = arrival + 2 * minute,
            plannedStartTime = arrival + 2 * minute, endTime = arrival + 22 * minute, plannedEndTime = arrival + 22 * minute)
        var clock = arrival + 2 * minute
        val original = Trip("transfer", listOf(subway, walk, later), "Test", clock, refreshToken = "token")
        var earlyDelay = 0
        var cancelled = false
        val boards = mutableListOf<Location>()
        val searchedAt = mutableListOf<Long>()
        val engine = object : Engine(original) {
            override suspend fun journeyPage(query: JourneyQuery, cursor: String?): JourneyPage {
                searchedAt += query.time
                clock += 1_000L
                // The normal trip search skips this service after its scheduled departure.
                return JourneyPage(if (query.time == arrival)
                    listOf(Trip("earlier-train", listOf(earlier), "Test", clock)) else emptyList())
            }
            override suspend fun departures(stop: Location): List<Departure> {
                boards += stop
                return if (stop == railStop) listOf(
                    Departure("earlier", railStop, earlier.lineName, earlier.lineType, b.name,
                        earlier.plannedStartTime, earlier.plannedStartTime + earlyDelay * 1_000L, DelayInfo(earlyDelay, cancelled = cancelled), "4"),
                    Departure("later", railStop, later.lineName, later.lineType, b.name,
                        later.plannedStartTime, later.plannedStartTime + 4 * minute, DelayInfo(240), "8"),
                ) else emptyList()
            }
        }
        val controller = PinnedJourneyController(RuntimeEnvironment.getApplication(), { engine }, positions, now = { clock })
        controller.close()
        controller.pin(favorite, query, original, AppSettings())
        controller.refreshOnce()
        assertNull(controller.state.value.session!!.alternative)

        earlyDelay = 300
        clock = arrival + 3 * minute
        controller.refreshOnce()
        val session = controller.state.value.session!!
        assertEquals(arrival + 19 * minute, session.trip.segments.last().effectiveDeparture())
        val offer = availablePinnedAlternative(session, clock, null)!!
        assertEquals(arrival + 7 * minute, offer.firstBoardingTime())
        assertEquals("4", offer.segments.first().departurePlatform)
        assertTrue("The targeted search starts before the nominal departure", arrival in searchedAt)
        assertEquals(listOf(railStop, railStop), boards)
        val alert = earlierConnectionAlert(session, clock, null)!!
        assertTrue(alert.message.contains("RE 1"))
        assertTrue(alert.message.contains("17:37"))
        assertTrue(alert.message.contains(clockTime(offer.effectiveArrival())))
        assertTrue(compactPinnedNotification(session, clock).text.contains(alert.message))

        val beforeArrival = arrival - minute
        val underway = session.copy(trip = original, alternative = null, alternativeQuery = null)
        val recovery = pinnedRecoveryQuery(underway, beforeArrival, null)
        assertEquals(subwayStop, recovery.origin)
        val nominal = offer.copy(segments = listOf(walk, earlier), fetchedAt = beforeArrival)
        val predicted = offer.copy(segments = listOf(walk) + offer.segments, fetchedAt = beforeArrival)
        assertNull(reachableAssistantAlternative(underway, recovery, nominal, beforeArrival, null))
        assertNotNull(reachableAssistantAlternative(underway, recovery, predicted, beforeArrival, null))
        val stillAboard = underway.copy(alternative = predicted, alternativeQuery = recovery)
        assertNull("A reachable connection waits until the passenger can act", availablePinnedAlternative(stillAboard, beforeArrival, null))
        assertNull(earlierConnectionAlert(stillAboard, beforeArrival, null))

        val tooLate = arrival + 6 * minute + 30_000L
        assertNull(reachableAssistantAlternative(session, session.alternativeQuery!!,
            offer.copy(fetchedAt = tooLate), tooLate, null))

        cancelled = true
        clock = arrival + 4 * minute
        controller.refreshOnce()
        assertNull(availablePinnedAlternative(controller.state.value.session!!, clock, null))
        assertNull(earlierConnectionAlert(controller.state.value.session!!, clock, null))
        assertEquals("RE 2", controller.state.value.session!!.trip.segments.last().lineName)
        assertEquals(3, boards.size)
        controller.close()
    }

}
