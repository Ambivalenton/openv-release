// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.data.repository.parseEfaTrip
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

private val dortmund = Location("Dortmund Hbf", "d", 51.517, 7.459, "VRR")
private val bochum = Location("Bochum Hbf", "b", 51.478, 7.223, "VRR")
private val herne = Location("Herne Bf", "h", 51.54, 7.22, "VRR")
private const val T = 1_800_000_000_000L
private const val MIN = 60_000L

/** Two rides with a transfer in Bochum; [departure] and [arrival] change the first ride's platforms. */
private fun journey(id: String = "c0", start: Long = T, departure: Pair<String, String?> = "3" to null,
    arrival: Pair<String, String?> = "5" to null, onward: Pair<String, String?> = "7" to null, notices: List<String> = emptyList()) = Trip(id, listOf(
    TripSegment("r1", dortmund, bochum, start, start + 22 * MIN, LineType.SUBURBAN, "S1", departurePlatform = departure.first,
        plannedDeparturePlatform = departure.second, arrivalPlatform = arrival.first, plannedArrivalPlatform = arrival.second,
        direction = "Essen Hbf", notices = notices),
    TripSegment("w1", bochum, bochum, start + 22 * MIN, start + 26 * MIN, LineType.WALK, "Fußweg"),
    TripSegment("r2", bochum, herne, start + 30 * MIN, start + 44 * MIN, LineType.REGIONAL, "RE3", departurePlatform = onward.first,
        plannedDeparturePlatform = onward.second, arrivalPlatform = "1", direction = "Hamm"),
), "TEST", start)

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
class Build154LogicTest {
    private fun fixture(name: String) = javaClass.getResource("/$name")!!.readText()

    private fun JsonElement.with(path: List<Any>, value: JsonElement): JsonElement {
        if (path.isEmpty()) return value
        val head = path.first()
        return when (this) {
            is JsonObject -> JsonObject(this + (head as String to this[head]!!.with(path.drop(1), value)))
            is JsonArray -> JsonArray(mapIndexed { i, e -> if (i == head) e.with(path.drop(1), value) else e })
            else -> error("no container at $head")
        }
    }

    /** The provider's current and timetable platforms are read for boarding and alighting. */
    @Test fun changedPlatformsAreReadForBothEnds() {
        var raw: JsonElement = Json.parseToJsonElement(fixture("efa-trips.json")).jsonObject["trips"]!!.jsonArray.first()
        raw = raw.with(listOf("legs", 1, "points", 0, "platformName"), JsonPrimitive("6"))
        raw = raw.with(listOf("legs", 1, "points", 1, "platformName"), JsonPrimitive("5"))
        val trip = parseEfaTrip(raw)!!
        val ride = trip.segments.withIndex().filter { !it.value.isWalk }.last()
        assertEquals("4", ride.value.plannedDeparturePlatform); assertEquals("2", ride.value.plannedArrivalPlatform)
        val changes = trip.platformChanges()
        assertEquals(listOf(PlatformCall.DEPARTURE, PlatformCall.ARRIVAL), changes.map { it.call })
        assertEquals("jetzt Gleis 6 statt 4", changes[0].text.replace("Steig", "Gleis").replace("Bussteig", "Gleis"))
        // Unchanged rides in the same answer stay unmarked, and a missing platform never counts as a change.
        assertTrue(parseEfaTrip(Json.parseToJsonElement(fixture("efa-trips.json")).jsonObject["trips"]!!.jsonArray.first())!!.platformChanges().isEmpty())
        assertNull(TripSegment("x", dortmund, bochum, T, T + MIN, LineType.REGIONAL, "RE1", departurePlatform = null, plannedDeparturePlatform = "3")
            .departurePlatformChange(0))
        assertNull(TripSegment("x", dortmund, bochum, T, T + MIN, LineType.REGIONAL, "RE1", departurePlatform = "Gleis 3", plannedDeparturePlatform = "3")
            .departurePlatformChange(0))
    }

