// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Region
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.OverviewEntry
import dev.ambivalenton.openv.ui.OverviewUiState
import dev.ambivalenton.openv.ui.components.offDotValueAt
import dev.ambivalenton.openv.ui.components.overviewNoteLines
import dev.ambivalenton.openv.ui.components.overviewScreenNotes
import dev.ambivalenton.openv.ui.components.overviewScreenRows
import dev.ambivalenton.openv.ui.components.previewClock
import dev.ambivalenton.openv.ui.components.SHAPE_SHADOW_ALPHA
import dev.ambivalenton.openv.ui.components.SHAPE_SHADOW_STEPS
import dev.ambivalenton.openv.ui.components.shadowCopies
import dev.ambivalenton.openv.ui.network.NetworkChipRequest
import dev.ambivalenton.openv.ui.network.NetworkGeometry
import dev.ambivalenton.openv.ui.network.NetworkPlanOptionsFrame
import dev.ambivalenton.openv.ui.network.SheetCorner
import dev.ambivalenton.openv.ui.network.cornerClearance
import dev.ambivalenton.openv.ui.network.placeNetworkChips
import dev.ambivalenton.openv.ui.network.planInset
import dev.ambivalenton.openv.ui.screens.BoardOptionsFrame
import dev.ambivalenton.openv.ui.screens.OverviewDesignSettings
import dev.ambivalenton.openv.ui.screens.overviewStageScale
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sqrt

private const val T = 1_800_000_000_000L
private const val MIN = 60_000L
private val herne = Location("Herne Bf", "h", 51.54, 7.22, "TEST")
private val wanne = Location("Wanne-Eickel Hbf", "w", 51.53, 7.16, "TEST")
private val gelsenkirchen = Location("Gelsenkirchen Hbf", "g", 51.50, 7.10, "TEST")
private val work = Favorite(id = "work", label = "Arbeit", location = gelsenkirchen, accentSeed = 0xff926126)

/** Walk 3 min, RE 42 for 10 min, 4 min wait, bus SB20 for 12 min. */
private fun journey() = Trip("j", listOf(
    TripSegment("walk", herne, herne, T, T + 3 * MIN, LineType.WALK, ""),
    TripSegment("re", herne, wanne, T + 3 * MIN, T + 13 * MIN, LineType.REGIONAL, "RE42", departurePlatform = "2"),
    TripSegment("bus", wanne, gelsenkirchen, T + 17 * MIN, T + 29 * MIN, LineType.BUS, "SB20"),
), "TEST", T)

/** Only departure and destination: the row itself shows them. */
private val bare = OverviewSettings(showArrivalTime = false, showOriginStop = false)

/** Build 162 · pure rules: sliders with an "Aus" dot, the plan's margins, the screen view's detail lines, the display's corners. */
class Build162RulesTest {
    @Test fun theOffDotIsOffAndTheTrackSnapsOrMovesFreely() {
        val stops = listOf(10f, 20f, 30f, 40f, 50f, 60f)
        // Dot 0..22, track 36..336.
        assertNull(offDotValueAt(5f, 22f, 36f, 336f, 10f..60f, stops, hasOff = true))
        assertNull(offDotValueAt(28f, 22f, 36f, 336f, 10f..60f, stops, hasOff = true))
        assertEquals(10f, offDotValueAt(30f, 22f, 36f, 336f, 10f..60f, stops, hasOff = true))
        assertEquals(30f, offDotValueAt(36f + 300f * .42f, 22f, 36f, 336f, 10f..60f, stops, hasOff = true))
        assertEquals(60f, offDotValueAt(900f, 22f, 36f, 336f, 10f..60f, stops, hasOff = true))
        // Without stops the value follows the finger.
        assertEquals(NETWORK_VEHICLE_SPEEDS.start + .5f * (NETWORK_VEHICLE_SPEEDS.endInclusive - NETWORK_VEHICLE_SPEEDS.start),
            offDotValueAt(186f, 22f, 36f, 336f, NETWORK_VEHICLE_SPEEDS, null, hasOff = true)!!, 1e-4f)
        // Without a dot the left end is the smallest value, never "off".
        assertEquals(0f, offDotValueAt(0f, 0f, 8f, 308f, 0f..4f, listOf(0f, 1f, 2f, 3f, 4f), hasOff = false))
    }

