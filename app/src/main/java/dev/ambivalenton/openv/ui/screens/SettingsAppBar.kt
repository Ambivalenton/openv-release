// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.material3.*
import androidx.compose.foundation.layout.*
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.ui.theme.appSystemHeader
import dev.ambivalenton.openv.ui.theme.appTopBarColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.AppSettings
import dev.ambivalenton.openv.ui.components.DayNightButton
import dev.ambivalenton.openv.ui.components.SettingsHeaderActionButton
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.components.AppIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SettingsAppBar(navigation:SettingsNavigationState,onExit:()->Unit,onQuietChange:((Boolean)->Unit)?=null,personalThemeUi:PersonalThemeUiState?=null,
    settings:AppSettings?=null,onDayNight:(()->Unit)?=null,updateSettings:(((AppSettings)->AppSettings)->Unit)?=null) {
    Column {
        TopAppBar(modifier=Modifier.appSystemHeader().testTag("settings-app-bar"),colors=appTopBarColors(),
            actions = {
                if (settings != null && onDayNight != null) {
                    when (navigation.page) {
                        SettingsPage.DESIGN -> DayNightButton(settings, onDayNight, Modifier.padding(end = 8.dp))
                        SettingsPage.ROOT -> if (updateSettings != null) SettingsHeaderActionButton(
                            settings = settings,
                            onSetUp = { navigation.openAt(SettingsPage.MODES_MORE, "settings-header-action") },
                            onDayNight = onDayNight,
                            update = updateSettings,
                            modifier = Modifier.padding(end = 8.dp),
                        )
                        else -> Unit
                    }
                }
            },
            title={dev.ambivalenton.openv.ui.components.FittedText(tr(navigation.page.titleKey),Modifier.testTag("settings-title"))},
            navigationIcon={IconButton({if(!navigation.back())onExit()},Modifier.testTag("settings-back")) {AppIcon(R.drawable.ic_back,tr("Zurück"))}})
    }
}
