// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.Manifest
import android.location.LocationManager
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.location.DeviceLocationProvider
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.SearchScreen
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration
import kotlin.math.abs

private val essen = Location("Essen Hbf", "de:05113:9289", 51.4513, 7.0135, "VRR", LocationKind.STOP)
private val bochum = Location("Bochum Hbf", "de:05911:5212", 51.4785, 7.2232, "VRR", LocationKind.STOP)
private val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)

private fun near(a: Color, b: Color, tolerance: Float = .035f) =
    abs(a.red - b.red) < tolerance && abs(a.green - b.green) < tolerance && abs(a.blue - b.blue) < tolerance && a.alpha > .98f

/** Build 134 · the planner's colours, its map symbols and its fields. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build134PlannerLookTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    /** Start, stops and destination differ in hue from each other, in a light and a dark design. */
    @Test fun theRolesDifferInColourInLightAndDark() {
        var theme by mutableStateOf(AppSettings(quietMode = false))
        var colors: PlannerRoleColors? = null
        compose.setContent { OpenVTheme(theme) { colors = plannerRoleColors() } }
        for (settings in listOf(AppSettings(quietMode = false), AppSettings(quietMode = false, appTheme = AppTheme.CLASSIC_DARK))) {
            theme = settings; compose.waitForIdle()
            val c = colors!!
            assertTrue("start/destination ${settings.appTheme}", plannerHueDistance(c.start.mark, c.destination.mark) > 60)
            assertTrue("start/stop ${settings.appTheme}", plannerHueDistance(c.start.mark, c.stop.mark) > 20)
            assertTrue("destination/stop ${settings.appTheme}", plannerHueDistance(c.destination.mark, c.stop.mark) > 20)
            for (tone in listOf(c.start, c.stop, c.destination)) assertNotEquals(tone.mark, tone.onMark)
        }
    }

    /**
     * The map draws start and destination as their own symbols at their own size (no giant pin), and a stop added
     * later builds in between and settles.
     */
    @Test fun theMapsSymbolsKeepTheirSizeAndAStopBuildsIn() {
        var places by mutableStateOf(listOf(PlannerMapPlace(1, essen, PlannerRole.START, 0), PlannerMapPlace(2, bochum, PlannerRole.DESTINATION, 0)))
        var colors: PlannerRoleColors? = null
        var dp = 0f
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = false)) { Surface { Box(Modifier.size(360.dp, 300.dp)) {
                colors = plannerRoleColors(); dp = LocalDensity.current.density
                PlannerRouteMap(places, null, null, unfold = { 1f }, visibleHeight = { 10_000f }, closing = false,
                    modifier = Modifier.fillMaxSize().testTag("map"))
            } } }
        }
        compose.mainClock.advanceTimeBy(4_000); compose.waitForIdle()
        fun count(colour: Color): Int = compose.runOnIdle {
            val bounds = compose.onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val view = compose.activity.window.decorView
            val image = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(image))
            var n = 0
            for (x in bounds.left.toInt() until bounds.right.toInt()) for (y in bounds.top.toInt() until bounds.bottom.toInt())
                if (near(Color(image.getPixel(x, y)), colour)) n++
            image.recycle(); n
        }
        val c = colors!!
        val start = count(c.start.mark); val destination = count(c.destination.mark)
        val dot = Math.PI * (7 * dp) * (7 * dp)
        // The start's dot is there, about its own size (its arc adds a little of the same colour).
        assertTrue("start $start vs $dot", start > dot * .6 && start < dot * 2.5)
        // The destination's drop: some hundred pixels, never a symbol across the map.
        assertTrue("destination $destination", destination > dot * .6 && destination < dot * 5)
        assertEquals(0, count(c.stop.mark))
        places = listOf(places[0], PlannerMapPlace(3, herne, PlannerRole.STOP, 1), places[1])
        compose.mainClock.advanceTimeBy(150); compose.waitForIdle()
        compose.mainClock.advanceTimeBy(4_000); compose.waitForIdle()
        assertTrue("the stop has built in", count(c.stop.mark) > dot * .5)
        assertTrue("start and destination stay", count(c.start.mark) > dot * .6 && count(c.destination.mark) > dot * .6)
    }

    /** A chosen place is removed with its "x"; while typing the "x" only empties the text. */
    @Test fun theXRemovesAChosenPlaceAndClearsTheTextWhileTyping() {
        var removed = 0
        var value by mutableStateOf<Location?>(essen)
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = false)) { Surface { Column(Modifier.padding(20.dp)) {
                PlaceSearchField("Start", value, "test", { emptyList() }, { value = it }, modifier = Modifier.testTag("field"),
                    expressive = true, onRemove = { removed++ }, removeLabel = "Start entfernen")
            } } }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("place-remove").assertExists().assertContentDescriptionEquals("Start entfernen").performClick()
        compose.waitForIdle()
        assertEquals(1, removed)
        // Typing: the field has the focus, the "x" empties the text and removes nothing.
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("field"))).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("place-remove").assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("field"))).performTextInput("Bo")
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Eingabe löschen").performClick()
        compose.waitForIdle()
        assertEquals(1, removed)
        val typed = compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("field"))).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text
        assertEquals("", typed)
    }
}

