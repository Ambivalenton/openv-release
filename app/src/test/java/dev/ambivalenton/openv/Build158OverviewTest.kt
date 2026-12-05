// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.lifecycle.ViewModelStore
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.location.CurrentPositionSource
import dev.ambivalenton.openv.ui.*
import java.io.File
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

/** Build 158: the last overview appears at once after a start, dimmed until the live answer confirms it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
@OptIn(ExperimentalCoroutinesApi::class)
class Build158OverviewTest {
    private val now = 1_800_000_000_000L
    private val here = Location("Aktueller Standort", latitude = 51.5, longitude = 7.2)
    private val far = Location("Zielort", latitude = 51.51, longitude = 7.2)

    private class Position(private val point: Location, now: Long) : CurrentPositionSource {
        override fun hasPermission() = true
        override val lastPresence = DevicePresence(point, now, 10f)
        override suspend fun current(): Location = point
    }

    private val locations
        get() = (RuntimeEnvironment.getApplication() as OpenVApp).locations

    @Before
    fun clearPersistentFixture() = runBlocking {
        locations.state.first().favorites.forEach { locations.deleteFavorite(it.id) }
        locations.updateSettings { AppSettings() }
        locations.clearPresence()
        Unit
    }

    private fun tempFile(): File = Files.createTempDirectory("openv158vm").toFile().resolve("overview-v1.json")

    /** First process: one live overview, saved to [file]. Returns the id of the shown connection. */
    private suspend fun TestScope.firstProcess(file: File, position: Location): String {
        val holder = ViewModelStore()
        try {
            val repo = OverviewRepository({ OverviewTestProvider() }, file) { now }
            val vm = OverviewViewModel(locations, repo, Position(position, now), { now })
            holder.put("overview", vm)
            vm.setForeground(true)
            val state = vm.state.first { it.ready && !it.loading && it.entries.firstOrNull()?.trip != null }
            var attempts = 0
            while (repo.savedOverview() == null) { check(++attempts < 100); delay(50) }
            repo.flush()
            return requireNotNull(state.entries.single().trip).id
        } finally { holder.clear() }
    }

    private class Gated : OverviewTestProvider() {
        val gate = CompletableDeferred<Unit>()
        init { response = { q, _ -> gate.await(); JourneyPage(listOf(overviewTestTrip(q, "-live"))) } }
    }

    @Test
    fun aManualStartShowsTheSavedRowAtOnceAndTheLiveAnswerConfirmsIt() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val holder = ViewModelStore()
        try {
            locations.updateSettings {
                it.copy(originMode = OriginMode.MANUAL, manualOrigin = here.copy(name = "Manueller Start", latitude = 51.53),
                    overview = OverviewSettings(bufferMinutes = 10f))
            }
            locations.saveFavorite(Favorite("far", "Zuhause", far))
            val file = tempFile()
            val earlier = firstProcess(file, here)

            val later = now + 60_000
            val live = Gated()
            val vm = OverviewViewModel(locations, OverviewRepository({ live }, file) { later }, Position(here, later), { later })
            holder.put("overview", vm)
            vm.setForeground(true)
            val shown = vm.state.first { it.entries.firstOrNull()?.trip != null }
            assertEquals(earlier, shown.entries.single().trip?.id)
            assertFalse(shown.entries.single().confirmed)
            assertTrue(shown.loading)

            live.gate.complete(Unit)
            val confirmed = vm.state.first { !it.loading && it.entries.firstOrNull()?.trip?.id?.endsWith("-live") == true }
            assertTrue(confirmed.entries.single().confirmed)
            assertEquals(1, live.queries.size)
        } finally {
            holder.clear()
            Dispatchers.resetMain()
        }
    }

    @Test
    fun aMeasuredStartIsOnlyShownAgainWhereTheDeviceStillIs() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        val holder = ViewModelStore()
        try {
            locations.updateSettings { it.copy(overview = OverviewSettings(bufferMinutes = 10f)) }
            locations.saveFavorite(Favorite("far", "Zuhause", far))
            val file = tempFile()
            val earlier = firstProcess(file, here)
            val later = now + 60_000
            // Each later process gets its own copy: it saves its own overview again.
            fun copy() = tempFile().also { file.copyTo(it) }

            // Two kilometres away: the saved overview does not fit, the row waits for its live answer.
            val moved = here.copy(latitude = 51.482)
            val away = Gated()
            val awayVm = OverviewViewModel(locations, OverviewRepository({ away }, copy()) { later }, Position(moved, later), { later })
            holder.put("away", awayVm)
            awayVm.setForeground(true)
            val waiting = awayVm.state.first { it.entries.isNotEmpty() }
            assertNull(waiting.entries.single().trip)
            away.gate.complete(Unit)
            awayVm.state.first { !it.loading && it.entries.firstOrNull()?.trip != null }
            holder.clear()

            // Still within a few metres: the saved row appears at once.
            locations.clearPresence()
            val near = Gated()
            val nearVm = OverviewViewModel(locations, OverviewRepository({ near }, copy()) { later },
                Position(here.copy(latitude = 51.5003), later), { later })
            val second = ViewModelStore()
            try {
                second.put("near", nearVm)
                nearVm.setForeground(true)
                val shown = nearVm.state.first { it.entries.firstOrNull()?.trip != null }
                assertEquals(earlier, shown.entries.single().trip?.id)
                assertFalse(shown.entries.single().confirmed)
                near.gate.complete(Unit)
                assertTrue(nearVm.state.first { !it.loading && it.entries.firstOrNull()?.confirmed == true }.entries.single().trip!!.id.endsWith("-live"))
            } finally { second.clear() }
        } finally {
            holder.clear()
            Dispatchers.resetMain()
        }
    }
}
