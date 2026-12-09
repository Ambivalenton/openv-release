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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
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
import dev.ambivalenton.openv.ui.theme.appSystemHeader
import dev.ambivalenton.openv.ui.theme.appTopBarSurface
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
 * on it tries again (it replaced the row of small red crosses). On the connections page the header takes the wave's
 * imprint ([WaveImprint]): its lower edge follows the wave at a constant distance, like a liquid pressed by the crests.
 * Build 175 · flatter (less height, a lower band) so it takes less room; the header's imprint goes deeper instead.
 */

/** Size of the wave in its normal, loading form. */
private const val WAVE_STROKE = 4f
private const val WAVE_LENGTH = 32f
private const val WAVE_HEIGHT = 2.3f
/** Trouble: a thicker line with longer waves. */
private const val TROUBLE_STROKE = 6f
private const val TROUBLE_LENGTH = 44f
/** Share of the width while loading; a good ending stretches it to the full width. */
private const val LOADING_SPAN = .9f
/** Seconds for one wavelength to pass: leisurely, calming rather than busy. */
private const val WAVE_PERIOD_SECONDS = 2.6f
/** How far the content that follows the wave gives way while it is shown. */
val LoadingWaveDrop: Dp = 12.dp
/** Build 175 · the band a loading wave takes at all times (lower than before: the wave itself is flatter). */
val LoadingWaveBand: Dp = 16.dp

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
 * The loading wave – see the file comment. Takes its band ([LoadingWaveBand]) at all times; draws only while it is shown. While it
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
    Box(modifier.fillMaxWidth().height(LoadingWaveBand)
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
 * Build 175 · the header takes the imprint of the loading wave. While a wave runs on the connections page, the header –
 * the top bar and the search details down to the wave – becomes a gently tinted liquid ([headerLiquid] in the page,
 * [headerLiquidBar] in the top bar). Its lower edge is pressed in by the wave: above the line it keeps the same small
 * distance at crests and troughs alike, beside the wave it flows back down to rest just below the line. The tint comes
 * and goes with the wave's thickness, so a finished wave takes the liquid with it. It works the same in every design,
 * also in those that draw their own header, because it is drawn as a layer of its own and not as the bar's surface.
 * (Build 174 moved the bar's own edge instead; that edge had the page colour and was not to be seen.)
 */
@Stable
class WaveImprint {
    internal var motion by mutableStateOf<LoadingWaveMotion?>(null)
    private var left by mutableFloatStateOf(0f)
    private var top by mutableFloatStateOf(Float.NaN)
    private var width by mutableFloatStateOf(0f)
    private var height by mutableFloatStateOf(0f)
    private var headerBottom by mutableFloatStateOf(Float.NaN)
    internal var headerHeight by mutableFloatStateOf(0f)
        private set

    internal fun placeHeader(bottom: Float, height: Float) { headerBottom = bottom; headerHeight = height }
    internal fun headerWeight(density: Density, minimal: Boolean): Float =
        if (headerBottom.isFinite()) liquid(density)?.weight(headerBottom, density, minimal) ?: 0f else 0f

    internal fun place(left: Float, top: Float, width: Float, height: Float) {
        this.left = left; this.top = top; this.width = width; this.height = height
    }

    /** The liquid now, in root pixels, or null while no wave is shown. */
    internal fun liquid(density: Density): HeaderLiquid? {
        val wave = motion ?: return null
        if (top.isNaN() || width <= 0f) return null
        val shape = wave.shape(width, density) ?: return null
        return with(density) {
            // The line sits in the middle of the gap it opened (as [LoadingWave] draws it).
            val centre = top + height / 2f + wave.dropDp.coerceAtLeast(0f).dp.toPx() / 2f
            HeaderLiquid(shape, left, centre, wave.presence, gap = shape.stroke / 2f + LIQUID_GAP.toPx(),
                rest = shape.amplitude * 1.2f + shape.stroke / 2f + LIQUID_REST.toPx(), shoulder = LIQUID_SHOULDER.toPx())
        }
    }
}

/** Distance between the wave line and the pressed-in edge; where the edge rests beside the wave; the shoulder between. */
private val LIQUID_GAP = 4.dp
private val LIQUID_REST = 3.dp
private val LIQUID_SHOULDER = 22.dp

/**
 * The header's liquid at one moment (pure, root pixels): [shape] is the wave with x relative to [left], [centre] the
 * root y of its middle line, [presence] how present the wave is (0..1).
 */
internal class HeaderLiquid(val shape: WaveShape, val left: Float, val centre: Float, val presence: Float,
    val gap: Float, val rest: Float, val shoulder: Float) {
    /** Root y of the header's lower edge at root x [x]. */
    fun edge(x: Float): Float {
        val local = x - left
        val outside = maxOf(shape.left - local, local - (shape.left + shape.span), 0f)
        val pressed = presence * smoothstep(shoulder, 0f, outside)
        val resting = centre + rest
        val above = centre + shape.offset(local) - gap
        return resting + (above - resting) * pressed
    }

    /** How strongly the liquid shows below a header that ends at root y [headerBottom]: not once the wave has scrolled away. */
    fun weight(headerBottom: Float, density: Density, minimal: Boolean = false): Float = with(density) {
        presence * smoothstep(headerBottom - 6.dp.toPx(), headerBottom + (if (minimal) 5.dp else 10.dp).toPx(), centre)
    }
}

/** The one imprint of the connections page, shared by its header and its loading wave. */
val LocalWaveImprint = staticCompositionLocalOf<WaveImprint?> { null }

/** Colour of the header's liquid: a light tint of the accent over whatever the design draws there. */
@Composable internal fun headerLiquidColour(minimal: Boolean): Color =
    MaterialTheme.colorScheme.primary.copy(alpha = if (minimal) .16f else .09f)

/**
 * The part of the header's liquid within the page (search details down to the wave): drawn behind the page's content,
 * from its top to the imprinted edge, with a soft shadow under the edge.
 */
@Composable
fun Modifier.headerLiquid(imprint: WaveImprint?, minimal: Boolean = false): Modifier {
    if (imprint == null) return this
    val colour = headerLiquidColour(minimal)
    val scheme = MaterialTheme.colorScheme
    val material = if (minimal) dev.ambivalenton.openv.ui.theme.topBarWaveMaterial() else null
    val dark = scheme.background.luminance() < .4f
    var top by remember { mutableFloatStateOf(Float.NaN) }
    var left by remember { mutableFloatStateOf(0f) }
    val path = remember { Path() }
    val rim = remember { Path() }
    return onGloballyPositioned { val p = it.positionInRoot(); top = p.y; left = p.x }
        .drawBehind {
            if (top.isNaN()) return@drawBehind
            val liquid = imprint.liquid(this) ?: return@drawBehind
            val weight = liquid.weight(top, this, minimal)
            if (weight <= .01f) return@drawBehind
            val step = 2.dp.toPx()
            path.reset(); rim.reset()
            path.moveTo(0f, 0f)
            var x = 0f
            while (true) {
                val y = (liquid.edge(x + left) - top).coerceAtLeast(0f)
                path.lineTo(x, y)
                if (x == 0f) rim.moveTo(x, y) else rim.lineTo(x, y)
                if (x >= size.width) break
                x = (x + step).coerceAtMost(size.width)
            }
            path.lineTo(size.width, 0f)
            path.close()
            val thickness = liquid.centre + liquid.rest - top
            if (minimal) {
                // Continue the bar's material from its exact lower seam. Only the curved rim and
                // its contact shadow should read as an edge, even on a transparent header.
                for (i in 3 downTo 1) translate(top = (i * .7f).dp.toPx()) {
                    drawPath(rim, Color.Black.copy(alpha = (if (dark) .08f else .035f) * weight),
                        style = Stroke((i * 1.15f).dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
                clipPath(path) { material?.invoke(this, imprint.headerHeight, thickness, weight) }
                drawPath(path, Brush.verticalGradient(
                    listOf(colour.copy(alpha = colour.alpha * weight),
                        colour.copy(alpha = colour.alpha * .52f * weight)),
                    endY = thickness.coerceAtLeast(1f)))
                translate(top = (-.55).dp.toPx()) {
                    drawPath(rim, lerp(scheme.primary, Color.White, .46f).copy(alpha = (if (dark) .34f else .46f) * weight),
                        style = Stroke(.85.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            } else {
                drawPath(path, colour.copy(alpha = colour.alpha * weight))
                translate(top = 1.dp.toPx()) {
                    drawPath(rim, Color.Black.copy(alpha = .08f * weight),
                        style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            drawPath(rim, colour.copy(alpha = colour.alpha * 2.2f * weight),
                style = Stroke(1.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
}

/**
 * The top bar's part of the liquid: the bar's own [surface] (transparent where a design draws its header itself) and,
 * while a wave runs close below it, the same tint as [headerLiquid], so bar and search details form one header.
 */
@Composable
fun Modifier.headerLiquidBar(imprint: WaveImprint?, surface: Color, minimal: Boolean = false): Modifier {
    val colour = headerLiquidColour(minimal)
    return onGloballyPositioned { imprint?.placeHeader(it.positionInRoot().y + it.size.height, it.size.height.toFloat()) }
        .drawBehind {
            if (surface.alpha > 0f) drawRect(surface)
            val weight = imprint?.headerWeight(this, minimal) ?: 0f
            if (weight > .01f) drawRect(colour.copy(alpha = colour.alpha * weight))
        }
}

@Composable
internal fun Modifier.resultsTopBar(imprint: WaveImprint, minimal: Boolean): Modifier {
    val surface = appTopBarSurface()
    return if (minimal) {
        appSystemHeader { 1f - imprint.headerWeight(this, minimal = true) }
            .headerLiquidBar(imprint, surface, minimal = true)
    } else headerLiquidBar(imprint, surface).appSystemHeader()
}
