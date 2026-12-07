// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.AppUiState
import dev.ambivalenton.openv.ui.AppViewModel
import dev.ambivalenton.openv.ui.components.*
import dev.ambivalenton.openv.ui.screens.SettingsPage
import dev.ambivalenton.openv.ui.screens.SettingsScreen
import dev.ambivalenton.openv.ui.screens.settingsSearchIndex
import dev.ambivalenton.openv.ui.theme.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Build 135 · the curated catalogue: areas, real glass, the ornaments and no near copies left. */
class Build135CatalogTest {
    private val visible = groupedAppThemes()

    /** Every collection lies in exactly one area; the areas run from quiet to sumptuous. */
    @Test fun everyCollectionHasOneAreaInOrder() {
        AppThemeGroup.entries.forEach { g -> assertEquals(g.name, 1, DesignSection.entries.count { g in it.groups }) }
        val order = visible.map { it.first.section.ordinal }
        assertEquals("areas follow each other", order.sorted(), order)
        assertEquals(DesignSection.QUIET, visible.first().first.section)
        assertEquals(DesignSection.SPLENDID, visible.last().first.section)
    }

    /** "Glas & Licht" holds glass only, and every member lies in front of a light of its own or soft lights. */
    @Test fun theGlassCollectionIsGlassThroughout() {
        val glass = visible.first { it.first == AppThemeGroup.GLASS }.second
        assertTrue(glass.size >= 6)
        glass.forEach { assertEquals(it.name, DesignLanguage.GLASS, it.language); assertTrue(it.name, it.glassOpacity < 1f) }
        assertEquals(setOf(GlassField.AURORA, GlassField.PRISM, GlassField.PLUMAGE),
            glass.map { it.glassField }.filter { it != GlassField.LIGHTS }.toSet())
    }

    /** The ornaments: a collection of their own with a gilded language; light and dark both. */
    @Test fun theOrnamentsHaveTheirOwnCollection() {
        val ornate = visible.first { it.first == AppThemeGroup.ORNATE }.second
        assertTrue(ornate.size >= 6)
        ornate.forEach { assertEquals(it.name, DesignLanguage.ORNATE, it.language) }
        assertTrue(ornate.any { it.dark } && ornate.any { !it.dark })
        assertEquals(AppThemeGroup.RETRO, appThemeGroup(AppTheme.AERO_SKY))
        assertEquals(AppThemeGroup.PAPER, appThemeGroup(AppTheme.PAPER_LIBRARY))
        assertEquals(AppThemeGroup.BOLD, appThemeGroup(AppTheme.BAUHAUS))
    }

    /** Retired near copies leave the picker and stored choices move to the kept twin. */
    @Test fun nearCopiesAreRetired() {
        val shown = visible.flatMap { it.second }.toSet()
        mapOf(AppTheme.BUBBLEGUM to AppTheme.KNETE_BUBBLEGUM, AppTheme.COMIC_POP to AppTheme.POP_PRINT, AppTheme.AQUA_ATLAS to AppTheme.SEA_GLASS,
            AppTheme.CAFE_PISTACHIO to AppTheme.CAFE_MATCHA, AppTheme.JAPANDI_BAMBOO to AppTheme.JAPANDI_SUMI,
            AppTheme.TEXTILE_DENIM to AppTheme.TEXTILE_SASHIKO, AppTheme.TILE_COBALT to AppTheme.TILE_TEAL).forEach { (old, kept) ->
            assertFalse(old.name, old in shown); assertEquals(kept, old.successor); assertTrue(kept.name, kept in shown)
            assertEquals(old.name, old.dark, kept.dark)
        }
        assertEquals(AppTheme.SEA_GLASS, AppSettings(appTheme = AppTheme.AQUA_ATLAS).curatedThemes().appTheme)
        // No visible design lost its English name.
        shown.forEach { assertNotNull(it.name, dev.ambivalenton.openv.localization.englishStrings[it.titleKey]) }
    }

    /** The ornament's frame metal is its gold or silver. */
    @Test fun theFrameMetalIsGoldOrSilver() {
        fun metal(t: AppTheme) = ornateMetal(androidx.compose.ui.graphics.Color(t.accent), androidx.compose.ui.graphics.Color(t.secondary))
        assertEquals(androidx.compose.ui.graphics.Color(AppTheme.ORNATE_MARBLE.secondary), metal(AppTheme.ORNATE_MARBLE))
        assertEquals(androidx.compose.ui.graphics.Color(AppTheme.ORNATE_OPERA.accent), metal(AppTheme.ORNATE_OPERA))
        assertEquals(androidx.compose.ui.graphics.Color(AppTheme.ORNATE_SAPPHIRE.accent), metal(AppTheme.ORNATE_SAPPHIRE))
    }
}

/** Build 135 · settings: the modes in their new order, "Weitere Einstellungen", day & night under design. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class)
class Build135SettingsTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun theMoreSettingsAndDayAndNightMoved() {
        val vm = (RuntimeEnvironment.getApplication() as OpenVApp).koin.get<AppViewModel>()
        val state = AppUiState(store = StoredState(settings = AppSettings(quietMode = true)), ready = true)
        compose.setContent { OpenVTheme(state.store.settings) { Surface { SettingsScreen(state, vm) } } }
        compose.onNodeWithTag("settings-MODES").performScrollTo().performClick()
        compose.onNodeWithTag("mode-hints").assertDoesNotExist()
        compose.onNodeWithTag("day-night-sun").assertDoesNotExist()
        compose.onNodeWithTag("settings-MODES_MORE").performScrollTo().performClick()
        compose.onNodeWithTag("mode-hints").assertExists()
        // Build 170: the floating journey card moved to "Unterwegs".
        compose.onNodeWithTag("mode-bubble").assertDoesNotExist()
        compose.onNodeWithTag("mode-long-press").performScrollTo().assertExists()
        compose.onNodeWithTag("settings-back").performClick(); compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-JOURNEY").performScrollTo().performClick()
        compose.onNodeWithTag("mode-bubble").performScrollTo().assertExists()
        compose.onNodeWithTag("settings-back").performClick()
        compose.onNodeWithTag("settings-DESIGN").performScrollTo().performClick()
        compose.onNodeWithTag("day-night-times").performScrollTo().assertExists()
        // The search still finds both where they are now.
        assertEquals(SettingsPage.DESIGN, settingsSearchIndex().first { it.titleKey == "Tag & Nacht" }.page)
        assertEquals(SettingsPage.MODES_MORE, settingsSearchIndex().first { it.titleKey == "Gesten & Schnellaktion" }.page)
    }

    /** "Designstandard" stays a framed button of its own while another font is chosen. */
    @Test fun theDesignDefaultIsAlwaysAButton() {
        var chosen by mutableStateOf<String?>("lora")
        compose.setContent { OpenVTheme(AppSettings(quietMode = true)) { FontPickerSheet(chosen, { chosen = it }, {}) } }
        compose.waitForIdle()
        compose.onNodeWithTag("font-default").assertHasClickAction()
            .assert(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Selected, false))
        compose.onNodeWithText("Zurück zur Schrift, die zum gewählten Design gehört.").assertExists()
        compose.onNodeWithTag("font-default").performClick()
        compose.runOnIdle { assertNull(chosen) }
    }
}
