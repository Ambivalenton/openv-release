// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.Manifest
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.SearchScreen
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * Build 131 · with the current GPS location as start, "Start und Ziel tauschen" refused whenever the last fix was
 * not precise to 50 m and younger than five minutes (indoors, approximate location): after ten seconds it asked for
 * a start. Swapping to "where I am now" – also to plan the way back for later – is one of the button's main uses.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build131GpsSwapTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)
    private val home = Location("hier", latitude = 51.5101, longitude = 7.2)

    private fun swapWithGpsStart(fix: DevicePresence?): AppViewModel {
        shadowOf(compose.activity.application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val app = compose.activity.application as OpenVApp
        val vm = app.koin.get<AppViewModel>()
        runBlocking {
            app.locations.updateSettings { it.copy(quietMode = false, originMode = OriginMode.AUTOMATIC, manualOrigin = null) }
            app.locations.clearPresence()
            fix?.let { app.locations.recordPresence(it) }
        }
        val gateway = PlaceSearchGateway({ listOf(herne) }, { flowOf(listOf(herne)) }, true)
        compose.setContent {
            val ui by vm.state.collectAsState()
            OpenVTheme(ui.store.settings) { CompositionLocalProvider(LocalPlaceSearchGateway provides gateway) {
                SearchScreen(ui, vm, { _, _, _ -> }, { _, _, _ -> }, {})
            } }
        }
        await { vm.state.value.store.settings.originMode == OriginMode.AUTOMATIC && vm.state.value.store.presence == fix }
        compose.onNode(hasSetTextAction() and hasText("Ziel, Adresse oder Haltestelle")).performTextInput("Herne")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Herne Bf").fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodesWithText("Herne Bf").onFirst().performClick(); compose.waitForIdle()
        compose.onNodeWithTag("swap-places").performClick()
        return vm
    }

    /** The store writes on its own thread and the swap may wait on the main looper: let both run. */
    private fun await(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 20_000
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            compose.mainClock.advanceTimeBy(16)
            assertTrue("timed out", System.currentTimeMillis() < deadline)
            Thread.sleep(10)
        }
        compose.waitForIdle()
    }

    @Test fun aCoarseRecentFixBecomesTheDestinationAtOnce() {
        val now = System.currentTimeMillis()
        // Indoors / approximate location: 900 m accuracy, half a minute old.
        val vm = swapWithGpsStart(DevicePresence(home, now - 30_000, 900f))
        await { vm.state.value.store.settings.manualOrigin == herne }
        assertEquals(OriginMode.MANUAL, vm.state.value.store.settings.originMode)
        compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle()
        compose.onNodeWithText("Ungefährer Standort um", substring = true).assertExists()
        compose.onAllNodesWithTag("search-start-hint").assertCountEquals(0)
    }

    @Test fun anOlderFixStillAllowsTheSwapWhenNoNewerOneComes() {
        val now = System.currentTimeMillis()
        // Twenty minutes old and precise: no newer measurement arrives (test device), the known one is taken.
        val vm = swapWithGpsStart(DevicePresence(home, now - 20 * 60_000L, 20f))
        await { vm.state.value.store.settings.manualOrigin == herne }
        compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle()
        compose.onNodeWithText("Standort um", substring = true).assertExists()
    }

    @Test fun withoutAnyPositionTheStartFieldAsks() {
        val vm = swapWithGpsStart(null)
        await { compose.onAllNodesWithTag("search-start-hint").fetchSemanticsNodes().isNotEmpty() }
        assertNotEquals(herne, runBlocking { (compose.activity.application as OpenVApp).locations.state.first() }.settings.manualOrigin)
        assertEquals(OriginMode.AUTOMATIC, vm.state.value.store.settings.originMode)
    }

    @Test fun theDestinationNamesTheMomentAndPrecisionOfTheFix() {
        val at = java.time.ZonedDateTime.of(2026, 11, 28, 9, 41, 0, 0, transitZone).toInstant().toEpochMilli()
        val gps = home.copy(isDevicePosition = true)
        val precise = swapPlan(herne, gps, at + 5 * 60_000L, fixAt = at) as SwapPlan.Swap
        assertEquals("Standort um 09:41 Uhr", precise.newDestination.name)
        val coarse = swapPlan(herne, gps, at, approximate = true) as SwapPlan.Swap
        assertTrue(coarse.newDestination.name.startsWith("Ungefährer Standort"))
        assertTrue(DevicePresence(home, at - 29 * 60_000L, 2_500f).usableAsSwapDestination(at))
        assertFalse(DevicePresence(home, at - 31 * 60_000L, 20f).usableAsSwapDestination(at))
        assertFalse(DevicePresence(home, at, 5_000f).usableAsSwapDestination(at))
    }
}
