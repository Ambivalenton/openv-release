// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.NetworkCountdownChip
import dev.ambivalenton.openv.ui.OverviewEntry
import dev.ambivalenton.openv.ui.components.OverviewDetailChooser
import dev.ambivalenton.openv.ui.components.OverviewPresentationSettings
import dev.ambivalenton.openv.ui.components.overviewScreenEntries
import dev.ambivalenton.openv.ui.components.overviewScreenRows
import dev.ambivalenton.openv.ui.loadedNetworkChips
import dev.ambivalenton.openv.ui.loadingNetworkChips
import dev.ambivalenton.openv.ui.screens.OverviewAccents
import dev.ambivalenton.openv.ui.screens.overviewAccents
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val T = 1_800_000_000_000L
private val herne = Location("Herne Bf", "h", 51.54, 7.22, "TEST")
private val dortmund = Location("Dortmund Hbf", "d", 51.51, 7.46, "TEST")
private val work = Favorite(id = "work", label = "Arbeit", location = dortmund, accentSeed = 0xff926126)
private val home = Favorite(id = "home", label = "Zuhause", location = herne, accentSeed = 0xff156b56)

private fun trip(id: String, start: Long, delay: DelayInfo = DelayInfo()) = Trip(id,
    listOf(TripSegment("$id-leg", herne, dortmund, start, start + 1_800_000, LineType.BUS, "SB20", plannedStartTime = start,
        delay = delay, departurePlatform = "A")), "TEST", T)

