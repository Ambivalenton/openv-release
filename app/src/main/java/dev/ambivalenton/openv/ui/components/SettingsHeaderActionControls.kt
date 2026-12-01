// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.data.model.AppSettings
import dev.ambivalenton.openv.data.model.SettingsHeaderAction
import dev.ambivalenton.openv.data.model.nextDayNightIsNight
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.localization.tr
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

@Composable
internal fun SettingsHeaderActionSetting(settings: AppSettings, onSelect: (SettingsHeaderAction) -> Unit) {
    val choices = SettingsHeaderAction.entries
    val selected = settings.settingsHeaderAction
    StepBubbleSetting(
        title = tr("Schnellaktion oben in den Einstellungen"),
        options = choices.map { tr(it.titleKey) },
        selected = (selected ?: SettingsHeaderAction.NONE).ordinal,
        onSelect = { onSelect(choices[it]) },
        tag = "settings-header-action",
        preview = { progress -> HeaderActionPreview(settings, progress) },
        confirmChoice = selected == null,
    )
}

@Composable
private fun HeaderActionPreview(settings: AppSettings, progress: State<Float>) {
    val choices = SettingsHeaderAction.entries
    fun position() = (progress.value * choices.lastIndex).coerceIn(0f, choices.lastIndex.toFloat())
    val visible by remember(progress) {
        derivedStateOf {
            val step = position()
            floor(step).toInt()..ceil(step).toInt()
        }
    }
    Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
        for (index in visible) key(index) {
            HeaderActionPicture(choices[index], settings, Modifier.matchParentSize().graphicsLayer {
                // Both pictures move with the same spring as the speech bubble.
                val distance = position() - index
                val fade = abs(distance).coerceIn(0f, 1f)
                alpha = 1f - fade
                scaleX = 1f - fade * .24f
                scaleY = scaleX
                translationX = -distance * size.width * .28f
                rotationZ = -distance * 15f
            })
        }
    }
}

@Composable
internal fun SettingsHeaderActionButton(
    settings: AppSettings,
    onSetUp: () -> Unit,
    onDayNight: () -> Unit,
    update: ((AppSettings) -> AppSettings) -> Unit,
    modifier: Modifier = Modifier,
) {
    val action = settings.settingsHeaderAction
    if (action == SettingsHeaderAction.NONE) return
    if (action == SettingsHeaderAction.DAY_NIGHT) {
        DayNightButton(settings, onDayNight, modifier)
        return
    }
    val colors = MaterialTheme.colorScheme
    val button = modifier.size(48.dp).testTag("settings-header-action-button")
    if (action == null) {
        val label = tr("Schnellaktion einrichten")
        IconButton(onSetUp, button.semantics { contentDescription = label }) {
            Box(Modifier.size(24.dp).border(1.6.dp, colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                AppIcon(R.drawable.ic_add, null, Modifier.size(16.dp), tint = colors.primary)
            }
        }
        return
    }

    val calm = settings.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val checked = action.isEnabledIn(settings)
    val label = tr(action.titleKey)
    val state = if (checked) tr("Aktiv") else tr("Nicht aktiv")
    IconToggleButton(
        checked = checked,
        onCheckedChange = {
            if (!calm) scope.launch {
                press.animateTo(.83f, tween(80))
                press.animateTo(1f, spring(dampingRatio = .48f, stiffness = 440f))
            }
            // Two taps can arrive before DataStore's first update has reached the header.
            update { latest -> action.setEnabledIn(latest, !action.isEnabledIn(latest)) }
        },
        modifier = button.semantics {
            contentDescription = label
            stateDescription = state
        },
        colors = IconButtonDefaults.iconToggleButtonColors(checkedContainerColor = colors.primaryContainer),
    ) {
        HeaderActionPicture(action, settings, Modifier.size(30.dp).graphicsLayer {
            scaleX = if (calm) 1f else press.value
            scaleY = scaleX
        }, compact = true)
    }
}

@Composable
private fun HeaderActionPicture(
    action: SettingsHeaderAction, settings: AppSettings, modifier: Modifier, compact: Boolean = false,
) {
    val enabled = action.isEnabledIn(settings)
    val colors = MaterialTheme.colorScheme
    when (action) {
        SettingsHeaderAction.NONE -> Box(modifier, contentAlignment = Alignment.Center) {
            AppIcon(R.drawable.ic_remove, null, Modifier.size(20.dp), tint = colors.onPrimaryContainer)
        }
        SettingsHeaderAction.DAY_NIGHT -> SunMoonGlyph(
            if (settings.nextDayNightIsNight(isSystemInDarkTheme())) 1f else 0f, colors.primary, modifier,
        )
        SettingsHeaderAction.PLANNER -> PlannerPicture(enabled, modifier, compact)
        SettingsHeaderAction.QUIET -> QuietPicture(enabled, modifier, compact)
        SettingsHeaderAction.POWER_SAVING -> BatteryPicture(enabled, modifier)
    }
}
