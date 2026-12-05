// SPDX-License-Identifier: GPL-3.0-or-later

package dev.ambivalenton.openv.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import dev.ambivalenton.openv.data.model.BoardDesign
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Build 161 · how a display moves a text that is longer than its field. */
enum class TickerMotion {
    /** Dot matrices: the text moves one dot column at a time. */
    COLUMN,
    /** Character displays (teletext, terminals, 16-segment modules): one whole character at a time. */
    CHARACTER,
    /** Pixel screens (TFT, LCD monitors): a smooth glide. */
    SMOOTH,
}

/**
 * Build 161 · a text field of a board picture that is too short for its text, as a running text (ticker).
 * All values in bitmap pixels of the board picture.
 */
class TickerField(
    val left: Int, val top: Int, val width: Int, val height: Int,
    /** The whole text and the gap before it comes round again, transparent, starting at the field's left edge. */
    val strip: Bitmap,
    /** Pixels the text moves before it stands at the start again (text and gap). */
    val travel: Float,
    val motion: TickerMotion,
    /** Pixels of one step (a dot column or a character); 0 for a glide. */
    val step: Float,
    /** Pixels per second. */
    val speed: Float,
) {
    /** The field of the board without its text, glass included. */
    var plate: Bitmap? = null
    /** The glass in front of the field (reflections, filters), drawn onto the moving text only. */
    var glass: Bitmap? = null
}

/** Build 161 · the pause before a text starts to run and after it is back at its start. */
const val TICKER_PAUSE_MS = 2_600L

/**
 * Where a ticker stands [elapsed] ms after the board started: 0 while it pauses at its start, else the pixels it has
 * moved, in whole steps for stepping displays (pure, unit-tested).
 */
fun tickerOffset(field: TickerField, elapsed: Long): Float = tickerOffset(field.travel, field.speed, field.step, elapsed)

internal fun tickerOffset(travel: Float, speed: Float, step: Float, elapsed: Long): Float {
    if (travel <= 0f || speed <= 0f || elapsed <= 0L) return 0f
    val run = (travel / speed * 1000f).toLong().coerceAtLeast(1L)
    val cycle = TICKER_PAUSE_MS + run
    val t = elapsed % cycle - TICKER_PAUSE_MS
    if (t <= 0L) return 0f
    val moved = (t * speed / 1000f).coerceAtMost(travel)
    val shown = if (step > 0f) floor(moved / step) * step else moved.roundToInt().toFloat()
    return if (shown >= travel - .5f) 0f else shown
}

/** ms until [tickerOffset] can next change after [elapsed] (pure, unit-tested); 0 means every frame. */
internal fun tickerNextChange(field: TickerField, elapsed: Long): Long = tickerNextChange(field.travel, field.speed, field.step, elapsed)

internal fun tickerNextChange(travel: Float, speed: Float, step: Float, elapsed: Long): Long {
    if (travel <= 0f || speed <= 0f) return Long.MAX_VALUE
    val run = (travel / speed * 1000f).toLong().coerceAtLeast(1L)
    val cycle = TICKER_PAUSE_MS + run
    val t = elapsed.coerceAtLeast(0L) % cycle
    if (t < TICKER_PAUSE_MS) return TICKER_PAUSE_MS - t
    if (step <= 0f) return 0L
    val stepMs = (step / speed * 1000f).coerceAtLeast(16f)
    val into = (t - TICKER_PAUSE_MS) % stepMs
    return (stepMs - into).toLong().coerceAtLeast(1L)
}

/**
 * Build 161 · how a display type runs its long texts, or null where the real thing cannot: split-flap, roller blinds,
 * paper and e-paper, nixie tubes and the app's own designs keep the shortened text.
 */
internal fun tickerMotion(design: BoardDesign): TickerMotion? = when (design) {
    BoardDesign.DOT_MATRIX, BoardDesign.MODERN_MATRIX, BoardDesign.SEVEN_SEGMENT, BoardDesign.RGB_LED, BoardDesign.FLIP_DOT,
    BoardDesign.PLASMA, BoardDesign.VFD, BoardDesign.LAMP_MATRIX, BoardDesign.RETRO_LCD -> TickerMotion.COLUMN
    BoardDesign.TELETEXT, BoardDesign.DOS, BoardDesign.RETRO_CRT, BoardDesign.SIXTEEN_SEGMENT -> TickerMotion.CHARACTER
    BoardDesign.MATERIAL, BoardDesign.DB, BoardDesign.PLAIN, BoardDesign.AIRPORT_GATE -> TickerMotion.SMOOTH
    else -> null
}

