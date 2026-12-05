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
 * e-paper at bus stops and the incandescent lamp matrix of old station and stadium boards. Each one draws its text in
 * its own cells (dots, bars, bulbs or ink) on its own material; nothing animates and nothing is downloaded.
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

/** The material behind the cells. */
private fun drawHardwarePanel(c: Canvas, design: BoardDesign, w: Float, h: Float, bg: Int, signal: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    when (design) {
        BoardDesign.VFD -> {
            // Filter glass tinted like the phosphor, darker towards the edges, with the fine control grid in front.
            p.shader = RadialGradient(w * .5f, h * .42f, max(w, h) * .78f,
                intArrayOf(ColorUtils.blendARGB(bg, signal, .07f), bg, ColorUtils.blendARGB(bg, Color.BLACK, .5f)), floatArrayOf(0f, .62f, 1f),
                Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            p.color = ColorUtils.setAlphaComponent(signal, 10); p.strokeWidth = .35f
            var x = 1.3f; while (x < w) { c.drawLine(x, 0f, x, h, p); x += 2.4f }
        }
        BoardDesign.SIXTEEN_SEGMENT -> {
            // Smoked filter in the segments' colour.
            p.shader = LinearGradient(0f, 0f, 0f, h, ColorUtils.blendARGB(bg, signal, .06f), ColorUtils.blendARGB(bg, Color.BLACK, .35f),
                Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
        }
        BoardDesign.PLASMA -> drawTechnologyGlass(c, BoardDisplayTechnology.PLASMA, w, h, bg, signal)
        BoardDesign.RGB_LED -> {
            // Open LED modules: black, with the faint seams between the tiles.
            p.shader = LinearGradient(0f, 0f, 0f, h, ColorUtils.blendARGB(bg, Color.WHITE, .025f), ColorUtils.blendARGB(bg, Color.BLACK, .4f),
                Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            p.color = ColorUtils.setAlphaComponent(Color.WHITE, 9); p.strokeWidth = .5f
            var x = 64f; while (x < w) { c.drawLine(x, 0f, x, h, p); x += 64f }
            var y = 32f; while (y < h) { c.drawLine(0f, y, w, y, p); y += 32f }
        }
        BoardDesign.COLOR_E_PAPER -> drawTechnologyGlass(c, BoardDisplayTechnology.E_INK, w, h, bg, signal)
        BoardDesign.LAMP_MATRIX -> {
            // Painted sheet metal behind the reflectors, lit from above.
            p.shader = LinearGradient(0f, 0f, 0f, h, ColorUtils.blendARGB(bg, Color.WHITE, .06f), ColorUtils.blendARGB(bg, Color.BLACK, .35f),
                Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            p.color = ColorUtils.setAlphaComponent(Color.BLACK, 22)
            var y = 2f; while (y < h) { c.drawRect(0f, y, w, y + .4f, p); y += 3f }
        }
        else -> Unit
    }
}

/** The glass in front of filtered displays: one broad reflection. */
private fun drawHardwareGlass(c: Canvas, design: BoardDesign, w: Float, h: Float) {
    if (design !in setOf(BoardDesign.VFD, BoardDesign.SIXTEEN_SEGMENT, BoardDesign.PLASMA)) return
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.shader = LinearGradient(0f, 0f, w * .7f, h * .6f, intArrayOf(0x14ffffff, 0x00ffffff), null, Shader.TileMode.CLAMP)
    val shine = Path().apply { moveTo(0f, 0f); lineTo(w * .78f, 0f); lineTo(w * .26f, h * .34f); lineTo(0f, h * .42f); close() }
    c.drawPath(shine, p)
}

/** Draws [m] when its design is one of [hardwareBoardDesigns]; false otherwise. */
internal fun drawHardwareBoard(c: Canvas, m: BoardPresentation, w: Float, h: Float, l: BoardLayout, fontScale: Float,
    headerAction: Boolean): Boolean {
    val technology = hardwareTechnology(m.design) ?: return false
    val bg = m.colors.background.toInt(); val ink = m.colors.foreground.toInt(); val signal = m.colors.accent.toInt()
    val pad = l.padding
    val scale = if (l.singleLine) min(1.1f, l.rowHeight / 20) else fontScale.coerceIn(1f, 2f)
    val face = if (m.design == BoardDesign.COLOR_E_PAPER) m.typeface ?: Typeface.create("sans-serif-condensed", Typeface.NORMAL)
        else Typeface.create("sans-serif-condensed", Typeface.BOLD)
    val text = HardwareText(c, technology, bg, face)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    fun fill(color: Int, alpha: Int = 255) { p.shader = null; p.style = Paint.Style.FILL; p.color = ColorUtils.setAlphaComponent(color, alpha) }
    val rgb = m.design == BoardDesign.RGB_LED
    val paper = m.design == BoardDesign.COLOR_E_PAPER
    // Coarse cells (bars, bulbs) carry one line per row; the platform follows the destination when it fits.
    val oneLine = m.design == BoardDesign.SIXTEEN_SEGMENT || m.design == BoardDesign.LAMP_MATRIX
    // Full-colour LED and plasma print line numbers inverse, e-paper as a coloured label; the others in the signal colour.
    val blocks = rgb || paper || m.design == BoardDesign.PLASMA
    val dim = ColorUtils.blendARGB(ink, bg, if (paper) .3f else .34f)
    val late = when {
        rgb -> 0xffffb02e.toInt()
        paper -> ePaperInk(0xffc4241c).toInt()
        else -> signal
    }
    val cancelled = when {
        rgb -> 0xffff5a4a.toInt()
        paper -> ePaperInk(0xffc4241c).toInt()
        else -> readableForeground(signal.toLong() and 0xffffffffL, m.colors.background).toInt()
    }
    fun lineColor(row: Departure) = when {
        rgb -> ledColor(row.lineType.argb)
        paper -> ePaperInk(row.lineType.argb).toInt()
        else -> signal
    }
    drawHardwarePanel(c, m.design, w, h, bg, signal)
    val actionRoom = if (headerAction) 28f else 0f
    if (!m.isDesignPreview) {
        val cy = pad + l.header * .42f
        if (paper) {
            fill(ePaperInk(m.colors.accent).toInt()); c.drawRect(pad + 2f, cy - l.header * .26f, pad + 5f, cy + l.header * .26f, p)
            text.draw(m.title, pad + 10f, cy, w - 2 * pad - 10f - actionRoom, 15 * scale, l.header * .72f, ink, true)
        } else text.draw(m.title, pad + 2f, cy, w - 2 * pad - 2f - actionRoom, 14 * scale, l.header * .7f, if (rgb) ink else signal, true)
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
                val lineW = min(52 * scale, cw * .2f); val clockW = min(96 * scale, cw * .32f)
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
                text.draw(row.destination, left + lineW, top + rh * .33f, textW, 12.5f * scale, rh * .5f, ink)
                platform?.let { text.draw(it, left + lineW, top + rh * .76f, textW, 9.5f * scale, rh * .36f, dim) }
                time(right - clockW, top + rh * .33f, clockW, rh * .5f, 12.5f * scale, false)
                if (delay != null) text.draw(delay, right - clockW, top + rh * .76f, clockW, 9.5f * scale, rh * .36f, late, true, HardwareText.END)
            }
        }
        c.restore(); top += l.rowHeight
    }
    if (!m.isDesignPreview && l.footer > 0) text.draw(m.caption, pad + 2f, h - pad - l.footer / 2f, w - 2 * pad - 4f - actionRoom,
        10 * scale, l.footer * .8f, dim)
    if (headerAction) { fill(if (rgb || paper) ink else signal); repeat(3) { c.drawCircle(w - 16f, 11f + it * 5.5f, 1.4f, p) } }
    drawHardwareGlass(c, m.design, w, h)
    return true
}
