// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.*
import dev.ambivalenton.openv.ui.components.AppBuilderSettings
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import dev.ambivalenton.openv.ui.tutorial.TutorialPaths
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import okhttp3.*
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Build 136 · the layout of the "App-Baukasten" as data. */
class Build136LayoutTest {
    @Test fun aLayoutAlwaysHoldsEveryPageAndBlockAndOneVisiblePage() {
        val partial = AppLayout(tabs = listOf(HomeTab.DEPARTURES), blocks = listOf(PageBlock.SEARCH_FAVORITES))
        val n = partial.normalized()
        assertEquals(listOf(HomeTab.DEPARTURES, HomeTab.OVERVIEW, HomeTab.SEARCH), n.tabs)
        assertEquals(PageBlock.entries.toSet(), n.blocks.toSet())
        assertEquals(PageBlock.SEARCH_FAVORITES, n.blocksOf(HomeTab.SEARCH).first())
        // Hiding everything keeps the search.
        assertEquals(listOf(HomeTab.SEARCH), AppLayout(hiddenTabs = HomeTab.entries.toSet()).visibleTabs)
        // The last visible page cannot be hidden.
        val one = AppLayout().withTab(HomeTab.OVERVIEW, false).withTab(HomeTab.DEPARTURES, false)
        assertEquals(listOf(HomeTab.SEARCH), one.visibleTabs)
        assertEquals(one, one.withTab(HomeTab.SEARCH, false))
    }

    @Test fun blocksMoveWithinTheirPageOnly() {
        val moved = AppLayout().withBlockOrder(HomeTab.SEARCH, listOf(PageBlock.SEARCH_FAVORITES, PageBlock.SEARCH_ROUTE, PageBlock.SEARCH_TIME,
            PageBlock.SEARCH_SAVED, PageBlock.SEARCH_RECENT, PageBlock.SEARCH_FREQUENT))
        assertEquals(PageBlock.SEARCH_FAVORITES, moved.blocksOf(HomeTab.SEARCH).first())
        assertEquals(AppLayout().blocksOf(HomeTab.DEPARTURES), moved.blocksOf(HomeTab.DEPARTURES))
        val hidden = moved.withBlock(PageBlock.SEARCH_TIME, false)
        assertFalse(PageBlock.SEARCH_TIME in hidden.visibleBlocks(HomeTab.SEARCH))
        // Resetting a page restores its order and visibility, nothing else.
        val other = hidden.withBlock(PageBlock.DEPARTURES_NEARBY, false).resetPage(HomeTab.SEARCH)
        assertEquals(AppLayout().blocksOf(HomeTab.SEARCH), other.blocksOf(HomeTab.SEARCH))
        assertTrue(other.shows(PageBlock.SEARCH_TIME)); assertFalse(other.shows(PageBlock.DEPARTURES_NEARBY))
        assertTrue(AppLayout().isDefault); assertFalse(other.isDefault)
    }

    @Test fun theOldSwitchesMoveIntoTheLayoutAndItIsStored() {
        val old = AppSettings(overview = OverviewSettings(showQuotes = false), board = BoardSettings(hiddenInApp = true))
        val migrated = old.withLayoutMigrated()
        assertFalse(migrated.layout.shows(PageBlock.OVERVIEW_HEADER)); assertFalse(migrated.layout.shows(PageBlock.DEPARTURES_BOARD))
        assertTrue(migrated.overview.showQuotes); assertFalse(migrated.board.hiddenInApp)
        assertEquals(migrated, migrated.withLayoutMigrated())
        // Stored and read back unchanged; an old file without a layout reads as the default one.
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        val custom = AppSettings(layout = AppLayout().withTabOrder(listOf(HomeTab.DEPARTURES, HomeTab.SEARCH, HomeTab.OVERVIEW)).withTab(HomeTab.OVERVIEW, false))
        assertEquals(custom.layout, json.decodeFromString(AppSettings.serializer(), json.encodeToString(AppSettings.serializer(), custom)).layout)
        assertEquals(AppLayout(), json.decodeFromString(AppSettings.serializer(), "{}").layout)
    }
}