    /** Operators' own words for a changed platform are recognised and tied to the right call. */
    @Test fun noticesAboutChangedPlatformsAreRecognised() {
        fun hits(text: String) = scanJourneyNotices(journey(notices = listOf(text)))
        hits("Gleiswechsel: Abfahrt heute von Gleis 3.").single().let {
            assertEquals(NoticeEffect.PLATFORM_CHANGED, it.effect)
            assertEquals(NoticeCall.BOARDING, it.targets.first().call); assertEquals("Gleiswechsel beim Einstieg", it.label())
        }
        assertEquals(NoticeEffect.PLATFORM_CHANGED, hits("In Bochum Hbf hält der Zug heute an Gleis 5.").single().effect)
        assertTrue(hits("In Bochum Hbf abweichend von Gleis 7.").single().targets.any { it.call == NoticeCall.ALIGHTING && it.stopName == "Bochum Hbf" })
        assertEquals(NoticeEffect.PLATFORM_CHANGED, hits("Platform change: the train now departs from platform 3.").single().effect)
        // Without a stop named, a ride's own notice is shown at its boarding.
        assertEquals(NoticeCall.BOARDING, hits("Bitte beachten Sie den Gleiswechsel.").single().targets.single().call)
        // A mere possibility or nothing about platforms is no hit.
        assertTrue(hits("Eventuell kann es zu einem Gleiswechsel kommen.").isEmpty())
        assertTrue(hits("Fahrradmitnahme eingeschränkt.").isEmpty())
        // The bar's marks name notices and data changes together.
        val both = journeyWarningMarks(journey(departure = "4" to "3"), scanJourneyNotices(journey(departure = "4" to "3", notices = listOf("Gleiswechsel in Dortmund Hbf."))))
        assertTrue(both[0]!!, both[0]!!.contains("Gleiswechsel bei der Abfahrt: jetzt Gleis 4 statt 3"))
        assertTrue(both[0]!!, both[0]!!.contains("Gleiswechsel beim Einstieg"))
    }

