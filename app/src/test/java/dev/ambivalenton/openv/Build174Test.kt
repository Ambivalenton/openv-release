// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.DEPARTURE_LOOKBACK_MILLIS
import dev.ambivalenton.openv.data.repository.EfaTransitRepository
import dev.ambivalenton.openv.data.repository.NetworkClient
import dev.ambivalenton.openv.data.repository.boardReachableFrom
import dev.ambivalenton.openv.ui.components.FootprintControls
import dev.ambivalenton.openv.ui.components.LoadingWave
import dev.ambivalenton.openv.ui.components.LoadingWaveMotion
import dev.ambivalenton.openv.ui.components.SectionHeading
import dev.ambivalenton.openv.ui.components.WaveImprint
import dev.ambivalenton.openv.ui.components.WaveShape
import dev.ambivalenton.openv.ui.components.headingEnvelope
import dev.ambivalenton.openv.ui.components.rememberLoadingWaveMotion
import dev.ambivalenton.openv.ui.components.waveEnds
import dev.ambivalenton.openv.ui.screens.SettingsPage
import dev.ambivalenton.openv.ui.components.SettingsTileKind
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Build 174 · one wave for the whole app: the standing reddish wave instead of the red crosses, the imprint in the top
 * bar, the wave headings, walks drawn as the wave (footprints switched off by default), the board query that no longer
 * loses the departures of the running minute and the optional "reachable departures only" switch.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
