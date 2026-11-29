// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Build 137 · a place field low on a short page (as above an open keyboard) scrolls up until its first three
 * suggestions are in view, also when the list grows after the first answer; the list itself is never cut shorter
 * than three suggestions.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Build137RevealTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun places(n: Int) = (1..n).map {
        Location("Hacheney Ort $it mit einem langen Namen, Dortmund", "de:05913:$it", 51.48 + it / 1000.0, 7.47, "VRR", LocationKind.STOP, city = "Dortmund")
    }

    /** Where a node really is: bounds that are not cut down to the visible part (a hidden row keeps its place). */
    private fun SemanticsNode.place(): androidx.compose.ui.geometry.Rect =
        androidx.compose.ui.geometry.Rect(positionInRoot, androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))

    private fun rows() = compose.onAllNodes(hasTestTag("place-suggestion-stop"), useUnmergedTree = true).fetchSemanticsNodes()

    private fun thirdIsVisible(): Boolean {
        val host = compose.onNodeWithTag("reveal-host").fetchSemanticsNode().boundsInRoot
        val rows = rows()
        if (rows.size < 3) return false
        val third = rows[2].place()
        return third.top >= host.top - 1f && third.bottom <= host.bottom + 1f
    }

    @Test fun theFirstThreeSuggestionsComeIntoViewOnAShortPage() {
        var answer by mutableStateOf(places(2))
        val gateway = PlaceSearchGateway({ emptyList() }, { flowOf(answer) }, startsImmediately = true)
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) {
            // The page above the keyboard: 360 dp high, the field at its bottom edge.
            Column(Modifier.height(360.dp).fillMaxWidth().verticalScroll(rememberScrollState()).testTag("reveal-host")) {
                Spacer(Modifier.height(300.dp))
                PlaceSearchField("Ziel", null, "test", { emptyList() }, {}, fastSearch = gateway, expressive = true, favorites = emptyList())
                Spacer(Modifier.height(600.dp))
            }
        } }
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Hach")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("place-suggestion-stop"), useUnmergedTree = true).fetchSemanticsNodes().size == 2 }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        // Two answers: both in view.
        val host = compose.onNodeWithTag("reveal-host").fetchSemanticsNode().boundsInRoot
        assertTrue("second suggestion ${rows()[1].place()} in $host", rows()[1].place().bottom <= host.bottom + 1f)
        // A longer answer arrives later: the page follows until three are in view.
        answer = places(6)
        compose.onNode(hasSetTextAction()).performTextInput("e")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("place-suggestion-stop"), useUnmergedTree = true).fetchSemanticsNodes().size == 6 }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertTrue("third suggestion in view", thirdIsVisible())
        // The list shows three whole suggestions and a glimpse of the fourth.
        val list = compose.onNodeWithTag("place-suggestions").fetchSemanticsNode().place()
        val all = rows()
        assertTrue("three whole rows in the list", all[2].place().bottom <= list.bottom + 1f)
        assertTrue("the fourth peeks in", all[3].place().top < list.bottom - 8f)
    }

    /** The real case: the suggestions are there first, then the keyboard slides in and the page above it shrinks. */
    @Test fun aKeyboardThatArrivesLaterDoesNotHideTheSuggestions() {
        val gateway = PlaceSearchGateway({ emptyList() }, { flowOf(places(6)) }, startsImmediately = true)
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) {
            Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).testTag("reveal-host")) {
                Spacer(Modifier.height(420.dp))
                PlaceSearchField("Ziel", null, "test", { emptyList() }, {}, fastSearch = gateway, expressive = true, favorites = emptyList())
                Spacer(Modifier.height(900.dp))
            }
        } }
        compose.onNode(hasSetTextAction()).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("Hach")
        compose.waitUntil(5_000) { compose.onAllNodes(hasTestTag("place-suggestion-stop"), useUnmergedTree = true).fetchSemanticsNodes().size == 6 }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        assertTrue("in view before the keyboard", thirdIsVisible())
        // The keyboard: 420 dp from the bottom of the window.
        compose.runOnIdle {
            val view = compose.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0) as android.view.ViewGroup
            val target = view.getChildAt(0) ?: view
            val px = (420 * compose.activity.resources.displayMetrics.density).toInt()
            val insets = androidx.core.view.WindowInsetsCompat.Builder()
                .setInsets(androidx.core.view.WindowInsetsCompat.Type.ime(), androidx.core.graphics.Insets.of(0, 0, 0, px))
                .setVisible(androidx.core.view.WindowInsetsCompat.Type.ime(), true).build()
            androidx.core.view.ViewCompat.dispatchApplyWindowInsets(target, insets)
        }
        compose.mainClock.advanceTimeBy(1_500)
        compose.waitForIdle()
        val host = compose.onNodeWithTag("reveal-host").fetchSemanticsNode().boundsInRoot
        val window = compose.activity.window.decorView.height.toFloat()
        assertTrue("the page shrank above the keyboard: $host of $window", host.bottom < window * .6f)
        assertTrue("third suggestion above the keyboard", thirdIsVisible())
    }
}
