// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.*
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.readableForeground
import kotlin.math.*

/*
 * Build 160 · six display types modelled on real hardware: vacuum fluorescent modules (ticket machines, tills), the
 * alphanumeric 16-segment display, the orange gas-plasma panel, today's full-colour LED passenger information, colour
 * e-paper at bus stops and the incandescent lamp matrix of old station and stadium boards. The dot displays among them
 * (and the older LED, flip-dot, 7-segment and LCD boards) are drawn by [drawDotPanelBoard]; this file draws the
 * 16-segment and colour e-paper boards and holds the shared helpers.
 */

/** The display types drawn by [drawHardwareBoard]. */
internal val hardwareBoardDesigns = setOf(BoardDesign.VFD, BoardDesign.SIXTEEN_SEGMENT, BoardDesign.PLASMA, BoardDesign.RGB_LED,
    BoardDesign.COLOR_E_PAPER, BoardDesign.LAMP_MATRIX)

/** The cells a hardware design builds its characters from. */
internal fun hardwareTechnology(design: BoardDesign): BoardDisplayTechnology? = when (design) {
    BoardDesign.VFD -> BoardDisplayTechnology.VFD
    BoardDesign.SIXTEEN_SEGMENT -> BoardDisplayTechnology.SEGMENT_LED
    BoardDesign.PLASMA -> BoardDisplayTechnology.PLASMA
    BoardDesign.RGB_LED -> BoardDisplayTechnology.LED_MATRIX
    BoardDesign.COLOR_E_PAPER -> BoardDisplayTechnology.E_INK
    BoardDesign.LAMP_MATRIX -> BoardDisplayTechnology.LAMP
    else -> null
}

/** The inks a colour e-paper panel can print: black, red, yellow, blue, green and orange. */
internal val ePaperInks = longArrayOf(0xff1b1b1b, 0xffc4241c, 0xffe8b511, 0xff1f4fa3, 0xff2f7d34, 0xffdc6a1c)

/** The e-paper ink nearest to [color]: greys and very dark colours print black, everything else by hue. */
internal fun ePaperInk(color: Long): Long {
    val hct = Hct.fromInt(color.toInt())
    if (hct.chroma < 14 || hct.tone < 12) return ePaperInks[0]
    fun distance(a: Double, b: Double) = abs(a - b).let { min(it, 360 - it) }
    return ePaperInks.drop(1).minBy { distance(Hct.fromInt(it.toInt()).hue, hct.hue) }
}

/** A line colour as a full-colour LED shows it: the same hue, bright and saturated. */
internal fun ledColor(color: Long): Int {
    val hct = Hct.fromInt(color.toInt())
    val chroma = if (hct.chroma < 12) hct.chroma else max(hct.chroma, 52.0)
    return Hct.from(hct.hue, chroma, max(hct.tone, 62.0)).toInt()
}