    @Test fun theBoardChangesEveryTenToSixtySecondsOrNotAtAll() {
        assertEquals(0, boardRotationSeconds(0))
        assertEquals(0, boardRotationSeconds(-3))
        assertEquals(10, boardRotationSeconds(1))
        assertEquals(10, boardRotationSeconds(14))
        assertEquals(20, boardRotationSeconds(15))
        assertEquals(60, boardRotationSeconds(120))
        assertEquals(20, BoardSettings(autoRotate = true).rotationSeconds)
        assertEquals(0, BoardSettings().rotationSeconds)
        // Older settings with options that are gone still load; their interval is rounded to a stop.
        val old = Json { ignoreUnknownKeys = false }.decodeFromString(BoardSettings.serializer(),
            """{"hideSettingsButtons":true,"forceMaterialInApp":true,"rotationIntervalSeconds":120}""")
        assertEquals(60, old.rotationSeconds)
    }

    @Test fun vehiclesKeepTheirPaceAndTimeChipsStayOnByDefault() {
        val settings = AppSettings()
        assertEquals(1f, settings.networkVehicleSpeed)
        assertEquals(1f, settings.shownVehicleSpeed)
        assertTrue(settings.networkTimeChips)
        assertEquals(NETWORK_VEHICLE_SPEEDS.endInclusive, settings.copy(networkVehicleSpeed = 9f).shownVehicleSpeed)
        assertEquals(NETWORK_VEHICLE_SPEEDS.start, settings.copy(networkVehicleSpeed = 0f).shownVehicleSpeed)
        assertEquals(1f, settings.copy(networkVehicleSpeed = Float.NaN).shownVehicleSpeed)
    }

    @Test fun aMarkInASheetCornerStaysOnTheSheet() {
        val root2 = sqrt(2f)
        for (reach in listOf(4f, 12f, 30f, 60f)) for (size in listOf(0f, 8f, 24f, 40f)) {
            val round = cornerClearance(reach, SheetCorner(size))
            assertTrue(round >= reach)
            // Inside a rounded corner the mark's centre is at least [reach] from the arc.
            if (round < size) assertTrue("round $reach/$size", root2 * (size - round) + reach <= size + 1e-3f)
            val cut = cornerClearance(reach, SheetCorner(size, cut = true))
            assertTrue(cut >= reach)
            // ... and from a chamfer's slanted edge x + y = size.
            assertTrue("cut $reach/$size", (2 * cut - size) / root2 >= reach - 1e-3f)
        }
        assertEquals(10f, cornerClearance(10f, SheetCorner(0f)), 0f)
    }

    @Test fun veryLargeFavouritesPushThePlanInwardsUntilTheirRingsFit() {
        val corner = SheetCorner(24f)
        val node = { pitch: Float -> pitch * 1.15f }
        val inset = planInset(400f, 5, 6, node, 10f, 4f, 2f, corner)
        assertTrue(inset > 0f)
        val geometry = NetworkGeometry(400f, 5, 6, inset)
        val need = cornerClearance(node(geometry.pitch) / 2f + 10f + 2f, corner)
        val centre = geometry.center(GridPoint(0, 0))
        assertTrue("${centre.x + 4f} >= $need", centre.x + 4f >= need - .5f)
        // Small favourites need no margin.
        assertEquals(0f, planInset(400f, 5, 6, { it * .4f }, 10f, 4f, 2f, corner), 0f)
    }

    @Test fun aTimeChipCirclesAFavouriteThatCoversItsWholeLine() {
        val node = Rect(Offset(100f, 100f) - Offset(40f, 40f), Size(80f, 80f))
        val chip = NetworkChipRequest("a", listOf(Offset(100f, 100f), Offset(130f, 100f)), Size(40f, 16f))
        val at = placeNetworkChips(listOf(chip), listOf(node), Size(400f, 400f), 4f, 2f, 60f).getValue("a")
        val rect = Rect(at - Offset(20f, 8f), Size(40f, 16f))
        assertFalse("$rect overlaps $node", rect.overlaps(node))
        // Right beside the favourite, not somewhere far away.
        assertTrue((at - node.center).getDistance() < 70f)
    }

    @Test fun detailLinesFollowTheChosenDetailsOnly() {
        assertEquals(0, overviewNoteLines(bare))
        assertEquals(0, overviewNoteLines(bare.copy(showPlatforms = true)))
        assertEquals(1, overviewNoteLines(bare.copy(showDuration = true)))
        assertEquals(1, overviewNoteLines(bare.copy(showLineNames = true, showTransport = true)))
        assertEquals(2, overviewNoteLines(OverviewSettings().withSentencePreset(SentencePreset.DETAILED)))
        val all = OverviewSettings(showTransport = true, showLineNames = true, showWalks = true, showWaitTimes = true,
            showTransfers = true, showDuration = true, showWeather = true)
        assertEquals(2, overviewNoteLines(all))
    }

