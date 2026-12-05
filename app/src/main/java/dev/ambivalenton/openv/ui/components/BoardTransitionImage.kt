// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.components

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import androidx.compose.ui.unit.IntSize
import dev.ambivalenton.openv.data.model.reduceMotion
import dev.ambivalenton.openv.rendering.*
import dev.ambivalenton.openv.ui.theme.LocalAppSettings
import kotlin.math.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Build 159 · the board picture with transitions true to its display: when the rows change (a new
 * stop, "In der Nähe", a delay), only the cells that changed move – flaps fall, segments go out and
 * light up, LED rows step, discs turn, e-paper flashes. Planned off the main thread, drawn in the draw
 * phase only (no recomposition per frame). Without motion the new picture simply replaces the old.
 */
@Composable
fun TransitioningBoardImage(frame: BoardFrame, modifier: Modifier = Modifier, tickers: BoardTickers? = null) {
    val quiet = LocalAppSettings.current.reduceMotion
    var target by remember { mutableStateOf(frame) }
    var source by remember { mutableStateOf<BoardFrame?>(null) }
    var plan by remember { mutableStateOf<TransitionPlan?>(null) }
    val clock = remember { Animatable(0f) }
    val latest by rememberUpdatedState(frame)
    val still by rememberUpdatedState(quiet)
    // Build 160: one change after the other. A picture that arrives while the board is still changing waits for the
    // end of that change and then moves on from there – before, the running change was cut off and the board jumped
    // to its end in one frame. Pictures in between are skipped: the board always heads for the newest.
    LaunchedEffect(Unit) {
        snapshotFlow { latest }.collect { next ->
            val previous = target
            if (previous === next) return@collect
            val reduced = still || !ValueAnimator.areAnimatorsEnabled()
            val planned = if (reduced) null else try {
                withContext(Dispatchers.Default) { planBoardTransition(previous, next) }
            } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
            if (planned == null) { plan = null; source = null; target = next; return@collect }
            clock.snapTo(0f)
            source = previous; plan = planned; target = next
            try { clock.animateTo(planned.total, tween(planned.total.roundToInt().coerceAtLeast(1), easing = LinearEasing)) }
            finally { plan = null; source = null }
        }
    }
    // Build 161: the running texts of the picture on screen – only while no change runs, the board is on screen and the
    // app in front; a new picture starts them again from their beginning.
    val texts = tickers?.takeIf { it.frame === target && plan == null && !quiet && it.fields.isNotEmpty() }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    var onScreen by remember { mutableStateOf(false) }
    val ticking = texts != null && onScreen && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedEffect(texts, ticking) {
        elapsed = 0L
        val set = texts ?: return@LaunchedEffect
        if (!ticking) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            val wait = set.fields.minOf { tickerNextChange(it, elapsed) }
            if (wait > 0L) delay(wait)
            elapsed = withFrameMillis { it } - start
        }
    }
    val pieces = remember(texts) {
        texts?.fields?.map { TickerImages(it, it.strip.asImageBitmap(), it.plate?.asImageBitmap(), it.glass?.asImageBitmap()) }.orEmpty()
    }
    val shown = remember(target) { target.bitmap.asImageBitmap() }
    val before = remember(source) { source?.bitmap?.asImageBitmap() }
    val common = remember(plan) { plan?.common?.asImageBitmap() }
    val plate = remember(plan) { plan?.plate?.asImageBitmap() }
    // While cells move the board draws into its own layer: a cell can then be cleared before its frame
    // is drawn, so on boards with a see-through page nothing of the other picture shows through.
    Canvas(modifier.graphicsLayer { compositingStrategy = if (plan != null) CompositingStrategy.Offscreen else CompositingStrategy.Auto }
        .onGloballyPositioned { val b = it.boundsInWindow(); onScreen = b.width > 1f && b.height > 1f }) {
        // Build 160: a picture made for these very pixels is drawn 1:1. A scale a hair off 1 let the edges of the
        // moving cells blend with their surroundings (thin seams during a change).
        val kx = boardScale(size.width, shown.width); val ky = boardScale(size.height, shown.height)
        withTransform({ scale(kx, ky, Offset.Zero) }) {
            drawImage(shown)
            val running = plan; val old = before
            if (running != null && old != null) drawBoardTransition(running, old, shown, common, clock.value, plate)
            else if (ticking) drawTickers(pieces, elapsed)
        }
    }
}