/** Build 136 · the navigation follows the pages of the "App-Baukasten". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build136NavigationTest {
    private val state = MutableStateFlow(StoredState(onboardingVersion = 1, completedTutorials = TutorialPaths.all.map { it.id }.toSet(),
        settings = AppSettings(originMode = OriginMode.MANUAL, manualOrigin = Location("Essen Hbf", "e", 51.45, 7.01, "VRR", LocationKind.STOP),
            autoRefresh = false, manualOriginChangedAt = System.currentTimeMillis(),
            layout = AppLayout().withTabOrder(listOf(HomeTab.DEPARTURES, HomeTab.SEARCH, HomeTab.OVERVIEW)).withTab(HomeTab.OVERVIEW, false))))
    private val compose = createAndroidComposeRule<MainActivity>()
    private val fixture = object : ExternalResource() {
        override fun before() {
            val store = object : androidx.datastore.core.DataStore<StoredState> {
                override val data = state
                override suspend fun updateData(transform: suspend (StoredState) -> StoredState) = transform(state.value).also { state.value = it }
            }
            val client = OkHttpClient.Builder().addInterceptor { chain -> Response.Builder().request(chain.request())
                .protocol(Protocol.HTTP_1_1).code(200).message("Fixture").body("{}".toResponseBody()).build() }.build()
            (RuntimeEnvironment.getApplication() as OpenVApp).koin.loadModules(listOf(org.koin.dsl.module {
                single<LocationRepository> { LocationRepository(store) }
                single<NetworkClient> { NetworkClient(client) }
            }))
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(fixture).around(compose)
    private fun tabs(): List<String> = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes()
        .map { node ->
            (if (SemanticsProperties.Text in node.config) node.config[SemanticsProperties.Text].joinToString { t -> t.text } else "") +
                (if (SemanticsProperties.ContentDescription in node.config) node.config[SemanticsProperties.ContentDescription].joinToString() else "")
        }

    @Test fun hiddenPagesLeaveThePillAndTheOrderIsTheChosenOne() {
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("main-tabs-pager").fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        val shown = tabs()
        assertTrue("$shown", shown.indexOfFirst { "Abfahrten" in it } in 0 until shown.indexOfFirst { "Suchen" in it })
        assertTrue("$shown", shown.none { "Übersicht" in it })
        // The overview comes back at the end, and the page in view stays the one it was.
        compose.onNode(hasText("Suchen") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        compose.waitForIdle()
        state.value = state.value.copy(settings = state.value.settings.copy(layout = state.value.settings.layout.withTab(HomeTab.OVERVIEW, true)))
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val again = tabs()
        assertTrue("$again", again.indexOfFirst { "Übersicht" in it } > again.indexOfFirst { "Suchen" in it })
        compose.onNodeWithTag("main-screen-title").assertTextEquals("Suchen")
        // Only one page left: no navigation pill at all.
        state.value = state.value.copy(settings = state.value.settings.copy(layout = AppLayout().withTab(HomeTab.OVERVIEW, false).withTab(HomeTab.DEPARTURES, false)))
        compose.waitForIdle(); compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
        val left = tabs().filter { name -> listOf("Übersicht", "Suchen", "Abfahrten").any { it in name } }
        assertTrue("$left", left.isEmpty())
        compose.onNodeWithTag("main-screen-title").assertTextEquals("Suchen")
    }
}

/** Build 136 · the settings page of the "App-Baukasten". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build136BuilderUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private var settings by mutableStateOf(AppSettings(quietMode = false))

    private fun builder() {
        compose.setContent {
            OpenVTheme(settings) { Surface { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
                AppBuilderSettings(settings) { change -> settings = change(settings) }
            } } }
        }
        settle()
    }
    private fun settle() { compose.mainClock.advanceTimeBy(1_500); compose.waitForIdle() }
    private fun top(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top

    @Test fun aTappedPageShowsItsBlocksAndATapHidesABlock() {
        builder()
        // Build 137: it opens on the page on the left.
        compose.onNodeWithTag("builder-blocks-OVERVIEW").assertExists()
        compose.onNodeWithTag("builder-page-DEPARTURES").performClick(); settle()
        compose.onNodeWithTag("builder-blocks-DEPARTURES").assertExists()
        compose.onNodeWithTag("builder-block-DEPARTURES_BOARD").performScrollTo().performClick(); settle()
        assertFalse(settings.layout.shows(PageBlock.DEPARTURES_BOARD))
        compose.onNodeWithTag("builder-reset-page").assertExists().performClick(); settle()
        assertTrue(settings.layout.shows(PageBlock.DEPARTURES_BOARD))
    }

    @Test fun heldAndDraggedABlockChangesPlacesWithItsNeighbour() {
        builder()
        compose.onNodeWithTag("builder-page-SEARCH").performClick(); settle()
        val step = top("builder-block-SEARCH_TIME") - top("builder-block-SEARCH_ROUTE")
        compose.onNodeWithTag("builder-block-SEARCH_ROUTE").performTouchInput {
            down(center); advanceEventTime(800)
            repeat(10) { moveBy(androidx.compose.ui.geometry.Offset(0f, step * 1.2f / 10)); advanceEventTime(16) }
            up()
        }
        settle()
        assertEquals(listOf(PageBlock.SEARCH_TIME, PageBlock.SEARCH_ROUTE), settings.layout.blocksOf(HomeTab.SEARCH).take(2))
        assertTrue(top("builder-block-SEARCH_TIME") < top("builder-block-SEARCH_ROUTE"))
        // TalkBack: "Nach unten verschieben" moves one step.
        val actions = compose.onNodeWithTag("builder-block-SEARCH_TIME").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { actions.first { it.label == "Nach unten verschieben" }.action() }
        settle()
        assertEquals(listOf(PageBlock.SEARCH_ROUTE, PageBlock.SEARCH_TIME), settings.layout.blocksOf(HomeTab.SEARCH).take(2))
    }

    @Test fun pagesMoveAndTheLastVisibleOneStays() {
        builder()
        val actions = compose.onNodeWithTag("builder-page-OVERVIEW").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { actions.first { it.label == "Weiter nach hinten" }.action() }
        settle()
        assertEquals(listOf(HomeTab.SEARCH, HomeTab.OVERVIEW, HomeTab.DEPARTURES), settings.layout.tabs)
        compose.onNodeWithTag("builder-page-switch-OVERVIEW").performClick(); settle()
        compose.onNodeWithTag("builder-page-switch-DEPARTURES").performClick(); settle()
        assertEquals(listOf(HomeTab.SEARCH), settings.layout.visibleTabs)
        compose.onNodeWithTag("builder-page-switch-SEARCH").performClick(); settle()
        assertEquals(listOf(HomeTab.SEARCH), settings.layout.visibleTabs)
        compose.onNodeWithTag("builder-last-page").assertExists()
        compose.onNodeWithTag("builder-reset-all").performScrollTo().performClick(); settle()
        assertTrue(settings.layout.isDefault)
    }
}

/** Build 136 · the search page builds itself from its blocks in their order. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h1200dp-mdpi")
class Build136SearchBlocksTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val app get() = RuntimeEnvironment.getApplication() as OpenVApp
    @org.junit.Before @org.junit.After fun reset() { kotlinx.coroutines.runBlocking { app.locations.updateSettings { AppSettings() } } }

    private var shown = false
    private fun search(layout: AppLayout) {
        val vm = app.koin.get<dev.ambivalenton.openv.ui.AppViewModel>()
        kotlinx.coroutines.runBlocking { app.locations.updateSettings { it.copy(quietMode = true, layout = layout) } }
        if (!shown) { shown = true; compose.setContent {
            val ui by vm.state.collectAsState()
            OpenVTheme(ui.store.settings) { dev.ambivalenton.openv.ui.screens.SearchScreen(ui, vm, { _, _, _ -> }, { _, _, _ -> }, {}) }
        } }
        val deadline = System.currentTimeMillis() + 20_000
        while (vm.state.value.store.settings.layout != layout) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200))
            compose.mainClock.advanceTimeBy(50)
            assertTrue("layout applied", System.currentTimeMillis() < deadline)
            Thread.sleep(10)
        }
        compose.mainClock.advanceTimeBy(1_000); compose.waitForIdle()
    }

    @Test fun theTimeStandsWhereItWasPutAndTheRouteCanGo() {
        search(AppLayout().withBlockOrder(HomeTab.SEARCH, listOf(PageBlock.SEARCH_ROUTE, PageBlock.SEARCH_FAVORITES, PageBlock.SEARCH_TIME)))
        val favourites = compose.onNodeWithText("Favoriten").fetchSemanticsNode().boundsInRoot
        val time = compose.onNodeWithTag("search-time").fetchSemanticsNode().boundsInRoot
        assertTrue("time below the favourites: $time $favourites", time.top > favourites.bottom)
        compose.onNodeWithTag("origin-morph").assertExists()
        // Build 170: start and destination always stay, so a search is always possible; the time can go.
        search(AppLayout().withBlock(PageBlock.SEARCH_ROUTE, false).withBlock(PageBlock.SEARCH_TIME, false))
        compose.onNodeWithTag("origin-morph").assertExists()
        compose.onNodeWithTag("time-mode-pill").assertDoesNotExist()
        compose.onNodeWithText("Favoriten").assertExists()
    }
}
