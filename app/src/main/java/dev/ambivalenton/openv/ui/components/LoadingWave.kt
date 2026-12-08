// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.unit.Density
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
import kotlin.math.sin

/*
 * Build 173 · the loading wave in the manner of Material 3 Expressive: a thick wavy line in the accent colour with
 * rounded ends that behaves like a liquid. It springs out of the middle, flows, and while it is on screen it pushes
 * what follows it (the durations and bars of the chart, the rows of the overview) a little down – smoothly, without
 * bounce. A good ending gives it a short green cast: it straightens into a line that stretches to both edges and then
 * thins out until it is gone. A bad ending draws it together to its middle. Only then does the pushed content spring
 * back up with a little excess energy. With reduced motion the wave stands still, shows its state by colour and shape
 * only, and pushes nothing.
 *
 * Build 174 · calmer and of one family with the headings and the walks ([drawWave]): longer waves that flow at less
 * than half the former pace, a soft drop shadow, and a spring back that takes a little longer and swings further.
 * Trouble (a failed or retried request) gives the accent a red cast, longer waves and a thicker line; when earlier or
 * later connections could not be loaded this reddish wave stays in the band – still, so it costs no energy – and a tap
 * on it tries again (it replaced the row of small red crosses). On the connections page the top bar takes the wave's
 * imprint ([WaveImprint]): its lower edge follows the wave at a constant distance, like a liquid pressed by the crests.
 */