/** Build 161 · the running texts found for one board picture (see [rememberBoardTickers]). */
class BoardTickers(val frame: BoardFrame, val fields: List<TickerField>)

internal class TickerImages(val field: TickerField, val strip: ImageBitmap, val plate: ImageBitmap?, val glass: ImageBitmap?)

private val glassOnText by lazy { Paint().apply { blendMode = BlendMode.SrcAtop } }

/**
 * Build 161 · each running text over the picture (bitmap pixels): its field without text, then the text moved on by
 * [elapsed], twice so it comes round again, and the display's glass on top of the moving text only.
 */
internal fun DrawScope.drawTickers(pieces: List<TickerImages>, elapsed: Long) {
    for (piece in pieces) {
        val f = piece.field
        val moved = tickerOffset(f, elapsed)
        if (moved <= 0f) continue
        val plate = piece.plate ?: continue
        drawImage(plate, topLeft = Offset(f.left.toFloat(), f.top.toFloat()))
        val box = Rect(f.left.toFloat(), f.top.toFloat(), (f.left + f.width).toFloat(), (f.top + f.height).toFloat())
        clipRect(box.left, box.top, box.right, box.bottom) {
            drawIntoCanvas { c ->
                c.saveLayer(box, Paint())
                c.drawImage(piece.strip, Offset(box.left - moved, box.top), Paint())
                c.drawImage(piece.strip, Offset(box.left - moved + f.travel, box.top), Paint())
                piece.glass?.let { c.drawImage(it, Offset(box.left, box.top), glassOnText) }
                c.restore()
            }
        }
    }
}

/**
 * Build 161 · finds the running texts of [frame] in the background: [render] draws the same board once more, its long
 * texts left out, and the fields are cut from it. Nothing is drawn twice on the main thread; designs whose display
 * cannot run a text ([ticker] false) and calm motion skip it.
 */
@Composable
internal fun rememberBoardTickers(frame: BoardFrame, ticker: Boolean, render: () -> android.graphics.Bitmap): BoardTickers? {
    val quiet = LocalAppSettings.current.reduceMotion
    var found by remember { mutableStateOf<BoardTickers?>(null) }
    val draw by rememberUpdatedState(render)
    LaunchedEffect(frame, ticker, quiet) {
        if (!ticker || quiet) { found = null; return@LaunchedEffect }
        // The picture settles first (its change, the first look at it), then the plate is drawn.
        delay(TICKER_PAUSE_MS / 2)
        found = withContext(Dispatchers.Default) {
            try {
                val (plate, fields, glass) = BoardTickerRecorder.capture { draw() }
                val kept = if (fields.isEmpty()) emptyList() else prepareTickerFields(fields, plate, glass)
                if (kept.none { it.plate === plate }) plate.recycle()
                if (glass != null && kept.none { it.glass === glass }) glass.recycle()
                BoardTickers(frame, kept)
            } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
        }
    }
    return found?.takeIf { it.frame === frame }
}

/** Scale of the board picture on its canvas: exactly 1 when they differ by less than two pixels (pure, unit-tested). */
internal fun boardScale(canvas: Float, picture: Int): Float =
    if (picture <= 0) 1f else if (abs(canvas - picture) < 2f) 1f else canvas / picture

