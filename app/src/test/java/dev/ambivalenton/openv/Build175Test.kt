// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.AppSettings
import dev.ambivalenton.openv.data.model.ThemeMode
import dev.ambivalenton.openv.ui.components.HeaderLiquid
import dev.ambivalenton.openv.ui.components.SectionHeading
import dev.ambivalenton.openv.ui.components.WaveShape
import dev.ambivalenton.openv.ui.components.WaveImprint
import dev.ambivalenton.openv.ui.components.LocalWaveImprint
import dev.ambivalenton.openv.ui.components.LocalNavigationClearance
import dev.ambivalenton.openv.ui.components.LocalScreenTitleGap
import dev.ambivalenton.openv.ui.components.headerLiquidBar
import dev.ambivalenton.openv.ui.components.resultsTopBar
import dev.ambivalenton.openv.ui.screens.ResultsScreen
import dev.ambivalenton.openv.ui.AppUiState
import dev.ambivalenton.openv.ui.LoadState
import dev.ambivalenton.openv.data.model.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.ambivalenton.openv.ui.components.headingWaveEnvelope
import dev.ambivalenton.openv.ui.components.headingWavePieces
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * The shallow, symmetric heading wave and its straight-line rendering in quiet mode.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
class Build175Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theMinimalHeaderEdgeReplacesTheFlatRuleOnlyWhileLoading() {
        val imprint = WaveImprint()
        val themes = listOf(AppTheme.entries.first { it.themeLanguage == ThemeLanguage.GLOW_EDGE }, AppTheme.OS_WIN_7)
        var theme by mutableStateOf(themes.first())
        var loading by mutableStateOf(true)
        lateinit var density: Density
        compose.setContent {
            val settings = AppSettings(appTheme = theme, quietMode = true, minimalistMode = true)
            OpenVTheme(settings) {
                density = LocalDensity.current
                CompositionLocalProvider(LocalWaveImprint provides imprint, LocalScreenTitleGap provides 7.dp) {
                    Surface(Modifier.fillMaxSize()) {
                        Column {
                            Box(Modifier.fillMaxWidth().height(64.dp).resultsTopBar(imprint, minimal = true).testTag("compact-bar"))
                            ResultsScreen(AppUiState(ready = true, store = StoredState(settings = settings), futureLoading = loading),
                                {}, {}, {}, {}, {}, {}, {})
                        }
                    }
                }
            }
        }
        for (design in themes) {
            compose.runOnIdle { theme = design; loading = true }
            compose.waitForIdle()
            val bar = compose.onNodeWithTag("compact-bar").fetchSemanticsNode().boundsInRoot
            val liquid = requireNotNull(imprint.liquid(density))
            assertEquals(1f, imprint.headerWeight(density, minimal = true), .01f)
            assertTrue(liquid.edge(bar.left) - liquid.edge(bar.center.x) > with(density) { 4.dp.toPx() })
            assertTrue(liquid.edge(bar.center.x) >= bar.bottom)
            val bitmap = compose.runOnIdle {
                val view = compose.activity.window.decorView
                Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
            }
            val file = File("../audit/build175/images/minimal-${design.name.lowercase()}.png")
            file.parentFile!!.mkdirs()
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            compose.runOnIdle { loading = false }
            compose.waitForIdle()
            assertEquals(0f, imprint.headerWeight(density, minimal = true), .01f)
        }
    }

    @Test fun theHeadingEnvelopeRisesFromBothEdgesToTheWord() {
        val width = 400f; val reach = 120f
        assertEquals(0f, headingWaveEnvelope(0f, width, reach), 0f)
        assertEquals(0f, headingWaveEnvelope(width, width, reach), 0f)
        assertEquals(1f, headingWaveEnvelope(reach, width, reach), 0f)
        assertEquals(1f, headingWaveEnvelope(width / 2f, width, reach), 0f)
        // Rising all the way, and the same on both sides.
        var last = -1f
        for (x in 0..120 step 10) { val e = headingWaveEnvelope(x.toFloat(), width, reach); assertTrue(e >= last); last = e }
        for (x in listOf(10f, 47f, 99f)) assertEquals(headingWaveEnvelope(x, width, reach), headingWaveEnvelope(width - x, width, reach), 1e-5f)
        // Degenerate sizes give no wave instead of NaN.
        assertEquals(0f, headingWaveEnvelope(5f, 0f, reach), 0f)
        assertEquals(0f, headingWaveEnvelope(5f, width, 0f), 0f)
        assertEquals(0f, headingWaveEnvelope(5f, Float.NaN, reach), 0f)
    }

    @Test fun theWordAndTheButtonCutTheWaveIntoPieces() {
        val pieces = headingWavePieces(400f, listOf(150f..250f, 340f..400f))
        assertEquals(listOf(0f..150f, 250f..340f), pieces)
        assertEquals(listOf(0f..400f), headingWavePieces(400f, emptyList()))
        // A cut wider than the row leaves nothing; slivers under a pixel are dropped.
        assertTrue(headingWavePieces(400f, listOf(-10f..410f)).isEmpty())
        assertTrue(headingWavePieces(400f, listOf(-10f..399.5f)).isEmpty())
    }

    /** Rows of a column of [bitmap] that clearly differ from the background (the wave, not its faint shadow). */
    private fun inkRows(bitmap: Bitmap, x: Int, background: Int, top: Int, bottom: Int): List<Int> = (top until bottom).filter { y ->
        val p = bitmap.getPixel(x, y)
        abs(android.graphics.Color.red(p) - android.graphics.Color.red(background)) +
            abs(android.graphics.Color.green(p) - android.graphics.Color.green(background)) +
            abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(background)) > 90
    }

    @Test fun theHeadingWaveRisesGentlyAndBecomesStraightInQuietMode() {
        var paper = Color.Unspecified
        var quiet by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            OpenVTheme(AppSettings(themeMode = ThemeMode.LIGHT, quietMode = quiet)) {
                paper = androidx.compose.material3.MaterialTheme.colorScheme.surface
                Surface(Modifier.fillMaxSize()) { Column(Modifier.padding(top = 40.dp)) {
                    SectionHeading("Favoriten") { Box(Modifier.size(48.dp).testTag("probe-button")) }
                } }
            }
        }
        compose.mainClock.advanceTimeBy(64)
        val heading = compose.onNodeWithTag("section-heading", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val word = compose.onNodeWithTag("section-heading-text", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithTag("probe-button", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        // The word stands in the middle of the screen, not in the middle of the room left of the button.
        assertEquals(heading.center.x, word.center.x, 1.5f)
        fun render() = compose.runOnIdle {
            val view = compose.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        val bitmap = render()
        val file = File("../audit/build175/images/heading-wave.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val background = paper.toArgb()
        val top = heading.top.toInt(); val bottom = heading.bottom.toInt()
        /** Height swept by the wave over a few columns around [x] (one column alone only shows the line's thickness). */
        fun spread(image: Bitmap, x: Float, columns: Int = 1): Int = (0 until columns).flatMap { inkRows(image, x.toInt() + it, background, top, bottom) }
            .let { if (it.isEmpty()) 0 else it.max() - it.min() + 1 }
        val stroke = 2.4f * 2f // xhdpi
        // Flat at the screen edge: only the line itself (with its anti-aliased rim).
        val edge = spread(bitmap, heading.left + 2f)
        assertTrue("edge spread $edge", edge in 1..(stroke * 2f + 2f).toInt())
        val nearWordStart = heading.left + heading.width * .2f
        val nearWordWidth = (heading.width * .14f).toInt()
        val nearWord = spread(bitmap, nearWordStart, nearWordWidth)
        assertTrue("near-word sweep $nearWord vs edge $edge", nearWord > edge + 1)
        assertTrue("only a quarter of the old text-height wave", nearWord <= edge + word.height * .25f + 2f)
        // The wave is cut out under the button (nothing drawn there) and does not run into the word's gap.
        assertEquals(0, (button.left.toInt() + 2 until button.right.toInt() - 2).sumOf { inkRows(bitmap, it, background, top, bottom).size })
        // Mirror-symmetric about the middle where both sides are drawn (left of the word vs. right of it before the button).
        val mid = heading.center.x
        for (d in listOf(heading.width * .2f, heading.width * .24f, heading.width * .28f)) {
            if (mid + d >= button.left - 12f) continue
            assertEquals("spread at ±$d", spread(bitmap, mid - d).toFloat(), spread(bitmap, mid + d).toFloat(), 3f)
        }
        bitmap.recycle()
        compose.runOnIdle { quiet = true }
        compose.mainClock.advanceTimeBy(128)
        val straight = render()
        assertEquals(inkRows(straight, (heading.left + 2f).toInt(), background, top, bottom),
            inkRows(straight, nearWordStart.toInt(), background, top, bottom))
        assertTrue(spread(straight, nearWordStart, nearWordWidth) in 1..(stroke + 2f).toInt())
        straight.recycle()
        compose.mainClock.autoAdvance = true
    }

    @Test fun theHeaderLiquidKeepsTheSameDistanceAboveTheWaveAndRestsBesideIt() {
        val shape = WaveShape(mid = 200f, span = 360f, wavelength = 80f, amplitude = 5f, phase = .7f, stroke = 8f, fade = 30f)
        val liquid = HeaderLiquid(shape, left = 20f, centre = 300f, presence = 1f, gap = 12f, rest = 13f, shoulder = 40f)
        // Over the wave: crests and troughs alike, the edge is the same distance above the line.
        for (x in listOf(30f, 60f, 110f, 150f, 200f, 255f, 300f, 370f)) {
            val line = 300f + shape.offset(x)
            assertEquals(12f, line - liquid.edge(x + 20f), 1e-3f)
        }
        // Beside the wave (past the shoulder) it rests just below the line; never anywhere below that.
        assertEquals(313f, liquid.edge(20f + 20f - 60f), 1e-3f)
        assertEquals(313f, liquid.edge(20f + 380f + 60f), 1e-3f)
        for (x in -40..480 step 5) assertTrue(liquid.edge(x.toFloat()) <= 313f + 1e-3f)
        // Pressed in deeply: the dent is far more than the wave's own height.
        assertTrue(313f - liquid.edge(20f + 200f) > 2 * shape.amplitude)
        // A fading wave lets the liquid flow back to rest.
        val fading = HeaderLiquid(shape, 20f, 300f, presence = 0f, gap = 12f, rest = 13f, shoulder = 40f)
        assertEquals(313f, fading.edge(220f), 1e-3f)
        assertEquals(0f, fading.weight(260f, Density(2f)), 0f)
        // Once the wave has scrolled up under the header, the liquid is gone.
        assertEquals(0f, liquid.weight(340f, Density(2f)), 0f)
        assertEquals(1f, liquid.weight(260f, Density(2f)), 0f)
    }

    @Test fun theLoadingWavePressesTheHeaderInOnTheConnectionsPage() {
        val now = System.currentTimeMillis() / 60_000 * 60_000
        val a = Location("Bochum Hbf", "a", 51.47, 7.22, "VRR"); val b = Location("Dortmund Hbf", "b", 51.51, 7.45, "VRR")
        val trips = (0 until 4).map { i ->
            val t0 = now + i * 15 * 60_000L
            Trip("t$i", listOf(TripSegment("r$i", a, b, t0, t0 + 25 * 60_000L, LineType.REGIONAL, "RE3")), "VRR", now)
        }
        val settings = AppSettings(themeMode = ThemeMode.LIGHT, quietMode = true)
        val imprint = WaveImprint()
        var paper = Color.Unspecified
        compose.setContent {
            OpenVTheme(settings) {
                paper = androidx.compose.material3.MaterialTheme.colorScheme.background
                CompositionLocalProvider(LocalWaveImprint provides imprint, LocalNavigationClearance provides 112.dp, LocalScreenTitleGap provides 14.dp) {
                    Surface(Modifier.fillMaxSize(), color = paper) { Column {
                        Box(Modifier.fillMaxWidth().height(64.dp).headerLiquidBar(imprint, paper).testTag("probe-bar"))
                        ResultsScreen(AppUiState(ready = true, store = StoredState(settings = settings), query = JourneyQuery(a, b, now),
                            trips = LoadState(trips), futureLoading = true), {}, {}, {}, {}, {}, {}, {})
                    } }
                }
            }
        }
        compose.waitForIdle()
        val wave = compose.onNodeWithTag("loading-wave", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag("probe-bar", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val bitmap = compose.runOnIdle {
            val view = compose.activity.window.decorView
            Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
        }
        val file = File("../audit/build175/images/header-liquid.png"); file.parentFile!!.mkdirs()
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val background = paper.toArgb()
        fun tinted(x: Float, y: Float): Boolean {
            val p = bitmap.getPixel(x.toInt(), y.toInt())
            return abs(android.graphics.Color.red(p) - android.graphics.Color.red(background)) +
                abs(android.graphics.Color.green(p) - android.graphics.Color.green(background)) +
                abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(background)) in 6..80
        }
        // The bar and the search details form one tinted header.
        assertTrue("bar tinted", tinted(bar.left + 4f, bar.center.y))
        assertTrue("search details tinted", tinted(bar.left + 4f, (bar.bottom + wave.top) / 2f))
        // Where the liquid ends going down from the search details.
        fun liquidBottom(x: Float): Float {
            var y = (bar.bottom + wave.top) / 2f
            while (y < wave.bottom + 40f && tinted(x, y)) y += 1f
            return y
        }
        // Beside the wave the liquid rests below the line; above the wave it is pressed in deeply.
        val rest = liquidBottom(wave.left + 3f)
        val pressed = (0 until 40).map { liquidBottom(wave.center.x + it * 3f) }
        assertTrue("rests below the line at the edge ($rest vs ${wave.center.y})", rest > wave.center.y)
        assertTrue("pressed in above the wave (${pressed.max()} vs $rest)", pressed.max() < rest - 12f)
        // It follows the wave: crests and troughs give an edge that rises and falls.
        assertTrue("follows the wave ${pressed.min()}..${pressed.max()}", pressed.max() - pressed.min() >= 4f)
        // No wave, no liquid.
        assertNotNull(imprint.liquid(Density(2f)))
        bitmap.recycle()
    }
}
