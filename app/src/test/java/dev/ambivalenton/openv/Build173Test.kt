// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.OverviewEntry
import dev.ambivalenton.openv.ui.OverviewUiState
import dev.ambivalenton.openv.ui.components.DESIGNED_CARD_LAYOUTS
import dev.ambivalenton.openv.ui.components.GroupHeading
import dev.ambivalenton.openv.ui.components.LoadingWave
import dev.ambivalenton.openv.ui.components.LoadingWaveDrop
import dev.ambivalenton.openv.ui.components.LoadingWaveMotion
import dev.ambivalenton.openv.ui.components.OverviewConnectionCard
import dev.ambivalenton.openv.ui.components.SectionHeading
import dev.ambivalenton.openv.ui.components.TicketShape
import dev.ambivalenton.openv.ui.components.followsLoadingWave
import dev.ambivalenton.openv.ui.components.rememberLoadingWaveMotion
import dev.ambivalenton.openv.ui.components.titleKey
import dev.ambivalenton.openv.ui.onboarding.mordorOverviewExample
import dev.ambivalenton.openv.ui.screens.OverviewDesignSelector
import dev.ambivalenton.openv.ui.screens.OverviewDesignSettings
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import dev.ambivalenton.openv.ui.theme.argbToOklab
import dev.ambivalenton.openv.ui.theme.styledFieldPixels
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot

