// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.NetworkClient
import dev.ambivalenton.openv.data.repository.TransitProviderFactory
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.SearchScreen
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaTypeOrNull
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

private val essen = Location("Essen Hbf", "de:05113:9289", 51.4513, 7.0135, "VRR", LocationKind.STOP)
private val bochum = Location("Bochum Hbf", "de:05911:5212", 51.4785, 7.2232, "VRR", LocationKind.STOP)
private val herne = Location("Herne Bf", "de:05916:7501", 51.5432, 7.2193, "VRR", LocationKind.STOP)
private val wanne = Location("Wanne-Eickel Hbf", "de:05916:7590", 51.5317, 7.1659, "VRR", LocationKind.STOP)
private val dortmund = Location("Dortmund Hbf", "de:05913:131", 51.5177, 7.4590, "VRR", LocationKind.STOP)
private val steele = Location("Essen-Steele", "de:05113:9150", 51.4505, 7.0790, "VRR", LocationKind.STOP)

/** Build 133 · the planner's route as data: stops, order, the way back, what is missing and the search it makes. */
class Build133PlannerLogicTest {
    private val two = listOf(PlannerPlace(1, essen), PlannerPlace(2, bochum))

    @Test fun stopsGoBetweenStartAndDestinationAndAnyRowMoves() {
        val three = plannerInserted(two, 1, 3)
        assertEquals(listOf(1L, 3L, 2L), three.map { it.id })
        // Never before the start or after the destination.
        assertEquals(listOf(1L, 4L, 2L), plannerInserted(two, 0, 4).map { it.id })
        assertEquals(listOf(1L, 4L, 2L), plannerInserted(two, 9, 4).map { it.id })
        // Build 134: every row can be removed; the next stop becomes the start or the destination.
        assertEquals(listOf(3L, 2L), plannerRemoved(three, 1).map { it.id })
        assertEquals(listOf(1L, 3L), plannerRemoved(three, 2).map { it.id })
        assertEquals(two, plannerRemoved(three, 3))
        // With only start and destination left the row stays and is emptied.
        assertEquals(listOf(PlannerPlace(1, null), PlannerPlace(2, bochum)), plannerRemoved(two, 1))
        assertEquals(listOf(PlannerPlace(1, essen), PlannerPlace(2, null)), plannerRemoved(two, 2))
        // Moved: whatever ends up first is the start.
        assertEquals(listOf(3L, 2L, 1L), plannerMoved(three, 0, 2).map { it.id })
        assertEquals(listOf(2L, 3L, 1L), plannerReversed(three).map { it.id })
        // At most four stops.
        var full = two
        repeat(6) { full = plannerInserted(full, 1, 10L + it) }
        assertEquals(PLANNER_MAX_STOPS + 2, full.size)
        assertFalse(plannerCanAddStop(full))
    }

    @Test fun theSearchKeepsThePersonsOrderAndTheStays() {
        val route = listOf(PlannerPlace(1, essen), PlannerPlace(3, herne, 15f), PlannerPlace(4, wanne), PlannerPlace(2, bochum))
        val query = plannerQuery(route, 1_000L, TimeMode.ARRIVAL, setOf(LineType.SUBURBAN))!!
        assertEquals(essen, query.origin); assertEquals(bochum, query.destination)
        assertEquals(listOf(herne, wanne), query.waypoints)
        assertEquals(WaypointOrder.MANUAL, query.waypointOrder)
        assertEquals(mapOf(waypointIdentity(herne) to 15f), query.waypointDwellMinutes)
        assertEquals(TimeMode.ARRIVAL, query.timeMode)
        assertEquals(15f, plannerStayMinutes(route))
        // A round trip over a stop is a route; start = destination without a stop is not.
        assertNull(plannerProblem(listOf(PlannerPlace(1, essen), PlannerPlace(3, herne), PlannerPlace(2, essen))))
        assertEquals(PlannerProblem.SamePlace(1), plannerProblem(listOf(PlannerPlace(1, essen), PlannerPlace(2, essen))))
    }

