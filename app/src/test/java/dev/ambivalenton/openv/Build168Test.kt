// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.OverviewUiState
import dev.ambivalenton.openv.ui.screens.OverviewDesignSettings
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Build 168: the preview's caption stands beside the preview and springs off the screen while scrolling or enlarged. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build168Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theCaptionSitsBesideThePreviewAndLeavesWhileScrollingOrEnlarged() {
        val settings by mutableStateOf(AppSettings(overview = OverviewSettings().withSentencePreset(SentencePreset.COMPACT)))
        compose.setContent {
            OpenVTheme(settings) { Surface { Box(Modifier.fillMaxSize()) {
                OverviewDesignSettings(StoredState(settings = settings), OverviewUiState(), update = {})
            } } }
        }
        compose.waitForIdle()
        val preview = compose.onNodeWithTag("overview-design-preview").getBoundsInRoot()
        val caption = compose.onNodeWithTag("overview-preview-caption").getBoundsInRoot()
        // Right beside the preview, at its top, and fully on screen.
        assertTrue(caption.right <= preview.left && preview.left - caption.right < androidx.compose.ui.unit.Dp(16f))
        assertTrue(caption.top >= preview.top && caption.top < preview.top + androidx.compose.ui.unit.Dp(24f))
        assertTrue(caption.left > androidx.compose.ui.unit.Dp(0f))
        // Scrolling the options sends it out of the screen ...
        compose.onNodeWithTag("overview-design-options").performTouchInput { swipeUp(startY = bottom - 40f, endY = centerY, durationMillis = 300) }
        compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        assertTrue(compose.onNodeWithTag("overview-preview-caption").getBoundsInRoot().right <= androidx.compose.ui.unit.Dp(0f))
        // ... and back to the top brings it back.
        compose.onNodeWithTag("overview-design-options").performTouchInput { swipeDown(startY = top + 40f, endY = bottom - 40f, durationMillis = 300) }
        compose.mainClock.advanceTimeBy(1500); compose.waitForIdle()
        assertEquals(caption.left, compose.onNodeWithTag("overview-preview-caption").getBoundsInRoot().left)
        // Enlarging the preview sends it away too; it returns with the preview.
        compose.onNodeWithTag("overview-preview-zoom").performClick()
        compose.mainClock.advanceTimeBy(900); compose.waitForIdle()
        assertTrue(compose.onNodeWithTag("overview-preview-caption").getBoundsInRoot().right <= androidx.compose.ui.unit.Dp(0f))
        compose.mainClock.advanceTimeBy(4000); compose.waitForIdle()
        assertEquals(caption.left, compose.onNodeWithTag("overview-preview-caption").getBoundsInRoot().left)
    }

    @Test fun aFreeHeadingLiesOnAPlateThatHugsItsText() {
        compose.setContent {
            OpenVTheme(AppSettings()) { Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Color(0xFF6B4A2E))) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().testTag("heading-row")) {
                    dev.ambivalenton.openv.ui.components.SectionHeading("Favoriten", Modifier.weight(1f))
                    androidx.compose.foundation.layout.Spacer(Modifier.size(48.dp))
                }
            } }
        }
        compose.waitForIdle()
        val plate = compose.onNodeWithTag("section-heading", useUnmergedTree = true)
        plate.assert(SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsProperties.Heading))
        val text = compose.onNodeWithText("Favoriten", useUnmergedTree = true).getBoundsInRoot()
        val box = plate.getBoundsInRoot()
        val row = compose.onNodeWithTag("heading-row").getBoundsInRoot()
        // The plate surrounds the word with room on every side, and only the word: not the whole row.
        assertTrue(box.left < text.left && box.right > text.right && box.top < text.top && box.bottom > text.bottom)
        assertTrue((box.right - box.left).value < (row.right - row.left).value - 96f)
    }
}
