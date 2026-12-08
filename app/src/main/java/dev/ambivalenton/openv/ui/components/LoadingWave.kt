// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.sin

/*
 * Build 173 · the loading wave in the manner of Material 3 Expressive: a thick wavy line in the accent colour with
 * rounded ends that behaves like a liquid. It springs out of the middle, flows, and while it is on screen it pushes
 * what follows it (the durations and bars of the chart, the rows of the overview) a little down – smoothly, without
 * bounce. Trouble (a failed or retried request) gives the accent a red cast, draws the waves closer together and makes
 * the line thicker. A good ending gives it a short green cast: it straightens into a line that stretches to both
 * edges and then thins out until it is gone. A bad ending draws it together to its middle. Only then does the pushed
 * content spring back up with a little excess energy. With reduced motion the wave stands still, shows its state by
 * colour and shape only, and pushes nothing.
 */

/** Size of the wave in its normal, loading form. */
private const val WAVE_STROKE = 4f
private const val WAVE_LENGTH = 26f
private const val WAVE_HEIGHT = 3.2f
/** Trouble: thicker, shorter waves. */
private const val TROUBLE_STROKE = 6.5f
private const val TROUBLE_LENGTH = 14f
/** Share of the width while loading; a good ending stretches it to the full width. */
private const val LOADING_SPAN = .9f
/** How far the content that follows the wave gives way while it is shown. */
val LoadingWaveDrop: Dp = 14.dp

/**
 * The whole life of one loading wave: its shape, colour cast and the push it gives to the content below. Created with
 * [rememberLoadingWaveMotion]; drawn by [LoadingWave]; followed by [followsLoadingWave].
 */
@Stable
class LoadingWaveMotion internal constructor() {
    internal val span = Animatable(0f)
    internal val height = Animatable(0f)
    internal val stroke = Animatable(0f)
    internal val wavelength = Animatable(WAVE_LENGTH)
    internal val red = Animatable(0f)
    internal val green = Animatable(0f)
    internal val drop = Animatable(0f)
    internal val phase = mutableFloatStateOf(0f)
    internal var loading by mutableStateOf(false)

    /** True while any part of the wave is drawn; changes only when it appears or is gone. */
    val visible: Boolean by derivedStateOf { stroke.value > .05f }
    /** Current push of the following content in dp (negative while it springs past its place). */
    val dropDp: Float get() = drop.value

    internal suspend fun load(trouble: Boolean, quiet: Boolean) {
        loading = true
        val thick = if (trouble) TROUBLE_STROKE else WAVE_STROKE
        val length = if (trouble) TROUBLE_LENGTH else WAVE_LENGTH
        if (quiet) {
            span.snapTo(LOADING_SPAN); height.snapTo(1f); stroke.snapTo(thick); wavelength.snapTo(length)
            red.snapTo(if (trouble) 1f else 0f); green.snapTo(0f); drop.snapTo(0f)
            return
        }
        coroutineScope {
            // It springs out of the middle and swells to its thickness with a little overshoot; the content gives way
            // in one smooth, unbouncy movement – like a liquid filling the gap.
            launch { span.animateTo(LOADING_SPAN, spring(dampingRatio = .58f, stiffness = 340f)) }
            launch { height.animateTo(1f, spring(dampingRatio = .5f, stiffness = 260f)) }
            launch { stroke.animateTo(thick, spring(dampingRatio = .48f, stiffness = 420f)) }
            launch { wavelength.animateTo(length, spring(dampingRatio = .62f, stiffness = 180f)) }
            launch { red.animateTo(if (trouble) 1f else 0f, spring(dampingRatio = 1f, stiffness = 220f)) }
            launch { green.animateTo(0f, spring(dampingRatio = 1f, stiffness = 400f)) }
            launch { drop.animateTo(LoadingWaveDrop.value, spring(dampingRatio = .92f, stiffness = 160f)) }
        }
    }

    internal suspend fun leave(trouble: Boolean, quiet: Boolean) {
        val wasLoading = loading
        loading = false
        if (quiet || (!visible && drop.value == 0f)) { reset(); return }
        coroutineScope {
            if (!trouble && wasLoading) {
                // All went well: a short green cast, the wave straightens and stretches to both edges …
                launch { green.animateTo(1f, tween(160)) }
                launch { red.animateTo(0f, tween(160)) }
                launch { height.animateTo(0f, spring(dampingRatio = .72f, stiffness = 300f)) }
                launch { span.animateTo(1f, spring(dampingRatio = .74f, stiffness = 280f)) }
            } else {
                // Something failed: still reddish, it draws together to its middle.
                launch { red.animateTo(if (trouble) 1f else red.value, tween(160)) }
                launch { height.animateTo(.4f, spring(dampingRatio = .8f, stiffness = 300f)) }
                launch { span.animateTo(0f, spring(dampingRatio = .85f, stiffness = 300f)) }
            }
        }
        // … and then thins out until it is gone.
        stroke.animateTo(0f, spring(dampingRatio = 1f, stiffness = 520f, visibilityThreshold = .01f))
        // Only now the pushed content springs back up – past its place and back, with the energy it kept.
        drop.animateTo(0f, spring(dampingRatio = .38f, stiffness = 420f, visibilityThreshold = .05f))
        reset()
    }