/** Draws the moving cells of [plan] at [time] ms over the new picture (coordinates: bitmap pixels). */
internal fun DrawScope.drawBoardTransition(plan: TransitionPlan, old: ImageBitmap, new: ImageBitmap, common: ImageBitmap?, time: Float,
    plate: ImageBitmap? = null) {
    val images = arrayOf(old, new)
    val lit = if (plan.darkScreen && plan.units.any { it.motion in GLOWING }) litOnly(plan.background) else null
    for (unit in plan.units) {
        val local = time - unit.start
        if (local >= unit.duration) continue
        // The cell shows only its own frame: nothing of the picture underneath (the new one) shines through.
        drawRect(Color.Black, Offset(unit.left.toFloat(), unit.top.toFloat()), Size(unit.width.toFloat(), unit.height.toFloat()), blendMode = BlendMode.Clear)
        if (local < 0f) { region(old, unit); continue }
        // Motions that draw only what moves stand on the new picture.
        if (unit.motion in OVER_NEW) region(new, unit)
        val p = (local / unit.duration).coerceIn(0f, 1f)
        when (unit.motion) {
            BoardMotion.FLAP -> drawFlap(unit, images, local)
            BoardMotion.SEGMENT, BoardMotion.VFD, BoardMotion.LCD, BoardMotion.NIXIE -> {
                val (fade, light, glow) = segmentLevels(unit.motion, p)
                if (common != null) region(common, unit) else region(new, unit, 1f - fade)
                region(old, unit, fade)
                region(new, unit, light)
                // The flare brightens lit segments only, never the dark glass around them.
                if (glow > 0f && lit != null) region(new, unit, glow, filter = lit, blend = BlendMode.Plus)
            }
            BoardMotion.LED_ROLL -> drawLedRoll(unit, old, new, local)
            BoardMotion.FLIP_DOT -> drawFlipDots(unit, old, new, local)
            BoardMotion.E_INK -> drawPaperRefresh(unit, old, new, p, plan)
            BoardMotion.CRT -> drawBeam(unit, old, new, p, plan)
            BoardMotion.TELETEXT -> Unit
            BoardMotion.TERMINAL -> drawTyping(unit, local, plan, plate)
            BoardMotion.SLIDE -> drawGlide(unit, old, new, local, plate)
            BoardMotion.ROLL -> drawRoll(unit, old, new, local, plate)
        }
    }
}

/** Old picture, new picture and an added glow (light-on-dark only) of a lit display at progress [p] (pure, unit-tested). */
internal fun segmentLevels(motion: BoardMotion, p: Float): Triple<Float, Float, Float> = when (motion) {
    // LED segments go out almost at once, the new ones light up with a short flare.
    BoardMotion.SEGMENT -> Triple(1f - easeStep(0f, .3f, p), easeStep(.28f, .5f, p), bump(.28f, .66f, p) * .45f)
    // Vacuum fluorescent phosphor glows on a little.
    BoardMotion.VFD -> Triple(exp(-p * 5f) * (1f - easeStep(.7f, 1f, p)), easeStep(.2f, .46f, p), bump(.2f, .62f, p) * .3f)
    // Liquid crystal is slow: the old digit fades while the new one darkens in (ghosting), no glow.
    BoardMotion.LCD -> Triple(1f - easeStep(0f, .92f, p), easeStep(.12f, .82f, p), 0f)
    // A nixie cathode goes dark, the next one strikes with a flicker of gas before it glows steadily.
    BoardMotion.NIXIE -> Triple(exp(-p * 7f) * (1f - easeStep(.8f, 1f, p)), nixieStrike(p), bump(.42f, .85f, p) * .5f)
    else -> Triple(1f - p, p, 0f)
}

private fun nixieStrike(p: Float): Float = when {
    p < .18f -> 0f
    p < .23f -> .7f
    p < .27f -> .15f
    p < .32f -> .9f
    p < .36f -> .45f
    else -> easeStep(.36f, .55f, p).coerceAtLeast(.45f)
}

