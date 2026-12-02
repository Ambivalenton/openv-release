// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.*
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Build 155 · "Facettenglas", floating duration badges, the current logo on its tile and one calm pace. */
class Build155LogicTest {
    private val facets = listOf(AppTheme.FACET_POLAR, AppTheme.FACET_RUBY, AppTheme.FACET_SAPPHIRE, AppTheme.FACET_OBSIDIAN,
        AppTheme.FACET_CITRINE, AppTheme.FACET_ROSEQUARTZ, AppTheme.FACET_JADE)

    private fun contrast(a: Long, b: Long): Double {
        val la = spreadLuminance(a and 0xffffffffL); val lb = spreadLuminance(b and 0xffffffffL)
        return (maxOf(la, lb) + .05) / (minOf(la, lb) + .05)
    }

    /** Cut corners and clear glass, light and dark, each with its own colours, fonts and light field. */
    @Test fun facetGlassIsAModernCollection() {
        val grouped = groupedAppThemes().toMap()
        assertEquals(facets, grouped[AppThemeGroup.FACETS])
        assertEquals(DesignSection.MODERN, AppThemeGroup.FACETS.section)
        assertTrue(facets.all { it.shapeStyle == ThemeShape.CUT && it.language == DesignLanguage.GLASS })
        assertTrue(facets.any { it.dark } && facets.any { !it.dark })
        assertEquals(facets.size, facets.map { it.defaultColors() }.distinct().size)
        assertEquals(facets.size, facets.map { it.headFont to it.bodyFont }.distinct().size)
        assertTrue("several light fields", facets.map { it.glassField }.distinct().size >= 4)
        facets.forEach {
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.titleKey])
            assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.detailKey])
            assertTrue(it.name, contrast(it.accent, it.surface) >= 4.5)
            assertTrue(it.name, contrast(it.secondary, it.surface) >= 4.5)
        }
        assertEquals(AppThemeGroup.FACETS, featuredWallpaperMotifs(AppThemeGroup.FACETS).first().group)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build155UiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun pixels(): Bitmap = compose.runOnIdle {
        val v = compose.activity.window.decorView
        Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(android.graphics.Canvas(it)) }
    }

    /** No band behind the badge any more: the cell's corner shows the page, the badge floats with a shadow below it. */
    @Test fun theDurationBadgeFloatsWithoutABand() {
        var page = 0; var badge = 0
        compose.setContent {
            OpenVTheme(AppSettings()) {
                page = MaterialTheme.colorScheme.surface.toArgb(); badge = durationColors(DurationLook()).first.toArgb()
                Surface { Box(Modifier.padding(24.dp)) {
                    DurationBadge(42, "42", Modifier.size(80.dp, 30.dp).testTag("badge"), onClick = {})
                } }
            }
        }
        compose.mainClock.advanceTimeBy(600)
        val r = compose.onNodeWithTag("badge").fetchSemanticsNode().boundsInRoot
        val bmp = pixels()
        assertEquals("page colour in the cell's corner", page, bmp.getPixel(r.left.toInt() + 1, r.top.toInt() + 1))
        val centre = bmp.getPixel(r.center.x.toInt(), (r.top + 4).toInt() + 3)
        assertEquals("badge colour inside", badge, centre)
        // The shadow darkens the page just below the badge.
        val below = bmp.getPixel(r.center.x.toInt(), (r.bottom - 1).toInt())
        assertTrue("shadow below", android.graphics.Color.red(below) < android.graphics.Color.red(page))
    }

    /** The app-logo tile shows the logo actually chosen. */
    @Test fun theLogoTileShowsTheChosenLogo() {
        compose.setContent {
            OpenVTheme(AppSettings()) {
                CompositionLocalProvider(LocalCurrentAppLogo provides AppLogo.BRAND_NET) {
                    Surface { SettingsGlyph(SettingsPage.APP_LOGO) }
                }
            }
        }
        compose.mainClock.advanceTimeBy(1200)
        compose.onNodeWithTag("settings-glyph-logo-BRAND_NET", useUnmergedTree = true).assertExists()
    }

    /** Decorative loops last 1/0.8 of their base duration (the test clock runs at the normal animator scale). */
    @Test fun decorativeLoopsRunAtTheCalmPace() {
        var millis = 0
        compose.setContent { millis = calmDurationMillis(2_000) }
        compose.waitForIdle()
        assertEquals(2_500, millis)
    }
}
