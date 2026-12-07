// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.ui.components.LoadingWave
import dev.ambivalenton.openv.ui.components.SectionHeading
import dev.ambivalenton.openv.ui.components.organicRibbon
import dev.ambivalenton.openv.ui.components.smoothstep
import dev.ambivalenton.openv.ui.components.suggestedField
import dev.ambivalenton.openv.ui.components.themeHarmonies
import dev.ambivalenton.openv.ui.screens.SettingsPage
import dev.ambivalenton.openv.ui.screens.settingsPageTexts
import dev.ambivalenton.openv.ui.theme.HEADING_ACCENT_CONTRAST
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import dev.ambivalenton.openv.ui.theme.argbToOklab
import dev.ambivalenton.openv.ui.theme.contrastRatio
import dev.ambivalenton.openv.ui.theme.headingInk
import dev.ambivalenton.openv.ui.theme.styledFieldPixels
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.atan2

/** Build 171 · logic (the ribbon needs real Android paths): heading colours, the organic ribbon, the rotation through the list, the generator. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build171LogicTest {
    private val a = Location("A Markt", "a", 51.0, 7.0, "TEST")
    private val b = Location("B Platz", "b", 51.01, 7.0, "TEST")
    private val c = Location("C Hof", "c", 51.02, 7.0, "TEST")
    private val rotating = StoredState(boardStops = listOf(a, b, c), boardStopsDecoupled = true,
        settings = AppSettings(board = BoardSettings(rotationIntervalSeconds = 10)))

    @Test fun aHeadingTakesTheDesignColourThatStandsOutAgainstTheAverageBehindIt() {
        val light = lightColorScheme(primary = Color(0xFF1B5E20), background = Color(0xFFFAFAFA), onBackground = Color(0xFF111111))
        // On its own ground the readable accent is chosen.
        val own = headingInk(light, null)
        assertEquals(light.primary, own.fill)
        assertTrue(contrastRatio(own.fill, light.background) >= HEADING_ACCENT_CONTRAST)
        // Over a dark picture the dark accent and text would vanish: a light colour of the design wins, even its ground.
        val dark = headingInk(light, Color(0xFF15171A))
        val candidates = listOf(light.primary, light.secondary, light.tertiary, light.onBackground, light.background, light.surface,
            light.onSurface, light.inverseSurface, light.inverseOnSurface)
        assertTrue(dark.fill in candidates)
        assertTrue(contrastRatio(dark.fill, Color(0xFF15171A)) >= HEADING_ACCENT_CONTRAST)
        // The outline is the design colour that stands out most against the text.
        assertTrue(dark.outline in candidates)
        assertTrue(contrastRatio(dark.outline, dark.fill) >= 3.0)
        // A dark design over a light picture: the other way round.
        val night = darkColorScheme()
        val bright = headingInk(night, Color(0xFFF2F2F2))
        assertTrue(contrastRatio(bright.fill, Color(0xFFF2F2F2)) >= HEADING_ACCENT_CONTRAST)
    }

    @Test fun smoothstepRisesAndFallsAndTheRibbonEndsInHalfCircles() {
        assertEquals(0f, smoothstep(0f, 10f, -1f), 0f); assertEquals(1f, smoothstep(0f, 10f, 11f), 0f)
        assertEquals(.5f, smoothstep(0f, 10f, 5f), 1e-6f)
        // Reversed edges fall: 1 before the second edge, 0 from the first on.
        assertEquals(1f, smoothstep(10f, 0f, -1f), 0f); assertEquals(0f, smoothstep(10f, 0f, 11f), 0f)
        assertEquals(.5f, smoothstep(10f, 0f, 5f), 1e-6f)
        val path = organicRibbon(Path(), 20f, 220f, 2f, { 50f }, { 6f })
        val box = path.getBounds()
        // The round caps reach one half width beyond both ends; the body is twice the half width high.
        assertEquals(14f, box.left, .6f); assertEquals(226f, box.right, .6f)
        assertEquals(44f, box.top, .6f); assertEquals(56f, box.bottom, .6f)
        // A swelling half width shows in the outline, and a tiny length becomes a dot.
        val swollen = organicRibbon(Path(), 0f, 100f, 1f, { 30f }, { x -> 2f + 8f * smoothstep(0f, 100f, x) }).getBounds()
        assertEquals(20f, swollen.top, .8f)
        assertEquals(8f, organicRibbon(Path(), 5f, 5.2f, 1f, { 10f }, { 4f }).getBounds().width, .01f)
    }

    @Test fun withNearbyTheRotationStillGoesThroughTheWholeList() {
        // The nearest stop is the first slot (null), then every list member in list order, then the nearest again.
        assertEquals(a, nextRotationSlot(rotating, includeNearby = true))
        assertEquals(b, nextRotationSlot(rotating.copy(rotatingBoardStop = a), includeNearby = true))
        assertEquals(c, nextRotationSlot(rotating.copy(rotatingBoardStop = b), includeNearby = true))
        assertNull(nextRotationSlot(rotating.copy(rotatingBoardStop = c), includeNearby = true))
        // Without it the list members follow each other round.
        assertEquals(a, nextRotationSlot(rotating.copy(rotatingBoardStop = c), includeNearby = false))
        // The next two stops to load ahead, never the nearest-stop slot and never twice the same.
        assertEquals(listOf(a, b), upcomingRotationStops(rotating, includeNearby = true))
        assertEquals(listOf(a), upcomingRotationStops(rotating.copy(rotatingBoardStop = c), includeNearby = true, count = 1))
        assertEquals(listOf(b, c), upcomingRotationStops(rotating.copy(rotatingBoardStop = a), includeNearby = false))
        assertEquals(emptyList<Location>(), upcomingRotationStops(rotating.copy(settings = AppSettings()), includeNearby = true))
    }

    @Test fun theAutomaticChoiceContinuesFromTheMemberItsStopStandsFor() {
        // The board shows a stop the provider resolved (another id, a few metres away from the list member B).
        val resolved = Location("B Platz (Bussteig)", "b-1", 51.0101, 7.0001, "VRR")
        val shown = rotating.copy(departureBoard = DepartureBoardState(stop = resolved))
        assertEquals(c, nextRotatingBoardStop(shown))
    }

    @Test fun theGeneratorStartsWithTheDesignsOwnSimilarAndOppositeColours() {
        val scheme = lightColorScheme(primary = Color(0xFF2E6BD8), secondary = Color(0xFF5B6E91), tertiary = Color(0xFF8E4FA0))
        fun hue(argb: Long) = argbToOklab(argb.toInt()).let { Math.toDegrees(atan2(it[2], it[1]).toDouble()) }
        fun apart(x: Double, y: Double) = abs(((x - y) % 360 + 540) % 360 - 180)
        val h = themeHarmonies(scheme)
        val base = hue(h.base)
        h.similar.forEach { assertTrue(apart(hue(it), base) in 15.0..45.0) }
        h.contrasting.forEach { assertTrue(apart(hue(it), base) >= 135.0) }
        val field = suggestedField(scheme)
        assertEquals(scheme.primary.toArgb().toLong() and 0xffffffffL, field.first().color)
        assertTrue(field.any { it.color in h.contrasting } && field.any { it.color in h.similar })
        assertEquals(field.size, field.map { it.column to it.row }.distinct().size)
    }

    @Test fun everyNewTextureChangesTheFieldAndTheNewSlidersDoWhatTheySay() {
        val spots = listOf(WallpaperDot(0, 0, 0xFF2E6BD8), WallpaperDot(4, 6, 0xFFE0A030), WallpaperDot(2, 3, 0xFF8E4FA0))
        assertTrue(FieldTexture.entries.size >= 15)
        val smooth = styledFieldPixels(spots, .5f, FieldStyle(), perCell = 6)
        FieldTexture.entries.filter { it != FieldTexture.SMOOTH }.forEach { t ->
            val textured = styledFieldPixels(spots, .5f, FieldStyle(texture = t), perCell = 6)
            assertTrue("$t changes the field", textured.indices.count { textured[it] != smooth[it] } > textured.size / 20)
            // The same style gives the same picture.
            assertArrayEquals(textured, styledFieldPixels(spots, .5f, FieldStyle(texture = t), perCell = 6))
        }
        fun light(px: IntArray) = px.map { argbToOklab(it)[0] }.average()
        fun distance(x: IntArray, y: IntArray) = x.indices.sumOf { abs(argbToOklab(x[it])[0] - argbToOklab(y[it])[0]).toDouble() }
        val full = styledFieldPixels(spots, .5f, FieldStyle(texture = FieldTexture.HONEYCOMB), perCell = 6)
        val faint = styledFieldPixels(spots, .5f, FieldStyle(texture = FieldTexture.HONEYCOMB, textureStrength = .2f), perCell = 6)
        assertTrue(distance(faint, smooth) < distance(full, smooth) * .5)
        assertTrue(light(styledFieldPixels(spots, .5f, FieldStyle(lightness = .2f), perCell = 6)) > light(smooth) + .1)
        val vignette = styledFieldPixels(spots, .5f, FieldStyle(vignette = 1f), perCell = 6)
        assertTrue(argbToOklab(vignette[0])[0] < argbToOklab(smooth[0])[0] - .05f)
        // An older stored style (without the new values) still reads, with the defaults.
        val old = StateSerializer.json.decodeFromString(FieldStyle.serializer(), """{"flow":0.0,"grain":0.2,"vibrance":1.0,"texture":"SILK","seed":3}""")
        assertEquals(1f, old.textureStrength); assertEquals(0f, old.lightness); assertEquals(0f, old.vignette)
        assertFalse(FieldStyle(lightness = .1f).plain); assertTrue(FieldStyle().plain)
    }

    @Test fun theBoardsDesignPickerNoLongerCarriesTheTransportFrame() {
        val board = settingsPageTexts.getValue(SettingsPage.BOARD)
        assertFalse(board.contains("Haltestellen automatisch wechseln"))
        assertFalse(board.contains("Verkehrsmittel"))
        // Both stay under "Abfahrten & Tafel".
        val departures = settingsPageTexts.getValue(SettingsPage.DEPARTURES)
        assertTrue(departures.contains("Haltestellen automatisch wechseln") && departures.contains("Verkehrsmittel"))
    }
}

/** Build 171 · the rotation loads its next stops ahead and turns to them with their rows in one step. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
class Build171BoardTest {
    private val now = System.currentTimeMillis()
    private val a = Location("Herne A", "a", 51.5, 7.2, "VRR")
    private val b = Location("Herne B", "b", 51.51, 7.2, "VRR")
    private val c = Location("Herne C", "c", 51.52, 7.2, "VRR")

    @Before @After fun resetStore() = runBlocking {
        val locations = (RuntimeEnvironment.getApplication() as OpenVApp).locations
        val old = locations.state.first()
        old.favorites.forEach { locations.deleteFavorite(it.id) }
        old.boardStops.forEach { locations.removeBoardStop(it) }
        locations.updateSettings { AppSettings() }
        locations.resetBoardRotation()
        locations.saveDepartureBoard(DepartureBoardState())
        locations.clearPresence()
        Unit
    }

    private inner class Provider(val stops: List<Location>) : TransitRepository {
        override val name = "VRR / EFA · NRW"
        val asked = mutableListOf<String>()
        override suspend fun locations(query: String) = stops.filter { it.name == query }
        override suspend fun nearby(latitude: Double, longitude: Double, radiusMeters: Int) = stops
        override suspend fun departures(stop: Location): List<Departure> {
            asked += stop.id!!
            return listOf(Departure("${stop.id}-1", stop, "U35", LineType.SUBWAY, "Bochum ${stop.name}", now + 120_000, now + 120_000, DelayInfo(), "1"))
        }
        override suspend fun journeyPage(query: JourneyQuery, cursor: String?) = error("Unused")
        override suspend fun refresh(trip: Trip) = trip
    }

    @Test fun theNextTwoStopsAreLoadedAheadAndTheBoardTurnsWithTheirRowsWithoutAskingAgain() = runBlocking {
        val locations = (RuntimeEnvironment.getApplication() as OpenVApp).locations
        listOf(a, b, c).forEach { locations.addBoardStop(it) }
        locations.updateSettings { it.copy(board = it.board.copy(rotationIntervalSeconds = 10, selectedStop = a)) }
        val provider = Provider(listOf(a, b, c))
        val repo = DepartureBoardRepository(locations) { provider }
        val next = upcomingRotationStops(locations.state.first(), includeNearby = false)
        assertEquals(listOf(b, c), next)
        repo.preload(next)
        assertEquals(listOf("b", "c"), provider.asked)
        // A second round within the minute asks nothing again.
        repo.preload(next); assertEquals(listOf("b", "c"), provider.asked)
        locations.advanceBoardRotation()
        assertEquals(b, activeBoardSelection(locations.state.first()))
        repo.refresh()
        val board = locations.state.first().departureBoard
        assertEquals(b, board.stop)
        assertEquals(listOf("b-1"), board.departures.map { it.id })
        // The board used the answer loaded ahead: no third request for B.
        assertEquals(listOf("b", "c"), provider.asked)
        // An explicit refresh still asks the service.
        repo.refresh(force = true)
        assertEquals(listOf("b", "c", "b"), provider.asked)
    }

    @Test fun withNearbyTheRepositoryStepsThroughTheListAndBackToTheNearestSlot() = runBlocking {
        val locations = (RuntimeEnvironment.getApplication() as OpenVApp).locations
        listOf(a, b).forEach { locations.addBoardStop(it) }
        locations.updateSettings { it.copy(board = it.board.copy(rotationIntervalSeconds = 10)) }
        val seen = mutableListOf<String?>()
        repeat(4) { locations.advanceBoardRotation(includeNearby = true); seen += locations.state.first().rotatingBoardStop?.id }
        assertEquals(listOf("a", "b", null, "a"), seen)
    }
}

/** Build 171 · the free headings and the loading wave on screen. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build171UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun aFreeHeadingIsOneReadableHeadingWithoutAPlate() {
        compose.setContent { OpenVTheme(AppSettings()) { Surface(Modifier.fillMaxSize()) { Column { SectionHeading("Favoriten") } } } }
        compose.waitForIdle()
        // The outline layer is decoration: TalkBack meets the heading once.
        compose.onAllNodesWithText("Favoriten").assertCountEquals(1)
        compose.onNodeWithTag("section-heading", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithTag("section-heading-plate", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun theLoadingWaveSaysItIsLoadingOnlyWhileItLoads() {
        var loading by androidx.compose.runtime.mutableStateOf(true)
        compose.setContent { OpenVTheme(AppSettings()) { Surface(Modifier.fillMaxSize()) { LoadingWave(isLoading = loading, trouble = false) } } }
        compose.waitForIdle()
        compose.onNodeWithTag("loading-wave", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        loading = false
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNodeWithTag("loading-wave", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
    }
}
