// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.luminance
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

    @Test fun motifGalleryCoversTheDesignGroupsAndRestoresOldChoices() {
        val motifs = wallpaperMotifs
        assertTrue("${motifs.size} motifs", motifs.size >= 49)
        assertEquals(motifs.size, motifs.map { it.id }.distinct().size)
        assertEquals(AppThemeGroup.entries.toSet(), motifs.map { it.group }.toSet())
        AppThemeGroup.entries.forEach { group ->
            assertEquals(group, featuredWallpaperMotifs(group).first().group)
        }
        motifs.forEach { assertNotNull(it.id, dev.ambivalenton.openv.localization.englishStrings[it.titleKey]) }
        mapOf(
            "glass:AURORA" to "satin-cloud",
            "glass:ORBS" to "liquid-opal",
            "glass:TRAILS" to "blue-hour-tracks",
            "backdrop:SHAPES" to "bento-pebble",
            "texture:CATALOG_STARCHART" to "far-orbit",
            "language:CLAY" to "apricot-clay",
            "screen:OS_WIN_7" to "phosphor-window",
        ).forEach { (old, replacement) -> assertEquals(old, replacement, wallpaperMotif(old)?.id) }
        assertNull(wallpaperMotif("missing"))
    }

    @Test fun everyMotifKeepsItsOwnToneAndReadableColoursOnBothAppThemes() {
        val sourceThemes = listOf(AppTheme.CLASSIC_LIGHT to Size(180f, 340f), AppTheme.TUBE_RAIN to Size(270f, 154f))
        val previews = System.getenv("OPENV_SHOTS") != null
        assertTrue(wallpaperMotifs.count { it.ground.luminance() > .55f } >= 20)
        assertTrue(wallpaperMotifs.count { it.ground.luminance() < .15f } >= 15)
        for (motif in wallpaperMotifs) for ((theme, size) in sourceThemes) {
            val scheme = motifPresentationScheme(appThemeScheme(theme), theme, motif)
            assertEquals(motif.id, motif.dark, scheme.background.luminance() < .3f)
            assertTrue(motif.id, contrastRatio(scheme.onBackground, motif.ground) >= 5.2)
            val artwork = createWallpaperMotifArtwork(motif, size, scheme.onBackground)
            val width = size.width.toInt()
            val height = size.height.toInt()
            val left = draw(width, height) { artwork.draw(this, -1f) }
            val right = draw(width, height) { artwork.draw(this, 1f) }
            val textLuminance = scheme.onBackground.luminance()
            var changed = 0
            for (y in 0 until height step 3) for (x in 0 until width step 3) {
                val leftPixel = left.getPixel(x, y)
                val rightPixel = right.getPixel(x, y)
                if (leftPixel != rightPixel) changed++
                assertReadablePixel(motif.id, leftPixel, textLuminance)
                assertReadablePixel(motif.id, rightPixel, textLuminance)
            }
            assertTrue("${motif.id} does not move: $changed", changed > 100)
            if (width < height && previews) {
                val preview = draw(width, height) {
                    createWallpaperMotifArtwork(motif, size).draw(this, 0f, WALLPAPER_DEFAULT_VEIL)
                }
                val file = File("../audit/b145/motifs/${motif.id}.png")
                file.parentFile?.mkdirs()
                file.outputStream().use { preview.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
    }

    private fun assertReadablePixel(id: String, pixel: Int, textLuminance: Float) {
        assertEquals(id, 255, pixel ushr 24)
        val luma = Color(pixel).luminance()
        val contrast = (maxOf(luma, textLuminance) + .05f) / (minOf(luma, textLuminance) + .05f)
        assertTrue("$id contrast: $contrast", contrast >= 4.5f)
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

    @Test fun highTextContrastStillShowsTheSelectedNightBackground() {
        var settings by mutableStateOf(AppSettings(appTheme = AppTheme.CLASSIC_DARK,
            readability = AppReadability(contrast = AppContrast.HIGH)))
        var ink = Color.White
        var accent = Color.White
        compose.setContent {
            val stage = rememberWallpaperStage(settings.wallpaperFor(true), true)
            OpenVTheme(settings, wallpaperStage = stage) {
                val scheme = MaterialTheme.colorScheme
                SideEffect { ink = scheme.onBackground; accent = scheme.primary }
                Box(Modifier.fillMaxSize().appThemeBackground(capture = true))
            }
        }
        fun pixel(): Color {
            val image = snapshot()
            return Color(image.getPixel(image.width / 2, image.height / 2)).also { image.recycle() }
        }
        val original = pixel()
        compose.runOnIdle { settings = settings.withWallpaper(true) { it.showingMotif("paper-moon").copy(veil = 0f) } }
        settle()
        val chosen = pixel()
        assertNotEquals(original, chosen)
        assertTrue(contrastRatio(ink, chosen) >= HIGH_CONTRAST_TEXT_RATIO)
        assertTrue(contrastRatio(accent, chosen) >= HIGH_CONTRAST_TEXT_RATIO)
    }

    /** The switch, the colour-field studio (set, apply) and a motif. */
    @Test fun theBackgroundChooserWorks() {
        compose.mainClock.autoAdvance = false
        var settings by mutableStateOf(AppSettings(appTheme = AppTheme.TUBE_RAIN))
        var paletteIsDark = false
        compose.setContent {
            val night = settings.dayNightIsNight(false)
            val stage = rememberWallpaperStage(settings.wallpaperFor(night), false)
            OpenVTheme(settings, wallpaperStage = stage) {
                val dark = MaterialTheme.colorScheme.background.luminance() < .3f
                SideEffect { paletteIsDark = dark }
                CompositionLocalProvider(LocalAppOverlay provides remember { AppOverlayState() }) {
                    AppOverlayHost(LocalAppOverlay.current!!, Modifier.fillMaxSize()) {
                        Box(Modifier.fillMaxSize().appThemeBackground(capture = true)) {
                            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                                WallpaperFrame(settings) { target, change ->
                                    settings = settings.withWallpaper(target, change)
                                }
                            }
                        }
                    }
                }
            }
        }
        settle()
        // Build 153: the frame names the half it edits – the one shown now – and has no switch of its own.
        compose.onNodeWithTag("wallpaper-phase").assertTextEquals("Nacht-Design")
        compose.onAllNodesWithTag("wallpaper-phase-day").assertCountEquals(0)
        compose.onNodeWithTag("wallpaper-tab-design").assertIsSelected()
        save("design")
        compose.onNodeWithTag("wallpaper-tab-colors").performClick(); settle()
        compose.onNodeWithTag("wallpaper-field-preview").assertExists()
        compose.onNodeWithTag("wallpaper-field-open").performClick(); settle()
        compose.onNodeWithTag("studio-grid").assertExists()
        // A spot on an empty point of the grid (the middle holds a suggested colour since Build 171), then apply.
        compose.onNodeWithTag("studio-grid").performTouchInput { click(Offset(width * .3f, height * .3f)) }; settle()
        save("studio")
        compose.onNodeWithTag("studio-apply").performClick(); settle(); settle()
        assertEquals(WallpaperKind.COLOR, settings.wallpaperFor(true).kind)
        // Build 171: the field starts with five colours from the design (similar and opposite), plus the spot set here.
        assertEquals(6, settings.wallpaperFor(true).dots.size)
        compose.onNodeWithTag("wallpaper-veil").assertExists()
        save("field")
        compose.onNodeWithTag("wallpaper-tab-motif").performClick(); settle()
        compose.onNodeWithTag("wallpaper-motif-violet-afterimage").performClick(); settle()
        assertEquals(WallpaperKind.MOTIF, settings.wallpaperFor(true).kind)
        assertEquals("violet-afterimage", settings.wallpaperFor(true).motif)
        assertTrue(paletteIsDark)
        save("motif")
        compose.onNodeWithTag("wallpaper-motifs-all").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick); settle()
        compose.onNodeWithTag("wallpaper-motif-sheet").assertExists()
        save("motif-sheet")
        compose.onNodeWithTag("motif-paper-moon").performClick(); settle()
        assertEquals("paper-moon", settings.wallpaperFor(true).motif)
        compose.onNodeWithTag("wallpaper-motif-paper-moon").assertIsSelected()
        assertFalse(paletteIsDark)
        // The day has its own background: switching to the day edits that one.
        compose.runOnIdle { settings = settings.withDayNight(false) }; settle()
        compose.onNodeWithTag("wallpaper-phase").assertTextEquals("Tag-Design")
        compose.onNodeWithTag("wallpaper-tab-design").assertIsSelected()
        compose.onNodeWithTag("wallpaper-tab-colors").performClick(); settle()
        compose.onNodeWithTag("wallpaper-field-use").performClick(); settle()
        assertEquals(WallpaperKind.COLOR, settings.wallpaperFor(false).kind)
        assertEquals("paper-moon", settings.wallpaperFor(true).motif)
        compose.runOnIdle { settings = settings.withDayNight(true) }; settle()
        compose.onNodeWithTag("wallpaper-phase").assertTextEquals("Nacht-Design")
        compose.onNodeWithTag("wallpaper-motif-paper-moon").assertIsSelected()
        compose.onNodeWithTag("wallpaper-tab-design").performClick(); settle()
        assertTrue(paletteIsDark)
    }
}