    @Test fun theScreenViewShowsTheWayAndTheKeyFigures() {
        val settings = OverviewSettings(showTransport = true, showLineNames = true, showWalks = true, showWaitTimes = true,
            showTransfers = true, showDuration = true, showWeather = true, showArrivalTime = true, showOriginStop = true)
        val weather = ArrivalWeather(T, 17.6, 17.0, 61, precipitationProbability = 80)
        val entry = OverviewEntry(work, 0, null, journey(), loading = false, weather = weather)
        val notes = overviewScreenNotes(entry, settings)
        assertEquals(2, notes.lines.size)
        val way = notes.lines[0].start
        assertEquals(listOf(
            BoardNote.Picto(BoardPictogram.STOP), BoardNote.Words("Herne Bf"),
            BoardNote.Arrow, BoardNote.Picto(BoardPictogram.WALK), BoardNote.Words("3 min"),
            BoardNote.Arrow, BoardNote.Picto(BoardPictogram.TRAIN), BoardNote.Line("RE42", LineType.REGIONAL),
            BoardNote.Arrow, BoardNote.Picto(BoardPictogram.WAIT), BoardNote.Words("4 min"),
            BoardNote.Arrow, BoardNote.Picto(BoardPictogram.BUS), BoardNote.Line("SB20", LineType.BUS),
        ), way)
        val facts = notes.lines[1].start
        assertEquals(listOf(
            BoardNote.Picto(BoardPictogram.TRANSFER), BoardNote.Words("1×"),
            BoardNote.Picto(BoardPictogram.DURATION), BoardNote.Words("29 min"),
            BoardNote.Picto(BoardPictogram.ARRIVAL), BoardNote.Words(clockTime(T + 29 * MIN)),
            BoardNote.Picto(BoardPictogram.RAIN), BoardNote.Words("18°"),
        ), facts)
        listOf(tr("%1\$s zu Fuß", tr("%1\$s Minuten", 3)), tr("%1\$s warten", tr("%1\$s Minuten", 4)), "RE42", "SB20",
            tr("Dauer %1\$s", tr("%1\$s Minuten", 29)), tr("%1\$s Grad am Ziel", 18)).forEach {
            assertTrue("$it in ${notes.spoken}", it in notes.spoken)
        }
        // Without detail details the display has no lines; without a connection it keeps its lines, empty.
        assertTrue(overviewScreenNotes(entry, bare).lines.isEmpty())
        val waiting = overviewScreenNotes(OverviewEntry(work, 0, null, null, loading = true), settings)
        assertEquals(2, waiting.lines.size); assertTrue(waiting.lines.all { it.isEmpty })
        // A direct ride says so; the platform stands in the row only when it is chosen.
        val direct = Trip("d", listOf(journey().segments[1]), "TEST", T)
        val one = overviewScreenNotes(OverviewEntry(work, 0, null, direct, loading = false), bare.copy(showTransfers = true))
        assertEquals(listOf(BoardNoteLine(listOf(BoardNote.Picto(BoardPictogram.TRANSFER), BoardNote.Words(tr("direkt"))))), one.lines)
        val entries = listOf(OverviewEntry(work, 0, null, direct, loading = false))
        assertNull(overviewScreenRows(entries, bare).single().platform)
        assertEquals("2", overviewScreenRows(entries, bare.copy(showPlatforms = true)).single().platform)
    }

    @Test fun aShortenedLineKeepsPictogramsAndArrowsWithWhatTheyIntroduce() {
        val notes = listOf(BoardNote.Picto(BoardPictogram.STOP), BoardNote.Words("Herne"), BoardNote.Arrow,
            BoardNote.Picto(BoardPictogram.BUS), BoardNote.Line("SB20", LineType.BUS), BoardNote.Words("4 min"))
        assertEquals(listOf(
            listOf(BoardNote.Picto(BoardPictogram.STOP), BoardNote.Words("Herne")),
            listOf(BoardNote.Arrow, BoardNote.Picto(BoardPictogram.BUS), BoardNote.Line("SB20", LineType.BUS)),
            listOf(BoardNote.Words("4 min")),
        ), notes.noteGroups())
    }