class Build174Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun wave(loading: () -> Boolean, trouble: () -> Boolean, standing: () -> Boolean, retry: () -> Unit = {}): () -> LoadingWaveMotion {
        var motion: LoadingWaveMotion? = null
        compose.setContent { OpenVTheme(AppSettings()) { Surface(Modifier.fillMaxSize()) { Column {
            val m = rememberLoadingWaveMotion(loading(), trouble(), standing()); motion = m
            LoadingWave(m, onRetry = retry, troubleDescription = "Spätere Verbindungen nicht geladen")
        } } } }
        return { motion!! }
    }

    @Test fun aFailedPageLeavesAStillReddishWaveWithLongerWavesThatRetriesOnTap() {
        var loading by mutableStateOf(true)
        var standing by mutableStateOf(false)
        var retried = 0
        compose.mainClock.autoAdvance = false
        val motion = wave({ loading }, { true }, { standing }) { retried++ }
        compose.mainClock.advanceTimeBy(3_000)
        val calmLength = 32f
        assertTrue("a trouble wave has a longer wavelength (${motion().wavelength.value})", motion().wavelength.value > calmLength + 5f)
        loading = false; standing = true; Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(3_000)
        assertTrue(motion().visible)
        assertEquals(1f, motion().red.value, .02f)
        assertEquals(0f, motion().green.value, 0f)
        // A standing wave does not flow: no frame loop runs while it waits.
        val phase = motion().phase.floatValue
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(phase, motion().phase.floatValue, 0f)
        // It is no progress bar any more, but a button that says what failed.
        compose.onNodeWithTag("loading-wave", useUnmergedTree = true).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
        compose.onNodeWithContentDescription("Spätere Verbindungen nicht geladen").assertHasClickAction().performClick()
        assertEquals(1, retried)
        // The next attempt turns it into a loading wave again; success lets it leave.
        standing = false; loading = true; Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(500)
        assertTrue(motion().visible)
    }

    @Test fun headingWavesAreLowAtTheEndsAndHighestInTheMiddle() {
        val ends = headingEnvelope(0f)
        val middle = headingEnvelope(.5f)
        assertEquals(1f, middle, 1e-4f)
        assertTrue(ends < .25f)
        assertTrue(headingEnvelope(.25f) in ends..middle)
        assertEquals(headingEnvelope(.2f), headingEnvelope(.8f), 1e-4f)
        // The ends of every wave fade in instead of starting at full height.
        assertEquals(0f, waveEnds(10f, 10f, 100f, 20f), 0f)
        assertEquals(1f, waveEnds(60f, 10f, 100f, 20f), 0f)
    }

    @Test fun theTopBarEdgeFollowsTheWaveAtTheSameDistanceAtCrestsAndTroughs() {
        val shape = WaveShape(mid = 200f, span = 360f, wavelength = 80f, amplitude = 8f, phase = .7f, stroke = 10f, fade = 30f)
        val imprint = WaveImprint()
        imprint.place(left = 20f, top = 300f, width = 400f, height = 44f)
        for (x in listOf(60f, 110f, 150f, 200f, 255f, 300f)) {
            // Full weight: the bar's edge moves exactly as far as the wave below it, so the gap stays the same.
            assertEquals(shape.offset(x), imprint.edge(x + 20f, shape, 1f), 1e-4f)
            assertEquals(shape.offset(x) * .5f, imprint.edge(x + 20f, shape, .5f), 1e-4f)
        }
        assertEquals(0f, imprint.edge(120f, null, 1f), 0f)
        assertEquals(0f, imprint.edge(120f, shape, 0f), 0f)
        // Without a registered wave there is no imprint at all.
        assertNull(imprint.shapeNow(280f, Density(2f)))
    }

    @Test fun headingsKeepOneHeadingNodeWithTheirWord() {
        compose.setContent { OpenVTheme(AppSettings()) { Surface { SectionHeading("Favoriten") } } }
        compose.onAllNodesWithText("Favoriten").assertCountEquals(1)
        compose.onNodeWithTag("section-heading").assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
    }

    @Test fun footprintsAreOffByDefaultAndTheirSwitchGreysTheWholeFrame() {
        assertFalse(AppSettings().footprints.shown)
        var settings by mutableStateOf(AppSettings())
        compose.setContent { OpenVTheme(settings) { Surface { FootprintControls(settings) { settings = it(settings) } } } }
        compose.onNodeWithTag("footprint-off-note").assertExists()
        compose.onNodeWithTag("footprint-shown").assertIsOff().performClick()
        compose.waitForIdle()
        assertTrue(settings.footprints.shown)
        compose.onNodeWithTag("footprint-off-note").assertDoesNotExist()
    }

    @Test fun boardShowsEveryDepartureUnlessTheReachableSwitchIsOn() {
        val now = 1_800_000_000_000L
        val stop = Location("Bochum Hbf", "s", 51.4787, 7.2233, "VRR")
        val farAway = Location("Hier", null, 51.4832, 7.2233, null) // about 500 m north
        val near = Location("Nah", null, 51.4797, 7.2233, null) // about 110 m north
        val off = StoredState(presence = DevicePresence(farAway, now - 60_000L, 10f))
        assertNull("off by default: nothing is hidden", boardReachableFrom(off, stop, now))
        val on = off.copy(settings = off.settings.copy(board = off.settings.board.copy(reachableOnly = true)))
        val from = boardReachableFrom(on, stop, now)
        assertNotNull(from)
        val meters = distanceMeters(farAway, stop)!!
        assertEquals(now + kotlin.math.ceil(meters / on.settings.walkingSpeed.metersPerSecond * 1000).toLong(), from)
        // Close to the stop (within the station tolerance), with an old fix or without a fix: nothing is hidden.
        assertNull(boardReachableFrom(on.copy(presence = DevicePresence(near, now - 60_000L, 10f)), stop, now))
        assertNull(boardReachableFrom(on.copy(presence = DevicePresence(farAway, now - 40 * 60_000L, 10f)), stop, now))
        assertNull(boardReachableFrom(on.copy(presence = null), stop, now))
        // "Fußwege nicht berücksichtigen" wins as everywhere else.
        assertNull(boardReachableFrom(on.copy(settings = on.settings.copy(ignoreWalking = true)), stop, now))
    }

    @Test fun boardRequestStartsOneMinuteEarlierSoTheRunningMinuteIsNotLost() = runBlocking {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("""{"departureList":[]}"""))
            val provider = EfaTransitRepository(NetworkClient(OkHttpClient()), server.url("/"))
            val before = System.currentTimeMillis()
            provider.departures(Location("Bochum Hbf", "de:05911:5385", 51.4787, 7.2233, "VRR"), 10)
            val after = System.currentTimeMillis()
            val q = server.takeRequest().requestUrl!!
            assertEquals("dep", q.queryParameter("itdDateTimeDepArr"))
            assertEquals("12", q.queryParameter("limit"))
            val zone = ZoneId.of("Europe/Berlin")
            val allowed = setOf(before, after).map {
                Instant.ofEpochMilli(it - DEPARTURE_LOOKBACK_MILLIS).atZone(zone).format(DateTimeFormatter.ofPattern("yyyyMMddHHmm"))
            }
            assertTrue("${q.queryParameter("itdDate")}${q.queryParameter("itdTime")} in $allowed",
                q.queryParameter("itdDate") + q.queryParameter("itdTime") in allowed)
        }
    }

    @Test fun searchHitOrderOpensAsAPage() {
        assertEquals(SettingsTileKind.PAGE, SettingsPage.SEARCH_PRIORITY.kind)
        assertTrue(SettingsPage.entries.all { it.kind == SettingsTileKind.PAGE })
    }
}
