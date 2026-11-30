// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/** Build 142 · motifs leave the designs for "Hintergrund", the colour field, "Neon" and the stay capsule. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build142LogicTest {
    private fun draw(w: Int, h: Int, block: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): Bitmap {
        val image = ImageBitmap(w, h)
        CanvasDrawScope().draw(Density(2f), LayoutDirection.Ltr, Canvas(image), Size(w.toFloat(), h.toFloat()), block)
        return image.asAndroidBitmap()
    }

    /** Every design lies on colour and gradients only: no hard edge anywhere in its ground (the former motifs had them). */
    @Test fun everyDesignsOwnGroundIsColourAndGradientOnly() {
        val shown = groupedAppThemes().flatMap { it.second }
        for (theme in shown) {
            val c = theme.defaultColors()
            val bg = Color(c.background); val primary = Color(c.accent); val secondary = Color(c.secondary)
            val ground = draw(180, 360) { drawRect(bg); drawThemeGround(theme, bg, primary, secondary) }
            var steepest = 0
            for (y in 0 until 360 step 3) for (x in 1 until 180) {
                val a = ground.getPixel(x - 1, y); val b = ground.getPixel(x, y)
                val d = maxOf(abs(((a shr 16) and 0xff) - ((b shr 16) and 0xff)), abs(((a shr 8) and 0xff) - ((b shr 8) and 0xff)), abs((a and 0xff) - (b and 0xff)))
                if (d > steepest) steepest = d
            }
            assertTrue("${theme.name}: an edge of $steepest in its ground", steepest <= 6)
        }
    }

    /** The motifs are not lost: every one has a family, a name and draws (in any design's colours). */
    @Test fun theFormerMotifsAreChoicesUnderBackground() {
        val motifs = wallpaperMotifs
        assertEquals(motifs.size, motifs.map { it.id }.distinct().size)
        assertEquals(MotifFamily.entries.toSet(), motifs.map { it.family }.toSet())
        assertTrue("${motifs.size} motifs", motifs.size >= 60)
        listOf("glass:AURORA", "glass:ORBS", "glass:TRAILS", "backdrop:SHAPES", "texture:CATALOG_STARCHART").forEach { assertNotNull(it, wallpaperMotif(it)) }
        motifs.forEach { assertNotNull(it.id, dev.ambivalenton.openv.localization.englishStrings[it.titleKey]) }
        for (motif in motifs) {
            val picture = draw(360, 720) { drawRect(Color(0xFF15161B)); drawWallpaperMotif(motif.id, Color(0xFF15161B), Color(0xFFFF7AC6), Color(0xFF6FD8FF)) }
            val corner = picture.getPixel(0, 0)
            val varied = (0 until 720 step 3).any { y -> (0 until 360 step 3).any { x -> picture.getPixel(x, y) != corner } }
            assertTrue("${motif.id} draws nothing", varied)
        }
    }

    /** The colour field: one spot is one colour, clear patches without softness, one gradient with it. */
    @Test fun spotsSpreadAndMelt() {
        val red = 0xFFE53935L; val blue = 0xFF1E88E5L
        val one = colourField(listOf(WallpaperDot(2, 5, red)), .5f).asAndroidBitmap()
        assertEquals(Color(red).toArgb(), one.getPixel(0, 0)); assertEquals(Color(red).toArgb(), one.getPixel(one.width - 1, one.height - 1))
        val spots = listOf(WallpaperDot(0, 5, red), WallpaperDot(5, 5, blue))
        val crisp = colourField(spots, 0f).asAndroidBitmap(); val soft = colourField(spots, 1f).asAndroidBitmap()
        val y = crisp.height / 2
        // Without softness each side keeps its spot's colour up to the middle …
        fun redOf(p: Int) = (p shr 16) and 0xff
        assertTrue(redOf(crisp.getPixel(crisp.width / 4, y)) > 200)
        assertTrue(redOf(crisp.getPixel(crisp.width * 3 / 4, y)) < 60)
        // … with it, the quarter point is already mixed.
        assertTrue(redOf(soft.getPixel(soft.width / 4, y)) in 60..200)
        // The studio's result is kept within the grid and without doubles.
        val kept = WallpaperSettings().showingField(spots + WallpaperDot(0, 5, blue), .3f)
        assertEquals(2, kept.dots.size); assertEquals(WallpaperKind.COLOR, kept.kind); assertEquals(.3f, kept.softness)
        // A gradient saved by 1.2.1.9 is shown as a field.
        assertEquals(2, WallpaperSettings(kind = WallpaperKind.GRADIENT, gradient = listOf(red, blue)).field.size)
    }

    @Test fun theStayStepsThroughSensibleValues() {
        assertEquals(5, plannerStayStep(0f, 1)); assertEquals(40, plannerStayStep(30f, 1)); assertEquals(75, plannerStayStep(60f, 1))
        assertEquals(120, plannerStayStep(120f, 1)); assertEquals(0, plannerStayStep(0f, -1))
        assertEquals(40, plannerStayStep(37f, 1)); assertEquals(30, plannerStayStep(37f, -1))
    }

    @Test fun neonIsACollectionOfTubesOfLight() {
        val neon = groupedAppThemes().first { it.first == AppThemeGroup.NEON }.second
        assertEquals(6, neon.size)
        neon.forEach {
            assertEquals(it.name, DesignLanguage.NEON, it.language)
            assertNotNull(dev.ambivalenton.openv.localization.englishStrings[it.titleKey])
            assertNotNull(dev.ambivalenton.openv.localization.englishStrings[it.detailKey])
            val la = spreadLuminance(it.accent); val ls = spreadLuminance(it.surface)
            assertTrue(it.name, (maxOf(la, ls) + .05) / (minOf(la, ls) + .05) >= 4.5)
        }
        assertTrue(neon.any { it.dark } && neon.any { !it.dark })
        // Modern languages get the satin bar too; print and brutal ones keep solid surfaces.
        assertTrue(AppTheme.CLASSIC_LIGHT.frostedChrome && AppTheme.TUBE_RAIN.frostedChrome)
        assertFalse(AppTheme.BAUHAUS.frostedChrome)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build142UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun snapshot(): Bitmap {
        lateinit var bitmap: Bitmap
        compose.runOnUiThread {
            val v = android.view.inspector.WindowInspector.getGlobalWindowViews().lastOrNull { it.isShown && it.width > 0 } ?: compose.activity.window.decorView
            bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bitmap))
        }
        return bitmap
    }
    private fun save(name: String) {
        if (System.getenv("OPENV_SHOTS") == null) return
        val b = snapshot(); val f = File("../audit/b142/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun settle() = repeat(4) { compose.mainClock.advanceTimeBy(600); compose.waitForIdle() }

    /** The switch, the colour-field studio (set, apply) and a motif. */
    @Test fun theBackgroundChooserWorks() {
        compose.mainClock.autoAdvance = false
        var settings by mutableStateOf(AppSettings(appTheme = AppTheme.TUBE_RAIN))
        compose.setContent {
            OpenVTheme(settings) {
                val stage = rememberWallpaperStage(settings.wallpaper, false)
                CompositionLocalProvider(LocalWallpaperStage provides stage, LocalAppOverlay provides remember { AppOverlayState() }) {
                    AppOverlayHost(LocalAppOverlay.current!!, Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().appThemeBackground(capture = true)) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                                WallpaperFrame(settings) { change -> settings = change(settings) }
                            }
                        }
                    }
                }
            }
        }
        settle()
        compose.onNodeWithTag("wallpaper-tab-design").assertIsSelected()
        save("design")
        compose.onNodeWithTag("wallpaper-tab-colors").performClick(); settle()
        compose.onNodeWithTag("wallpaper-field-preview").assertExists()
        compose.onNodeWithTag("wallpaper-field-open").performClick(); settle()
        compose.onNodeWithTag("studio-grid").assertExists()
        // A spot in the middle of the grid, then apply.
        compose.onNodeWithTag("studio-grid").performTouchInput { click(Offset(width * .5f, height * .5f)) }; settle()
        save("studio")
        compose.onNodeWithTag("studio-apply").performClick(); settle(); settle()
        assertEquals(WallpaperKind.COLOR, settings.wallpaper.kind)
        assertEquals(4, settings.wallpaper.dots.size)
        compose.onNodeWithTag("wallpaper-veil").assertExists()
        save("field")
        compose.onNodeWithTag("wallpaper-tab-motif").performClick(); settle()
        compose.onNodeWithTag("wallpaper-motif-glass:AURORA").performClick(); settle()
        assertEquals(WallpaperKind.MOTIF, settings.wallpaper.kind); assertEquals("glass:AURORA", settings.wallpaper.motif)
        save("motif")
        compose.onNodeWithTag("wallpaper-motifs-all").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle()
        compose.onNodeWithTag("wallpaper-motif-sheet").assertExists()
        save("motif-sheet")
    }
}