/** Size of the wave in its normal, loading form. */
private const val WAVE_STROKE = 4f
private const val WAVE_LENGTH = 32f
private const val WAVE_HEIGHT = 3.2f
/** Trouble: a thicker line with longer waves. */
private const val TROUBLE_STROKE = 6f
private const val TROUBLE_LENGTH = 44f
/** Share of the width while loading; a good ending stretches it to the full width. */
private const val LOADING_SPAN = .9f
/** Seconds for one wavelength to pass: leisurely, calming rather than busy. */
private const val WAVE_PERIOD_SECONDS = 2.6f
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
    /** Build 174: the reddish wave stays because something could not be loaded; a tap tries again. */
    internal var standing by mutableStateOf(false)

    /** True while any part of the wave is drawn; changes only when it appears or is gone. */
    val visible: Boolean by derivedStateOf { stroke.value > .05f }
    /** Current push of the following content in dp (negative while it springs past its place). */
    val dropDp: Float get() = drop.value

    internal suspend fun load(trouble: Boolean, quiet: Boolean) {
        loading = true
        standing = false
        form(trouble, quiet)
    }

    /** Build 174: the trouble form that stays without loading (still: the phase does not run). */
    internal suspend fun stand(quiet: Boolean) {
        loading = false
        standing = true
        form(true, quiet)
    }

    private suspend fun form(trouble: Boolean, quiet: Boolean) {
        val thick = if (trouble) TROUBLE_STROKE else WAVE_STROKE
        val length = if (trouble) TROUBLE_LENGTH else WAVE_LENGTH
        if (quiet) {
            span.snapTo(LOADING_SPAN); height.snapTo(1f); stroke.snapTo(thick); wavelength.snapTo(length)
            red.snapTo(if (trouble) 1f else 0f); green.snapTo(0f); drop.snapTo(0f)
            return
        }
        coroutineScope {
            // It flows out of the middle and swells to its thickness with a gentle overshoot; the content gives way
            // in one smooth, unbouncy movement – like a liquid filling the gap.
            launch { span.animateTo(LOADING_SPAN, spring(dampingRatio = .7f, stiffness = 230f)) }
            launch { height.animateTo(1f, spring(dampingRatio = .62f, stiffness = 190f)) }
            launch { stroke.animateTo(thick, spring(dampingRatio = .6f, stiffness = 300f)) }
            launch { wavelength.animateTo(length, spring(dampingRatio = .8f, stiffness = 140f)) }
            launch { red.animateTo(if (trouble) 1f else 0f, spring(dampingRatio = 1f, stiffness = 220f)) }
            launch { green.animateTo(0f, spring(dampingRatio = 1f, stiffness = 400f)) }
            launch { drop.animateTo(LoadingWaveDrop.value, spring(dampingRatio = .92f, stiffness = 160f)) }
        }
    }

    internal suspend fun leave(trouble: Boolean, quiet: Boolean) {
        val wasLoading = loading
        loading = false
        standing = false
        if (quiet || (!visible && drop.value == 0f)) { reset(); return }
        coroutineScope {
            if (!trouble && wasLoading) {
                // All went well: a short green cast, the wave straightens and stretches to both edges …
                launch { green.animateTo(1f, tween(200)) }
                launch { red.animateTo(0f, tween(200)) }
                launch { height.animateTo(0f, spring(dampingRatio = .72f, stiffness = 260f)) }
                launch { span.animateTo(1f, spring(dampingRatio = .74f, stiffness = 240f)) }
            } else {
                // Something failed: still reddish, it draws together to its middle.
                launch { red.animateTo(if (trouble) 1f else red.value, tween(200)) }
                launch { height.animateTo(.4f, spring(dampingRatio = .8f, stiffness = 260f)) }
                launch { span.animateTo(0f, spring(dampingRatio = .85f, stiffness = 260f)) }
            }
        }
        // … and then thins out until it is gone.
        stroke.animateTo(0f, spring(dampingRatio = 1f, stiffness = 480f, visibilityThreshold = .01f))
        // Only now the pushed content springs back up – past its place and back, a little slower and with more swing.
        drop.animateTo(0f, spring(dampingRatio = .3f, stiffness = 300f, visibilityThreshold = .05f))
        reset()
    }

    private suspend fun reset() {
        span.snapTo(0f); height.snapTo(0f); stroke.snapTo(0f); wavelength.snapTo(WAVE_LENGTH)
        red.snapTo(0f); green.snapTo(0f); drop.snapTo(0f)
    }

    /** How present the wave is (0..1): follows its thickness, so the imprint comes and goes with the line. */
    internal val presence: Float get() = (stroke.value / WAVE_STROKE).coerceIn(0f, 1f)

    /** The wave's shape in a band of [width] pixels, or null while nothing is drawn. Shared by the line and its imprint. */
    internal fun shape(width: Float, density: Density): WaveShape? = with(density) {
        val strokePx = stroke.value.coerceAtLeast(0f).dp.toPx()
        if (strokePx < .1f) return null
        // Round ends reach half a stroke beyond the line, so even an overshooting span stays on screen.
        val span = (width * span.value.coerceAtLeast(0f)).coerceAtMost(width - strokePx)
        val lambda = wavelength.value.dp.toPx()
        WaveShape(width / 2f, span, lambda, WAVE_HEIGHT.dp.toPx() * height.value, phase.floatValue, strokePx,
            minOf(lambda * .55f, span * .2f).coerceAtLeast(1f))
    }
}

/** One moment of a loading wave, in pixels of its band (see [LoadingWaveMotion.shape]). */
internal class WaveShape(val mid: Float, val span: Float, val wavelength: Float, val amplitude: Float, val phase: Float,
    val stroke: Float, val fade: Float) {
    val left: Float get() = mid - span / 2f
    /** Height of the line at [x] relative to its middle line: an even wave whose crests rise and fall as a slow swell runs through. */
    fun offset(x: Float): Float {
        if (span < 1f || x < left || x > left + span) return 0f
        val swell = 1f + .16f * sin((x - mid) / (3.6f * wavelength) * 2f * PI.toFloat() - phase * .33f)
        return waveDisplacement(x, mid, wavelength, amplitude * swell, phase, waveEnds(x, left, span, fade))
    }
}

