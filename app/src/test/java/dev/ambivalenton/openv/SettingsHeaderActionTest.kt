// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import dev.ambivalenton.openv.data.model.AppSettings
import dev.ambivalenton.openv.data.model.AppTheme
import dev.ambivalenton.openv.data.model.SettingsHeaderAction
import dev.ambivalenton.openv.data.model.nextDayNightIsNight
import dev.ambivalenton.openv.data.model.withDayNight
import dev.ambivalenton.openv.ui.components.AppModesMoreSettings
import dev.ambivalenton.openv.ui.screens.SettingsAppBar
import dev.ambivalenton.openv.ui.screens.SettingsNavigationState
import dev.ambivalenton.openv.ui.screens.SettingsPage
import dev.ambivalenton.openv.ui.theme.OpenVTheme
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class, qualifiers = "de-rDE-w411dp-h891dp-420dpi")
class SettingsHeaderActionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val navigation = SettingsNavigationState()
    private var settings by mutableStateOf(AppSettings(appTheme = AppTheme.CLASSIC_LIGHT))

    private fun show() = compose.setContent {
        OpenVTheme(settings) {
            Column {
                SettingsAppBar(navigation, {}, settings = settings,
                    onDayNight = { settings = settings.withDayNight(settings.nextDayNightIsNight(false)) },
                    updateSettings = { settings = it(settings) })
                if (navigation.page == SettingsPage.MODES_MORE) AppModesMoreSettings(settings) { settings = it(settings) }
            }
        }
    }

    private fun select(action: SettingsHeaderAction) {
        compose.onNodeWithTag("settings-header-action-slider").performSemanticsAction(SemanticsActions.SetProgress) {
            it(action.ordinal.toFloat())
        }
        compose.runOnIdle { assertEquals(action, settings.settingsHeaderAction) }
    }

    @Test fun setupOpensTheSliderAndAnExplicitNothingHidesTheButton() {
        show()
        compose.onNodeWithContentDescription("Schnellaktion einrichten").performClick()
        compose.onNodeWithTag("settings-header-action-slider").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(SettingsPage.MODES_MORE, navigation.page)
            assertEquals("settings-header-action", navigation.anchor)
        }
        compose.onNode(hasClickAction() and hasText("Nichts")).performClick()
        compose.runOnIdle {
            val read = Json.decodeFromString<AppSettings>(Json.encodeToString(settings))
            assertEquals(SettingsHeaderAction.NONE, read.settingsHeaderAction)
            assertEquals(null, Json.decodeFromString<AppSettings>("{}").settingsHeaderAction)
            assertTrue(navigation.back())
            assertEquals(SettingsPage.MODES, navigation.page)
            assertTrue(navigation.back())
        }
        compose.onNodeWithTag("settings-header-action-button").assertDoesNotExist()
        compose.runOnIdle { navigation.open(SettingsPage.DESIGN) }
        compose.onNodeWithTag("day-night-toggle").assertExists()
    }

    @Test fun theSliderCanSelectEachActionAndTheHeaderUsesTheRealSwitches() {
        show()
        compose.onNodeWithContentDescription("Schnellaktion einrichten").performClick()
        select(SettingsHeaderAction.DAY_NIGHT)
        compose.runOnIdle { navigation.reset() }
        compose.onNodeWithTag("day-night-toggle").performClick()
        compose.runOnIdle { assertTrue(settings.dayNight.night) }

        for (action in listOf(SettingsHeaderAction.PLANNER, SettingsHeaderAction.QUIET, SettingsHeaderAction.POWER_SAVING)) {
            compose.runOnIdle { navigation.open(SettingsPage.MODES_MORE) }
            compose.onNodeWithTag("settings-header-action-button").assertDoesNotExist()
            select(action)
            compose.runOnIdle { navigation.reset() }
            val button = compose.onNodeWithContentDescription(action.titleKey)
            button.assertIsOff().performClick()
            button.assertIsOn().performClick()
            button.assertIsOff()
        }
        compose.runOnIdle { assertEquals(AppTheme.CLASSIC_DARK, settings.appTheme) }
    }
    @Test fun rapidTapsToggleTheLatestStoredModeEvenBeforeTheHeaderRecomposes() {
        val writes = mutableListOf<(AppSettings) -> AppSettings>()
        var saved by mutableStateOf(AppSettings(settingsHeaderAction = SettingsHeaderAction.PLANNER))
        compose.setContent {
            OpenVTheme(saved) {
                SettingsAppBar(navigation, {}, settings = saved, onDayNight = {}, updateSettings = { writes += it })
            }
        }
        compose.onNodeWithTag("settings-header-action-button").performTouchInput { doubleClick() }
        compose.runOnIdle {
            assertEquals(2, writes.size)
            saved = writes[0](saved)
            assertTrue(saved.plannerMode)
            saved = writes[1](saved)
            assertFalse(saved.plannerMode)
        }
    }

}
