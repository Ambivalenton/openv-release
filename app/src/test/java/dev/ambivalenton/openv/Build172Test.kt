// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.WallpaperFrame
import dev.ambivalenton.openv.ui.screens.SettingsPage
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Build 172 · the background tabs with symbols and one readable size for every name; the bottom settings group. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w360dp-h780dp-xhdpi")
class Build172Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyBackgroundTabShowsItsWholeNameInOneSizeEvenWithLargeType() {
        var settings by mutableStateOf(AppSettings())
        compose.setContent {
            val d = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(d.density, 1.6f)) {
                OpenVTheme(settings) { Surface(Modifier.fillMaxSize()) { Column(Modifier.padding(16.dp)) {
                    WallpaperFrame(settings) { target, change -> settings = settings.withWallpaper(target, change) }
                } } }
            }
        }
        compose.waitForIdle()
        val layouts = listOf("design" to "Design", "colors" to "Generator", "motif" to "Motiv", "photo" to "Foto").map { (tag, name) ->
            val node = compose.onNode(hasText(name) and hasAnyAncestor(hasTestTag("wallpaper-tab-$tag")), useUnmergedTree = true).fetchSemanticsNode()
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            results.single()
        }
        // Centered, unwrapped text reports a width "overflow" even when it fits, so compare the natural width directly.
        layouts.forEach {
            val name = it.layoutInput.text.text
            assertEquals(name, 1, it.lineCount)
            assertFalse(name, it.didOverflowHeight)
            assertTrue(name, it.multiParagraph.intrinsics.maxIntrinsicWidth <= it.layoutInput.constraints.maxWidth)
        }
        assertEquals(1, layouts.map { it.layoutInput.style.fontSize }.distinct().size)
        // The capsule still moves by tap.
        compose.onNodeWithTag("wallpaper-tab-colors").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("wallpaper-tab-colors").assertIsSelected()
    }

    @Test fun theBottomGroupIsCalledYourDataAndHelp() {
        assertEquals("Deine Daten & Hilfe", SettingsPage.SERVICES.groupKey)
    }
}
