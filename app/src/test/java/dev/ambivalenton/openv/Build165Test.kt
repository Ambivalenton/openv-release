// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.lifecycle.ViewModelStore
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.location.CurrentPositionSource
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.*
import java.nio.file.Files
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

/** Build 165: the overview keeps the rows of the network plan on a start and a tab switch; a message gives way at once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
@OptIn(ExperimentalCoroutinesApi::class)
class Build165Test {
    private var clock = 1_800_000_000_000L
    private val station = Location("Recklinghausen Hbf", latitude = 51.5, longitude = 7.2)
    private val home = Location("Zuhause", latitude = 51.53, longitude = 7.25)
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

    private fun entry(favorite: Favorite, network: OverviewNetworkRow? = null) =
        OverviewEntry(favorite, 0, null, null, network = network)

    @Test fun rowsOfTheNetworkPlanAreKeptLikePlainFavourites() {
        val hbf = Favorite("hbf", "Hbf", station); val zuhause = Favorite("home", "Zuhause", home)
        val route = NetworkRoute(hbf, zuhause, emptyList(), directEdge = true)
        val planned = entry(route.routingFavorite(), OverviewNetworkRow("hbf", "home", emptySet()))
        val plain = entry(zuhause)
        // The plan's row is named "hbf>home", which is no favourite of its own: it stays while both ends exist.
        assertEquals("hbf>home", planned.favorite.id)
        assertEquals(listOf(planned, plain), keptOverviewRows(listOf(planned, plain), listOf(zuhause), listOf(hbf, zuhause)))
        assertEquals(listOf(plain), keptOverviewRows(listOf(planned, plain), listOf(zuhause), listOf(zuhause)))
        // A plain favourite that is hidden now goes.
        assertEquals(listOf(planned), keptOverviewRows(listOf(planned, plain), emptyList(), listOf(hbf, zuhause)))
        // The saved row is rebuilt exactly as the plan makes it.
        assertEquals(route.routingFavorite(), savedRouteFavorite("hbf>home", hbf, zuhause))
        assertNull(savedRouteFavorite("other>home", hbf, zuhause))
        assertNull(savedRouteFavorite("hbf>home", null, zuhause))
    }

    @Test fun afterARestartTheNetworkPlanRowIsShownAtOnce() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val holder = ViewModelStore()
        val file = Files.createTempDirectory("openv165").toFile().resolve("overview-v1.json")
        try {
            locations.saveFavorite(Favorite("hbf", "Hbf", station))
            locations.saveFavorite(Favorite("home", "Zuhause", home))
            locations.connectNodes("hbf", "home", "line")
            val provider = OverviewTestProvider()
            var hold = CompletableDeferred<Unit>().apply { complete(Unit) }
            provider.response = { q, _ -> hold.await(); JourneyPage((0..3).map { i -> overviewTestTrip(q.copy(time = q.time + i * 600_000L), "-$i") }) }
            val position = Position(station)
            val repo = OverviewRepository({ provider }, file) { clock }
            val first = OverviewViewModel(locations, repo, position, { clock })
            holder.put("first", first)
            first.setForeground(true)
            val loaded = first.state.first { !it.loading && it.entries.firstOrNull()?.trip != null }
            assertEquals("hbf>home", loaded.entries.single().favorite.id)
            runCurrent()
            repo.flush()
            holder.clear()
            assertTrue(file.isFile)

            // A new start a few minutes later; the timetable does not answer yet.
            clock += 4 * 60_000L
            hold = CompletableDeferred()
            val again = OverviewViewModel(locations, OverviewRepository({ provider }, file) { clock }, position, { clock })
            holder.put("again", again)
            val seen = mutableListOf<OverviewUiState>()
            backgroundScope.launch { again.state.collect { seen += it } }
            again.setForeground(true)
            again.state.first { it.ready && it.loading }
            runCurrent()
            val shown = seen.filter { it.ready }
            assertTrue(shown.isNotEmpty())
            shown.forEach { state -> assertEquals("hbf>home", state.entries.single().favorite.id); assertNotNull(state.entries.single().trip) }
            assertFalse(dev.ambivalenton.openv.ui.components.overviewSearching(shown.first()))
            hold.complete(Unit)
            again.state.first { !it.loading }
            // Away from the tab and back: the row stays on screen while it asks again.
            again.setForeground(false); runCurrent()
            hold = CompletableDeferred()
            seen.clear()
            again.setForeground(true)
            again.state.first { it.loading }
            runCurrent()
            seen.filter { it.ready }.forEach { state -> assertNotNull(state.entries.single().trip) }
            hold.complete(Unit)
            again.state.first { !it.loading }
        } finally { holder.clear(); Dispatchers.resetMain() }
    }

    @Test fun aMessageGivesWayToRowsWithoutAChangeBandByBand() {
        fun frame(rows: Int) = BoardFrame(Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(if (rows == 0) 1 else 2) },
            emptyList(), BoardMotion.LED_ROLL, "x", 0, 0, rowTop = 8f, rowPitch = 10f, rowCount = rows)
        assertTrue(messageSwap(frame(0), frame(1)))
        assertTrue(messageSwap(frame(2), frame(0)))
        assertFalse(messageSwap(frame(1), frame(2)))
        assertNull(planBoardTransition(frame(0), frame(1)))
        // Rows that change keep their transition.
        val changed = BoardFrame(Bitmap.createBitmap(40, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(7) },
            emptyList(), BoardMotion.LED_ROLL, "x", 0, 0, rowTop = 8f, rowPitch = 10f, rowCount = 1)
        assertNotNull(planBoardTransition(frame(1), changed))
    }
}
