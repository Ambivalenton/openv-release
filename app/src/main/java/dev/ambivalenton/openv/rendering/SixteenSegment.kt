// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.ColorUtils
import dev.ambivalenton.openv.data.model.BoardDisplayTechnology

/**
 * Build 160 · the alphanumeric 16-segment display ("starburst"), as on bus destination signs, test instruments and
 * arcade cabinets: every character is made of the same sixteen bars, the unused ones stay faintly visible.
 *
 * Segments: a1 a2 (top halves), b c (right), d1 d2 (bottom halves, right then left), e f (left, lower then upper),
 * g1 g2 (middle halves), h i j (upper diagonal, upper centre, upper diagonal), k l m (lower diagonal right, lower
 * centre, lower diagonal left).
 */
internal object SixteenSegment {
    private val names = listOf("a1", "a2", "b", "c", "d1", "d2", "e", "f", "g1", "g2", "h", "i", "j", "k", "l", "m")
    private fun mask(spec: String) = spec.split(' ').filter { it.isNotEmpty() }.fold(0) { m, n -> m or (1 shl names.indexOf(n).also { require(it >= 0) { n } }) }

    private val glyphs: Map<Char, Int> = mapOf(
        '0' to "a1 a2 b c d1 d2 e f j m", '1' to "b c j", '2' to "a1 a2 b g1 g2 e d1 d2", '3' to "a1 a2 b c d1 d2 g2",
        '4' to "f g1 g2 b c", '5' to "a1 a2 f g1 g2 c d1 d2", '6' to "a1 a2 f e d1 d2 c g1 g2", '7' to "a1 a2 b c",
        '8' to "a1 a2 b c d1 d2 e f g1 g2", '9' to "a1 a2 b c d1 d2 f g1 g2",
        'A' to "a1 a2 b c e f g1 g2", 'B' to "a1 a2 b c d1 d2 i l g2", 'C' to "a1 a2 f e d1 d2", 'D' to "a1 a2 b c d1 d2 i l",
        'E' to "a1 a2 f e d1 d2 g1", 'F' to "a1 a2 f e g1", 'G' to "a1 a2 f e d1 d2 c g2", 'H' to "f e b c g1 g2",
        'I' to "a1 a2 i l d1 d2", 'J' to "b c d1 d2 e", 'K' to "f e g1 j k", 'L' to "f e d1 d2", 'M' to "f e h j b c",
        'N' to "f e h k c b", 'O' to "a1 a2 b c d1 d2 e f", 'P' to "a1 a2 b f e g1 g2", 'Q' to "a1 a2 b c d1 d2 e f k",
        'R' to "a1 a2 b f e g1 g2 k", 'S' to "a1 a2 f g1 g2 c d1 d2", 'T' to "a1 a2 i l", 'U' to "f e d1 d2 c b",
        'V' to "f e m j", 'W' to "f e m k c b", 'X' to "h j m k", 'Y' to "h j l", 'Z' to "a1 a2 j m d1 d2",
        '-' to "g1 g2", '+' to "g1 g2 i l", '/' to "j m", '\'' to "j", '(' to "j k", ')' to "h m", '*' to "g1 g2 h i j k l m",
        '=' to "g1 g2 d1 d2", '_' to "d1 d2", '<' to "j k", '>' to "h m", '&' to "a1 h i g1 e d2 d1 k",
    ).mapValues { mask(it.value) }

    /** The text as the display can show it: capitals, umlauts without dots, ß as SS. */
    fun normalize(text: String): String = buildString {
        for (ch in text.uppercase()) when (ch) {
            'Ä' -> append('A'); 'Ö' -> append('O'); 'Ü' -> append('U'); 'ẞ', 'ß' -> append("SS")
            'É', 'È', 'Ê' -> append('E'); 'Á', 'À', 'Â' -> append('A'); 'Ó', 'Ò', 'Ô' -> append('O'); 'Ú', 'Ù' -> append('U')
            else -> append(ch)
        }
    }

    fun mask(ch: Char): Int = glyphs[ch] ?: 0

