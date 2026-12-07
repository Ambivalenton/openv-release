// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.ui.screens.LocalDataScope
import dev.ambivalenton.openv.ui.screens.ServicesSettings
import dev.ambivalenton.openv.ui.screens.SettingsPage
import dev.ambivalenton.openv.ui.screens.settingsPageTexts
import dev.ambivalenton.openv.ui.screens.settingsSearchIndex
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Build 169: legacy dead ends removed – no mock service choice, honest delete actions, search hits that lead somewhere. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = OpenVApp::class, qualifiers = "de-rDE")
class Build169Test {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun everySearchHitNamesSomethingOnItsPage() {
        // Drawn inline in SettingsScreen (the backup frame) or by a shared frame the generator leaves out (the background).
        val inline = setOf("Sichern & Übertragen" to SettingsPage.SERVICES, "Hintergrund" to SettingsPage.DESIGN)
        settingsSearchIndex().forEach { entry ->
            val page = entry.page
            val onPage = entry.titleKey == page.titleKey || entry.titleKey in page.detailKey ||
                page.children.any { it.titleKey == entry.titleKey } || (entry.titleKey to page) in inline ||
                settingsPageTexts[page].orEmpty().any { it == entry.titleKey || it.startsWith("${entry.titleKey} (") }
            assertTrue("„${entry.titleKey}“ is not on $page", onPage)
        }
    }

    @Test fun servicesPageOffersNoChoiceAndDeletesEachThingOnItsOwn() {
        val cleared = mutableListOf<LocalDataScope>()
        compose.setContent { OpenVTheme(AppSettings()) { Surface {
            ServicesSettings(Engine.entries.first(), historyCount = 3, cachedCount = 0, learnTimetable = false, onLearnTimetable = {},
                onClearLearned = {}, learnedCounts = { 0 to 0 }, punctualityReports = 0, onClearPunctuality = {}, onServices = {},
                onClear = { cleared += it })
        } } }
        compose.onNodeWithTag("services-coverage").assertExists()
        compose.onNodeWithText("Fahrplandienst wählen").assertDoesNotExist()
        // Nothing cached: the button says so and cannot be pressed.
        compose.onNodeWithTag("clear-cache").assertIsNotEnabled()
        compose.onNodeWithText("Keine zwischengespeicherten Fahrten").assertExists()
        // History: first says what goes and what stays, "Behalten" keeps everything.
        compose.onNodeWithTag("clear-history").performClick()
        compose.onNodeWithTag("clear-local-data-dialog").assertExists()
        compose.onNodeWithText("Zwischengespeicherte Fahrten und der gemerkte Fahrplan bleiben erhalten.", substring = true).assertExists()
        compose.onNodeWithText("Behalten").performClick()
        assertTrue(cleared.isEmpty())
        compose.onNodeWithTag("clear-history").performClick()
        compose.onNodeWithTag("clear-local-data-confirm").performClick()
        assertEquals(listOf(LocalDataScope.HISTORY), cleared)
    }

    @Test fun aThemeTakesTheBoardsLookButNotItsStopsOrModes() {
        val own = AppSettings(board = BoardSettings(design = BoardDesign.entries.last(), products = setOf(LineType.BUS)))
        val theme = own.personalDesign(AppLogo.ORIGINAL)
        assertEquals(BoardSettings().products, theme.board.products)
        val other = AppSettings(board = BoardSettings(products = setOf(LineType.ICE), listSort = BoardStopSort.entries.last()))
        val applied = other.withPersonalDesign(theme)
        assertEquals(BoardDesign.entries.last(), applied.board.design)
        assertEquals(setOf(LineType.ICE), applied.board.products)
        assertEquals(BoardStopSort.entries.last(), applied.board.listSort)
        // Matching ignores the board's functions, also for a theme saved with the whole board before.
        assertTrue(theme.matches(applied.personalDesign(AppLogo.ORIGINAL)))
        assertTrue(theme.copy(board = own.board).matches(applied.personalDesign(AppLogo.ORIGINAL)))
    }

    @Test fun removedPagesAreGone() {
        val names = SettingsPage.entries.map { it.name }
        listOf("WIDGET", "WALKING_TIMELINE", "LEGAL", "HELP").forEach { assertFalse(it in names) }
        assertEquals("Keine", SettingsHeaderAction.NONE.titleKey)
    }
}
