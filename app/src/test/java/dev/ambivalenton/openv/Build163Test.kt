// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.lifecycle.ViewModelStore
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.location.CurrentPositionSource
import dev.ambivalenton.openv.ui.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Build 163: coming back to the overview never empties it; a departed connection is followed from the earlier answer. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
@OptIn(ExperimentalCoroutinesApi::class)
class Build163OverviewTest {
    private var clock = 1_800_000_000_000L
    private val here = Location("Aktueller Standort", latitude = 51.5, longitude = 7.2)
    private val far = Location("Zielort", latitude = 51.51, longitude = 7.2)
    private val locations get() = (RuntimeEnvironment.getApplication() as OpenVApp).locations

    private inner class Position(var point: Location) : CurrentPositionSource {
        override fun hasPermission() = true
        override val lastPresence get() = DevicePresence(point, clock, 10f)
        override suspend fun current(): Location = point
    }

    @Before fun clear() = runBlocking {
        locations.state.first().favorites.forEach { locations.deleteFavorite(it.id) }
        locations.updateSettings { AppSettings() }
        locations.clearPresence()
        Unit
    }

    @Test fun backOnTheOverviewTheRowsStayAndADepartedConnectionIsFollowedAtOnce() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val holder = ViewModelStore()
        try {
            locations.updateSettings { it.copy(overview = OverviewSettings(bufferMinutes = 10f)) }
            locations.saveFavorite(Favorite("far", "Zuhause", far))
            // One answer with six connections, ten minutes apart.
            val provider = OverviewTestProvider()
            val gate = CompletableDeferred<Unit>().apply { complete(Unit) }
            var hold = gate
            provider.response = { q, _ -> hold.await(); JourneyPage((0..5).map { i -> overviewTestTrip(q.copy(time = q.time + i * 600_000L), "-$i") }) }
            val position = Position(here)
            val vm = OverviewViewModel(locations, OverviewRepository({ provider }) { clock }, position, { clock })
            holder.put("overview", vm)
            val seen = mutableListOf<OverviewUiState>()
            backgroundScope.launch { vm.state.collect { seen += it } }
            vm.setForeground(true)
            vm.state.first { !it.loading && it.entries.firstOrNull()?.trip != null }
            assertEquals("trip-Zielort-0", vm.state.value.entries.single().trip?.id)

            // Away from the tab for two minutes: the first connection has left meanwhile, the device moved a little.
            vm.setForeground(false); runCurrent()
            clock += 135_000L
            position.point = here.copy(latitude = 51.5002)
            hold = CompletableDeferred()
            seen.clear()
            vm.setForeground(true)
            vm.state.first { it.loading }
            // From the first state on, the row shows the next connection of the earlier answer.
            seen.filter { it.ready }.forEach { state -> assertEquals("trip-Zielort-1", state.entries.single().trip?.id) }
            hold.complete(Unit)
            val settled = vm.state.first { !it.loading }
            assertNotNull(settled.entries.single().trip)
            assertTrue(seen.none { state -> state.ready && state.entries.any { it.trip == null } })
        } finally { holder.clear(); Dispatchers.resetMain() }
    }

    @Test fun aShortAnswerIsContinuedOnceAndLaterConnectionsStandInForHours() = runBlocking {
        var time = clock
        val query = JourneyQuery(here, far, clock + 600_000L)
        val provider = OverviewTestProvider().apply {
            response = { q, cursor ->
                if (cursor == null) JourneyPage(listOf(overviewTestTrip(q, "-a")), nextCursor = "later")
                else JourneyPage((1..4).map { overviewTestTrip(q.copy(time = q.time + it * 900_000L), "-$it") })
            }
        }
        val repo = OverviewRepository({ provider }) { time }
        assertEquals("trip-Zielort-a", repo.next(query, AppSettings())?.id)
        assertEquals(2, provider.queries.size)
        // Two hours later the third connection of that answer is shown without a request.
        time = clock + 40 * 60_000L
        assertEquals("trip-Zielort-3", repo.standIn(query.copy(time = time + 600_000L), AppSettings())?.trip?.id)
        assertEquals(2, provider.queries.size)
        time = clock + OVERVIEW_AHEAD_MILLIS
        assertNull(repo.standIn(query.copy(time = time), AppSettings()))
    }
}

/** Build 163: a dot grid follows the corners of the glass it sits behind. */
class Build163DotCornerTest {
    private fun panel() = dev.ambivalenton.openv.rendering.DotPanel(dev.ambivalenton.openv.rendering.DotStyle.LENS,
        4f, 4f, 100, 60, 3f, 0, 0)

    @Test fun cutCornersLeaveOutTheirCellsAlongTheChamfer() {
        val grid = panel().apply { followCorners(308f, 188f, dev.ambivalenton.openv.rendering.BoardScreenCorner(19f, cut = true)) }
        assertFalse(grid.shows(0, 0)); assertFalse(grid.shows(99, 59)); assertFalse(grid.shows(0, 59)); assertFalse(grid.shows(99, 0))
        // Along the 45° edge: a cell further in on one axis may lie closer to the edge on the other.
        assertFalse(grid.shows(1, 2)); assertTrue(grid.shows(3, 4)); assertTrue(grid.shows(6, 0)); assertTrue(grid.shows(0, 6))
        assertTrue(grid.shows(50, 0)); assertTrue(grid.shows(0, 30)); assertTrue(grid.shows(50, 30))
    }

    @Test fun roundCornersFollowTheArcAndSquareOnesKeepEveryCell() {
        val round = panel().apply { followCorners(308f, 188f, dev.ambivalenton.openv.rendering.BoardScreenCorner(19f)) }
        assertFalse(round.shows(0, 0)); assertFalse(round.shows(1, 0)); assertTrue(round.shows(5, 0)); assertTrue(round.shows(2, 2))
        val square = panel().apply { followCorners(308f, 188f, dev.ambivalenton.openv.rendering.BoardScreenCorner(3f)) }
        assertTrue(square.shows(0, 0))
        val none = panel().apply { followCorners(308f, 188f, null) }
        assertTrue(none.shows(0, 0))
    }

    @Test fun aLitCellIsNeverCutOff() {
        val grid = panel().apply {
            followCorners(308f, 188f, dev.ambivalenton.openv.rendering.BoardScreenCorner(19f, cut = true))
            set(0, 0, 0xffff9900.toInt())
        }
        assertTrue(grid.shows(0, 0))
    }
}