/**
 * Build 173 · the liquid loading wave that pushes what follows it and lets it spring back, the organic headings, five
 * designed card layouts, the fixes of the overview design preview and six more generator textures.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE-w411dp-h891dp-xhdpi")
class Build173Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun waveWithFollower(settings: AppSettings, loading: () -> Boolean, trouble: () -> Boolean = { false }): () -> LoadingWaveMotion {
        var motion: LoadingWaveMotion? = null
        compose.setContent { OpenVTheme(settings) { Surface(Modifier.fillMaxSize()) { Column {
            val m = rememberLoadingWaveMotion(loading(), trouble()); motion = m
            LoadingWave(m)
            Box(Modifier.size(40.dp).followsLoadingWave(m).testTag("follower"))
        } } } }
        return { motion!! }
    }

    @Test fun theWavePushesWhatFollowsWhileItShowsAndLetsItSpringBackWithExcessEnergy() {
        var loading by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        val motion = waveWithFollower(AppSettings(), { loading })
        compose.mainClock.advanceTimeBy(100)
        val rest = compose.onNodeWithTag("follower").getBoundsInRoot().top
        assertFalse(motion().visible)
        loading = true; Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(2_500)
        assertTrue(motion().visible)
        assertEquals(LoadingWaveDrop.value, motion().dropDp, .3f)
        assertEquals((rest + LoadingWaveDrop).value, compose.onNodeWithTag("follower").getBoundsInRoot().top.value, .6f)
        compose.onNodeWithTag("loading-wave", useUnmergedTree = true).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo))
        loading = false; Snapshot.sendApplyNotifications()
        var lowest = Float.MAX_VALUE; var greenest = 0f; var pushedWhileShown = true
        repeat(220) {
            compose.mainClock.advanceTimeBy(16)
            val m = motion()
            if (m.visible && m.dropDp < LoadingWaveDrop.value - 1f) pushedWhileShown = false
            lowest = minOf(lowest, m.dropDp); greenest = maxOf(greenest, m.green.value)
        }
        // A good ending: a green cast, and only once the wave is gone the content springs back – past its place.
        assertTrue(greenest > .9f)
        assertTrue(pushedWhileShown)
        assertTrue("springs past its place ($lowest)", lowest < -1f)
        assertFalse(motion().visible)
        assertEquals(0f, motion().dropDp, 0f)
        compose.onNodeWithTag("loading-wave", useUnmergedTree = true).assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.ProgressBarRangeInfo))
    }

    @Test fun troubleGivesTheAccentARedCastLongerWavesAndAThickerLine() {
        var trouble by mutableStateOf(false)
        var loading by mutableStateOf(true)
        compose.mainClock.autoAdvance = false
        val motion = waveWithFollower(AppSettings(), { loading }, { trouble })
        compose.mainClock.advanceTimeBy(2_000)
        val calmStroke = motion().stroke.value; val calmLength = motion().wavelength.value
        assertEquals(0f, motion().red.value, .01f)
        trouble = true; Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(2_000)
        assertEquals(1f, motion().red.value, .02f)
        assertTrue(motion().stroke.value > calmStroke + 1f)
        // Build 174: the trouble wave runs with a longer wavelength (was shorter in 173).
        assertTrue(motion().wavelength.value > calmLength + 5f)
        // A failed ending never turns green and draws the wave together instead of stretching it.
        loading = false; Snapshot.sendApplyNotifications()
        var greenest = 0f; var widest = 0f
        repeat(200) { compose.mainClock.advanceTimeBy(16); greenest = maxOf(greenest, motion().green.value); widest = maxOf(widest, motion().span.value) }
        assertEquals(0f, greenest, 0f)
        assertTrue(widest < .95f)
        assertFalse(motion().visible)
    }

    @Test fun withReducedMotionTheWaveStandsStillAndPushesNothing() {
        var loading by mutableStateOf(false)
        compose.mainClock.autoAdvance = false
        val motion = waveWithFollower(AppSettings(quietMode = true), { loading })
        compose.mainClock.advanceTimeBy(100)
        val rest = compose.onNodeWithTag("follower").getBoundsInRoot().top
        loading = true; Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(100)
        assertTrue(motion().visible)
        assertEquals(0f, motion().dropDp, 0f)
        assertEquals(rest, compose.onNodeWithTag("follower").getBoundsInRoot().top)
        loading = false; Snapshot.sendApplyNotifications()
        compose.mainClock.advanceTimeBy(100)
        assertFalse(motion().visible)
    }

    @Test fun headingsAreOneHeadingEachWithoutOutlineOrPlate() {
        compose.setContent { OpenVTheme(AppSettings()) { Surface(Modifier.fillMaxSize()) { Column {
            SectionHeading("Favoriten")
            GroupHeading("Deine Wege", Modifier.testTag("group"))
        } } } }
        compose.waitForIdle()
        compose.onAllNodesWithText("Favoriten").assertCountEquals(1)
        compose.onAllNodesWithText("Deine Wege").assertCountEquals(1)
        compose.onNodeWithTag("section-heading", useUnmergedTree = true).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithTag("group", useUnmergedTree = true).assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        compose.onNodeWithTag("section-heading-plate", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test fun everyDesignedCardLayoutDrawsItsOwnCard() {
        assertEquals(5, DESIGNED_CARD_LAYOUTS.size)
        val (favorite, trip) = mordorOverviewExample()
        val entry = OverviewEntry(favorite, 0, trip = trip, loading = false)
        var layout by mutableStateOf(OverviewCardLayout.COUNTDOWN)
        compose.setContent { OpenVTheme(AppSettings()) { Surface(Modifier.fillMaxSize()) {
            OverviewConnectionCard(entry, OverviewSettings().withView(OverviewView.CARDS).copy(card = OverviewCardStyle(layout = layout)), {})
        } } }
        DESIGNED_CARD_LAYOUTS.forEach { l ->
            layout = l
            compose.waitForIdle()
            DESIGNED_CARD_LAYOUTS.forEach { other ->
                val node = compose.onNodeWithTag("overview-card-${other.name.lowercase()}", useUnmergedTree = true)
                if (other == l) node.assertExists() else node.assertDoesNotExist()
            }
            assertTrue(l.title.isNotBlank())
        }
        // The example left long ago: no false "jetzt", its time instead.
        layout = OverviewCardLayout.COUNTDOWN
        compose.waitForIdle()
        compose.onAllNodes(hasContentDescription("Losgehen um", substring = true), useUnmergedTree = true).assertCountEquals(1)
    }

    @Test fun theTicketHasTwoNotchesAtItsStubOnTheReadingSide() {
        fun region(direction: LayoutDirection) = android.graphics.Region().apply {
            val outline = TicketShape().createOutline(Size(600f, 300f), direction, Density(2f)) as Outline.Generic
            setPath(outline.path.asAndroidPath(), android.graphics.Region(0, 0, 600, 300))
        }
        val ltr = region(LayoutDirection.Ltr)
        assertTrue(ltr.contains(300, 150)); assertTrue(ltr.contains(400, 4))
        assertFalse(ltr.contains(216, 3)); assertFalse(ltr.contains(216, 296))
        val rtl = region(LayoutDirection.Rtl)
        assertFalse(rtl.contains(384, 3)); assertTrue(rtl.contains(216, 3))
    }

    @Test fun aTapAnywhereOnTheOverviewPreviewInTheDesignSettingsOpensItsPage() {
        var opened = 0
        val settings = AppSettings(overview = OverviewSettings().withView(OverviewView.CARDS))
        compose.setContent { OpenVTheme(settings) { Surface(Modifier.fillMaxSize()) { Column {
            OverviewDesignSelector(StoredState(settings = settings), OverviewUiState()) { opened++ }
        } } } }
        compose.waitForIdle()
        // The middle of the preview is where the example card sits; before, it caught the tap and nothing opened.
        compose.onNodeWithTag("overview-design-selector-preview", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        assertEquals(1, opened)
    }

    @Test fun aTapOnTheEnlargedPreviewSendsItBackAtOnce() {
        val settings = AppSettings(overview = OverviewSettings().withSentencePreset(SentencePreset.COMPACT))
        compose.setContent { OpenVTheme(settings) { Surface { Box(Modifier.fillMaxSize()) {
            OverviewDesignSettings(StoredState(settings = settings), OverviewUiState(), update = {})
        } } } }
        compose.waitForIdle()
        val small = compose.onNodeWithTag("overview-design-preview").getBoundsInRoot()
        compose.onNodeWithTag("overview-preview-zoom").performClick()
        compose.mainClock.advanceTimeBy(600); compose.waitForIdle()
        assertTrue(compose.onNodeWithTag("overview-design-preview").getBoundsInRoot().width > small.width * 1.3f)
        compose.onNodeWithTag("overview-preview-unzoom").performClick()
        // Closed at once (well before the two-second hold would end) and back in its corner.
        compose.onNodeWithTag("overview-preview-unzoom").assertDoesNotExist()
        compose.waitForIdle()
        val back = compose.onNodeWithTag("overview-design-preview").getBoundsInRoot()
        assertEquals(small.left.value, back.left.value, 1f)
        assertEquals(small.width.value, back.width.value, 1f)
    }

    @Test fun sixMoreTexturesWithANetworkPlanThatFollowsTheSeed() {
        val added = listOf(FieldTexture.NETWORK, FieldTexture.TERRAZZO, FieldTexture.GRAPH, FieldTexture.SCALES, FieldTexture.ARCS, FieldTexture.BANDS)
        // New entries go at the end, so stored styles keep their texture.
        assertEquals(added, FieldTexture.entries.takeLast(6))
        assertEquals(listOf("Netzplan", "Terrazzo", "Karopapier", "Schuppen", "Bögen", "Retro-Bänder"), added.map { it.titleKey })
        val spots = listOf(WallpaperDot(0, 0, 0xFF2E6BD8), WallpaperDot(4, 6, 0xFFE0A030), WallpaperDot(2, 3, 0xFF8E4FA0))
        val maps = (1..4).map { styledFieldPixels(spots, .5f, FieldStyle(texture = FieldTexture.NETWORK, seed = it), perCell = 24) }
        maps.forEach { px ->
            val lab = px.map { argbToOklab(it) }
            // Coloured lines and the dark rings of stations (nothing else in this field is that dark).
            assertTrue(lab.count { hypot(it[1], it[2]) > .1f } > px.size / 40)
            assertTrue(lab.count { it[0] < .25f } > 12)
        }
        assertEquals(4, maps.map { it.toList() }.distinct().size)
        // A field without spots still renders every texture.
        added.forEach { styledFieldPixels(emptyList(), .5f, FieldStyle(texture = it), perCell = 4) }
    }
}