/**
 * Drives a [LoadingWaveMotion] from the loading state of a screen. [trouble] is a failed or retried request; when the
 * loading ends with it, the wave leaves the way a failure does. [standing] (Build 174) keeps the reddish wave in place
 * after loading – something could not be loaded and can be tried again by tapping it.
 */
@Composable
fun rememberLoadingWaveMotion(isLoading: Boolean, trouble: Boolean = false, standing: Boolean = false): LoadingWaveMotion {
    val quiet = LocalAppSettings.current.reduceMotion || !ValueAnimator.areAnimatorsEnabled()
    val motion = remember { LoadingWaveMotion() }
    LaunchedEffect(isLoading, trouble, standing, quiet) {
        when {
            isLoading -> motion.load(trouble, quiet)
            standing -> motion.stand(quiet)
            else -> motion.leave(trouble, quiet)
        }
    }
    // Only a loading wave flows; a standing one and a leaving one keep their last shape.
    val flowing = !quiet && motion.visible && motion.loading
    LaunchedEffect(flowing) {
        if (!flowing) return@LaunchedEffect
        var last = withInfiniteAnimationFrameNanos { it }
        while (true) {
            val now = withInfiniteAnimationFrameNanos { it }
            val dt = ((now - last) / 1e9f).coerceIn(0f, .1f); last = now
            motion.phase.floatValue = (motion.phase.floatValue + dt * 2f * PI.toFloat() / WAVE_PERIOD_SECONDS) % (2000f * PI.toFloat())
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

/**
 * The loading wave – see the file comment. Takes its band (22 dp) at all times; draws only while it is shown. While it
 * stands for something that could not be loaded, [onRetry] makes it a button described by [troubleDescription].
 * [imprint] lets the top bar take its imprint.
 */
@Composable
fun LoadingWave(motion: LoadingWaveMotion, modifier: Modifier = Modifier, description: String = tr("Verbindungen werden geladen"),
    onRetry: (() -> Unit)? = null, troubleDescription: String = tr("Weitere Verbindungen nicht geladen"), imprint: WaveImprint? = null) {
    val scheme = MaterialTheme.colorScheme
    val accent = scheme.primary
    val troubled = lerp(accent, scheme.error, .48f)
    val good = lerp(accent, Color(0xFF34C77B), .5f)
    val path = remember { Path() }
    val announced = motion.visible && motion.loading
    val retry = if (motion.standing && motion.visible) onRetry else null
    if (imprint != null) DisposableEffect(imprint, motion) {
        imprint.motion = motion
        onDispose { if (imprint.motion === motion) imprint.motion = null }
    }
    Box(modifier.fillMaxWidth().height(22.dp)
        .then(if (imprint != null) Modifier.onGloballyPositioned { imprint.place(it.positionInRoot().x, it.positionInRoot().y, it.size.width.toFloat(), it.size.height.toFloat()) } else Modifier)
        .then(if (retry != null) Modifier
            .clickable(interactionSource = null, indication = null, role = Role.Button, onClickLabel = tr("Erneut versuchen"), onClick = retry)
            .semantics { contentDescription = troubleDescription; liveRegion = LiveRegionMode.Polite } else Modifier)) {
        // Its own layer: the wave's frames redraw only the wave, never the chart or list around it.
        Canvas(Modifier.fillMaxSize().graphicsLayer().testTag("loading-wave").semantics {
            if (announced) { contentDescription = description; progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }
        }) {
            val shape = motion.shape(size.width, this) ?: return@Canvas
            // The wave sits in the middle of the gap it opened.
            val cy = size.height / 2f + motion.dropDp.coerceAtLeast(0f).dp.toPx() / 2f
            val colour = colour(accent, troubled, good, motion)
            if (shape.span < 1f) {
                drawCircle(colour, shape.stroke / 2f, center.copy(y = cy))
                return@Canvas
            }
            path.waveThrough(shape.left, shape.left + shape.span, 1.5.dp.toPx()) { x -> cy + shape.offset(x) }
            drawWave(path, colour, shape.stroke)
        }
    }
}

private fun colour(accent: Color, troubled: Color, good: Color, motion: LoadingWaveMotion): Color =
    lerp(lerp(accent, troubled, motion.red.value.coerceIn(0f, 1f)), good, motion.green.value.coerceIn(0f, 1f))

/**
 * Build 174 · the imprint of a loading wave in the top bar above it. The wave registers its place ([LoadingWave] with
 * `imprint`), the top bar draws its own surface with [waveImprintedSurface]: its lower edge follows the height of the
 * wave at every point, so it keeps the same distance to the wave above crests and troughs alike – the crests press the
 * bar in, the troughs let it flow down. Only a wave close below the bar leaves an imprint; without a wave or with a
 * transparent bar (designs that draw their own header) the edge stays straight.
 */
@Stable
class WaveImprint {
    internal var motion by mutableStateOf<LoadingWaveMotion?>(null)
    private var left by mutableFloatStateOf(0f)
    private var top by mutableFloatStateOf(Float.NaN)
    private var width by mutableFloatStateOf(0f)
    private var height by mutableFloatStateOf(0f)

    internal fun place(left: Float, top: Float, width: Float, height: Float) {
        this.left = left; this.top = top; this.width = width; this.height = height
    }

    /**
     * How far the bar's lower edge moves at root x [x] (pixels, down positive), with [shape] and [weight] from
     * [shapeNow]: the wave's own height at that point, faded by its presence and distance.
     */
    internal fun edge(x: Float, shape: WaveShape?, weight: Float): Float =
        if (shape == null || weight <= 0f) 0f else shape.offset(x - left) * weight

    /** The wave's shape now and how strongly the bar below [bottom] follows it (0 = not at all). */
    internal fun shapeNow(bottom: Float, density: Density): Pair<WaveShape, Float>? {
        val wave = motion ?: return null
        if (top.isNaN() || width <= 0f) return null
        val shape = wave.shape(width, density) ?: return null
        val gap = top + height / 2f - bottom
        val near = with(density) { smoothstep(0f, 6.dp.toPx(), gap) * smoothstep(120.dp.toPx(), 96.dp.toPx(), gap) }
        val weight = wave.presence * near
        return if (weight <= 0f) null else shape to weight
    }
}

/** The one imprint of the connections page, shared by its top bar and its loading wave. */
val LocalWaveImprint = staticCompositionLocalOf<WaveImprint?> { null }

/**
 * Draws the surface of a top bar in [colour] (or nothing for a transparent bar) with the imprint of [imprint]'s wave
 * along its lower edge. The bar may reach a few pixels below its bounds there; it is placed above the page content.
 */
@Composable
fun Modifier.waveImprintedSurface(imprint: WaveImprint?, colour: Color): Modifier {
    val place = remember { floatArrayOf(Float.NaN, 0f) }
    val path = remember { Path() }
    if (colour.alpha <= 0f) return this
    if (imprint == null) return drawBehind { drawRect(colour) }
    return onGloballyPositioned { place[0] = it.positionInRoot().y + it.size.height; place[1] = it.positionInRoot().x }
        .drawBehind {
            val bottom = place[0]; val left = place[1]
            val now = if (bottom.isNaN()) null else imprint.shapeNow(bottom, this)
            if (now == null) { drawRect(colour); return@drawBehind }
            val (shape, weight) = now
            path.reset()
            path.moveTo(0f, 0f)
            path.lineTo(size.width, 0f)
            val step = 2.dp.toPx()
            var x = size.width
            while (x > 0f) { path.lineTo(x, size.height + imprint.edge(x + left, shape, weight)); x -= step }
            path.lineTo(0f, size.height + imprint.edge(left, shape, weight))
            path.close()
            drawPath(path, colour)
        }
}