    @Test fun theBoardMakesRoomForItsDetailLines() {
        val rows = listOf(Departure("1", herne, "RE42", LineType.REGIONAL, "Arbeit", T, T, DelayInfo(), null),
            Departure("2", herne, "SB20", LineType.BUS, "Zuhause", T, T, DelayInfo(), null))
        val plain = BoardPresentation("", rows, BoardDesign.FLIP_DOT, BoardColors(0xffffaa00, 0xff101010, 0xffffaa00), "", "", fitRows = true)
        // A fitted board without a caption has no empty band under its rows.
        assertEquals(2 * 6f + 22f + 2 * FIT_ROW_HEIGHT + .5f, plain.fittedHeight(320f, 1f), 1e-3f)
        assertEquals(plain.fittedHeight(320f, 1f) + 12f, plain.copy(caption = "Stand 12:00").fittedHeight(320f, 1f), 1e-3f)
        val noted = plain.copy(notes = List(2) { listOf(BoardNoteLine(listOf(BoardNote.Words("x")))) }, noteLines = 1)
        val height = noted.fittedHeight(320f, 1f)
        assertTrue(height > plain.fittedHeight(320f, 1f))
        val layout = noted.layout(320f, height, 1f)
        assertTrue(layout.rows >= 2)
        assertEquals(NOTE_LINE_HEIGHT, layout.journeyLinkHeight, 1e-3f)
        assertEquals(2 * NOTE_LINE_HEIGHT, boardLayout(320f, 600f, 1f, notes = 2).journeyLinkHeight, 1e-3f)
    }

    @Test fun theStageZoomsOutTallContentButNeverEnlargesIt() {
        assertEquals(1f, overviewStageScale(180, 240), 0f)
        assertEquals(.5f, overviewStageScale(480, 240), 1e-4f)
        assertEquals(.33f, overviewStageScale(2_000, 240), 1e-4f)
        assertEquals(1f, overviewStageScale(0, 240), 0f)
    }

    @Test fun aShadowReachesEquallyFarBeyondEveryEdgeWithoutRings() {
        // The overview's flat display at 3× density: 360 × 80 dp, lifted by 7 dp.
        val (w, h, lift) = Triple(1_080f, 240f, 21f)
        val copies = shadowCopies(w, h, lift)
        assertTrue(copies.size > SHAPE_SHADOW_STEPS)
        val reaches = copies.map { c ->
            val sideways = (c.scaleX - 1f) * w / 2f; val down = (c.scaleY - 1f) * h / 2f
            assertEquals(sideways, down, 1e-3f)
            sideways
        }
        // Before, the copies grew by the short side: about 4.5 × as far to the sides as below.
        assertEquals(lift * 1.1f, reaches.first(), 1e-3f)
        reaches.zipWithNext().forEach { (a, b) -> assertTrue(a - b <= 1.6f) }
        assertEquals(SHAPE_SHADOW_ALPHA, copies.sumOf { it.alpha.toDouble() }.toFloat(), 1e-4f)
        // Small favourites keep their six copies.
        assertEquals(SHAPE_SHADOW_STEPS, shadowCopies(90f, 90f, 6f).size)
    }

