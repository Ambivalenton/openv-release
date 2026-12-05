// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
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
    const val ADVANCE = .7f
    private const val NARROW = .3f
    private const val SLANT = .08f

    fun advance(ch: Char, height: Float) = height * if (ch == ':' || ch == '.' || ch == ',') NARROW else ADVANCE
    fun width(text: String, height: Float) = normalize(text).sumOf { advance(it, height).toDouble() }.toFloat()

    /** At most the characters that fit into [width], with an ellipsis-like ".." when cut. */
    fun fit(text: String, height: Float, width: Float): String {
        val shown = normalize(text)
        // A little tolerance: a field sized for exactly this text must not lose its last character to rounding.
        if (width(shown, height) <= width + height * .05f) return shown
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
     * Draws [text] from [x], the characters [height] tall from [top], slightly slanted like most such displays. Returns
     * the width used. Segments are the real bar shapes (pointed ends, a small gap between them); unlit ones stay barely
     * visible behind the filter, lit ones bloom. Each character is recorded as a segment cell.
     */
    fun draw(c: Canvas, text: String, x: Float, top: Float, height: Float, width: Float, color: Int, background: Int): Float {
        val shown = fit(text, height, width)
        val t = height * .1f
        val off = ColorUtils.blendARGB(background, color, .075f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = ColorUtils.setAlphaComponent(color, 110); maskFilter = BlurMaskFilter(t * 1.4f, BlurMaskFilter.Blur.NORMAL) }
        val lit = Path(); val dark = Path()
        var cx = x
        for (ch in shown) {
            val adv = advance(ch, height)
            val y0 = top + t * .5f; val y1 = top + height - t * .5f; val ym = (y0 + y1) / 2f
            fun sx(px: Float, py: Float) = px + (ym - py) * SLANT
            if (ch == ':' || ch == '.' || ch == ',') {
                val dx = cx + adv / 2f
                val r = t * .62f
                if (ch == ':') { lit.addCircle(sx(dx, top + height * .34f), top + height * .34f, r, Path.Direction.CW); lit.addCircle(sx(dx, top + height * .7f), top + height * .7f, r, Path.Direction.CW) }
                else lit.addCircle(sx(dx, y1), y1, r, Path.Direction.CW)
                cx += adv; continue
            }
            val m = mask(ch)
            val cw = height * .5f
            val x0 = cx + t * .5f + height * .06f; val x1 = x0 + cw - t; val xm = (x0 + x1) / 2f
            val g = t * .22f; val h2 = t / 2f
            fun target(index: Int) = if (m and (1 shl index) != 0) lit else dark
            fun poly(path: Path, vararg pts: Float) {
                path.moveTo(sx(pts[0], pts[1]), pts[1])
                var k = 2; while (k < pts.size) { path.lineTo(sx(pts[k], pts[k + 1]), pts[k + 1]); k += 2 }
                path.close()
            }
            fun horizontal(index: Int, a: Float, b: Float, y: Float) = poly(target(index),
                a + g, y, a + g + h2, y - h2, b - g - h2, y - h2, b - g, y, b - g - h2, y + h2, a + g + h2, y + h2)
            fun vertical(index: Int, xx: Float, a: Float, b: Float) = poly(target(index),
                xx, a + g, xx + h2, a + g + h2, xx + h2, b - g - h2, xx, b - g, xx - h2, b - g - h2, xx - h2, a + g + h2)
            fun diagonal(index: Int, ax: Float, ay: Float, bx: Float, by: Float) {
                // A slim bar between two corners, kept clear of the frame and the middle.
                val dx = bx - ax; val dy = by - ay; val len = kotlin.math.hypot(dx, dy)
                val ux = dx / len; val uy = dy / len; val nx = -uy * t * .36f; val ny = ux * t * .36f
                val sa = t * .95f; val sb = t * .75f
                val px = ax + ux * sa; val py = ay + uy * sa; val qx = bx - ux * sb; val qy = by - uy * sb
                poly(target(index), px + nx, py + ny, qx + nx, qy + ny, qx - nx, qy - ny, px - nx, py - ny)
            }
            horizontal(0, x0, xm, y0); horizontal(1, xm, x1, y0)
            vertical(2, x1, y0, ym); vertical(3, x1, ym, y1)
            horizontal(4, xm, x1, y1); horizontal(5, x0, xm, y1)
            vertical(6, x0, ym, y1); vertical(7, x0, y0, ym)
            horizontal(8, x0, xm, ym); horizontal(9, xm, x1, ym)
            diagonal(10, x0, y0, xm, ym); vertical(11, xm, y0, ym); diagonal(12, x1, y0, xm, ym)
            diagonal(13, x1, y1, xm, ym); vertical(14, xm, ym, y1); diagonal(15, x0, y1, xm, ym)
            if (BoardCellRecorder.recording && ch != ' ')
                BoardCellRecorder.record(c, BoardCellKind.SEGMENT, cx, top, cx + adv, top + height, glyph = ch, technology = BoardDisplayTechnology.SEGMENT_LED)
            cx += adv
        }
        fill.color = off; c.drawPath(dark, fill)
        c.drawPath(lit, glow)
        fill.color = color; c.drawPath(lit, fill)
        return cx - x
    }
}