/** Text in the cells of a hardware display, aligned at the start, centred or at the end of its field. */
internal class HardwareText(private val canvas: Canvas, val technology: BoardDisplayTechnology, private val background: Int,
    private val face: Typeface) {
    private val paint = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)
    private val segments get() = technology == BoardDisplayTechnology.SEGMENT_LED
    private val printed get() = technology == BoardDisplayTechnology.E_INK

    private fun segmentHeight(size: Float, height: Float) = min(size * 1.12f, height * .9f)
    private fun print(size: Float, height: Float, bold: Boolean) {
        paint.reset(); paint.isAntiAlias = true; paint.isSubpixelText = true
        paint.typeface = Typeface.create(face, if (bold) Typeface.BOLD else Typeface.NORMAL); paint.textSize = size
        val fh = paint.fontMetrics.descent - paint.fontMetrics.ascent
        if (fh > height) paint.textSize *= height / fh
    }

    /** Width [value] needs at [size] in a field [height] tall. */
    fun width(value: String, size: Float, height: Float, bold: Boolean = false): Float = when {
        value.isEmpty() -> 0f
        segments -> SixteenSegment.width(value, segmentHeight(size, height))
        printed -> { print(size, height, bold); paint.measureText(value) }
        else -> dotTextWidth(technology, value, size, height)
    }

    /** Draws [value] into the field from [x] to [x]+[width]; [align] is [START], [CENTER] or [END]. Returns the width used. */
    fun draw(value: String, x: Float, cy: Float, width: Float, size: Float, height: Float, color: Int, bold: Boolean = false,
        align: Int = START): Float {
        if (width <= 0f || height <= 0f || value.isBlank()) return 0f
        val needed = width(value, size, height, bold)
        val used = min(needed, width)
        val left = when (align) { CENTER -> x + (width - used) / 2f; END -> x + width - used; else -> x }
        when {
            segments -> {
                val ch = segmentHeight(size, height)
                // Build 161: a 16-segment module shows a long text by moving it on one character at a time; the gap
                // before it comes round again is made of dark modules like the rest of the display.
                if (needed > width + ch * .05f && BoardTickerRecorder.active) {
                    val looped = value.trim() + "   "
                    val run = SixteenSegment.width(looped, ch)
                    if (BoardTickerRecorder.field(canvas, x, cy - ch * .62f, x + width, cy + ch * .62f, run, 0f, TickerMotion.CHARACTER,
                            SixteenSegment.advance('M', ch), SixteenSegment.advance('M', ch) * 2.6f) { sc, sx ->
                            SixteenSegment.draw(sc, looped, sx, cy - ch / 2f, ch, run + ch, color, background)
                        }) return width
                }
                return SixteenSegment.draw(canvas, value, left, cy - ch / 2f, ch, width - (left - x), color, background)
            }
            printed -> {
                print(size, height, bold); paint.color = color
                val shown = TextUtils.ellipsize(value, paint, width, TextUtils.TruncateAt.END).toString()
                val baseline = cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f
                canvas.drawText(shown, left, baseline, paint)
                return min(paint.measureText(shown), width)
            }
            else -> {
                // A dot field ends where its text ends, so an end-aligned time sits flush right.
                if (align == START || needed > width) drawDotText(canvas, technology, value, x, cy, width, size, height, color, face, false)
                else {
                    val pitch = dotPitch(size, height, dotRows(technology))
                    drawDotText(canvas, technology, value, left, cy, used + pitch * .5f, size, height, color, face, false)
                }
                return used
            }
        }
    }

    /** A line number as a block: lit cells with dark text on dot displays, a printed colour label on e-paper. */
    fun badge(value: String, left: Float, top: Float, right: Float, bottom: Float, size: Float, color: Int) {
        if (right - left < 4f || bottom - top < 4f) return
        if (printed) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
            val r = min(4f, (bottom - top) * .22f)
            canvas.drawRoundRect(left, top, right, bottom, r, r, p)
            val text = if (ColorUtils.calculateLuminance(color) > .42) 0xff1b1b1b.toInt() else 0xfffbf9f2.toInt()
            draw(value, left + 2f, (top + bottom) / 2f, right - left - 4f, size, (bottom - top) * .8f, text, true, CENTER)
            return
        }
        val rows = dotRows(technology)
        val pitch = minOf((bottom - top) / (rows + 1.5f), (right - left) / (MatrixFont.width(value) + 2.5f), size * 1.18f / MatrixFont.CAP)
            .coerceAtLeast(.8f)
        drawDotBadge(canvas, technology, value, left, top, right, bottom, pitch, color)
    }

    companion object { const val START = 0; const val CENTER = 1; const val END = 2 }
}

/** The material behind the cells (segment filter or e-paper). */
private fun drawHardwarePanel(c: Canvas, design: BoardDesign, w: Float, h: Float, bg: Int, signal: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    when (design) {
        BoardDesign.SIXTEEN_SEGMENT -> {
            // Smoked filter in the segments' colour.
            p.shader = LinearGradient(0f, 0f, 0f, h, ColorUtils.blendARGB(bg, signal, .06f), ColorUtils.blendARGB(bg, Color.BLACK, .35f),
                Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
        }
        BoardDesign.COLOR_E_PAPER -> drawTechnologyGlass(c, BoardDisplayTechnology.E_INK, w, h, bg, signal)
        else -> Unit
    }
}

/** The filter glass in front of the segments: one broad reflection. */
private fun drawHardwareGlass(c: Canvas, design: BoardDesign, w: Float, h: Float) {
    if (design != BoardDesign.SIXTEEN_SEGMENT) return
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, w * .7f, h * .6f, intArrayOf(0x14ffffff, 0x00ffffff), null, Shader.TileMode.CLAMP)
    val shine = Path().apply { moveTo(0f, 0f); lineTo(w * .78f, 0f); lineTo(w * .26f, h * .34f); lineTo(0f, h * .42f); close() }
    c.drawPath(shine, p)
}

