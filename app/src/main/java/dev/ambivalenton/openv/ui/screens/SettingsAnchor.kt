// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlinx.coroutines.delay

/** Build 170: the settings navigation that search hits point into; null outside the settings pages. */
val LocalSettingsNavigation = staticCompositionLocalOf<SettingsNavigationState?> { null }

/**
 * Build 170 · one place a settings search hit can point to ([SettingsSearchEntry.anchor] = [id]). When the page
 * opens for that hit, the frame is brought into view once and outlined briefly, so the eye finds it among many
 * frames; then the anchor is consumed. With reduced motion the outline appears and disappears without fading.
 * Replaces the hand-written scroll targets of single pages (backup, background, day & night, quick action).
 */
@Composable fun SettingsAnchor(id: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val navigation = LocalSettingsNavigation.current
    val requester = remember { BringIntoViewRequester() }
    val outline = remember { Animatable(0f) }
    val quiet = LocalAppSettings.current.reduceMotion
    LaunchedEffect(navigation?.anchor) {
        if (navigation != null && navigation.anchor == id) {
            // The page springs in first; then the frame is brought into view.
            delay(260)
            runCatching { requester.bringIntoView() }
            navigation.anchor = null
            outline.snapTo(1f)
            delay(1_100)
            if (quiet) outline.snapTo(0f) else outline.animateTo(0f, tween(600))
        }
    }
    val color = MaterialTheme.colorScheme.primary
    Box(modifier.testTag("settings-anchor-$id").bringIntoViewRequester(requester).drawWithContent {
        drawContent()
        val strength = outline.value
        if (strength > 0f) drawRoundRect(color.copy(alpha = strength), style = Stroke(3.dp.toPx()),
            cornerRadius = CornerRadius(24.dp.toPx()))
    }) { content() }
}