private fun easeStep(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
private fun bump(a: Float, b: Float, x: Float): Float = if (x <= a || x >= b) 0f else sin(PI.toFloat() * (x - a) / (b - a))

private fun DrawScope.part(image: ImageBitmap, sx: Int, sy: Int, sw: Int, sh: Int, dl: Float, dt: Float, dw: Float, dh: Float,
    alpha: Float = 1f, filter: ColorFilter? = null, blend: BlendMode = BlendMode.SrcOver) {
    val x = sx.coerceIn(0, image.width); val y = sy.coerceIn(0, image.height)
    val w = min(sw, image.width - x); val h = min(sh, image.height - y)
    if (w <= 0 || h <= 0 || dw <= .05f || dh <= .05f || alpha <= .002f) return
    withTransform({ translate(dl, dt); scale(dw / w, dh / h, Offset.Zero) }) {
        drawImage(image, IntOffset(x, y), IntSize(w, h), IntOffset.Zero, IntSize(w, h), alpha.coerceIn(0f, 1f), colorFilter = filter, blendMode = blend)
    }
}

private fun DrawScope.region(image: ImageBitmap, u: TransitionUnit, alpha: Float = 1f, filter: ColorFilter? = null, blend: BlendMode = BlendMode.SrcOver) =
    part(image, u.left, u.top, u.width, u.height, u.left.toFloat(), u.top.toFloat(), u.width.toFloat(), u.height.toFloat(), alpha, filter, blend)

private fun DrawScope.shade(l: Float, t: Float, w: Float, h: Float, alpha: Float) {
    if (alpha > .003f && w > 0f && h > 0f) drawRect(Color.Black.copy(alpha = alpha.coerceIn(0f, 1f)), Offset(l, t), Size(w, h))
}

/**
 * A split-flap module turning through its faces: the upper flap of the old face falls over the hinge
 * (foreshortened, darkening as it turns away from the light, a little wider as it swings towards the
 * viewer) and uncovers the upper half of the next face; then the lower half of that face falls into
 * place and bounces once against its stop.
 */
private fun DrawScope.drawFlap(u: TransitionUnit, images: Array<ImageBitmap>, local: Float) {
    val faces = u.faces
    val w = u.width; val l = u.left.toFloat()
    val fold = (u.hinge - u.top).roundToInt().coerceIn(1, u.height - 1)
    val upper = fold.toFloat(); val lower = (u.height - fold).toFloat(); val hinge = u.top + upper
    var time = local
    for (i in 0 until faces.size - 1) {
        val d = if (i == 0) FLAP_FIRST_MILLIS else FLAP_FLUTTER_MILLIS
        if (time < d) {
            val p = time / d
            val a = faces[i]; val b = faces[i + 1]
            val ia = images[a.image]; val ib = images[b.image]
            // Behind: the next face's upper half (in the falling flap's shadow) and the old lower half.
            part(ib, b.left, b.top, w, fold, l, u.top.toFloat(), w.toFloat(), upper)
            shade(l, u.top.toFloat(), w.toFloat(), upper, .34f * (1f - p))
            part(ia, a.left, a.top + fold, w, u.height - fold, l, hinge, w.toFloat(), lower)
            val swing = sin(PI.toFloat() * p)
            val dw = w * (1f + .07f * swing); val dl = l - (dw - w) / 2f
            if (p < .5f) {
                val c = cos(PI.toFloat() * p)
                part(ia, a.left, a.top, w, fold, dl, hinge - upper * c, dw, upper * c)
                shade(dl, hinge - upper * c, dw, upper * c, .55f * (1f - c))
            } else {
                val c = -cos(PI.toFloat() * p)
                shade(l, hinge, w.toFloat(), lower, .32f * (1f - c))
                part(ib, b.left, b.top + fold, w, u.height - fold, dl, hinge, dw, lower * c)
                shade(dl, hinge, dw, lower * c, .45f * (1f - c))
            }
            shade(l, hinge - .6f, w.toFloat(), 1.2f, .5f)
            return
        }
        time -= d
    }
    // The last face has landed: its lower flap rebounds once from the stop.
    val q = (time / FLAP_BOUNCE_MILLIS).coerceIn(0f, 1f)
    val lift = .11f * exp(-3.2f * q) * abs(sin(PI.toFloat() * 2.1f * q))
    if (lift < .004f) return
    val end = faces.last(); val image = images[end.image]
    shade(l, hinge, w.toFloat(), lower, .55f)
    part(image, end.left, end.top + fold, w, u.height - fold, l, hinge, w.toFloat(), lower * (1f - lift))
    shade(l, hinge, w.toFloat(), lower * (1f - lift), lift * 2.4f)
}

/** LED rows step upwards dot by dot, the way a matrix controller scrolls: the lens grid stays in place. */
private fun DrawScope.drawLedRoll(u: TransitionUnit, old: ImageBitmap, new: ImageBitmap, local: Float) {
    val lines = if (u.pitch > 0f) (u.height / u.pitch).roundToInt().coerceIn(1, 16) else 7
    val pitch = u.height.toFloat() / lines
    val step = (floor(local / LED_STEP_MILLIS).toInt() + 1).coerceIn(0, lines)
    val shift = (step * pitch).roundToInt().coerceIn(0, u.height)
    part(old, u.left, u.top + shift, u.width, u.height - shift, u.left.toFloat(), u.top.toFloat(), u.width.toFloat(), (u.height - shift).toFloat())
    part(new, u.left, u.top, u.width, shift, u.left.toFloat(), (u.bottom - shift).toFloat(), u.width.toFloat(), shift.toFloat())
}

/** Flip-dot discs turn column by column (only those that change), each showing its edge midway. */
private fun DrawScope.drawFlipDots(u: TransitionUnit, old: ImageBitmap, new: ImageBitmap, local: Float) {
    val pitch = u.pitch.coerceAtLeast(1f)
    val columns = (u.width / pitch).roundToInt().coerceAtLeast(1)
    // A wide field sends its wave faster (the plan keeps every transition within its limit).
    val step = ((u.duration - FLIP_DISC_MILLIS) / columns).coerceAtLeast(1f)
    val done = (floor((local - FLIP_DISC_MILLIS) / step).toInt() + 1).coerceIn(0, columns)
    val started = (floor(local / step).toInt() + 1).coerceIn(0, columns)
    val doneWidth = (done * pitch).roundToInt().coerceAtMost(u.width)
    val startedWidth = (started * pitch).roundToInt().coerceAtMost(u.width)
    if (doneWidth > 0) part(new, u.left, u.top, doneWidth, u.height, u.left.toFloat(), u.top.toFloat(), doneWidth.toFloat(), u.height.toFloat())
    if (startedWidth < u.width) part(old, u.left + startedWidth, u.top, u.width - startedWidth, u.height,
        (u.left + startedWidth).toFloat(), u.top.toFloat(), (u.width - startedWidth).toFloat(), u.height.toFloat())
    val socket = Color(0xff0c0d0b)
    for (c in done until started) {
        val x = u.left + c * pitch
        val strip = pitch.roundToInt().coerceAtLeast(1)
        part(old, x.roundToInt(), u.top, strip, u.height, x, u.top.toFloat(), strip.toFloat(), u.height.toFloat())
        val p = ((local - c * step) / FLIP_DISC_MILLIS).coerceIn(0f, 1f)
        val face = if (p < .5f) old else new
        val visible = abs(cos(PI.toFloat() * p))
        for (row in u.dots[c] ?: continue) {
            val y = u.top + row * pitch
            val r = pitch * .46f
            drawCircle(socket, r, Offset(x + pitch / 2f, y + pitch / 2f))
            val dh = pitch * visible
            part(face, x.roundToInt(), y.roundToInt(), strip, strip, x, y + (pitch - dh) / 2f, pitch, dh)
            if (p in .08f..0.92f) drawCircle(Color.White.copy(alpha = .20f * sin(PI.toFloat() * p)), r * .5f, Offset(x + pitch * .38f, y + pitch / 2f))
        }
    }
}

/** Electronic paper refreshes: the old text inverts, the area goes black, then white, the new text appears inverted and settles with a faint ghost. */
private fun DrawScope.drawPaperRefresh(u: TransitionUnit, old: ImageBitmap, new: ImageBitmap, p: Float, plan: TransitionPlan) {
    val box = Offset(u.left.toFloat(), u.top.toFloat()) to Size(u.width.toFloat(), u.height.toFloat())
    when {
        p < .16f -> region(old, u, filter = INVERT)
        p < .32f -> drawRect(Color(plan.ink), box.first, box.second)
        p < .46f -> drawRect(Color(plan.background), box.first, box.second)
        p < .58f -> region(new, u, filter = INVERT)
        else -> region(old, u, .16f * (1f - (p - .58f) / .42f))
    }
}

/** A CRT writes the new text with its beam from top to bottom; below it the old picture's phosphor fades. */
private fun DrawScope.drawBeam(u: TransitionUnit, old: ImageBitmap, new: ImageBitmap, p: Float, plan: TransitionPlan) {
    val y = (u.height * easeStep(0f, 1f, p)).roundToInt().coerceIn(0, u.height)
    part(old, u.left, u.top + y, u.width, u.height - y, u.left.toFloat(), (u.top + y).toFloat(), u.width.toFloat(), (u.height - y).toFloat())
    shade(u.left.toFloat(), (u.top + y).toFloat(), u.width.toFloat(), (u.height - y).toFloat(), .45f * p)
    val beam = Color(plan.ink)
    val glow = min(8f, y.toFloat())
    if (glow > 0f) drawRect(Brush.verticalGradient(listOf(Color.Transparent, beam.copy(alpha = .28f)), u.top + y - glow, (u.top + y).toFloat()),
        Offset(u.left.toFloat(), u.top + y - glow), Size(u.width.toFloat(), glow))
    drawRect(beam.copy(alpha = .75f), Offset(u.left.toFloat(), u.top + y - 1f), Size(u.width.toFloat(), 1.6f))
}

/** A terminal clears the line and types the new text, a block cursor running ahead. */
private fun DrawScope.drawTyping(u: TransitionUnit, local: Float, plan: TransitionPlan, plate: ImageBitmap?) {
    val characters = (u.duration / 13f).coerceAtLeast(1f)
    val cell = u.width / characters
    val typed = (floor(local / 13f) + 1f).coerceAtMost(characters)
    val x = u.left + typed * cell
    val from = x.roundToInt().coerceIn(u.left, u.right)
    if (plate != null) part(plate, from, u.top, u.right - from, u.height, from.toFloat(), u.top.toFloat(), (u.right - from).toFloat(), u.height.toFloat())
    else drawRect(Color(u.fill), Offset(x, u.top.toFloat()), Size(u.right - x, u.height.toFloat()))
    drawRect(Color(plan.ink).copy(alpha = .85f), Offset(x, u.top + u.height * .14f), Size(cell * .8f, u.height * .72f))
}

/** Modern screens: the old row glides up and fades, the new one rises from below on a spring and settles. */
private fun DrawScope.drawGlide(u: TransitionUnit, old: ImageBitmap, new: ImageBitmap, local: Float, plate: ImageBitmap?) {
    val p = glidePose(local, u.height.toFloat())
    clipRect(u.left.toFloat(), u.top.toFloat(), u.right.toFloat(), u.bottom.toFloat()) {
        // Build 160: the screen itself stays still under the text (its own gradient and texture, no patch of one colour).
        if (plate != null) region(plate, u) else drawRect(Color(u.fill), Offset(u.left.toFloat(), u.top.toFloat()), Size(u.width.toFloat(), u.height.toFloat()))
        part(old, u.left, u.top, u.width, u.height, u.left.toFloat(), u.top + p.oldShift, u.width.toFloat(), u.height.toFloat(), p.oldAlpha)
        part(new, u.left, u.top, u.width, u.height, u.left.toFloat(), u.top + p.newShift, u.width.toFloat(), u.height.toFloat(), p.newAlpha)
    }
}

/**
 * Build 160 · a rollsign winds its film: the old text runs up out of the window, blank film and the new text follow,
 * the motor slows down and stops on the mark. While the film runs fast its print blurs along the motion.
 */
private fun DrawScope.drawRoll(u: TransitionUnit, old: ImageBitmap, new: ImageBitmap, local: Float, plate: ImageBitmap?) {
    val height = u.height.toFloat()
    val travel = height * (1f + ROLL_GAP)
    val p = local / u.duration
    val at = rollPosition(p, travel, height)
    val speed = abs(rollPosition(p + .012f, travel, height) - at)
    clipRect(u.left.toFloat(), u.top.toFloat(), u.right.toFloat(), u.bottom.toFloat()) {
        if (plate != null) region(plate, u) else drawRect(Color(u.fill), Offset(u.left.toFloat(), u.top.toFloat()), Size(u.width.toFloat(), height))
        val copies = if (speed > 2f) 3 else 1
        for (k in 0 until copies) {
            val d = at + (k - (copies - 1) / 2f) * speed * .5f
            val alpha = 1f / copies + if (k == copies / 2) .12f else 0f
            part(old, u.left, u.top, u.width, u.height, u.left.toFloat(), u.top - d, u.width.toFloat(), height, alpha.coerceAtMost(1f))
            part(new, u.left, u.top, u.width, u.height, u.left.toFloat(), u.top + travel - d, u.width.toFloat(), height, alpha.coerceAtMost(1f))
        }
    }
}

/** Build 160 · pose of a gliding row (pure, unit-tested): the old text rises a little and fades, the new one rises on a spring. */
internal data class GlidePose(val oldShift: Float, val oldAlpha: Float, val newShift: Float, val newAlpha: Float)
internal fun glidePose(local: Float, height: Float): GlidePose {
    val t = (local / 1000f).coerceAtLeast(0f)
    val zeta = .72f; val omega = 2f * PI.toFloat() / .46f
    val damped = omega * sqrt(1f - zeta * zeta)
    val spring = 1f - exp(-zeta * omega * t) * (cos(damped * t) + zeta * omega / damped * sin(damped * t))
    // A third of the row, not more: the text moves, the row itself stays a calm frame.
    val distance = height * .34f
    val out = (local / 180f).coerceIn(0f, 1f)
    return GlidePose(-distance * .6f * easeStep(0f, 1f, out), 1f - easeStep(0f, 1f, out),
        distance * (1f - spring), easeStep(0f, 1f, (local - 40f) / 200f))
}

private val GLOWING = setOf(BoardMotion.SEGMENT, BoardMotion.VFD, BoardMotion.NIXIE)

/** Keeps only what is brighter than the display's [background] (the lit segments), a little amplified. */
private fun litOnly(background: Int): ColorFilter {
    val k = 1.4f
    val r = android.graphics.Color.red(background) * k
    val g = android.graphics.Color.green(background) * k
    val b = android.graphics.Color.blue(background) * k
    return ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
        k, 0f, 0f, 0f, -r,
        0f, k, 0f, 0f, -g,
        0f, 0f, k, 0f, -b,
        0f, 0f, 0f, 1f, 0f,
    )))
}

private val OVER_NEW = setOf(BoardMotion.FLAP, BoardMotion.E_INK, BoardMotion.CRT, BoardMotion.TELETEXT, BoardMotion.TERMINAL)

private val INVERT = ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    -1f, 0f, 0f, 0f, 255f,
    0f, -1f, 0f, 0f, 255f,
    0f, 0f, -1f, 0f, 255f,
    0f, 0f, 0f, 1f, 0f,
)))