    @Test fun whatIsMissingIsNamedFromTheTop() {
        assertEquals(PlannerProblem.MissingStart(), plannerProblem(listOf(PlannerPlace(1), PlannerPlace(2, bochum))))
        assertEquals(PlannerProblem.MissingDestination(1), plannerProblem(listOf(PlannerPlace(1, essen), PlannerPlace(2))))
        // An opened stop left empty is not silently skipped.
        assertEquals(PlannerProblem.EmptyStop(1), plannerProblem(listOf(PlannerPlace(1, essen), PlannerPlace(3), PlannerPlace(2, bochum))))
        assertEquals(PlannerProblem.SamePlace(2), plannerProblem(listOf(PlannerPlace(1, essen), PlannerPlace(3, herne), PlannerPlace(4, herne), PlannerPlace(2, bochum))))
        assertNull(plannerQuery(listOf(PlannerPlace(1, essen), PlannerPlace(3), PlannerPlace(2, bochum)), 0L, TimeMode.DEPARTURE, localProducts))
    }

    @Test fun theMapDrawsOnlyRealPathsAndAPreviewIsTheSameWhileTheMinutesPass() {
        val ride = TripSegment("r", herne, wanne, 0L, 60_000L, LineType.SUBURBAN, "S2",
            routeShape = listOf(RoutePoint(51.5432, 7.2193), RoutePoint(51.54, 7.19), RoutePoint(51.5317, 7.1659)))
        val bus = TripSegment("b", wanne, bochum, 60_000L, 120_000L, LineType.BUS, "368",
            stops = listOf(Stopover(Location("Zwischen", latitude = 51.50, longitude = 7.20))))
        val unknown = TripSegment("u", Location("Ohne"), Location("Ort"), 0L, 1L, LineType.BUS, "1")
        val lines = plannerRouteLines(Trip("t", listOf(ride, bus, unknown), "VRR", 0L))
        // The ride follows its path; the bus goes stop to stop; a leg without coordinates is left out (never invented).
        assertEquals(2, lines.size)
        assertEquals(3, lines[0].points.size)
        assertEquals(listOf(51.5317 to 7.1659, 51.50 to 7.20, 51.4785 to 7.2232), lines[1].points)
        val query = JourneyQuery(essen, bochum, 1_000_000L)
        assertEquals(plannerPreviewKey(query, now = true), plannerPreviewKey(query.copy(time = 1_060_000L), now = true))
        assertNotEquals(plannerPreviewKey(query, now = false), plannerPreviewKey(query.copy(time = 1_000_000L + 600_000L), now = false))
        assertNotEquals(plannerPreviewKey(query, now = true), plannerPreviewKey(query.copy(waypoints = listOf(herne)), now = true))
    }

    @Test fun stopsCanBeOrderedAlongTheWayStartAndDestinationStay() {
        val route = listOf(PlannerPlace(1, essen), PlannerPlace(3, bochum, 20f), PlannerPlace(4, steele), PlannerPlace(2, dortmund))
        val ordered = dev.ambivalenton.openv.data.repository.plannerOptimized(route)!!
        assertEquals(listOf(1L, 4L, 3L, 2L), ordered.map { it.id })
        assertEquals(20f, ordered[2].stayMinutes)
        // Already in order, a single stop, a round trip or a place without coordinates: nothing to offer.
        assertNull(dev.ambivalenton.openv.data.repository.plannerOptimized(ordered))
        assertNull(dev.ambivalenton.openv.data.repository.plannerOptimized(listOf(PlannerPlace(1, essen), PlannerPlace(3, bochum), PlannerPlace(2, dortmund))))
        assertNull(dev.ambivalenton.openv.data.repository.plannerOptimized(listOf(PlannerPlace(1, essen), PlannerPlace(3, bochum), PlannerPlace(4, steele), PlannerPlace(2, essen))))
        assertNull(dev.ambivalenton.openv.data.repository.plannerOptimized(route.map { if (it.id == 4L) it.copy(place = Location("Irgendwo", "x", provider = "VRR")) else it }))
    }