    /** The assistant names a changed platform in every place it speaks about boarding or changing trains. */
    @Test fun theAssistantWarnsAboutChangedPlatforms() {
        val trip = journey(departure = "4" to "3", arrival = "8" to "5", onward = "9" to "7")
        val session = PinnedJourneySession(id = "p", favorite = Favorite("z", "Zuhause", herne),
            query = JourneyQuery(dortmund, herne, T - 30 * MIN), initialTrip = trip, routing = AppSettings())
        // A separate alert once a boarding within the hour has a new platform – keyed by the platform, so a second change alerts again.
        val alert = platformChangeAlert(session, T - 30 * MIN)!!
        assertEquals("Gleiswechsel", alert.title)
        assertEquals("S1 Richtung Essen Hbf fährt in Dortmund Hbf jetzt Gleis 4 statt 3 ab.", alert.message)
        assertNotEquals(alert.key, platformChangeAlert(session.copy(trip = journey(departure = "6" to "3", arrival = "8" to "5")), T - 30 * MIN)!!.key)
        assertNull("not hours ahead", platformChangeAlert(session, T - 3 * 60 * MIN))
        assertNull("nothing changed", platformChangeAlert(session.copy(trip = journey()), T - 30 * MIN))
        // The boarding alert itself says "Gleiswechsel", not just the new number.
        val board = smartJourneyAlert(session, T - MIN, null)!!
        assertEquals(JourneyAlertKind.BOARD, board.kind)
        assertTrue(board.message, board.message.contains("Gleiswechsel: jetzt Gleis 4 statt 3"))
        // The transfer: arrival and onward platform both changed.
        val transfer = transferNodes(trip).single()
        assertTrue(transfer.platformChanged)
        assertTrue(transfer.snippet(), transfer.snippet().contains("Ankunft – jetzt Gleis 8 statt 5"))
        assertTrue(transfer.snippet(), transfer.snippet().contains("Gleiswechsel: weiter jetzt Gleis 9 statt 7"))
        // While riding towards the transfer, the summary line names it, too.
        val riding = assistantTravelSummary(session, T + 5 * MIN)
        assertTrue(riding.change, riding.change.contains("Gleiswechsel: jetzt Gleis 9 statt 7"))
        assertTrue(riding.change, riding.change.contains("Ankunft jetzt Gleis 8 statt 5"))
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build154UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun save(name: String) {
        if (System.getenv("OPENV_SHOTS") == null) return
        compose.runOnIdle {
            val v = compose.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
            val f = File("../audit/b154/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** The bar of a ride with a changed platform carries the plaque, the band and the spoken sentence. */
    @Test fun theBarShowsAChangedPlatform() {
        val trips = listOf(journey("c0", T, departure = "4" to "3"), journey("c1", T + 15 * MIN), journey("c2", T + 30 * MIN, arrival = "8" to "5"))
        compose.setContent {
            OpenVTheme(AppSettings()) {
                CompositionLocalProvider(LocalFootprintSeed provides 73L) { Surface { OeffiTimelineGraph(trips, {}, minimumHeight = 520.dp) } }
            }
        }
        compose.mainClock.advanceTimeBy(400)
        // The plaque is drawn into the bar (the bar is one node for TalkBack): amber pixels near the top of the first ride.
        val bar = compose.onNodeWithTag("timeline-segment-c0-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val plain = compose.onNodeWithTag("timeline-segment-c1-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        fun amber(b: androidx.compose.ui.geometry.Rect, top: Boolean): Int = compose.runOnIdle {
            val v = compose.activity.window.decorView
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bmp))
            val y0 = if (top) b.top.toInt() else (b.bottom - 90).toInt(); var n = 0
            for (y in y0 until (y0 + 90).coerceAtMost(b.bottom.toInt())) for (x in b.left.toInt() until b.right.toInt()) {
                val p = bmp.getPixel(x, y)
                if (android.graphics.Color.red(p) > 200 && android.graphics.Color.green(p) in 130..175 && android.graphics.Color.blue(p) < 60) n++
            }
            n
        }
        assertTrue("plaque on the changed ride (${amber(bar, true)})", amber(bar, true) > 150)
        assertTrue("no plaque on an unchanged ride", amber(plain, true) < 20)
        // TalkBack hears it on the column.
        val spoken = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .mapNotNull { node -> node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }?.joinToString() }
        assertTrue(spoken.toString(), spoken.any { it.contains("Gleiswechsel bei der Abfahrt: jetzt Gleis 4 statt 3") })
        assertTrue(spoken.toString(), spoken.any { it.contains("Gleiswechsel bei der Ankunft: jetzt Gleis 8 statt 5") })
        save("bar")
    }

    /** The route timeline and the transfer card tag a changed platform with the former one. */
    @Test fun theTimelineTagsAChangedPlatform() {
        val trip = journey(departure = "4" to "3", arrival = "8" to "5", onward = "9" to "7")
        compose.setContent {
            OpenVTheme(AppSettings()) { Surface { Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                ModernRouteTimeline(trip)
                TransferPlatformDetails(transferNodes(trip).single())
            } } }
        }
        compose.mainClock.advanceTimeBy(800)
        compose.onAllNodesWithContentDescription("Gleiswechsel bei der Abfahrt: jetzt Gleis 4 statt 3").onFirst().assertExists()
        compose.onAllNodesWithContentDescription("Gleiswechsel bei der Ankunft: jetzt Gleis 8 statt 5").onFirst().assertExists()
        compose.onAllNodesWithContentDescription("Gleiswechsel bei der Abfahrt: jetzt Gleis 9 statt 7").onFirst().assertExists()
        save("timeline")
    }
}