/** Draws [m] when its design is one of [hardwareBoardDesigns]; false otherwise. */
internal fun drawHardwareBoard(c: Canvas, m: BoardPresentation, w: Float, h: Float, l: BoardLayout, fontScale: Float,
    headerAction: Boolean, corner: BoardScreenCorner? = null): Boolean {
    if (dotStyle(m.design) != null) return drawDotPanelBoard(c, m, w, h, l, headerAction, corner)
    val technology = hardwareTechnology(m.design) ?: return false
    val bg = m.colors.background.toInt(); val ink = m.colors.foreground.toInt(); val signal = m.colors.accent.toInt()
    val pad = l.padding
    val scale = if (l.singleLine) min(1.1f, l.rowHeight / 20) else fontScale.coerceIn(1f, 2f)
    val face = if (m.design == BoardDesign.COLOR_E_PAPER) m.typeface ?: Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        else Typeface.create("sans-serif-condensed", Typeface.BOLD)
    val text = HardwareText(c, technology, bg, face)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    fun fill(color: Int, alpha: Int = 255) { p.shader = null; p.style = Paint.Style.FILL; p.color = ColorUtils.setAlphaComponent(color, alpha) }
    val paper = m.design == BoardDesign.COLOR_E_PAPER
    // Segment characters are wide: one line per row, the platform after the destination when it fits.
    val oneLine = m.design == BoardDesign.SIXTEEN_SEGMENT
    // E-paper prints line numbers as coloured labels; segments show them in the signal colour.
    val blocks = paper
    val dim = ColorUtils.blendARGB(ink, bg, if (paper) .3f else .34f)
    val late = if (paper) ePaperInk(0xffc4241c).toInt() else signal
    val cancelled = if (paper) ePaperInk(0xffc4241c).toInt() else readableForeground(signal.toLong() and 0xffffffffL, m.colors.background).toInt()
    fun lineColor(row: Departure) = if (paper) ePaperInk(row.lineType.argb).toInt() else signal
    drawHardwarePanel(c, m.design, w, h, bg, signal)
    val actionRoom = if (headerAction) 28f else 0f
    if (!m.isDesignPreview) {
        val cy = pad + l.header * .42f
        if (paper) {
            fill(ePaperInk(m.colors.accent).toInt()); c.drawRect(pad + 2f, cy - l.header * .26f, pad + 5f, cy + l.header * .26f, p)
            text.draw(m.title, pad + 10f, cy, w - 2 * pad - 10f - actionRoom, 15 * scale, l.header * .72f, ink, true)
        } else text.draw(m.title, pad + 2f, cy, w - 2 * pad - 2f - actionRoom, 14 * scale, l.header * .7f, signal, true)
        val y = pad + l.header - 2.5f
        if (paper) { fill(ink); c.drawRect(pad, y, w - pad, y + 1.1f, p) } else { fill(signal, 36); c.drawRect(pad, y, w - pad, y + .7f, p) }
    }
    var top = pad + l.header
    val rows = m.rows.take(l.rows)
    if (rows.isEmpty()) text.draw(m.emptyMessage, pad + 2f, (top + 16).coerceAtMost(h - pad - 8), w - 2 * pad - 4f, 12 * scale, 24 * scale, ink)
    rows.forEachIndexed { index, row ->
        val rh = l.rowHeight - l.journeyLinkHeight
        val left = pad + 3f; val right = w - pad - 3f; val cw = right - left
        c.save(); c.clipRect(pad, top, w - pad, top + rh)
        if (paper && index > 0) { fill(ink, 40); c.drawRect(left, top, right, top + .8f, p) }
        val off = row.delay.cancelled
        val delay = row.delay.minutes?.takeIf { it > 0 && !off }?.let { "+$it" }
        val platform = row.platform?.let { platformName(it, row.lineType) }
        fun line(x: Float, cy: Float, width: Float, height: Float, size: Float) {
            if (blocks) text.badge(row.lineName, x, cy - height / 2f, x + width, cy + height / 2f, size, lineColor(row))
            else text.draw(row.lineName, x, cy, width, size, height, lineColor(row), true)
        }
        /** Time (or "Fällt aus") flush right in [x]..[x]+[width]; with [inline] the delay sits to its right. */
        fun time(x: Float, cy: Float, width: Float, height: Float, size: Float, inline: Boolean) {
            if (off) { text.draw(tr("Fällt aus"), x, cy, width, size * .9f, height, cancelled, true, HardwareText.END); return }
            var end = width
            if (inline && delay != null) {
                val used = text.draw(delay, x, cy, width, size * .82f, height * .8f, late, true, HardwareText.END)
                end -= used + size * .3f
            }
            text.draw(clockTime(row.time), x, cy, end, size, height, signal, true, HardwareText.END)
        }
        when {
            l.singleLine || m.isDesignPreview -> {
                val cy = top + rh / 2f; val fh = rh * .8f
                val lineW = min(50 * scale, cw * .2f); val clockW = min(if (oneLine) 78 * scale else 64 * scale, cw * .3f)
                line(left, cy, lineW - 5f, fh * .9f, 11.5f * scale)
                text.draw(row.destination, left + lineW, cy, cw - lineW - clockW - 5f, 11.5f * scale, fh, ink)
                time(right - clockW, cy, clockW, fh, 11.5f * scale, true)
            }
            l.narrow -> {
                val lineW = min(46 * scale, cw * .42f)
                line(left, top + rh * .2f, lineW, rh * .3f, 10 * scale)
                platform?.let { text.draw(it, left + lineW + 5f, top + rh * .2f, cw - lineW - 5f, 9.5f * scale, rh * .26f, dim) }
                text.draw(row.destination, left, top + rh * .5f, cw, 12 * scale, rh * .3f, ink)
                time(left, top + rh * .8f, cw, rh * .28f, 11 * scale, true)
            }
            oneLine -> {
                val cy = top + rh / 2f; val fh = rh * .66f
                // The time field is as wide as its own characters (and the delay after them), never cut.
                val size = 13 * scale
                val clockW = min(cw * .42f, if (off) text.width(tr("Fällt aus"), size * .9f, fh, true) + 2f
                    else text.width(clockTime(row.time), size, fh, true) + (delay?.let { text.width(it, size * .82f, fh * .8f, true) + size * .3f } ?: 0f) + 2f)
                // Line field as wide as the longest line number shown (segment characters are wide).
                val lineW = min(cw * .24f, max(52 * scale, rows.maxOf { text.width(it.lineName, size, fh, true) } + 8f))
                line(left, cy, lineW - 6f, fh, 13 * scale)
                val destW = cw - lineW - clockW - 6f
                val used = text.draw(row.destination, left + lineW, cy, destW, 13 * scale, fh, ink)
                // The platform only when it fits completely after the destination.
                if (platform != null) {
                    val gap = 10 * scale
                    val pw = text.width(platform, 10.5f * scale, fh * .8f)
                    if (used + gap + pw <= destW) text.draw(platform, left + lineW + used + gap, cy, pw + 2f, 10.5f * scale, fh * .8f, dim)
                }
                time(right - clockW, cy, clockW, fh, 13 * scale, true)
            }
            else -> {
                val lineW = min(50 * scale, cw * .2f); val clockW = min(70 * scale, cw * .28f)
                line(left, top + rh * .5f, lineW - 6f, rh * .7f, 12 * scale)
                val textW = cw - lineW - clockW - 6f
                // Build 161: the second line at 10.5 sp (was 9.5) and the first at 13.5, readable on a phone.
                text.draw(row.destination, left + lineW, top + rh * .34f, textW, 13.5f * scale, rh * .52f, ink)
                platform?.let { text.draw(it, left + lineW, top + rh * .77f, textW, 10.5f * scale, rh * .38f, dim) }
                time(right - clockW, top + rh * .34f, clockW, rh * .52f, 13.5f * scale, false)
                if (delay != null) text.draw(delay, right - clockW, top + rh * .77f, clockW, 10.5f * scale, rh * .38f, late, true, HardwareText.END)
            }
        }
        c.restore(); top += l.rowHeight
    }
    if (!m.isDesignPreview && l.footer > 0) text.draw(m.caption, pad + 2f, h - pad - l.footer / 2f, w - 2 * pad - 4f - actionRoom,
        10 * scale, l.footer * .8f, dim)
    if (headerAction) { fill(if (paper) ink else signal); repeat(3) { c.drawCircle(w - 16f, 11f + it * 5.5f, 1.4f, p) } }
    drawHardwareGlass(c, m.design, w, h)
    return true
}