    private suspend fun reset() {
        span.snapTo(0f); height.snapTo(0f); stroke.snapTo(0f); wavelength.snapTo(WAVE_LENGTH)
        red.snapTo(0f); green.snapTo(0f); drop.snapTo(0f)
    }
}

/**
 * Drives a [LoadingWaveMotion] from the loading state of a screen. [trouble] is a failed or retried request; when the
 * loading ends with it, the wave leaves the way a failure does.
 */
@Composable
fun rememberLoadingWaveMotion(isLoading: Boolean, trouble: Boolean = false): LoadingWaveMotion {
    val quiet = LocalAppSettings.current.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val motion = remember { LoadingWaveMotion() }
    LaunchedEffect(isLoading, trouble, quiet) {
        if (isLoading) motion.load(trouble, quiet) else motion.leave(trouble, quiet)
    }
    val flowing = !quiet && motion.visible
    LaunchedEffect(flowing) {
        if (!flowing) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, .1f); last = now
            motion.phase.floatValue = (motion.phase.floatValue + dt * 2f * PI.toFloat() / 1.15f) % (2000f * PI.toFloat())
        }
    }
    return motion
}

/** Content below a loading wave gives way while it is shown and springs back after it (a layer move: no relayout). */
fun Modifier.followsLoadingWave(motion: LoadingWaveMotion): Modifier = graphicsLayer { translationY = motion.dropDp.dp.toPx() }

/** Convenience: a wave with its own motion, for places where nothing follows it. */
@Composable
fun LoadingWave(modifier: Modifier = Modifier, isLoading: Boolean = false, trouble: Boolean = false,
    description: String = tr("Verbindungen werden geladen")) {
    LoadingWave(rememberLoadingWaveMotion(isLoading, trouble), modifier, description)
}

/** The loading wave – see the file comment. Takes its band (22 dp) at all times; draws only while it is shown. */
@Composable
fun LoadingWave(motion: LoadingWaveMotion, modifier: Modifier = Modifier, description: String = tr("Verbindungen werden geladen")) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val troubled = lerp(accent, scheme.error, .48f)
    val good = lerp(accent, Color(0xFF34C77B), .5f)
    val path = remember { Path() }
    val announced = motion.visible && motion.loading
    Box(modifier.fillMaxWidth().height(22.dp)) {
        // Its own layer: the wave's frames redraw only the wave, never the chart or list around it.
        Canvas(Modifier.fillMaxSize().graphicsLayer().testTag("loading-wave").semantics {
            if (announced) { contentDescription = description; progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
        }) {
            val stroke = motion.stroke.value.coerceAtLeast(0f).dp.toPx()
            if (stroke < .1f) return@Canvas
            // Round ends reach half a stroke beyond the line, so even an overshooting span stays on screen.
            val span = (size.width * motion.span.value.coerceAtLeast(0f)).coerceAtMost(size.width - stroke)
            if (span < 1f) {
                drawCircle(colour(accent, troubled, good, motion), stroke / 2f, center.copy(y = size.height / 2f + motion.dropDp.coerceAtLeast(0f).dp.toPx() / 2f))
                return@Canvas
            }
            val mid = size.width / 2f
            val left = mid - span / 2f
            // The wave sits in the middle of the gap it opened.
            val cy = size.height / 2f + motion.dropDp.coerceAtLeast(0f).dp.toPx() / 2f
            val lambda = motion.wavelength.value.dp.toPx()
            val k = 2f * PI.toFloat() / lambda
            val amplitude = WAVE_HEIGHT.dp.toPx() * motion.height.value
            val phase = motion.phase.floatValue
            val fade = minOf(lambda * .55f, span * .2f).coerceAtLeast(1f)
            fun y(x: Float): Float {
                val d = x - left
                val ends = smoothstep(0f, fade, d) * smoothstep(span, span - fade, d)
                // A liquid surface: one even line whose crests rise and fall a little as a slower swell runs through.
                val swell = 1f + .16f * sin((x - mid) / (3.6f * lambda) * 2f * PI.toFloat() - phase * .33f)
                return cy + ends * swell * amplitude * sin((x - mid) * k - phase)
            }
            path.reset()
            val step = 1.5.dp.toPx()
            val n = ceil(span / step).toInt().coerceAtLeast(2)
            path.moveTo(left, y(left))
            for (i in 1..n) { val x = left + span * i / n; path.lineTo(x, y(x)) }
            drawPath(path, colour(accent, troubled, good, motion), style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun colour(accent: Color, troubled: Color, good: Color, motion: LoadingWaveMotion): Color =
    lerp(lerp(accent, troubled, motion.red.value.coerceIn(0f, 1f)), good, motion.green.value.coerceIn(0f, 1f))
