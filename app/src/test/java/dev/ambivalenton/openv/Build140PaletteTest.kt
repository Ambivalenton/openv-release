// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import android.graphics.Region
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Build 140 · the mixing palette: the wells fill the palette for any number of colours (the timeline has nine line
 * colours plus the two special wells – the palette opened no more in 1.2.1.7), never overlap, never leave the
 * palette's outline and keep the thumb hole free.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build140PaletteTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun wellsFillThePaletteWithoutOverlapForAnyNumberOfColours() {
        for (wide in listOf(false, true)) for (spread in listOf(false, true)) for (fields in 1..12) {
            val w = 1000f; val h = w * mixingPaletteAspect(fields, wide)
            val spots = mixingPaletteLayout(fields, spread, 7, wide)
            assertEquals(fields + 1 + (if (spread) 1 else 0), spots.size)
            val path = mixingPalettePath(w, h, 1f, wide, spots.size)
            val region = Region().apply { setPath(path, Region(0, 0, w.toInt(), h.toInt())) }
            val hole = mixingPaletteHole(spots.size, wide); val holeR = mixingPaletteHoleRadius(w, h, 1f)
            spots.forEachIndexed { i, s ->
                val cx = s.x * w; val cy = s.y * h; val r = s.radius * w
                for (k in 0 until 16) {
                    val a = k * Math.PI / 8
                    val px = (cx + cos(a) * r * 1.03).toInt(); val py = (cy + sin(a) * r * 1.03).toInt()
                    assertTrue("wide=$wide spread=$spread n=$fields well $i leaves the palette at ($px,$py)", region.contains(px, py))
                }
                assertTrue("well $i covers the thumb hole", hypot(cx - hole.x * w, cy - hole.y * h) > r + holeR * 1.6f)
                spots.forEachIndexed { j, o -> if (j > i)
                    assertTrue("wide=$wide n=$fields wells $i and $j overlap", hypot(cx - o.x * w, cy - o.y * h) >= (r + o.radius * w) * 1.04f) }
            }
            // The colour wells share one size.
            assertEquals(1, spots.take(fields).map { it.radius }.distinct().size)
        }
    }

    private fun shot(name: String) {
        if (System.getenv("OPENV_SHOTS") == null) return
        compose.runOnIdle {
            val v = android.view.inspector.WindowInspector.getGlobalWindowViews().lastOrNull { it.isShown && it.width > 0 } ?: compose.activity.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
            val f = File("../audit/b140/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun theTimelinePaletteOpensWithAllItsWells() {
        var settings by mutableStateOf(AppSettings(appTheme = AppTheme.BLUE_HOUR, quietMode = true))
        compose.setContent { OpenVTheme(settings) { Surface {
            TimelinePaletteDialog(settings, settings.timelineTheme, {}, { change -> settings = change(settings) })
        } } }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNodeWithTag("palette-spread").assertExists()
        compose.onNodeWithTag("palette-reset").assertExists()
        assertEquals(LineType.entries.size, compose.onAllNodes(hasTestTagPrefix("palette-field-")).fetchSemanticsNodes().size)
        shot("timeline")
    }

    @Test fun theAppPaletteLooksRight() {
        val settings = AppSettings(appTheme = AppTheme.NORDIC_ICE, quietMode = true)
        compose.setContent { OpenVTheme(settings) { Surface { AppThemePaletteDialog(settings, AppTheme.NORDIC_ICE, {}, { }) } } }
        compose.mainClock.advanceTimeBy(2_000); compose.waitForIdle()
        compose.onNodeWithTag("palette-spread").assertExists()
        shot("app")
    }

    private fun hasTestTagPrefix(prefix: String) = SemanticsMatcher("tag starts with $prefix") { node ->
        node.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsProperties.TestTag) { null }?.startsWith(prefix) == true }
}
