// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.LocalFootprintSeed
import dev.ambivalenton.openv.ui.components.OeffiTimelineGraph
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import java.io.File
import org.junit.Assert.*
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.semantics.getOrNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real chart draws the time chips flush on the bar; walks are liquid time frames (build 175). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build73ChartClockUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val home = Location("Wohnung", "home", 51.51, 7.46)
    private val dortmund = Location("Dortmund Hbf", "d", 51.517, 7.459, "VRR")
    private val herne = Location("Herne Bf", "h", 51.54, 7.22, "VRR")
    private val t = 1_800_000_000_000L
    private val minute = 60_000L

    /** Like the reported screenshot: a short walk to the platform, a ride, a short walk away. */
    private fun connection(i: Int, walk: Int): Trip {
        val start = t + i * 15 * minute
        val ride = start + walk * minute
        val line = if (i % 2 == 0) "RE3" else "S2"
        val type = if (i % 2 == 0) LineType.REGIONAL else LineType.SUBURBAN
        return Trip("c$i", listOf(
            TripSegment("w$i", home, dortmund, start, ride, LineType.WALK, "Fußweg", distanceMeters = walk * 80),
            TripSegment("r$i", dortmund, herne, ride, ride + 16 * minute, type, line),
            TripSegment("e$i", herne, home, ride + 16 * minute, ride + (16 + walk) * minute, LineType.WALK, "Fußweg", distanceMeters = walk * 80),
        ), "TEST", start)
    }

    private fun pixels(): Bitmap {
        val view = compose.activity.window.decorView
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }
    private fun capture(name: String) = compose.runOnIdle {
        val bitmap = pixels(); val file = File("../audit/build73/images/$name.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }; bitmap.recycle()
    }
    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    private var primary = androidx.compose.ui.graphics.Color.Unspecified
    private fun show(trips: List<Trip>, settings: AppSettings = AppSettings(), dark: Boolean = false) {
        compose.setContent {
            OpenVTheme(settings.copy(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT)) {
                primary = androidx.compose.material3.MaterialTheme.colorScheme.primary
                // The chart fits its height; this one keeps the 16-minute ride a short bar with chips.
                CompositionLocalProvider(LocalFootprintSeed provides 73L) { Surface { OeffiTimelineGraph(trips, {}, minimumHeight = 200.dp) } }
            }
        }
    }

    @Test fun departureAndArrivalChipsSitFlushOnTheBar() {
        show((0..3).map { connection(it, if (it == 1) 9 else 2) })
        compose.mainClock.advanceTimeBy(64)
        val bar = bounds("timeline-segment-c0-1")
        val departure = bounds("timeline-ride-start-1-c0")
        val arrival = bounds("timeline-ride-end-1-c0")
        assertEquals("departure label box ends on the bar top", bar.top, departure.bottom, 1.5f)
        assertEquals("arrival label box starts on the bar bottom", bar.bottom, arrival.top, 1.5f)
        capture("chart-clock-chips-light")
    }

    /** Pixels inside a walk frame (and a few around it) that change while the clock runs [millis]. */
    private fun changedAroundWalk(settings: AppSettings, millis: Long): Int {
        compose.mainClock.autoAdvance = false
        show(listOf(connection(0, 9), connection(1, 12)), settings)
        compose.mainClock.advanceTimeBy(2_400)
        val frame = bounds("timeline-walk-c0-0")
        assertTrue("the walk has a frame", frame.height > 10f)
        val before = compose.runOnIdle { pixels() }
        compose.mainClock.advanceTimeBy(millis)
        val after = compose.runOnIdle { pixels() }
        var changed = 0
        for (y in (frame.top.toInt() - 8).coerceAtLeast(0) until (frame.bottom.toInt() + 8).coerceAtMost(before.height))
            for (x in frame.left.toInt().coerceAtLeast(0) until frame.right.toInt().coerceAtMost(before.width))
                if (before.getPixel(x, y) != after.getPixel(x, y)) changed++
        before.recycle(); after.recycle()
        compose.mainClock.autoAdvance = true
        return changed
    }

    /** Build 175: the walk is a liquid time frame. Its outline flows calmly. */
    @Test fun walkFramesFlow() {
        val moving = changedAroundWalk(AppSettings(), 900)
        capture("chart-walk-frame-liquid")
        assertTrue("the outline flows ($moving pixels changed)", moving > 30)
    }

    /** With "Bewegung reduzieren" the wave stands still: no frame loop runs for it. */
    @Test fun walkFramesStandStillInQuietMode() {
        assertEquals(0, changedAroundWalk(AppSettings(quietMode = true), 900))
    }

    @Test fun aWalkFrameHoldsTheStartOfWalkingAndTheDepartureBelowIt() {
        show(listOf(connection(0, 15), connection(1, 15)))
        compose.mainClock.advanceTimeBy(64)
        val frame = bounds("timeline-walk-c0-0")
        val start = bounds("timeline-walk-start-c0")
        val departure = bounds("timeline-ride-start-1-c0")
        val bar = bounds("timeline-segment-c0-1")
        assertEquals("the frame ends on the bar", bar.top, frame.bottom, 1.5f)
        assertTrue("walking starts at the top of the frame", start.top >= frame.top - 1f && start.bottom < departure.top)
        assertEquals("the departure stands at the bottom, on the bar", bar.top, departure.bottom, 1.5f)
        // No footprints and no wave line in the chart any more, whatever the footprint setting.
        compose.onAllNodes(SemanticsMatcher("footprints") { node ->
            node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.let {
                it.startsWith("timeline-footprints-") || it.startsWith("timeline-walk-wave-") } ?: false
        }, useUnmergedTree = true).assertCountEquals(0)
    }

    @Test fun darkModeKeepsReadableChips() {
        compose.mainClock.autoAdvance = false
        show((0..3).map { connection(it, if (it % 2 == 0) 2 else 12) }, dark = true)
        compose.mainClock.advanceTimeBy(2_400)
        capture("chart-clock-chips-dark")
        compose.mainClock.autoAdvance = true
    }

    @Test fun theWalkFrameAndVehicleChipAreThreeQuartersOfTheirPriorWidth() {
        val walk = connection(0, 9)
        val ride = connection(1, 2).let { it.copy(id = "ride", segments = it.segments.filterNot { leg -> leg.isWalk }) }
        var oldClockWidth = 0f
        compose.setContent {
            OpenVTheme(AppSettings(quietMode = true)) {
                val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                oldClockWidth = rememberTextMeasurer().measure("88:88", style).size.width.toFloat()
                Surface { OeffiTimelineGraph(listOf(walk, ride, connection(5, 2)), {}, minimumHeight = 200.dp) }
            }
        }
        val d = compose.density.density
        val walkBar = bounds("timeline-segment-c0-1").width
        val rideBar = bounds("timeline-segment-ride-0").width
        assertEquals(.75f * minOf(oldClockWidth + 14f * d, walkBar), bounds("timeline-walk-c0-0").width, 1f)
        assertEquals(.75f * minOf(oldClockWidth + 12f * d, rideBar), bounds("timeline-ride-start-0-ride").width, 1f)
    }

    @Test fun quietModeKeepsTheChipsOnTheBar() {
        show((0..3).map { connection(it, 12) }, AppSettings(quietMode = true))
        compose.mainClock.advanceTimeBy(64)
        assertEquals(bounds("timeline-segment-c0-1").top, bounds("timeline-ride-start-1-c0").bottom, 1.5f)
        capture("chart-clock-chips-quiet")
    }
}