    @Test fun previewsShowAQuietClock() {
        val now = T + 4 * MIN + 1_234
        val clock = previewClock(now)
        assertEquals(0L, clock % (10 * MIN))
        assertTrue(clock > now && clock <= now + 10 * MIN)
        assertEquals(clock, previewClock(now + MIN))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build162UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun region(w: Float, h: Float, corner: BoardScreenCorner, inset: Float = 0f) =
        Region().apply { setPath(screenOutline(w, h, corner, inset), Region(0, 0, w.toInt(), h.toInt())) }

    @Test fun theBlackBorderFollowsTheCornersOfTheFrame() {
        // Square corners: the border reaches into the corner; rounded and cut ones leave it open.
        assertTrue(region(200f, 100f, BoardScreenCorner(0f)).contains(1, 1))
        assertFalse(region(200f, 100f, BoardScreenCorner(20f)).contains(1, 1))
        val cut = region(200f, 100f, BoardScreenCorner(20f, cut = true))
        assertFalse(cut.contains(3, 3))
        assertTrue(cut.contains(100, 1))
        assertTrue(cut.contains(12, 12))
        // The inner edge of the border keeps the same corner, a little inside: it never pokes out of the screen.
        for (corner in listOf(BoardScreenCorner(0f), BoardScreenCorner(18f), BoardScreenCorner(18f, cut = true))) {
            val outside = region(200f, 100f, corner, 3f)
            assertFalse(outside.op(region(200f, 100f, corner), Region.Op.DIFFERENCE))
        }
    }

    @Test fun theBoardFrameHoldsOnlyTheProductsAndTheChangeSlider() {
        var settings by mutableStateOf(AppSettings(quietMode = true))
        compose.setContent {
            OpenVTheme(settings) { Surface { Column(Modifier.verticalScroll(rememberScrollState())) {
                BoardOptionsFrame(StoredState(settings = settings)) { change -> settings = change(settings) }
            } } }
        }
        compose.onNodeWithTag("board-display-options").assertIsDisplayed()
        compose.onAllNodesWithText("Standard Material Design erzwingen").assertCountEquals(0)
        compose.onAllNodesWithText("Einstellungsbuttons verbergen").assertCountEquals(0)
        val bus = compose.onNodeWithTag("board-product-BUS")
        bus.assertIsOn()
        bus.performClick()
        compose.runOnIdle { assertFalse(LineType.BUS in settings.board.products) }
        compose.onNodeWithTag("board-product-BUS").assertIsOff()
        val slider = compose.onNodeWithTag("board-rotation-interval-control")
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(33f) }
        compose.runOnIdle { assertEquals(30, settings.board.rotationSeconds) }
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.runOnIdle { assertEquals(0, settings.board.rotationSeconds); assertFalse(settings.board.autoRotate) }
    }

    @Test fun theNetworkFrameSetsPaceChipsAndSymbolSize() {
        var settings by mutableStateOf(AppSettings(quietMode = true))
        compose.setContent {
            OpenVTheme(settings) { Surface { Column(Modifier.verticalScroll(rememberScrollState())) {
                NetworkPlanOptionsFrame(settings, { change -> settings = change(settings) })
            } } }
        }
        compose.onNodeWithTag("network-options").assertIsDisplayed()
        compose.onNodeWithTag("network-vehicle-speed-control").performSemanticsAction(SemanticsActions.SetProgress) { it(1.4f) }
        compose.runOnIdle { assertTrue(settings.networkVehicles); assertEquals(1.4f, settings.networkVehicleSpeed, 1e-4f) }
        compose.onNodeWithTag("network-time-chips").performScrollTo().performClick()
        compose.runOnIdle { assertFalse(settings.networkTimeChips) }
        compose.onNodeWithTag("favorite-icon-size-control").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        compose.runOnIdle { assertEquals(favoriteIconScales.last(), settings.favoriteIconScale, 1e-4f) }
        // Off keeps the chosen pace for later.
        compose.onNodeWithTag("network-vehicle-speed-control").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        compose.runOnIdle { assertFalse(settings.networkVehicles); assertEquals(1.4f, settings.networkVehicleSpeed, 1e-4f) }
    }

    @Test fun theOverviewPageStaysStillWhileItsPreviewChanges() {
        var settings by mutableStateOf(AppSettings(quietMode = true, overview = OverviewSettings().withSentencePreset(SentencePreset.COMPACT)))
        compose.setContent {
            OpenVTheme(settings) { Surface { Box(Modifier.fillMaxSize()) {
                OverviewDesignSettings(StoredState(settings = settings), OverviewUiState(), update = { change -> settings = change(settings) })
            } } }
        }
        compose.onNodeWithTag("overview-design-preview").assertIsDisplayed()
        val stage = compose.onNodeWithTag("overview-design-preview").getBoundsInRoot()
        val chooser = compose.onNodeWithTag("overview-view-chooser").getBoundsInRoot()
        // From "Knapp" to "Ausführlich": the preview grows, the page does not move.
        compose.runOnIdle { settings = settings.copy(overview = settings.overview.withSentencePreset(SentencePreset.DETAILED)) }
        compose.waitForIdle()
        assertEquals(stage, compose.onNodeWithTag("overview-design-preview").getBoundsInRoot())
        assertEquals(chooser, compose.onNodeWithTag("overview-view-chooser").getBoundsInRoot())
        // The details are folded: only their summary shows until the section is opened.
        compose.onNodeWithTag("overview-detail-pills").assertDoesNotExist()
        compose.onNodeWithTag("overview-section-details-header").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("overview-detail-pills").performScrollTo().assertIsDisplayed()
        assertEquals(stage, compose.onNodeWithTag("overview-design-preview").getBoundsInRoot())
        assertTrue(stage.height >= 200.dp)
    }
}