/** Build 134 · the network plan's editor: the map rises while "Abfahrt/Ankunft" is still leaving, without a pause. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Build134EditorMotionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun firstFold(withRow: Boolean): Pair<Float, Long> {
        var editing by mutableStateOf(false)
        var motion: SearchEditorMotion? = null
        compose.mainClock.autoAdvance = false
        compose.setContent { motion = rememberSearchEditorMotion(editing, 1, true, false, withRow = withRow) }
        compose.mainClock.advanceTimeByFrame(); compose.mainClock.advanceTimeByFrame()
        editing = true
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        var elapsed = 0L
        while (motion!!.paper.value <= .001f) {
            compose.mainClock.advanceTimeByFrame(); elapsed += 16
            assertTrue("the map folds within a second", elapsed < 1_000)
        }
        return motion!!.row.value to elapsed
    }

    @Test fun theMapRisesAsSoonAsTheRowHasLeft() {
        val (row, elapsed) = firstFold(withRow = true)
        // The row has (nearly) left the screen, but its spring has not settled yet.
        assertTrue("row $row", row >= .8f && row < .999f)
        assertTrue("no pause: $elapsed ms", elapsed < 400)
    }

    @Test fun inThePlannerNothingWaitsForTheRow() {
        val (_, elapsed) = firstFold(withRow = false)
        assertTrue("at once: $elapsed ms", elapsed <= 64)
    }
}

/** Build 134 · leaving the planner mode gives the GPS start back at once (no stale "no location access"). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class Build134LocationTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theAvailabilityFollowsThePlannersLocationSwitch() {
        val app = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
        val device = DeviceLocationProvider(app)
        var available: Boolean? = null
        compose.setContent { available = rememberDeviceLocationAvailable(device).available }
        compose.waitForIdle()
        assertEquals(true, available)
        compose.runOnIdle { device.setLocationOff(true) }
        compose.waitForIdle()
        assertEquals(false, available)
        // Back from the planner: no broadcast, no resume – the value follows all the same.
        compose.runOnIdle { device.setLocationOff(false) }
        compose.waitForIdle()
        assertEquals(true, available)
    }
}

/** Build 134 · the planner on the search page: time first, a floating search button, every row removable. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build134PlannerFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication() as OpenVApp

    @org.junit.Before @org.junit.After fun reset() { runBlocking { app.locations.updateSettings { AppSettings() } } }

    private fun await(why: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 20_000
        while (!condition()) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200))
            compose.mainClock.advanceTimeBy(50)
            assertTrue(why, System.currentTimeMillis() < deadline)
            Thread.sleep(10)
        }
        compose.waitForIdle()
    }

    private fun choose(field: String, typed: String, place: String) {
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag(field))).performTextInput(typed)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(place) and hasAnyAncestor(hasTestTag("place-suggestions"))).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasText(place) and hasAnyAncestor(hasTestTag("place-suggestions"))).onFirst().performClick()
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
    }

    @Test fun timeFirstAFloatingButtonAndEveryRowCanGo() {
        val vm = app.koin.get<AppViewModel>()
        runBlocking { app.locations.updateSettings { it.copy(plannerMode = true, quietMode = false, powerSaving = true) } }
        val gateway = PlaceSearchGateway({ q -> listOf(essen, bochum, herne).filter { it.name.startsWith(q.take(3)) } },
            { q -> flowOf(listOf(essen, bochum, herne).filter { it.name.startsWith(q.take(3)) }) }, true)
        var searched = 0
        compose.setContent {
            val ui by vm.state.collectAsState()
            OpenVTheme(ui.store.settings) { CompositionLocalProvider(LocalPlaceSearchGateway provides gateway) {
                SearchScreen(ui, vm, { _, _, _ -> }, { _, _, _ -> }, {}, onSearchFrom = { _, _, _, _, _ -> searched++ })
            } }
        }
        await("planner shown") { vm.state.value.store.settings.plannerMode && compose.onAllNodesWithTag("planner-start-field").fetchSemanticsNodes().isNotEmpty() }
        // "Abfahrt/Ankunft" and the time stand above the route.
        val pill = compose.onNodeWithTag("time-mode-pill").fetchSemanticsNode().boundsInRoot
        val start = compose.onNodeWithTag("planner-start-field").fetchSemanticsNode().boundsInRoot
        assertTrue("time first: $pill $start", pill.bottom <= start.top)
        // The search button floats at the bottom of the screen and can be pressed before anything is chosen.
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithTag("search-submit").assertHasClickAction().fetchSemanticsNode().boundsInRoot
        assertTrue("at the bottom: $button in $root", button.bottom > root.bottom * .8f)
        compose.onNodeWithTag("search-submit").performClick(); compose.waitForIdle()
        assertEquals(0, searched)
        compose.onNodeWithTag("search-start-hint").assertExists()
        // A route with a stop; removing the start makes the stop the start.
        choose("planner-start-field", "Ess", "Essen Hbf")
        choose("planner-destination-field", "Boc", "Bochum Hbf")
        compose.onNodeWithContentDescription("Zwischenstopp hier einfügen").performClick()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        choose("planner-stop-field", "Her", "Herne Bf")
        // A chosen place closes the keyboard: the chosen places show their "x".
        compose.onNode(hasTestTag("place-remove") and hasAnyAncestor(hasTestTag("planner-start-field"))).performClick()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNode(hasText("Herne Bf") and hasAnyAncestor(hasTestTag("planner-start-field"))).assertExists()
        compose.onAllNodesWithTag("planner-stop-field").assertCountEquals(0)
        // The button is still there and searches the route now.
        compose.onNodeWithTag("search-submit").performClick(); compose.waitForIdle()
        assertEquals(1, searched)
    }
}
