// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.PinnedJourneyCard
import dev.ambivalenton.openv.ui.components.ExpandedPinnedJourneyBrief
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Build 125 · test drive in the S2: the card flipped between "07:13" and "ca. 07:16 +3 Min." (own GPS estimate
 * against the provider, decided afresh with every fix), and it said too much – "S2 · Ankunft Gleis 6" while
 * sitting in the S2, the onward ride in a big box twenty minutes before the change.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build125CardTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val now = System.currentTimeMillis() / 60_000 * 60_000
    private val min = 60_000L

    @Test fun theOwnEstimateIsHeldAndDoesNotFlip() {
        val provider = now + 20 * min
        val threshold = 120_000L
        fun step(held: LocalArrivalHold?, local: Long) = decideLocalArrivalHold(held, "k", local, provider, threshold, false, now)
        // Build 156: a slight disagreement (2.5 min) is not shown at all – the live value stays.
        var h = step(null, provider + 150_000)
        assertNull(h.time)
        // Ten minutes behind: the weighted mean (85 % location) is shown.
        h = step(h, provider + 10 * min); assertEquals(provider + 510_000, h.time)
        // Wavering around it (9, 10.5, 9.5 min): the shown time stays where it is.
        for (local in listOf(provider + 9 * min, provider + 630_000, provider + 570_000)) {
            h = step(h, local); assertEquals("held at $local", provider + 510_000, h.time)
        }
        // A real change of a minute and more is followed.
        h = step(h, provider + 14 * min); assertEquals(provider + 714_000, h.time)
        // Clear agreement again: back to the provider – and it stays there for small differences.
        h = step(h, provider + 30_000); assertNull(h.time)
        h = step(h, provider + 100_000); assertNull(h.time)
        // An own estimate never makes a provider forecast earlier.
        assertNull(step(null, provider - 5 * min).time)
    }

    private fun place(name: String, id: String, lat: Double, lon: Double) = Location(name, id, lat, lon, "VRR")
    private val start = place("Recklinghausen Süd", "s", 51.57, 7.20)
    private val hbf = place("Dortmund Hbf", "h", 51.517, 7.459)
    private val hacheney = place("Hacheney", "z", 51.48, 7.48)

    private fun trip(arriveIn: Long, stops: Boolean = true): Trip {
        val sArrival = now + arriveIn
        val calls = if (!stops) emptyList() else (0..9).map { k -> val at = now - 20 * min + k * (sArrival - (now - 20 * min)) / 9
            Stopover(if (k == 0) start else if (k == 9) hbf else place("Halt $k", "x$k", 51.55 - k / 100.0, 7.25 + k / 50.0), at, at) }
        val s2 = TripSegment("s2", start, hbf, now - 20 * min, sArrival, LineType.SUBURBAN, "S2", arrivalPlatform = "6", direction = "Dortmund Hbf",
            stops = calls, delay = DelayInfo(0, 0), departureSource = TimeSource.PROGNOSIS, arrivalSource = TimeSource.PROGNOSIS)
        val u = TripSegment("u49", hbf, hacheney, sArrival + 5 * min, sArrival + 16 * min, LineType.SUBWAY, "U49",
            departurePlatform = "2", direction = "Dortmund Hacheney")
        return Trip("trip", listOf(s2, u), "VRR", now)
    }

    @Test fun projectionUsesTheHeldDecision() {
        val t = trip(20 * min)
        val provider = t.segments[0].effectiveArrival()
        val held = projectJourneyTimes(t, now, held = HeldArrival(0, provider + 3 * min)).leg(0)!!.arrival
        assertEquals(provider + 3 * min, held.time)
        assertTrue(held.approximate)
        assertEquals(provider, projectJourneyTimes(t, now, held = HeldArrival(0, null)).leg(0)!!.arrival.time)
    }

    @Test fun theStageFollowsStopsAndTime() {
        assertEquals(BriefStage.CALM, briefStage(BriefStepKind.ALIGHT, 9, now + 25 * min, now))
        assertEquals(BriefStage.SOON, briefStage(BriefStepKind.ALIGHT, 2, now + 6 * min, now))
        assertEquals(BriefStage.SOON, briefStage(BriefStepKind.ALIGHT, 9, now + 3 * min, now))
        // Without the ride's stops, "one stop" is the destination itself: only the time decides.
        assertEquals(BriefStage.CALM, briefStage(BriefStepKind.ALIGHT, 1, now + 25 * min, now, stopsKnown = false))
    }

    private fun texts(): List<String> = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text } }

    private fun show(trip: Trip) {
        val session = PinnedJourneySession(favorite = Favorite("bfw", "BFW", hacheney), query = JourneyQuery(start, hacheney, now),
            initialTrip = trip, routing = AppSettings())
        val state = stabilizedAssistantState(PinnedJourneyState(), PinnedJourneyState(session, PinnedTrackingStatus.RUNNING), System.currentTimeMillis())
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) { Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(16.dp)) { PinnedJourneyCard(state, {}, {}) }
        } } }
        compose.waitForIdle()
    }

    @Test fun onTheRideOnlyWhereAndWhenItEnds() {
        show(trip(22 * min))
        val all = texts()
        assertTrue(all.toString(), all.any { it == "Ankunft" })
        assertTrue(all.toString(), all.any { it == "Dortmund Hbf" })
        // Not repeated while sitting in it: the line and the arrival platform.
        assertFalse(all.toString(), all.any { "S2 ·" in it || "Ankunft Gleis" in it })
        // The onward ride waits in one quiet line, without its platform.
        assertTrue(all.toString(), all.any { it.startsWith("Weiter mit U49 um") })
        compose.onAllNodesWithTag("card-platform", useUnmergedTree = true).assertCountEquals(0)
        assertTrue(all.toString(), all.any { it.startsWith("Am Ziel") })
        save("ride")
    }

    @Test fun shortlyBeforeTheChangeTheOnwardRideComesToTheFront() {
        show(trip(3 * min))
        val all = texts()
        assertTrue(all.toString(), all.any { it == "Aussteigen in Dortmund Hbf" })
        assertTrue(all.toString(), all.any { it == "Weiter mit U49" })
        compose.onNodeWithTag("card-platform", useUnmergedTree = true).assertExists()
        assertEquals(all.toString(), 1, all.count { "Dortmund Hbf" in it && "Hacheney" !in it })
        save("change-soon")
    }

    @Test fun theExpandedCardKeepsTheStopAndClockInOneWideColumn() {
        val journey = trip(22 * min).let { it.copy(segments = it.segments.take(1)) }
        val session = PinnedJourneySession(favorite = Favorite("bfw", "Ziel", hbf), query = JourneyQuery(start, hbf, now),
            initialTrip = journey, routing = AppSettings())
        val state = stabilizedAssistantState(PinnedJourneyState(), PinnedJourneyState(session, PinnedTrackingStatus.RUNNING), now)
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = true)) {
                PinnedJourneyCard(state, {}, {}, modifier = Modifier.fillMaxSize(), expanded = true)
            }
        }
        val body = compose.onNodeWithTag("pinned-journey-body", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val place = compose.onNodeWithTag("card-next-place", useUnmergedTree = true).assertTextEquals("Dortmund Hbf").fetchSemanticsNode().boundsInRoot
        val clock = compose.onNodeWithTag("pinned-expanded-clock", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertEquals("the stop can use the same wide area as the clock", clock.width, place.width, 1f)
        assertTrue("the clock has its own row", place.bottom < clock.top)
        assertTrue("the key information starts in the upper part of the card", place.top in body.top..(body.top + body.height * .35f))
        compose.onNodeWithTag("card-upcoming-stop", useUnmergedTree = true).assertExists()
        save("expanded")
    }

    @Test
    @Config(qualifiers = "de-rDE-w320dp-h690dp-xhdpi")
    fun aLongStationAndTransferStayReadableOnANarrowDarkScreenWithLargeType() {
        val brief = PinnedJourneyBrief(
            kind = BriefStepKind.ALIGHT, place = "Recklinghausen Hauptbahnhof", time = now + min,
            approximate = true, line = "S2", platform = null, delayMinutes = 5, stopsLeft = 1,
            next = BriefBoarding("SB20", LineType.BUS, "Herne Wanne-Eickel Hauptbahnhof", "Bussteig 12",
                now + 9 * min, TransferStatus.AT_RISK, null),
            arrival = now + 30 * min, arrivalApproximate = true, arrivalChange = 5, alert = null,
        )
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.65f)) {
                OpenVTheme(AppSettings(appTheme = AppTheme.AMOLED_BLACK, quietMode = true)) {
                    Surface(Modifier.fillMaxSize()) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(14.dp)) {
                            ExpandedPinnedJourneyBrief(brief, Color(0xFFFF9D69), Color(0xFFFF9D69), now)
                        }
                    }
                }
            }
        }
        save("expanded-dark-large-font")
        fun checkText(node: SemanticsNodeInteraction): TextLayoutResult {
            val result = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(result) }
            val layout = result.single()
            assertFalse(layout.layoutInput.text.text, layout.hasVisualOverflow)
            return layout
        }
        val station = checkText(compose.onNodeWithTag("card-next-place", useUnmergedTree = true))
        assertTrue(station.lineCount > 1)
        val time = checkText(compose.onNodeWithTag("card-time", useUnmergedTree = true))
        assertEquals(1, time.lineCount)
        checkText(compose.onNodeWithTag("card-delay", useUnmergedTree = true))
        checkText(compose.onNodeWithText("Richtung Herne Wanne-Eickel Hauptbahnhof", useUnmergedTree = true))
        checkText(compose.onNodeWithTag("card-platform", useUnmergedTree = true))
        checkText(compose.onNodeWithTag("card-transfer", useUnmergedTree = true))
        checkText(compose.onNodeWithTag("card-arrival", useUnmergedTree = true))
        val arrivalChange = checkText(compose.onNodeWithTag("card-arrival-change", useUnmergedTree = true))
        assertEquals(1, arrivalChange.lineCount)
    }

    @Test fun aBriefExactForecastDoesNotBlinkTheEstimateMarkerOrMoveTheClock() {
        var brief by mutableStateOf(PinnedJourneyBrief(BriefStepKind.ARRIVE, "Recklinghausen Hbf", now + min,
            true, "S2", null, 5, 4, null, now + min, true, 0, null))
        var displayNow by mutableStateOf(now)
        compose.setContent { OpenVTheme {
            Column(Modifier.width(320.dp)) { ExpandedPinnedJourneyBrief(brief, Color.Blue, Color.Blue, displayNow) }
        } }
        val marker = compose.onNodeWithTag("card-time-estimate", useUnmergedTree = true)
        val time = compose.onNodeWithTag("card-time", useUnmergedTree = true)
        val top = time.fetchSemanticsNode().boundsInRoot.top
        repeat(3) {
            compose.runOnIdle { brief = brief.copy(approximate = false) }
            compose.runOnIdle { displayNow += 2_000 }
            marker.assertExists()
            compose.runOnIdle { brief = brief.copy(approximate = true); displayNow += 1_000 }
        }
        compose.runOnIdle { brief = brief.copy(approximate = false) }
        compose.runOnIdle { displayNow += 8_500 }
        marker.assertDoesNotExist()
        assertEquals(top, time.fetchSemanticsNode().boundsInRoot.top, 1f)
    }

    private fun save(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(android.graphics.Canvas(it)) }
        val file = File("../audit/build125/card-$name.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
}