/** Build 161 · pure rules: ticker timing, chips of the network plan, the overview's views and its display. */
class Build161RulesTest {
    @Test fun aTickerPausesThenRunsInWholeStepsAndComesBackToItsStart() {
        val travel = 120f; val speed = 40f; val step = 6f
        // At rest at its start first.
        assertEquals(0f, tickerOffset(travel, speed, step, 0L), 0f)
        assertEquals(0f, tickerOffset(travel, speed, step, TICKER_PAUSE_MS - 1), 0f)
        // Then in whole dot columns.
        val moving = (1..55).map { tickerOffset(travel, speed, step, TICKER_PAUSE_MS + it * 50L) }
        moving.forEach { assertEquals("$it", 0f, it % step, .001f) }
        assertTrue(moving.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(moving.last() > 0f)
        // After travelling the text and its gap it stands at its start again, and the cycle repeats.
        val run = (travel / speed * 1000f).toLong()
        assertEquals(0f, tickerOffset(travel, speed, step, TICKER_PAUSE_MS + run + 10), 0f)
        assertEquals(tickerOffset(travel, speed, step, TICKER_PAUSE_MS + 700), tickerOffset(travel, speed, step, 2 * (TICKER_PAUSE_MS + run) + TICKER_PAUSE_MS + 700), 0f)
        // A glide moves by whole pixels.
        val glide = tickerOffset(travel, speed, 0f, TICKER_PAUSE_MS + 333)
        assertEquals(glide, Math.round(glide).toFloat(), 0f)
        // Nothing to run: nothing moves.
        assertEquals(0f, tickerOffset(0f, speed, step, 5_000L), 0f)
    }

    @Test fun theFrameLoopSleepsWhileNothingCanChange() {
        val travel = 120f; val speed = 40f; val step = 6f
        // During the pause it waits for its end.
        assertEquals(TICKER_PAUSE_MS, tickerNextChange(travel, speed, step, 0L))
        assertEquals(600L, tickerNextChange(travel, speed, step, TICKER_PAUSE_MS - 600))
        // A stepping display waits for its next step (here 150 ms per dot column), never a whole frame loop.
        val wait = tickerNextChange(travel, speed, step, TICKER_PAUSE_MS + 10)
        assertTrue("$wait", wait in 100L..150L)
        val at = TICKER_PAUSE_MS + 10 + wait
        assertTrue(tickerOffset(travel, speed, step, at) > tickerOffset(travel, speed, step, at - 2))
        // A glide draws every frame; nothing to run sleeps for good.
        assertEquals(0L, tickerNextChange(travel, speed, 0f, TICKER_PAUSE_MS + 10))
        assertEquals(Long.MAX_VALUE, tickerNextChange(0f, speed, step, 10L))
    }

    @Test fun onlyDisplaysThatCanRunTextRunIt() {
        assertEquals(TickerMotion.COLUMN, tickerMotion(BoardDesign.DOT_MATRIX))
        assertEquals(TickerMotion.COLUMN, tickerMotion(BoardDesign.FLIP_DOT))
        assertEquals(TickerMotion.CHARACTER, tickerMotion(BoardDesign.TELETEXT))
        assertEquals(TickerMotion.SMOOTH, tickerMotion(BoardDesign.MATERIAL))
        // Split-flap modules, roller blinds and nixie tubes keep the shortened text.
        assertNull(tickerMotion(BoardDesign.NIXIE))
        assertNull(tickerMotion(BoardDesign.APP_THEME))
        // Slow mechanical discs run slower than LEDs.
        assertTrue(tickerColumns(DotStyle.DISC) < tickerColumns(DotStyle.SMD))
    }

    @Test fun networkChipsShowOnlyTimesThatAreKnownAndAhead() {
        val now = T
        val ahead = NetworkCountdownChip("e1", "Arbeit", trip("a", now + 300_000))
        val gone = NetworkCountdownChip("e2", "Uni", trip("b", now - 60_000))
        // While loading: the known time ahead stays (marked as loading), a departed one and a new line show nothing.
        val loading = loadingNetworkChips(listOf(ahead, gone), listOf("e1" to "Arbeit", "e2" to "Uni", "e3" to "Oma"), now)
        assertEquals(listOf("e1"), loading.map { it.edgeId })
        assertTrue(loading.single().loading)
        assertTrue(loading.all { it.trip != null })
        // Loaded: found times replace, a failed request keeps the time ahead, one chip per line.
        val fresh = trip("c", now + 600_000)
        val loaded = loadedNetworkChips(loading, listOf(Triple("e1", "Arbeit", null), Triple("e3", "Oma", fresh), Triple("e3", "Oma 2", trip("d", now))), now)
        assertEquals(listOf("e1", "e3"), loaded.map { it.edgeId })
        assertFalse(loaded.any { it.loading })
        assertEquals(fresh, loaded[1].trip)
    }

    @Test fun earlierSettingsKeepTheirViewAndANewChoiceKeepsTheOldFlagInStep() {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        // Saved before the views existed: cards or text.
        val cards = json.decodeFromString(OverviewSettings.serializer(), """{"cards":true}""")
        assertEquals(OverviewView.CARDS, cards.shownView)
        assertEquals(OverviewView.TEXT, json.decodeFromString(OverviewSettings.serializer(), "{}").shownView)
        assertEquals(OverviewTextStyle(), cards.text)
        assertEquals(OverviewScreenStyle(), cards.screen)
        val screen = cards.withView(OverviewView.SCREEN)
        assertEquals(OverviewView.SCREEN, screen.shownView)
        assertFalse(screen.cards)
        assertTrue(screen.withView(OverviewView.CARDS).cards)
        // Stored and read back.
        val styled = screen.copy(text = OverviewTextStyle("lora", 3, 2, OverviewHighlight.MONO, true),
            screen = OverviewScreenStyle(BoardDesign.VFD, 2, false), card = OverviewCardStyle(OverviewCardLayout.TIMELINE, false, false))
        assertEquals(styled, json.decodeFromString(OverviewSettings.serializer(), json.encodeToString(OverviewSettings.serializer(), styled)))
        // Out-of-range steps and displays no longer offered fall back.
        assertEquals(OVERVIEW_TEXT_SIZES.last(), OverviewTextStyle(size = 9).sizeFactor, 0f)
        assertEquals(BoardDesign.DOT_MATRIX, OverviewScreenStyle(BoardDesign.SPLIT_FLAP).shownDesign)
        assertTrue(OVERVIEW_SCREENS.all { tickerMotion(it) != null })
    }

    @Test fun theDisplayListsOnlyFoundConnectionsAndKnowsNoTimeItHasNot() {
        val found = OverviewEntry(work, 0, null, trip("a", T + 300_000, DelayInfo(240, 240)), loading = false)
        val searching = OverviewEntry(home, 0, null, null, loading = true)
        val entries = listOf(searching, found)
        assertEquals(listOf(found), overviewScreenEntries(entries))
        val rows = overviewScreenRows(entries)
        assertEquals(1, rows.size)
        with(rows.single()) {
            assertEquals("SB20", lineName); assertEquals("Arbeit", destination); assertEquals(T + 300_000, time)
            assertEquals("A", platform); assertEquals(4, delay.minutes)
        }
    }

    @Test fun aFittedBoardIsExactlyAsTallAsItsRows() {
        val colors = BoardColors(0xffffaa00, 0xff000000, 0xffffaa00)
        for (count in 0..12) {
            val rows = (0 until count).map { Departure("$it", herne, "SB20", LineType.BUS, "Ziel $it", T, T, DelayInfo(), "A") }
            val model = BoardPresentation("Herne Bf", rows, BoardDesign.DOT_MATRIX, colors, "", "", fitRows = true)
            for (width in listOf(180f, 260f, 380f)) {
                val height = model.fittedHeight(width, 1f)
                val layout = model.layout(width, height, 1f)
                assertTrue("$count @ $width: ${layout.rows}", layout.rows >= maxOf(1, count))
                // No empty lines: at most half a row of room is left over.
                val left = height - layout.padding * 2 - layout.header - layout.footer - layout.rowHeight * maxOf(1, count)
                assertTrue("$count @ $width: $left", left < layout.rowHeight)
                if (width >= 220 && count in 1..7) assertTrue(layout.singleLine)
            }
        }
    }

    @Test fun marksFollowTheChosenHighlighting() {
        val own = OverviewAccents(Color.Red, Color.Red.copy(alpha = .5f), Color.Green, Color.Green.copy(alpha = .5f))
        assertEquals(own, overviewAccents(OverviewHighlight.COLOR, own, Color.Blue, Color.Black))
        assertEquals(Color.Blue, overviewAccents(OverviewHighlight.ACCENT, own, Color.Blue, Color.Black).origin)
        val mono = overviewAccents(OverviewHighlight.MONO, own, Color.Blue, Color.Black)
        assertEquals(listOf(Color.Black), listOf(mono.accent, mono.muted, mono.origin, mono.originMuted).distinct())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build161UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun board(design: BoardDesign, destination: String): BoardPresentation {
        val rows = listOf(Departure("1", herne, "RE42", LineType.REGIONAL, destination, T, T, DelayInfo(), "Gleis 2"))
        return BoardPresentation("Herne Bf", rows, design, BoardColors(0xffffaa00, 0xff101010, 0xffffaa00), "", "")
    }

    @Test fun aLongDestinationRunsOnADisplayThatCanAndStandsOnOneThatCannot() {
        val long = "Mönchengladbach Hauptbahnhof / Europaplatz"
        val (plate, fields, glass) = BoardTickerRecorder.capture { BoardRenderer.render(board(BoardDesign.FLIP_DOT, long), 300f, 120f, 1f, density = 2f) }
        assertTrue(fields.isNotEmpty())
        val kept = prepareTickerFields(fields, plate, glass)
        kept.forEach { f ->
            assertNotNull(f.plate); assertEquals(f.width, f.plate!!.width)
            assertTrue(f.travel > 0f && f.speed > 0f)
            assertEquals(TickerMotion.COLUMN, f.motion)
            assertTrue(f.strip.width >= f.width)
        }
        // Outside a capture nothing is recorded and the board is drawn as always.
        assertFalse(BoardTickerRecorder.active)
        // A short destination fits: nothing runs.
        assertTrue(BoardTickerRecorder.capture { BoardRenderer.render(board(BoardDesign.FLIP_DOT, "Herne"), 300f, 120f, 1f, density = 2f) }.second.isEmpty())
        // A nixie tube cannot run text.
        assertTrue(BoardTickerRecorder.capture { BoardRenderer.render(board(BoardDesign.NIXIE, long), 300f, 120f, 1f, density = 2f) }.second.isEmpty())
    }

    @Test fun theViewSliderSwitchesTheOptionsInTheSameFrame() {
        var settings by mutableStateOf(OverviewSettings())
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = true)) { Surface { Column(Modifier.verticalScroll(rememberScrollState())) {
                OverviewPresentationSettings(settings, { change -> settings = change(settings) })
            } } }
        }
        compose.onNodeWithTag("overview-view-frame").assertIsDisplayed()
        compose.onNodeWithTag("overview-view-options-TEXT").assertIsDisplayed()
        compose.onNodeWithTag("overview-view-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.runOnIdle { assertEquals(OverviewView.SCREEN, settings.shownView) }
        compose.onNodeWithTag("overview-view-options-SCREEN").assertIsDisplayed()
        compose.onNodeWithTag("overview-screen-designs").performScrollToNode(hasTestTag("overview-screen-VFD"))
        compose.onNodeWithTag("overview-screen-VFD").performClick()
        compose.runOnIdle { assertEquals(BoardDesign.VFD, settings.screen.design) }
        compose.onNodeWithTag("overview-view-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        compose.runOnIdle { assertEquals(OverviewView.CARDS, settings.shownView); assertTrue(settings.cards) }
        compose.onNodeWithTag("overview-card-layout-COMPACT").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(OverviewCardLayout.COMPACT, settings.card.layout) }
        // The text view's font opens the app's font window and keeps the choice for the overview only.
        compose.onNodeWithTag("overview-view-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.onNodeWithTag("overview-font-select").performScrollTo().performClick()
        compose.onNodeWithTag("font-picker").assertIsDisplayed()
        compose.onNodeWithTag("font-group-SERIF").performClick()
        compose.onNodeWithTag("font-picker-list").performScrollToNode(hasTestTag("font-lora"))
        compose.onNodeWithTag("font-lora").performClick()
        compose.runOnIdle { assertEquals("lora", settings.text.fontId) }
        compose.onNodeWithTag("overview-font-current", useUnmergedTree = true).assertTextEquals("Lora")
    }

    @Test fun detailsArePillsWithACounterAndStartingPoints() {
        var settings by mutableStateOf(OverviewSettings().withSentencePreset(SentencePreset.EVERYDAY))
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = true)) { Surface { Column(Modifier.verticalScroll(rememberScrollState())) {
                OverviewDetailChooser(settings) { change -> settings = change(settings) }
            } } }
        }
        compose.onNodeWithTag("overview-details-frame").assertIsDisplayed()
        val before = compose.runOnIdle { settings.showDuration }
        val pill = compose.onNodeWithTag("overview-detail-duration").performScrollTo()
        if (before) pill.assertIsOn() else pill.assertIsOff()
        pill.performClick()
        compose.runOnIdle { assertEquals(!before, settings.showDuration) }
        // No starting point matches any more: the own choice is named.
        compose.onNodeWithTag("overview-details-own").assertIsDisplayed()
        compose.onNodeWithTag("overview-details-preset-DETAILED").performClick()
        compose.runOnIdle { assertEquals(SentencePreset.DETAILED, settings.sentencePreset()) }
    }
}
