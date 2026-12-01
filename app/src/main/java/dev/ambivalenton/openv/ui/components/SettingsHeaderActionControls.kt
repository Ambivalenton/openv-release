// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.AppSettings
import dev.ambivalenton.openv.data.model.SettingsHeaderAction
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.data.model.withQuietMode
import dev.ambivalenton.openv.localization.tr
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

@Composable
internal fun SettingsHeaderActionSetting(selected: SettingsHeaderAction?, onSelect: (SettingsHeaderAction) -> Unit) {
    val choices = SettingsHeaderAction.entries
    val ink = MaterialTheme.colorScheme.onPrimaryContainer
    StepBubbleSetting(
        title = tr("Schnellaktion oben in den Einstellungen"),
        options = choices.map { tr(it.titleKey) },
        selected = (selected ?: SettingsHeaderAction.NONE).ordinal,
        onSelect = { onSelect(choices[it]) },
        tag = "settings-header-action",
        preview = { progress -> HeaderActionGlyph(ink) { progress.value * choices.lastIndex } },
        confirmChoice = selected == null,
    )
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
    val calm = settings.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val button = modifier.size(48.dp).testTag("settings-header-action-button")
    val glyph = Modifier.graphicsLayer {
        scaleX = if (calm) 1f else press.value
        scaleY = scaleX
    }
    fun bounce() {
        if (!calm) scope.launch {
            press.animateTo(.83f, tween(80))
            press.animateTo(1f, spring(dampingRatio = .48f, stiffness = 440f))
        }
    }
    if (action == null) {
        val label = tr("Schnellaktion einrichten")
        IconButton(onSetUp, button.semantics { contentDescription = label }) {
            HeaderActionGlyph(colors.primary, glyph, setup = true) { 0f }
        }
        return
    }
    val checked = when (action) {
        SettingsHeaderAction.PLANNER -> settings.plannerMode
        SettingsHeaderAction.QUIET -> settings.quietMode
        SettingsHeaderAction.POWER_SAVING -> settings.powerSaving
        else -> false
    }
    val label = tr(action.titleKey)
    IconToggleButton(
        checked = checked,
        onCheckedChange = { enabled ->
            bounce()
            update { latest ->
                when (action) {
                    SettingsHeaderAction.PLANNER -> latest.copy(plannerMode = enabled)
                    SettingsHeaderAction.QUIET -> latest.withQuietMode(enabled)
                    SettingsHeaderAction.POWER_SAVING -> latest.copy(powerSaving = enabled)
                    else -> latest
                }
            }
        },
        modifier = button.semantics { contentDescription = label },
        colors = IconButtonDefaults.iconToggleButtonColors(checkedContainerColor = colors.primaryContainer),
    ) {
        HeaderActionGlyph(if (checked) colors.onPrimaryContainer else colors.primary, glyph) { action.ordinal.toFloat() }
    }
}

/** All five silhouettes use four cubic segments so their outline can follow the slider continuously. */
private val headerContours = listOf(
    floatArrayOf(12f, 4f, 16.4f, 4f, 20f, 7.6f, 20f, 12f, 20f, 16.4f, 16.4f, 20f, 12f, 20f,
        7.6f, 20f, 4f, 16.4f, 4f, 12f, 4f, 7.6f, 7.6f, 4f, 12f, 4f),
    floatArrayOf(12f, 7f, 14.8f, 7f, 17f, 9.2f, 17f, 12f, 17f, 14.8f, 14.8f, 17f, 12f, 17f,
        9.2f, 17f, 7f, 14.8f, 7f, 12f, 7f, 9.2f, 9.2f, 7f, 12f, 7f),
    floatArrayOf(7f, 5f, 15f, 5f, 19f, 6f, 17f, 9f, 15f, 12f, 8f, 11f, 7f, 14f,
        6f, 17f, 8f, 19f, 12f, 19f, 14f, 19f, 15f, 19f, 17f, 19f),
    floatArrayOf(13f, 4f, 7f, 3f, 4f, 8f, 4f, 12f, 4f, 17f, 7.5f, 20f, 12f, 20f,
        16f, 20f, 19.5f, 17f, 20f, 12f, 15f, 15f, 9f, 9f, 13f, 4f),
    floatArrayOf(11.5f, 6.5f, 20f, 6.5f, 20f, 6.5f, 20f, 12f, 20f, 17.5f, 20f, 17.5f, 11.5f, 17.5f,
        3f, 17.5f, 3f, 17.5f, 3f, 12f, 3f, 6.5f, 3f, 6.5f, 11.5f, 6.5f),
)

@Composable
private fun HeaderActionGlyph(color: Color, modifier: Modifier = Modifier, setup: Boolean = false, position: () -> Float) {
    Canvas(modifier.size(26.dp)) {
        val step = position().coerceIn(0f, headerContours.lastIndex.toFloat())
        val first = floor(step).toInt()
        val second = (first + 1).coerceAtMost(headerContours.lastIndex)
        val fraction = step - first
        fun coordinate(index: Int): Float {
            val a = headerContours[first][index]
            return a + (headerContours[second][index] - a) * fraction
        }
        scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
            val outline = Path().apply {
                moveTo(coordinate(0), coordinate(1))
                for (i in 2 until 26 step 6) cubicTo(
                    coordinate(i), coordinate(i + 1), coordinate(i + 2),
                    coordinate(i + 3), coordinate(i + 4), coordinate(i + 5),
                )
            }
            drawPath(outline, color, style = Stroke(1.65f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawHeaderGlyphDetails(first, color.copy(alpha = color.alpha * (1f - fraction)), setup)
            if (fraction > 0f) drawHeaderGlyphDetails(second, color.copy(alpha = color.alpha * fraction), setup = false)
        }
    }
}

private fun DrawScope.drawHeaderGlyphDetails(index: Int, ink: Color, setup: Boolean) {
    fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
        drawLine(ink, Offset(x1, y1), Offset(x2, y2), 1.65f, StrokeCap.Round)
    when (SettingsHeaderAction.entries[index]) {
        SettingsHeaderAction.NONE -> {
            line(8.5f, 12f, 15.5f, 12f)
            if (setup) line(12f, 8.5f, 12f, 15.5f)
        }
        SettingsHeaderAction.DAY_NIGHT -> repeat(8) { i ->
            val angle = (i * PI / 4).toFloat()
            val x = cos(angle); val y = sin(angle)
            line(12f + x * 7.5f, 12f + y * 7.5f, 12f + x * 9.6f, 12f + y * 9.6f)
        }
        SettingsHeaderAction.PLANNER -> {
            drawCircle(ink, 2.2f, Offset(7f, 5f))
            drawCircle(ink, 2.2f, Offset(17f, 19f))
        }
        SettingsHeaderAction.QUIET -> {
            line(18f, 5f, 21f, 5f)
            line(19.5f, 3.5f, 19.5f, 6.5f)
        }
        SettingsHeaderAction.POWER_SAVING -> {
            line(22f, 10.5f, 22f, 13.5f)
            line(7f, 12f, 14f, 12f)
        }
    }
}