    @Test fun theRouteMapKeepsItsHeightWithManyStops() {
        // Tall planner controls: without a minimum the map would vanish below 180 dp.
        assertEquals(0.dp, dev.ambivalenton.openv.ui.screens.searchActionPlacement(780.dp, 112.dp, 640.dp).mapHeight)
        val planner = dev.ambivalenton.openv.ui.screens.searchActionPlacement(780.dp, 112.dp, 640.dp, minimumMap = 280.dp)
        assertEquals(280.dp, planner.mapHeight)
        assertTrue(planner.height >= planner.mapHeight)
    }

    @Test fun aDraggedRowLandsInTheNearestSlot() {
        val order = listOf(1L, 2L, 3L)
        val height = { id: Long -> if (id == 2L) 100f else 60f }
        assertEquals(mapOf(1L to 0f, 2L to 70f, 3L to 180f), plannerSlots(order, height, 10f))
        // Row 1 held at 150 px (below row 2's middle): it goes behind row 2.
        assertEquals(1, plannerDropIndex(order, 1L, 120f, height, 10f))
        assertEquals(2, plannerDropIndex(order, 1L, 190f, height, 10f))
        assertEquals(0, plannerDropIndex(order, 3L, -40f, height, 10f))
    }
}

/** Build 133 · the route editor on screen: plus, turn-around, holding and moving, stays and removing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build133PlannerEditorTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var route by mutableStateOf(listOf(PlannerPlace(1, essen), PlannerPlace(2, bochum)))
    private var next = 3L
    private val requesters = mutableMapOf<Long, FocusRequester>()

    private fun editor(start: List<PlannerPlace> = route) {
        route = start
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = false)) { Surface { Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(20.dp)) {
                PlannerRouteEditor(route, { route = it }, { next++ }, { _, id -> requesters.getOrPut(id) { FocusRequester() } },
                    optimized = { dev.ambivalenton.openv.data.repository.plannerOptimized(it) },
                    field = { slot, m ->
                        Box(m.height(64.dp).focusRequester(slot.focusRequester).focusable()
                            .semantics { customActions = slot.actions }.testTag("field-${slot.entry.id}")) {
                            Text(slot.entry.place?.name ?: "leer")
                            // As the real field's "x" once a place is chosen.
                            Text("x", Modifier.align(androidx.compose.ui.Alignment.CenterEnd)
                                .clickable { slot.onRemove() }.testTag("remove-${slot.entry.id}"))
                        }
                    })
            } } }
        }
        settle()
    }

    private fun settle() { compose.mainClock.advanceTimeBy(3_000); compose.waitForIdle() }
    private fun top(id: Long) = compose.onNodeWithTag("field-$id").fetchSemanticsNode().boundsInRoot.top

    @Test fun aPlusOnTheSeamOpensAStopBetweenTheFields() {
        editor()
        compose.onAllNodesWithContentDescription("Zwischenstopp hier einfügen").assertCountEquals(1)
        val seam = compose.onNodeWithContentDescription("Zwischenstopp hier einfügen").fetchSemanticsNode().boundsInRoot
        val first = compose.onNodeWithTag("field-1").fetchSemanticsNode().boundsInRoot
        val second = compose.onNodeWithTag("field-2").fetchSemanticsNode().boundsInRoot
        // In the middle of the fields, on the seam between them.
        assertEquals((first.left + first.right) / 2, seam.center.x, 2f)
        assertTrue("on the seam: $first $seam $second", seam.center.y > first.bottom - 1 && seam.center.y < second.top + 1)
        compose.onNodeWithContentDescription("Zwischenstopp hier einfügen").performClick()
        settle()
        assertEquals(listOf(1L, 3L, 2L), route.map { it.id })
        assertTrue(top(1) < top(3) && top(3) < top(2))
        // Now one plus on each seam.
        compose.onAllNodesWithContentDescription("Zwischenstopp hier einfügen").assertCountEquals(2)
    }

    @Test fun theArrowOnTheEdgeTurnsTheRouteAroundAndTheFieldsSettle() {
        editor(listOf(PlannerPlace(1, essen), PlannerPlace(3, herne, 10f), PlannerPlace(2, bochum)))
        val before = listOf(top(1), top(3), top(2))
        val arrow = compose.onNodeWithContentDescription("Start und Ziel tauschen").assertHasClickAction().fetchSemanticsNode().boundsInRoot
        val field = compose.onNodeWithTag("field-1").fetchSemanticsNode().boundsInRoot
        assertTrue("right of the fields: $arrow $field", arrow.left >= field.right - 1)
        compose.onNodeWithContentDescription("Start und Ziel tauschen").performClick()
        settle()
        assertEquals(listOf(2L, 3L, 1L), route.map { it.id })
        assertEquals(10f, route[1].stayMinutes)
        assertEquals(before, listOf(top(2), top(3), top(1)))
    }

    @Test fun heldDownAFieldMovesAndTheOthersMakeRoom() {
        editor(listOf(PlannerPlace(1, essen), PlannerPlace(3, herne), PlannerPlace(2, bochum)))
        val rowStep = top(2) - top(3)
        compose.onNodeWithTag("planner-hold-0").performTouchInput { down(center) }
        compose.waitForIdle()
        repeat(8) { compose.mainClock.advanceTimeBy(100); compose.waitForIdle() }
        repeat(8) { compose.onNodeWithTag("planner-hold-0").performTouchInput { moveBy(Offset(0f, rowStep * 2 / 8)) }; compose.waitForIdle() }
        compose.onNodeWithTag("planner-hold-0").performTouchInput { up() }
        settle()
        // Essen went to the end: it is the destination now, Herne the start.
        assertEquals(listOf(3L, 2L, 1L), route.map { it.id })
        assertTrue(top(3) < top(2) && top(2) < top(1))
        // A short tap does not move anything.
        compose.onNodeWithTag("planner-hold-0").performClick(); settle()
        assertEquals(listOf(3L, 2L, 1L), route.map { it.id })
    }

    @Test fun aStopKeepsItsStayAndCanBeRemoved() {
        editor(listOf(PlannerPlace(1, essen), PlannerPlace(3, herne), PlannerPlace(2, bochum)))
        // Build 142: the capsule opens in place; + and − step through the stays.
        compose.onNodeWithTag("planner-stay-1").performClick(); compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        repeat(3) { compose.onNodeWithTag("planner-stay-more-1").performClick(); compose.waitForIdle() }
        assertEquals(15f, route[1].stayMinutes)
        compose.onNodeWithText("15 Min").assertExists()
        // After a short rest the capsule folds back and shows the stay.
        compose.mainClock.advanceTimeBy(3_000); settle()
        compose.onAllNodesWithTag("planner-stay-more-1").assertCountEquals(0)
        compose.onNodeWithText("15 Min Aufenthalt").assertExists()
        compose.onNodeWithTag("planner-stay-1").performClick(); compose.mainClock.advanceTimeBy(500); compose.waitForIdle()
        repeat(2) { compose.onNodeWithTag("planner-stay-more-1").performClick(); compose.waitForIdle() }
        assertEquals(25f, route[1].stayMinutes)
        compose.onNodeWithTag("planner-stay-clear-1").performClick(); compose.waitForIdle()
        assertEquals(0f, route[1].stayMinutes)
        compose.onNodeWithTag("remove-3").performClick(); settle()
        assertEquals(listOf(1L, 2L), route.map { it.id })
    }

    @Test fun talkBackMovesRowsWithoutDragging() {
        editor(listOf(PlannerPlace(1, essen), PlannerPlace(3, herne), PlannerPlace(2, bochum)))
        val actions = compose.onNodeWithTag("field-3").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf("Nach oben verschieben", "Nach unten verschieben", "Zwischenstopp entfernen"), actions.map { it.label })
        compose.runOnIdle { actions.first { it.label == "Nach unten verschieben" }.action() }
        settle()
        assertEquals(listOf(1L, 2L, 3L), route.map { it.id })
        // Build 134: start and destination are removed in their own words; the stop next to them takes their place.
        val start = compose.onNodeWithTag("field-1").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertTrue(start.none { it.label == "Zwischenstopp entfernen" })
        compose.runOnIdle { start.first { it.label == "Start entfernen" }.action() }
        settle()
        assertEquals(listOf(2L, 3L), route.map { it.id })
    }

    @Test fun aShorterOrderIsOfferedAndTaken() {
        editor(listOf(PlannerPlace(1, essen), PlannerPlace(3, bochum), PlannerPlace(4, steele), PlannerPlace(2, dortmund)))
        compose.onNodeWithTag("planner-optimize").performScrollTo().performClick()
        settle()
        assertEquals(listOf(1L, 4L, 3L, 2L), route.map { it.id })
        assertTrue(top(4) < top(3))
        compose.onNodeWithTag("planner-optimize").assertDoesNotExist()
    }

    @Test fun withFourStopsThereIsNoFurtherPlus() {
        editor(listOf(PlannerPlace(1, essen)) + (3L..6L).map { PlannerPlace(it, Location("Halt $it", latitude = 51.5, longitude = 7.0 + it / 100.0)) } +
            PlannerPlace(2, bochum))
        compose.onAllNodesWithContentDescription("Zwischenstopp hier einfügen").assertCountEquals(0)
    }
}

/** Build 133 · the planner on the search page: stops and stays reach the search; the map's preview asks once. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build133PlannerFlowTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication() as OpenVApp
    private var requests = 0

    // The app's own store outlives a test in the same process: planner and power saving must not reach other tests.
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

    @Test fun stopsAndStaysGoIntoTheSearchInThePersonsOrder() {
        val vm = app.koin.get<AppViewModel>()
        runBlocking { app.locations.updateSettings { it.copy(plannerMode = true, quietMode = false, powerSaving = true) } }
        val gateway = PlaceSearchGateway({ q -> listOf(essen, bochum, herne).filter { it.name.startsWith(q.take(3)) } },
            { q -> flowOf(listOf(essen, bochum, herne).filter { it.name.startsWith(q.take(3)) }) }, true)
        var searched: JourneyQuery? = null; var from: Location? = null; var to: Location? = null
        compose.setContent {
            val ui by vm.state.collectAsState()
            OpenVTheme(ui.store.settings) { CompositionLocalProvider(LocalPlaceSearchGateway provides gateway) {
                SearchScreen(ui, vm, { _, _, _ -> }, { _, _, _ -> }, {},
                    onSearchFrom = { origin, target, _, _, query -> from = origin; to = target; searched = query })
            } }
        }
        await("planner shown") { vm.state.value.store.settings.plannerMode && compose.onAllNodesWithTag("planner-start-field").fetchSemanticsNodes().isNotEmpty() }
        choose("planner-start-field", "Ess", "Essen Hbf")
        choose("planner-destination-field", "Boc", "Bochum Hbf")
        compose.onNodeWithContentDescription("Zwischenstopp hier einfügen").performClick()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        choose("planner-stop-field", "Her", "Herne Bf")
        compose.onNodeWithTag("planner-stay-1").performClick()
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        repeat(6) { compose.onNodeWithTag("planner-stay-more-1").performClick(); compose.waitForIdle() }
        // The keyboard's search action on the destination searches the complete route.
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("planner-destination-field"))).performImeAction()
        compose.waitForIdle()
        assertEquals(essen, from); assertEquals(bochum, to)
        assertEquals(listOf(herne), searched!!.waypoints)
        assertEquals(mapOf(waypointIdentity(herne) to 30f), searched!!.waypointDwellMinutes)
        assertEquals(WaypointOrder.MANUAL, searched!!.waypointOrder)
    }

    @Test fun anEmptyStopIsNamedInsteadOfSearchedWithout() {
        val vm = app.koin.get<AppViewModel>()
        runBlocking { app.locations.updateSettings { it.copy(plannerMode = true, powerSaving = true) } }
        val gateway = PlaceSearchGateway({ q -> listOf(essen, bochum).filter { it.name.startsWith(q.take(3)) } },
            { q -> flowOf(listOf(essen, bochum).filter { it.name.startsWith(q.take(3)) }) }, true)
        var searched = 0
        compose.setContent {
            val ui by vm.state.collectAsState()
            OpenVTheme(ui.store.settings) { CompositionLocalProvider(LocalPlaceSearchGateway provides gateway) {
                SearchScreen(ui, vm, { _, _, _ -> }, { _, _, _ -> }, {}, onSearchFrom = { _, _, _, _, _ -> searched++ })
            } }
        }
        await("planner shown") { compose.onAllNodesWithTag("planner-start-field").fetchSemanticsNodes().isNotEmpty() }
        choose("planner-start-field", "Ess", "Essen Hbf")
        choose("planner-destination-field", "Boc", "Bochum Hbf")
        compose.onNodeWithContentDescription("Zwischenstopp hier einfügen").performClick()
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        // The keyboard's action on a filled field first leads to the empty one; the search button names it.
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("planner-destination-field"))).performImeAction()
        compose.waitForIdle()
        assertEquals(0, searched)
        compose.onNodeWithTag("search-submit").performClick(); compose.waitForIdle()
        assertEquals(0, searched)
        compose.onNodeWithTag("planner-hint").assertExists()
    }

    /** The map's route: one request for a complete, resting route; not again for the same route; none in power saving. */
    @Test fun thePreviewAsksOnceForACompleteRoute() {
        val client = okhttp3.OkHttpClient.Builder().addInterceptor { chain ->
            requests++
            val url = chain.request().url.toString()
            val body = if ("XML_TRIP_REQUEST2" in url) javaClass.getResource("/efa-coordinate-trips.json")!!.readText() else "{}"
            okhttp3.Response.Builder().request(chain.request()).protocol(okhttp3.Protocol.HTTP_1_1).code(200).message("Fixture")
                .body(okhttp3.ResponseBody.create("application/json".toMediaTypeOrNull(), body)).build()
        }.build()
        runBlocking { app.locations.updateSettings { AppSettings(plannerMode = true) } }
        val holder = androidx.lifecycle.ViewModelStore()
        val vm = AppViewModel(app.locations, app.deviceLocation, TransitProviderFactory(NetworkClient(client) { true }),
            app.koin.get(), app.koin.get(), dev.ambivalenton.openv.data.preferences.UserPreferencesRepository(app.locations))
        holder.put("vm", vm)
        try {
            await("store ready") { vm.state.value.ready }
            // The recorded trip answer is from 25.10.2026 around 13:00.
            val recorded = java.time.ZonedDateTime.of(2026, 10, 25, 12, 55, 0, 0, transitZone).toInstant().toEpochMilli()
            // Its trips run from Herne (Konrad-Adenauer-Platz) to Dortmund (Mitte).
            val from = Location("Konrad-Adenauer-Platz 3, Herne", latitude = 51.543866, longitude = 7.218718, kind = LocationKind.ADDRESS)
            val to = Location("Mitte, Dortmund", latitude = 51.517896, longitude = 7.459296, kind = LocationKind.ADDRESS)
            val query = JourneyQuery(from, to, recorded)
            vm.previewPlannerRoute(query, now = true)
            // Edited again within the settle time: still one request.
            vm.previewPlannerRoute(query.copy(time = query.time + 30_000), now = true)
            await("preview") { vm.plannerPreview.value != null }
            val preview = vm.plannerPreview.value!!
            assertEquals(plannerPreviewKey(query, true), preview.key)
            assertNotNull("the next connection came", preview.trip)
            assertTrue("a path to draw", plannerRouteLines(preview.trip!!).isNotEmpty())
            val asked = requests
            assertTrue(asked >= 1)
            vm.previewPlannerRoute(query.copy(time = query.time + 60_000), now = true)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            assertEquals("the same route is not asked again", asked, requests)
            // Power saving: no request for a new route.
            runBlocking { app.locations.updateSettings { it.copy(powerSaving = true) } }
            await("power saving known") { vm.state.value.store.settings.powerSaving }
            vm.previewPlannerRoute(query.copy(destination = essen), now = true)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3))
            assertEquals(asked, requests)
            vm.previewPlannerRoute(null, now = true)
            assertNull(vm.plannerPreview.value)
        } finally { holder.clear() }
    }
}