    /** Characters are this much wider than tall: a cell of [height] is [ADVANCE] × height wide (gap included). */
    const val ADVANCE = .62f
    private const val NARROW = .26f

    fun advance(ch: Char, height: Float) = height * if (ch == ':' || ch == '.' || ch == ',') NARROW else ADVANCE
    fun width(text: String, height: Float) = normalize(text).sumOf { advance(it, height).toDouble() }.toFloat()

    /** At most the characters that fit into [width], with an ellipsis-like ".." when cut. */
    fun fit(text: String, height: Float, width: Float): String {
        val shown = normalize(text)
        if (width(shown, height) <= width) return shown
        var used = height * NARROW * 2
        val out = StringBuilder()
        for (ch in shown) {
            val a = advance(ch, height)
            if (used + a > width) break
            out.append(ch); used += a
        }
        return out.toString().trimEnd() + ".."
    }

    /**
     * Draws [text] from [x], the characters [height] tall from [top], slanted like most such displays. Returns the
     * width used. Unlit segments glow faintly, lit ones bloom; each character is recorded as a segment cell.
     */
    fun draw(c: Canvas, text: String, x: Float, top: Float, height: Float, width: Float, color: Int, background: Int): Float {
        val shown = fit(text, height, width)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        val t = height * .085f
        p.strokeWidth = t
        val slant = .1f
        val off = ColorUtils.blendARGB(background, color, .10f)
        var cx = x
        val glow = Paint(p).apply { this.color = ColorUtils.setAlphaComponent(color, 120); maskFilter = BlurMaskFilter(t * 1.6f, BlurMaskFilter.Blur.NORMAL) }
        for (ch in shown) {
            val adv = advance(ch, height)
            if (ch == ':' || ch == '.' || ch == ',') {
                val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
                val dx = cx + adv / 2
                if (ch == ':') { c.drawCircle(dx + slant * height * .2f, top + height * .32f, t * .7f, dot); c.drawCircle(dx - slant * height * .2f, top + height * .74f, t * .7f, dot) }
                else c.drawCircle(dx - slant * height * .5f, top + height - t * .6f, t * .7f, dot)
                cx += adv; continue
            }
            val m = mask(ch)
            val w = height * .46f
            val x0 = cx + t; val x1 = x0 + w; val xm = (x0 + x1) / 2
            val y0 = top + t * .7f; val y1 = top + height - t * .7f; val ym = (y0 + y1) / 2
            fun sx(px: Float, py: Float) = px + (ym - py) * slant
            val gap = t * .9f
            fun seg(index: Int, ax: Float, ay: Float, bx: Float, by: Float) {
                val len = kotlin.math.hypot(bx - ax, by - ay).coerceAtLeast(.01f)
                val ux = (bx - ax) / len * gap; val uy = (by - ay) / len * gap
                val sxa = sx(ax + ux, ay + uy); val sya = ay + uy; val sxb = sx(bx - ux, by - uy); val syb = by - uy
                val on = m and (1 shl index) != 0
                if (on) c.drawLine(sxa, sya, sxb, syb, glow)
                p.color = if (on) color else off
                c.drawLine(sxa, sya, sxb, syb, p)
            }
            seg(0, x0, y0, xm, y0); seg(1, xm, y0, x1, y0)
            seg(2, x1, y0, x1, ym); seg(3, x1, ym, x1, y1)
            seg(4, xm, y1, x1, y1); seg(5, x0, y1, xm, y1)
            seg(6, x0, ym, x0, y1); seg(7, x0, y0, x0, ym)
            seg(8, x0, ym, xm, ym); seg(9, xm, ym, x1, ym)
            seg(10, x0, y0, xm, ym); seg(11, xm, y0, xm, ym); seg(12, x1, y0, xm, ym)
            seg(13, x1, y1, xm, ym); seg(14, xm, ym, xm, y1); seg(15, x0, y1, xm, ym)
            if (BoardCellRecorder.recording && ch != ' ')
                BoardCellRecorder.record(c, BoardCellKind.SEGMENT, cx, top, cx + adv, top + height, glyph = ch, technology = BoardDisplayTechnology.SEGMENT_LED)
            cx += adv
        }
        return cx - x
    }
}
