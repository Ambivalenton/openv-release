// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/*
 * Build 171 · the loading wave replaces the loading dots. It is one closed, organic element – an organic ribbon
 * (OrganicRibbon.kt) with rounded ends, fullest in the middle and slimmer towards both ends, where the wave also
 * comes to rest. At rest it is a quiet divider at 60 % of the width with a gentle ripple; while loading it springs
 * out to the full width, flows calmly, and a lit swell travels along it in the accent colour. When something goes
 * wrong ([trouble]: a failed or retried request), it grows wider and its waves draw closer together, tinted towards
 * the error colour – still calm, never flickering. With reduced motion it stands still and shows loading only by
 * its colour and fuller shape.
 */

/** Phase of the flow and position of the swell, advanced only while the wave moves. */
private class LoadingWaveClock { val phase = mutableFloatStateOf(0f); val swell = mutableFloatStateOf(0f) }

/** The loading wave (and quiet divider at rest) – see the file comment. */
@Composable
fun LoadingWave(modifier: Modifier = Modifier, isLoading: Boolean = false, trouble: Boolean = false,
    description: String = tr("Verbindungen werden geladen")) {
    val quiet = LocalAppSettings.current.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val calm = spring<Float>(dampingRatio = .82f, stiffness = Spring.StiffnessLow)
    val activity by animateFloatAsState(if (isLoading) 1f else 0f, if (quiet) snap() else calm, label = "loading-wave-activity")
    val troubled by animateFloatAsState(if (trouble) 1f else 0f, if (quiet) snap() else spring(dampingRatio = .9f, stiffness = Spring.StiffnessVeryLow),
        label = "loading-wave-trouble")
    val scheme = MaterialTheme.colorScheme
    val base by animateColorAsState(lerp(scheme.onSurfaceVariant.copy(alpha = .5f), scheme.error.copy(alpha = .75f), if (trouble) .6f else 0f),
        if (quiet) snap() else spring(stiffness = Spring.StiffnessLow), label = "loading-wave-colour")
    val light = if (trouble) lerp(scheme.primary, scheme.error, .55f) else scheme.primary
    val clock = remember { LoadingWaveClock() }
    val moving by remember(quiet) { derivedStateOf { !quiet && (isLoading || activity > .001f) } }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, .1f); last = now
            // Troubled waves flow a little slower: a calm, deliberate pulse instead of hurry.
            clock.phase.floatValue = (clock.phase.floatValue + dt * 2f * PI.toFloat() / (1.7f + .9f * troubled)) % (2000f * PI.toFloat())
            clock.swell.floatValue = (clock.swell.floatValue + dt / (1.9f + .6f * troubled)) % 1f
        }
    }
    val path = remember { Path() }
    Box(modifier.fillMaxWidth().padding(top = 6.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(12.dp).testTag("loading-wave").semantics {
            if (isLoading) { contentDescription = description; progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
        }) {
            val a = activity.coerceIn(0f, 1f)
            val tb = troubled.coerceIn(0f, 1f)
            val shownLoading = if (quiet && isLoading) 1f else a
            val rest = size.width * .6f
            val span = rest + (size.width - 4.dp.toPx() - rest) * a
            val left = (size.width - span) / 2f
            val right = left + span
            val cy = size.height / 2f
            // Wider and closer waves when something went wrong.
            val halfBase = (1f + .3f * shownLoading).dp.toPx() + .85f.dp.toPx() * tb
            val amplitude = ((.9f + .8f * shownLoading) * (1f + .85f * tb)).dp.toPx()
            val lambda = ((26f + 6f * a) * (1f - .45f * tb)).dp.toPx()
            val phase = clock.phase.floatValue
            // The lit swell travels from beyond the left end to beyond the right one.
            val swellAt = left + (-.25f + 1.5f * clock.swell.floatValue) * span
            val swellWidth = span * .16f
            fun lift(x: Float) = if (quiet) 0f else a * exp(-((x - swellAt) / swellWidth).pow(2))
            fun u(x: Float) = ((x - left) / span).coerceIn(0f, 1f)
            fun y(x: Float): Float {
                // Level at both ends: the element closes in itself.
                val envelope = sin(PI.toFloat() * u(x)).coerceAtLeast(0f).pow(.85f)
                val wave = sin((x - left) / lambda * 2f * PI.toFloat() - phase) + .22f * sin((x - left) / lambda * 3.7f * PI.toFloat() - phase * 1.3f + 1.1f)
                return cy + envelope * (amplitude + 1.4f.dp.toPx() * lift(x)) * wave / 1.22f
            }
            fun half(x: Float) = (halfBase * (.5f + .5f * sin(PI.toFloat() * u(x)).coerceAtLeast(0f).pow(.6f)) + .8f.dp.toPx() * lift(x))
                .coerceAtMost(cy - 1f)
            val body = organicRibbon(path, left, right, 1.5f.dp.toPx(), ::y, ::half)
            drawPath(body, if (quiet && isLoading) lerp(base, light, .55f) else base)
            if (!quiet && a > .01f) drawPath(body, Brush.horizontalGradient(0f to Color.Transparent, .5f to light.copy(alpha = .9f * a),
                1f to Color.Transparent, startX = swellAt - swellWidth * 1.6f, endX = swellAt + swellWidth * 1.6f))
        }
    }
}