/** Dot columns per second of a dot display: mechanical discs and slow cells run slower than LEDs. */
internal fun tickerColumns(style: DotStyle): Float = when (style) {
    DotStyle.DISC -> 7f
    DotStyle.LCD -> 9f
    DotStyle.BULB -> 11f
    DotStyle.GAS -> 17f
    DotStyle.PHOSPHOR -> 19f
    DotStyle.LENS, DotStyle.SMD -> 22f
}

/**
 * Build 161 · collects the running texts of a board while it is drawn a second time without them (in the background).
 * Thread-confined like [BoardCellRecorder]: the main picture never records anything and is drawn exactly as before.
 */
object BoardTickerRecorder {
    private const val LIMIT = 16
    private const val MAX_STRIP = 4_096

    private class Session {
        val fields = ArrayList<TickerField>()
        var glass: Bitmap? = null
    }

    private val sessions = ThreadLocal<Session?>()

    /** Runs [block] (a board render) as the plate of its running texts and returns the fields found meanwhile. */
    fun <T> capture(block: () -> T): Triple<T, List<TickerField>, Bitmap?> {
        val session = Session()
        val previous = sessions.get()
        sessions.set(session)
        try { return Triple(block(), session.fields, session.glass) } finally { sessions.set(previous) }
    }

    /** True while a plate is drawn: a field that runs is then left empty. */
    internal val active: Boolean get() = sessions.get() != null

    /**
     * A text field from [left] to [right] that is too short. While a plate is drawn this records the field (with [draw]
     * painting the whole text, its left edge at the x it is given) and returns true: the caller leaves the field empty.
     * [content] and [gap] are the widths of the whole text and of the space before it comes round again.
     */
    internal fun field(canvas: Canvas, left: Float, top: Float, right: Float, bottom: Float, content: Float, gap: Float,
        motion: TickerMotion, step: Float, speed: Float, draw: (Canvas, Float) -> Unit): Boolean {
        val session = sessions.get() ?: return false
        if (session.fields.size >= LIMIT || right - left < 4f || bottom <= top) return false
        val matrix = Matrix().also { @Suppress("DEPRECATION") canvas.getMatrix(it) }
        val box = RectF(left, top, right, bottom).also { matrix.mapRect(it) }
        val scale = floatArrayOf(1f, 0f).also { matrix.mapVectors(it) }.let { hypot(it[0], it[1]) }.coerceAtLeast(.01f)
        val l = floor(box.left).toInt().coerceAtLeast(0); val t = floor(box.top).toInt().coerceAtLeast(0)
        val r = ceil(box.right).toInt().coerceAtMost(canvas.width); val b = ceil(box.bottom).toInt().coerceAtMost(canvas.height)
        if (r - l < 2 || b - t < 2) return false
        val travel = (content + gap) * scale
        val stripWidth = ceil(travel + (r - l)).toInt()
        if (stripWidth > MAX_STRIP) return false
        val strip = createBitmap(stripWidth, b - t)
        Canvas(strip).apply { translate(-l.toFloat(), -t.toFloat()); concat(matrix) }.also { draw(it, left) }
        session.fields += TickerField(l, t, r - l, b - t, strip, travel, motion, step * scale, speed * scale)
        return true
    }

    /** Paints the board's glass [draw] once more onto a clear layer of the canvas' size while a plate is drawn. */
    internal fun glass(canvas: Canvas, draw: (Canvas) -> Unit) {
        val session = sessions.get() ?: return
        val layer = session.glass ?: createBitmap(canvas.width, canvas.height).also { session.glass = it }
        val matrix = Matrix().also { @Suppress("DEPRECATION") canvas.getMatrix(it) }
        draw(Canvas(layer).apply { setMatrix(matrix) })
    }

    /** The glass layer of a finished board picture: [finish] paints the screen's finish onto a clear picture. */
    internal fun finish(image: Bitmap, finish: (Bitmap) -> Unit) {
        val session = sessions.get() ?: return
        if (session.fields.isEmpty()) return
        val layer = session.glass ?: createBitmap(image.width, image.height).also { session.glass = it }
        finish(layer)
    }
}

/**
 * Build 161 · cuts the plate and glass of each running text out of the full pictures (which are then let go), so the
 * board keeps only small pieces while it runs its texts.
 */
fun prepareTickerFields(fields: List<TickerField>, plate: Bitmap, glass: Bitmap?): List<TickerField> {
    val kept = fields.filter { it.left + it.width <= plate.width && it.top + it.height <= plate.height }
    kept.forEach { f ->
        f.plate = Bitmap.createBitmap(plate, f.left, f.top, f.width, f.height)
        if (glass != null && f.left + f.width <= glass.width && f.top + f.height <= glass.height)
            f.glass = Bitmap.createBitmap(glass, f.left, f.top, f.width, f.height)
    }
    return kept
}
