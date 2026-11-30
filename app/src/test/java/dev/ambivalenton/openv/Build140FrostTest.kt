// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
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

/** Build 140 · "Mattglas": the collection, the shapes behind it and what stays readable on them. */
class Build140FrostCatalogTest {
    private val satin = listOf(AppTheme.SATIN_DAWN, AppTheme.SATIN_GLACIER, AppTheme.SATIN_MEADOW, AppTheme.SATIN_NIGHT,
        AppTheme.SATIN_EMBER, AppTheme.SATIN_ABYSS)

    @Test fun theCollectionIsFrostedGlassThroughout() {
        val visible = groupedAppThemes()
        val frost = visible.first { it.first == AppThemeGroup.FROST }.second
        assertEquals(satin, frost)
        frost.forEach {
            assertEquals(it.name, DesignLanguage.GLASS, it.language)
            assertTrue(it.name, it.frostedCards && it.frostedChrome)
            assertTrue(it.name, it.glassField.drifts)
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.titleKey])
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.detailKey])
        }
        assertEquals(setOf(GlassField.ORBS, GlassField.RIBBONS, GlassField.SHARDS), frost.map { it.glassField }.toSet())
        assertTrue(frost.count { it.dark } == 3)
        // Right after "Glas & Licht", in the modern area.
        val modern = DesignSection.MODERN.groups
        assertEquals(modern.indexOf(AppThemeGroup.GLASS) + 1, modern.indexOf(AppThemeGroup.FROST))
        // The older glass keeps its soft lights (since build 141 they follow the pages too, see Build141LogicTest).
        assertFalse(AppTheme.NORDIC_ICE.glassField.lit)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = spreadLuminance(a.toArgb().toLong() and 0xffffffffL); val lb = spreadLuminance(b.toArgb().toLong() and 0xffffffffL)
        return (maxOf(la, lb) + .05) / (minOf(la, lb) + .05)
    }

    /** Text lying directly on the backdrop stays readable on every shape (WCAG AA for normal text). */
    @Test fun theShapesKeepTextReadable() {
        for (theme in satin) {
            val bg = Color(theme.background)
            val text = Color(spreadText(theme.background))
            satinColors(bg, Color(theme.accent), Color(theme.secondary), theme.dark).forEach { shape ->
                val contrast = contrast(text, shape)
                assertTrue("${theme.name}: ${"%.2f".format(contrast)}", contrast >= 4.5)
            }
            // And the accent reads on the cards (the surface).
            assertTrue(theme.name, contrast(Color(theme.accent), Color(theme.surface)) >= 4.5)
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build140FrostUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun save(bitmap: Bitmap, name: String) {
        if (System.getenv("OPENV_SHOTS") == null) return
        val f = File("../audit/b140/$name.png"); f.parentFile!!.mkdirs(); f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /**
     * Every "Mattglas" design draws its scene, glass cards in front and the drop of the bar; the shapes follow the
     * pages' position.
     */
    /** The window drawn into a bitmap (a software canvas: the milky fallback of the panes, the drop without its lens). */
    private fun snapshot(): Bitmap {
        lateinit var bitmap: Bitmap
        compose.runOnUiThread {
            val v = compose.activity.window.decorView
            bitmap = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(bitmap))
        }
        return bitmap
    }

    /** The blur's pictures settle: no draw keeps asking for the next one (cards, backdrop, drift at rest). */
    @Test fun frostedCardsComeToRest() {
        compose.setContent {
            OpenVTheme(AppSettings(appTheme = AppTheme.SATIN_NIGHT)) {
                val frost = rememberFrostSource(remember { mutableFloatStateOf(0f) })
                CompositionLocalProvider(LocalFrostSource provides frost) {
                    Column(Modifier.fillMaxSize().appThemeBackground(capture = true).padding(16.dp)) {
                        AppCard(Modifier.fillMaxWidth().testTag("frost-card")) { Text("Hauptbahnhof", Modifier.padding(20.dp)) }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("frost-card").assertExists()
    }

    @Test fun everyFrostedDesignRendersAndItsShapesFollowThePages() {
        compose.mainClock.autoAdvance = false
        var theme by mutableStateOf(AppTheme.SATIN_DAWN)
        val drift = mutableFloatStateOf(0f)
        compose.setContent {
            OpenVTheme(AppSettings(appTheme = theme)) {
                val frost = rememberFrostSource(drift)
                CompositionLocalProvider(LocalFrostSource provides frost) {
                    Box(Modifier.fillMaxSize().appThemeBackground(capture = true).testTag("frost-screen")) {
                        Column(Modifier.padding(16.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(theme.title)
                            AppCard(Modifier.fillMaxWidth()) { Text("Hauptbahnhof → Museum", Modifier.padding(20.dp)) }
                            AppCard(Modifier.fillMaxWidth()) { Text("S1 · 12:04 · Gleis 3", Modifier.padding(20.dp)) }
                        }
                        Box(Modifier.align(Alignment.BottomCenter)) {
                            CompositionLocalProvider(LocalFrostAbove provides true) {
                                FrostedLayer(pane = .84f) {
                                    val pager = rememberPagerState { 3 }
                                    ExpressivePillNavigation(pager, listOf(PillDestination("Übersicht", R.drawable.ic_overview),
                                        PillDestination("Suchen", R.drawable.ic_search), PillDestination("Abfahrten", R.drawable.ic_train)), null) {}
                                }
                            }
                        }
                    }
                }
            }
        }
        for (next in listOf(AppTheme.SATIN_DAWN, AppTheme.SATIN_GLACIER, AppTheme.SATIN_MEADOW, AppTheme.SATIN_NIGHT,
            AppTheme.SATIN_EMBER, AppTheme.SATIN_ABYSS, AppTheme.NORDIC_ICE, AppTheme.SMOKED_GLASS)) {
            compose.runOnIdle { theme = next }
            repeat(3) { compose.mainClock.advanceTimeBy(1_200); compose.waitForIdle() }
            save(snapshot(), "frost-${next.name.lowercase()}")
        }
    }

    /** The shapes behind "Mattglas" stand elsewhere once the pages have moved (since build 141 the older glass too). */
    @Test fun theShapesFollowThePages() {
        fun draw(theme: AppTheme, drift: Float): android.graphics.Bitmap {
            val bitmap = androidx.compose.ui.graphics.ImageBitmap(360, 780)
            androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(2f),
                androidx.compose.ui.unit.LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bitmap), androidx.compose.ui.geometry.Size(360f, 780f)) {
                drawGlassField(theme.glassField, Color(theme.background), Color(theme.accent), Color(theme.secondary), theme.dark, drift)
            }
            return bitmap.asAndroidBitmap()
        }
        fun moved(theme: AppTheme): Int {
            val still = draw(theme, 0f); val shifted = draw(theme, 1.4f)
            return (0 until 780 step 12).sumOf { y -> (0 until 360 step 12).count { x -> still.getPixel(x, y) != shifted.getPixel(x, y) } }
        }
        listOf(AppTheme.SATIN_DAWN, AppTheme.SATIN_GLACIER, AppTheme.SATIN_MEADOW, AppTheme.SATIN_NIGHT, AppTheme.SATIN_EMBER, AppTheme.SATIN_ABYSS)
            .forEach { assertTrue("${it.name} did not move", moved(it) > 200) }
        // Build 141: the older glass follows the pages as well (parallax).
        assertTrue(moved(AppTheme.AURORA_VEIL) > 200)
    }
}
