// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.*
import android.util.LruCache
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.theme.readableForeground
import kotlin.math.*

/*
 * Build 160 · dot displays as the real panels are built: one even grid of cells over the whole board (every LED,
 * disc, gas cell, phosphor dot, bulb or liquid-crystal pixel is there, lit or not), and the characters sit exactly on
 * that grid. Unlit cells are one tiled pattern; lit cells are small pre-drawn sprites, so a board stays cheap to draw.
 */

/** What one cell of a dot display is made of. */
internal enum class DotStyle(val technology: BoardDisplayTechnology) {
    /** Round LED lens (classic orange/amber or white matrix). */
    LENS(BoardDisplayTechnology.LED_MATRIX),
    /** Square SMD diode of a full-colour panel. */
    SMD(BoardDisplayTechnology.LED_MATRIX),
    /** Electromagnetic disc: painted face or black back. */
    DISC(BoardDisplayTechnology.FLIP_DOT),
    /** Gas-discharge cell of a plasma panel. */
    GAS(BoardDisplayTechnology.PLASMA),
    /** Phosphor anode of a vacuum fluorescent module. */
    PHOSPHOR(BoardDisplayTechnology.VFD),
    /** Incandescent bulb in a reflector. */
    BULB(BoardDisplayTechnology.LAMP),
    /** Pixel of a reflective liquid-crystal display, with its shadow on the reflector. */
    LCD(BoardDisplayTechnology.REFLECTIVE_LCD),
}

internal fun dotStyle(design: BoardDesign): DotStyle? = when (design) {
    BoardDesign.DOT_MATRIX, BoardDesign.MODERN_MATRIX, BoardDesign.SEVEN_SEGMENT -> DotStyle.LENS
    BoardDesign.RGB_LED -> DotStyle.SMD
    BoardDesign.FLIP_DOT -> DotStyle.DISC
    BoardDesign.PLASMA -> DotStyle.GAS
    BoardDesign.VFD -> DotStyle.PHOSPHOR
    BoardDesign.LAMP_MATRIX -> DotStyle.BULB
    BoardDesign.RETRO_LCD -> DotStyle.LCD
    else -> null
}

/** Pre-drawn cells, keyed by style, resolution, colour and kind; bounded. */
private object DotSprites {
    private val cache = object : LruCache<String, Bitmap>(96) {}

    /** Resolution of a sprite cell in pixels for a cell [px] pixels wide on screen (a little supersampled). */
    fun resolution(px: Float) = (ceil(px * 2f).toInt()).coerceIn(6, 40)

    @Synchronized fun get(style: DotStyle, res: Int, color: Int, kind: Int, background: Int): Bitmap {
        val key = "${style.ordinal}|$res|$color|$kind|$background"
        cache.get(key)?.let { return it }
        val size = if (kind == HALO) res * 3 else res
        val b = createBitmap(size, size)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        val r = res / 2f
        val cx = size / 2f; val cy = size / 2f
        when (kind) {
            UNLIT -> drawUnlit(c, p, style, res.toFloat(), color, background)
            LIT -> drawLit(c, p, style, res.toFloat(), color, background)
            HALO -> {
                // A soft round glow three cells wide (lamps and phosphor bloom more than diodes).
                val strength = when (style) { DotStyle.BULB -> 150; DotStyle.PHOSPHOR -> 120; DotStyle.GAS -> 90; DotStyle.SMD -> 95; else -> 105 }
                val reach = when (style) { DotStyle.BULB -> 1.5f; DotStyle.GAS -> .95f; else -> 1.2f }
                p.shader = RadialGradient(cx, cy, r * 2f * reach, intArrayOf(ColorUtils.setAlphaComponent(color, strength),
                    ColorUtils.setAlphaComponent(color, strength / 3), 0), floatArrayOf(0f, .45f, 1f), Shader.TileMode.CLAMP)
                c.drawCircle(cx, cy, r * 2f * reach, p)
            }
        }
        cache.put(key, b)
        return b
    }

    private fun drawUnlit(c: Canvas, p: Paint, style: DotStyle, s: Float, color: Int, background: Int) {
        val m = s / 2f
        when (style) {
            DotStyle.LENS -> {
                p.color = ColorUtils.blendARGB(color, Color.BLACK, .86f); c.drawCircle(m, m, s * .36f, p)
                p.color = ColorUtils.setAlphaComponent(Color.WHITE, 12); c.drawCircle(m - s * .1f, m - s * .1f, s * .12f, p)
            }
            DotStyle.SMD -> {
                // A black louvred face with the small dark package of the diode.
                p.color = ColorUtils.blendARGB(background, Color.WHITE, .07f)
                c.drawRoundRect(s * .2f, s * .2f, s * .8f, s * .8f, s * .08f, s * .08f, p)
                p.color = ColorUtils.blendARGB(background, Color.WHITE, .12f)
                c.drawRect(s * .3f, s * .3f, s * .42f, s * .42f, p)
            }
            DotStyle.DISC -> {
                p.color = 0xff0b0c0a.toInt(); c.drawCircle(m, m, s * .48f, p)
                p.color = 0xff1d1f1b.toInt(); c.drawCircle(m, m, s * .43f, p)
                p.color = ColorUtils.setAlphaComponent(Color.BLACK, 70); c.drawRect(m - s * .43f, m - s * .04f, m + s * .43f, m + s * .04f, p)
                p.color = ColorUtils.setAlphaComponent(Color.WHITE, 14); c.drawCircle(m - s * .14f, m - s * .15f, s * .11f, p)
            }
            DotStyle.GAS -> {
                // The cell walls of the panel and a faint glow of the neon priming.
                p.color = ColorUtils.blendARGB(background, Color.BLACK, .35f); c.drawRect(0f, 0f, s, s, p)
                p.color = ColorUtils.blendARGB(background, color, .07f); c.drawRect(s * .1f, s * .1f, s * .9f, s * .9f, p)
            }
            DotStyle.PHOSPHOR -> {
                p.color = ColorUtils.blendARGB(background, color, .07f)
                c.drawRoundRect(s * .17f, s * .17f, s * .83f, s * .83f, s * .12f, s * .12f, p)
            }
            DotStyle.BULB -> {
                p.color = 0xff2a2420.toInt(); c.drawCircle(m, m, s * .47f, p)
                p.shader = RadialGradient(m, m, s * .42f, intArrayOf(0xff0d0b09.toInt(), 0xff221d18.toInt()), null, Shader.TileMode.CLAMP)
                c.drawCircle(m, m, s * .41f, p); p.shader = null
                p.color = ColorUtils.blendARGB(0xff3b342d.toInt(), color, .10f); c.drawCircle(m, m, s * .26f, p)
                p.color = ColorUtils.setAlphaComponent(Color.WHITE, 40); c.drawCircle(m - s * .08f, m - s * .09f, s * .07f, p)
            }
            DotStyle.LCD -> {
                p.color = ColorUtils.setAlphaComponent(color, 14); c.drawRect(s * .08f, s * .08f, s * .92f, s * .92f, p)
            }
        }
    }

    private fun drawLit(c: Canvas, p: Paint, style: DotStyle, s: Float, color: Int, background: Int) {
        val m = s / 2f
        when (style) {
            DotStyle.LENS -> {
                p.color = color; c.drawCircle(m, m, s * .38f, p)
                p.color = ColorUtils.blendARGB(color, Color.WHITE, .5f); c.drawCircle(m - s * .05f, m - s * .05f, s * .18f, p)
            }
            DotStyle.SMD -> {
                p.color = color; c.drawRoundRect(s * .16f, s * .16f, s * .84f, s * .84f, s * .1f, s * .1f, p)
                p.color = ColorUtils.blendARGB(color, Color.WHITE, .45f); c.drawRoundRect(s * .3f, s * .3f, s * .7f, s * .7f, s * .08f, s * .08f, p)
            }
            DotStyle.DISC -> {
                p.color = 0xff0b0c0a.toInt(); c.drawCircle(m, m, s * .48f, p)
                p.color = color; c.drawCircle(m, m, s * .43f, p)
                p.color = ColorUtils.setAlphaComponent(Color.BLACK, 55); c.drawRect(m - s * .43f, m - s * .04f, m + s * .43f, m + s * .04f, p)
                p.color = ColorUtils.setAlphaComponent(Color.WHITE, 85); c.drawCircle(m - s * .14f, m - s * .15f, s * .12f, p)
            }
            DotStyle.GAS -> {
                p.color = ColorUtils.blendARGB(background, Color.BLACK, .35f); c.drawRect(0f, 0f, s, s, p)
                p.color = color; c.drawRect(s * .1f, s * .1f, s * .9f, s * .9f, p)
                p.color = ColorUtils.blendARGB(color, Color.WHITE, .28f); c.drawRect(s * .28f, s * .28f, s * .72f, s * .72f, p)
            }
            DotStyle.PHOSPHOR -> {
                p.color = color; c.drawRoundRect(s * .17f, s * .17f, s * .83f, s * .83f, s * .12f, s * .12f, p)
                p.color = ColorUtils.blendARGB(color, Color.WHITE, .45f); c.drawRoundRect(s * .32f, s * .32f, s * .68f, s * .68f, s * .08f, s * .08f, p)
            }
            DotStyle.BULB -> {
                p.color = 0xff2a2420.toInt(); c.drawCircle(m, m, s * .47f, p)
                p.color = ColorUtils.blendARGB(color, Color.BLACK, .25f); c.drawCircle(m, m, s * .41f, p)
                p.color = color; c.drawCircle(m, m, s * .33f, p)
                p.color = ColorUtils.blendARGB(color, 0xfffff7e6.toInt(), .75f); c.drawCircle(m, m, s * .17f, p)
            }
            DotStyle.LCD -> {
                // The crystal darkens the pixel; the reflector behind shows its shadow a little lower right.
                p.color = ColorUtils.setAlphaComponent(color, 60); c.drawRect(s * .2f, s * .24f, s, s, p)
                p.color = color; c.drawRect(s * .08f, s * .08f, s * .88f, s * .88f, p)
            }
        }
    }

    const val UNLIT = 0; const val LIT = 1; const val HALO = 2
}

/** One display's grid of cells: text and blocks are written into it, then it is drawn at once. */
internal class DotPanel(val style: DotStyle, val left: Float, val top: Float, val cols: Int, val rows: Int, val pitch: Float,
    private val base: Int, private val background: Int) {
    private val cells = IntArray(cols * rows)
    /** Build 161: texts that do not fit, kept for the ticker while its plate is drawn (they stay dark on the plate). */
    private class Running(val value: String, val col: Int, val row: Int, val span: Int, val color: Int)
    private val running = ArrayList<Running>()

    fun col(x: Float) = ((x - left) / pitch).roundToInt().coerceIn(0, cols)
    fun row(y: Float) = ((y - top) / pitch).roundToInt().coerceIn(0, rows)
    fun x(col: Int) = left + col * pitch
    fun y(row: Int) = top + row * pitch

    fun set(col: Int, row: Int, color: Int) { if (col in 0 until cols && row in 0 until rows) cells[row * cols + col] = color }

    /** Build 163: per row, the first and last cell inside the screen's corners (null: the whole grid). */
    private var spans: IntArray? = null

    /**
     * Build 163 · the grid follows the corners of the glass it sits behind: cells beyond a rounded or cut corner,
     * moved inwards as far as the grid lies inside the screen, are left out, as on a panel built for that housing.
     */
    fun followCorners(w: Float, h: Float, corner: BoardScreenCorner?) {
        spans = null
        if (corner == null || corner.size <= 0f || cols <= 0 || rows <= 0) return
        val inset = min(left, top).coerceAtLeast(0f)
        val l = left; val t = top; val r = left + cols * pitch; val b = top + rows * pitch
        val size = if (corner.cut) corner.size - inset * (2f - 1.41421356f) else corner.size - inset
        if (size <= pitch * .5f) return
        val found = IntArray(rows * 2)
        var trimmed = false
        for (row in 0 until rows) {
            var first = -1; var last = -1
            for (col in 0 until cols) {
                if (!cornerCell(col, row, l, t, r, b, size, corner.cut)) continue
                if (first < 0) first = col
                last = col
            }
            if (first != 0 || last != cols - 1) trimmed = true
            found[row * 2] = first; found[row * 2 + 1] = last
        }
        if (trimmed) spans = found
    }

    private fun cornerCell(col: Int, row: Int, l: Float, t: Float, r: Float, b: Float, size: Float, cut: Boolean): Boolean {
        val cx = left + (col + .5f) * pitch; val cy = top + (row + .5f) * pitch
        val dx = min(cx - l, r - cx); val dy = min(cy - t, b - cy)
        return if (cut) dx + dy >= size + pitch * .42f
        else dx >= size || dy >= size || hypot(size - dx, size - dy) <= size - pitch * .3f
    }

    /** Whether the cell at [col], [row] is part of the grid's shape (a lit cell always shows). */
    fun shows(col: Int, row: Int): Boolean {
        val found = spans ?: return true
        return col in found[row * 2]..found[row * 2 + 1] || cells[row * cols + col] != 0
    }

    /** The cells drawn under [spans]; a lit cell outside them stays (no text is ever cut off). */
    private fun cornerClip(): Path? {
        val found = spans ?: return null
        val path = Path()
        var row = 0
        while (row < rows) {
            val first = found[row * 2]; val last = found[row * 2 + 1]
            var end = row + 1
            while (end < rows && found[end * 2] == first && found[end * 2 + 1] == last) end++
            if (first >= 0) path.addRect(x(first), y(row), x(last + 1), y(end), Path.Direction.CW)
            row = end
        }
        for (i in cells.indices) {
            if (cells[i] == 0) continue
            val col = i % cols; val r = i / cols
            if (col < found[r * 2] || col > found[r * 2 + 1]) path.addRect(x(col), y(r), x(col + 1), y(r + 1), Path.Direction.CW)
        }
        return path
    }

    /** Columns [value] needs in the matrix font. */
    fun width(value: String) = MatrixFont.width(value.trim())

    /** Writes [value] with its top at [row] into [col]..[col]+[span]; returns the columns used. [color] 0 writes dark cells. */
    fun text(value: String, col: Int, row: Int, span: Int, color: Int, align: Int = HardwareText.START): Int {
        if (span <= 0 || value.isBlank()) return 0
        val shown = MatrixFont.fit(value, span)
        if (shown.isEmpty()) return 0
        val (w, bits) = MatrixFont.mask(shown)
        val start = when (align) { HardwareText.END -> col + span - w; HardwareText.CENTER -> col + (span - w) / 2; else -> col }
        if (color != 0 && BoardTickerRecorder.active && shown != value.trim()) { running += Running(value.trim(), col, row, span, color); return w }
        for (r in 0 until MatrixFont.ROWS) for (k in 0 until w) if (bits[r * w + k]) set(start + k, row + r, color)
        return w
    }

    fun block(col: Int, row: Int, width: Int, height: Int, color: Int) {
        for (r in row until row + height) for (k in col until col + width) {
            // Rounded corners: the four corner cells stay dark.
            val corner = (r == row || r == row + height - 1) && (k == col || k == col + width - 1)
            if (!corner) set(k, r, color)
        }
    }

    /** Reports a band of the grid to the transition as one dot field. */
    fun record(c: Canvas, row: Int, height: Int, fromCol: Int = 0, toCol: Int = cols) {
        if (!BoardCellRecorder.recording || height <= 0) return
        BoardCellRecorder.record(c, BoardCellKind.DOTS, x(fromCol), y(row), x(toCol), y(min(rows, row + height)), pitch = pitch,
            technology = style.technology)
    }

    fun draw(c: Canvas, scale: Float, skip: List<RectF> = emptyList(), unlit: Boolean = true) {
        val res = DotSprites.resolution(pitch * scale)
        val p = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        // Every cell of the panel, unlit, as one tiled pattern exactly on the grid.
        if (unlit) {
            val tile = DotSprites.get(style, res, base, DotSprites.UNLIT, background)
            p.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
                setLocalMatrix(Matrix().apply { setScale(pitch / res, pitch / res); postTranslate(left, top) })
            }
        }
        c.save()
        cornerClip()?.let { c.clipPath(it) }
        skip.forEach { @Suppress("DEPRECATION") c.clipRect(it, Region.Op.DIFFERENCE) }
        if (unlit) c.drawRect(left, top, left + cols * pitch, top + rows * pitch, p)
        p.shader = null
        val glow = style != DotStyle.DISC && style != DotStyle.LCD
        val dst = RectF()
        if (glow) for (i in cells.indices) {
            val color = cells[i]; if (color == 0) continue
            val cx = left + (i % cols + .5f) * pitch; val cy = top + (i / cols + .5f) * pitch
            dst.set(cx - pitch * 1.5f, cy - pitch * 1.5f, cx + pitch * 1.5f, cy + pitch * 1.5f)
            c.drawBitmap(DotSprites.get(style, res, color, DotSprites.HALO, background), null, dst, p)
        }
        for (i in cells.indices) {
            val color = cells[i]; if (color == 0) continue
            val x0 = left + (i % cols) * pitch; val y0 = top + (i / cols) * pitch
            dst.set(x0, y0, x0 + pitch, y0 + pitch)
            c.drawBitmap(DotSprites.get(style, res, color, DotSprites.LIT, background), null, dst, p)
        }
        c.restore()
        // Build 161: each text that does not fit runs through its field one dot column at a time, at the pace of the
        // technology (mechanical discs slowly, LEDs briskly).
        for (t in running) {
            val (w, bits) = MatrixFont.mask(t.value)
            val gap = MatrixFont.width("   ") + 2
            BoardTickerRecorder.field(c, x(t.col), y(t.row) - pitch * .5f, x(t.col + t.span), y(t.row + MatrixFont.ROWS) + pitch * .5f,
                w * pitch, gap * pitch, TickerMotion.COLUMN, pitch, pitch * tickerColumns(style)) { sc, sx ->
                val strip = DotPanel(style, sx, y(t.row), w, MatrixFont.ROWS, pitch, base, background)
                for (r in 0 until MatrixFont.ROWS) for (k in 0 until w) if (bits[r * w + k]) strip.set(k, r, t.color)
                strip.draw(sc, scale, unlit = false)
            }
        }
    }
}

/** Material behind the grid: housing depth, the filter glass or the panel's own surface. */
private fun drawDotHousing(c: Canvas, style: DotStyle, w: Float, h: Float, bg: Int, signal: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    val top = when (style) { DotStyle.LCD -> ColorUtils.blendARGB(bg, Color.WHITE, .12f); DotStyle.BULB -> ColorUtils.blendARGB(bg, Color.WHITE, .06f)
        else -> ColorUtils.blendARGB(bg, Color.WHITE, .025f) }
    val bottom = when (style) { DotStyle.LCD -> ColorUtils.blendARGB(bg, Color.BLACK, .1f); else -> ColorUtils.blendARGB(bg, Color.BLACK, .35f) }
    p.shader = LinearGradient(0f, 0f, 0f, h, top, bottom, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, w, h, p); p.shader = null
    if (style == DotStyle.PHOSPHOR || style == DotStyle.GAS) {
        p.shader = RadialGradient(w * .5f, h * .45f, max(w, h) * .75f, intArrayOf(ColorUtils.setAlphaComponent(signal, 16), 0), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w, h, p); p.shader = null
    }
}

/** Glass and light in front of the cells. */
private fun drawDotGlass(c: Canvas, style: DotStyle, w: Float, h: Float, signal: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    when (style) {
        DotStyle.PHOSPHOR -> {
            // The control grid (a fine mesh) in front of the anodes, and the tinted filter's reflection.
            p.color = ColorUtils.setAlphaComponent(Color.BLACK, 40); p.strokeWidth = .3f
            var x = .8f; while (x < w) { c.drawLine(x, 0f, x, h, p); x += 1.6f }
        }
        DotStyle.LCD -> {
            // A reflective LCD: the polariser's sheen from the top left.
            p.shader = LinearGradient(0f, 0f, w, h, intArrayOf(0x1affffff, 0x00ffffff, 0x0a000000), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            return
        }
        DotStyle.DISC, DotStyle.BULB, DotStyle.SMD -> return
        else -> Unit
    }
    p.shader = LinearGradient(0f, 0f, w * .7f, h * .6f, intArrayOf(0x12ffffff, 0x00ffffff), null, Shader.TileMode.CLAMP)
    val shine = Path().apply { moveTo(0f, 0f); lineTo(w * .78f, 0f); lineTo(w * .26f, h * .34f); lineTo(0f, h * .42f); close() }
    c.drawPath(shine, p)
}

/**
 * A dot display board. Each departure is a band of the grid: line, destination and time on the first text line,
 * platform and delay on the second (coarse lamp panels show one line). Seven-segment and LCD boards add digit modules
 * for the times.
 */
internal fun drawDotPanelBoard(c: Canvas, m: BoardPresentation, w: Float, h: Float, l: BoardLayout, headerAction: Boolean,
    corner: BoardScreenCorner? = null): Boolean {
    val style = dotStyle(m.design) ?: return false
    val bg = m.colors.background.toInt(); val ink = m.colors.foreground.toInt(); val signal = m.colors.accent.toInt()
    val rgb = m.design == BoardDesign.RGB_LED
    val disc = style == DotStyle.DISC
    val digits = m.design == BoardDesign.SEVEN_SEGMENT || m.design == BoardDesign.RETRO_LCD
    val lcd = style == DotStyle.LCD
    // Coarse cells (bulbs, flip discs) carry one text line per departure where the band is low, the others two.
    val coarse = style == DotStyle.BULB || style == DotStyle.DISC
    val rh = l.rowHeight - l.journeyLinkHeight
    val shownRows = m.rows.take(l.rows)
    val block = rgb || style == DotStyle.GAS
    // Build 161: the grid is as fine as the width needs to show a destination of about sixteen characters (with the
    // line, the delay and the time beside it); before, the row height alone set it, so on a phone with large type a
    // lamp or flip-dot board had room for five letters. Where two text lines fit at almost the same size, two it is.
    val lineNeed = ((shownRows.maxOfOrNull { MatrixFont.width(it.lineName) } ?: MatrixFont.width("RE42")) + if (block) 4 else 1)
        .coerceIn(MatrixFont.width("S1") + 1, MatrixFont.width("TB216") + 4)
    val clockNeed = if (digits) ceil(DIGIT_MODULE_CELLS * 2.84f).toInt() + 4 else MatrixFont.width("00:00") + 1
    val delayNeed = if (shownRows.any { (it.delay.minutes ?: 0) > 0 } && !digits) MatrixFont.width("+12") + 3 else 0
    val destNeed = MatrixFont.width(READABLE_DESTINATION)
    val inner = (w - 2 * l.padding - 4f).coerceAtLeast(20f)
    fun widthPitch(lines: Int) = inner / (lineNeed + 3 + destNeed + 3 + clockNeed + if (lines == 1) delayNeed else 0)
    val onlyOne = l.singleLine || m.isDesignPreview
    val single = (if (coarse && !onlyOne) rh / 12.5f else rh / 11f).let { min(it, widthPitch(1)) }
    val double = min(rh / 21f, widthPitch(2))
    val lines = when {
        onlyOne -> 1
        l.narrow -> 3
        coarse -> if (double >= single * .85f) 2 else 1
        else -> 2
    }
    // Build 162: detail lines need room for a whole character (and a little air) in the same grid.
    val noteCap = if (m.noteLines > 0 && l.journeyLinkHeight > 0f) l.journeyLinkHeight / m.noteLines / 10.6f else Float.MAX_VALUE
    val pitch = min(when (lines) { 1 -> single; 2 -> double; else -> rh / 31f }, noteCap).coerceAtLeast(.9f)
    val cellsPerRow = rh / pitch
    drawDotHousing(c, style, w, h, bg, signal)
    val edge = max(2f, l.padding * .45f)
    val cols = floor((w - 2 * edge) / pitch).toInt().coerceAtLeast(4)
    val gridRows = floor((h - 2 * edge) / pitch).toInt().coerceAtLeast(4)
    val panel = DotPanel(style, (w - cols * pitch) / 2f, (h - gridRows * pitch) / 2f, cols, gridRows, pitch,
        if (rgb) ink else signal, bg)
    panel.followCorners(w, h, corner)
    // Flip discs have one colour only; a monochrome LED or lamp dims its secondary text.
    fun dimmed(color: Int) = if (disc) color else ColorUtils.blendARGB(color, bg, if (lcd) .45f else .42f)
    val dim = dimmed(ink)
    val late = when { rgb -> 0xffffb02e.toInt(); disc -> ink; else -> signal }
    val cancelled = when { rgb -> 0xffff5a4a.toInt(); disc -> ink; else -> readableForeground(signal.toLong() and 0xffffffffL, m.colors.background).toInt() }
    fun lineColor(row: Departure) = if (rgb) ledColor(row.lineType.argb) else if (disc) ink else signal
    val firstCol = panel.col(l.padding + 2f)
    val lastCol = panel.col(w - l.padding - 2f)
    val actionCols = if (headerAction) ceil(28f / pitch).toInt() else 0
    val digitModules = ArrayList<RectF>()
    if (!m.isDesignPreview) {
        val titleRow = panel.row(l.padding + l.header / 2f) - MatrixFont.ROWS / 2
        panel.text(m.title, firstCol, titleRow, lastCol - firstCol - actionCols, if (rgb || disc) ink else signal)
        panel.record(c, titleRow, MatrixFont.ROWS)
    }
    val shown = m.rows.take(l.rows)
    if (shown.isEmpty()) {
        val row = panel.row(l.padding + l.header + 4f)
        panel.text(m.emptyMessage, firstCol, row, lastCol - firstCol, ink)
        panel.record(c, row, MatrixFont.ROWS)
    }
    val span = lastCol - firstCol
    val lineCols = min(span / 4, lineNeed)
    shown.forEachIndexed { index, row ->
        val y = l.padding + l.header + index * l.rowHeight
        val bandTop = panel.row(y)
        // The text lines stand in the middle of their band (a finer grid than the band leaves room above and below).
        val first = bandTop + when (lines) {
            1 -> ((cellsPerRow - MatrixFont.ROWS) / 2f).roundToInt()
            2 -> ((cellsPerRow - 19f) / 2f).roundToInt().coerceAtLeast(1)
            else -> 1
        }
        val off = row.delay.cancelled
        val clock = clockTime(row.time)
        val delay = row.delay.minutes?.takeIf { it > 0 && !off }?.let { "+$it" }
        val platform = row.platform?.let { platformName(it, row.lineType) }
        // The line: a lit block with dark figures on colour panels, plain characters elsewhere.
        fun line(col: Int, r: Int, span: Int) {
            if (rgb || style == DotStyle.GAS) {
                val used = min(span, panel.width(row.lineName) + 4)
                panel.block(col, r - 1, used, MatrixFont.ROWS + 1, lineColor(row))
                panel.text(row.lineName, col, r, used, 0, HardwareText.CENTER)
            } else panel.text(row.lineName, col, r, span, lineColor(row))
        }
        when (lines) {
            3 -> {
                line(firstCol, first, lineCols)
                platform?.let { panel.text(it, firstCol + lineCols + 3, first, span - lineCols - 3, dim) }
                panel.text(row.destination, firstCol, first + 10, span, ink)
                val used = panel.text(if (off) tr("Fällt aus") else clock, firstCol, first + 20, span, if (off) cancelled else signal)
                delay?.let { panel.text(it, firstCol + used + 4, first + 20, span - used - 4, late) }
                panel.record(c, first - 1, 31)
            }
            else -> {
                // Times: segment digits on 7-segment and LCD boards, dot characters elsewhere.
                val timeText = if (off) tr("Fällt aus") else clock
                val timeCols = if (digits && !off) {
                    val height = if (lines == 1) pitch * (MatrixFont.ROWS + 1) else pitch * DIGIT_MODULE_CELLS
                    val width = height * 2.84f + pitch * 2
                    val right = panel.x(lastCol)
                    // The module stands centred on the row's text (one line: on it; two lines: between them).
                    val middle = panel.y(first) + pitch * (if (lines == 1) MatrixFont.ROWS else 19) / 2f
                    val box = RectF(right - width, middle - height / 2f, right, middle + height / 2f)
                    digitModules += box
                    drawDigitModule(c, clock, box, signal, bg, lcd)
                    ceil(width / pitch).toInt() + 2
                } else max(panel.width(clock), panel.width(timeText)) + 1
                line(firstCol, first, lineCols)
                val destCol = firstCol + lineCols + 3
                // On one line the delay stands between destination and time.
                val delayCols = if (lines == 1 && delay != null && !digits) panel.width(delay) + 3 else 0
                val destSpan = lastCol - destCol - timeCols - 3 - delayCols
                val used = panel.text(row.destination, destCol, first, destSpan, ink)
                if (!(digits && !off)) panel.text(timeText, lastCol - timeCols, first, timeCols, if (off) cancelled else signal, HardwareText.END)
                if (lines == 2) {
                    // Build 161: beside a digit module the delay ends the second line, so the platform stops before it.
                    val delayRoom = if (digits && delay != null) panel.width(delay) + 3 else 0
                    platform?.let { panel.text(it, destCol, first + 10, destSpan - delayRoom, dim) }
                    delay?.let {
                        if (digits) panel.text(it, destCol + destSpan - panel.width(it), first + 10, panel.width(it) + 1, late, HardwareText.END)
                        else panel.text(it, lastCol - timeCols, first + 10, timeCols, late, HardwareText.END)
                    }
                    panel.record(c, first - 1, 10); panel.record(c, first + 10, 9)
                } else {
                    // One line: the platform follows the destination when it fits completely, the delay the time.
                    if (platform != null && used + 4 + panel.width(platform) <= destSpan) panel.text(platform, destCol + used + 4, first, destSpan - used - 4, dim)
                    if (delay != null && !digits) {
                        val dw = panel.width(delay)
                        panel.text(delay, lastCol - timeCols - dw - 2, first, dw + 1, late)
                    }
                    panel.record(c, first - 1, MatrixFont.ROWS + 1)
                }
            }
        }
        if (m.noteLines > 0 && l.journeyLinkHeight > 0f && !m.isDesignPreview) {
            // Build 162: the detail lines of the overview's screen view, written into the same cells.
            val lineHeight = l.journeyLinkHeight / m.noteLines
            val cells = lineHeight / pitch
            val picto = if (rgb) ink else signal
            fun label(type: LineType) = if (rgb) ledColor(type.argb) else if (disc) ink else signal
            m.notes.getOrNull(index)?.take(m.noteLines)?.forEachIndexed { k, note ->
                val noteRow = panel.row(y + rh + lineHeight * k) + ((cells - MatrixFont.CAP) / 2f).toInt().coerceAtLeast(1)
                val endCols = if (note.end.isEmpty()) 0 else min(panel.notesWidth(note.end), span * 3 / 5)
                if (endCols > 0) panel.notes(note.end, lastCol - endCols, noteRow, endCols, ink, dim, picto, ::label)
                panel.notes(note.start, firstCol, noteRow, span - endCols - if (endCols > 0) 5 else 0, ink, dim, picto, ::label)
                panel.record(c, noteRow - 1, MatrixFont.ROWS + 1)
            }
        } else if (row.journey != null && l.journeyLinkHeight > 0f && !m.isDesignPreview) {
            val linkRow = panel.row(y + rh)
            panel.text(tr("Zeitstrahl öffnen"), firstCol, linkRow, span, signal)
        }
    }
    if (!m.isDesignPreview && l.footer > 0) {
        val footRow = panel.row(h - l.padding - l.footer / 2f) - MatrixFont.ROWS / 2
        panel.text(m.caption, firstCol, footRow, span - actionCols, dim)
        panel.record(c, footRow, MatrixFont.ROWS)
    }
    if (headerAction) {
        val col = lastCol - 2; val row0 = panel.row(l.padding + l.header / 2f) - 3
        for (k in 0..2) { panel.set(col, row0 + k * 3, if (rgb || disc) ink else signal); panel.set(col, row0 + k * 3 + 1, if (rgb || disc) ink else signal) }
    }
    // LED digit modules sit in their own window; liquid-crystal digits are part of the same glass.
    panel.draw(c, c.width / w, if (lcd) emptyList() else digitModules)
    drawDotGlass(c, style, w, h, signal)
    BoardTickerRecorder.glass(c) { drawDotGlass(it, style, w, h, signal) }
    return true
}

/** Columns one detail piece takes in the matrix font (a line label has a lit margin of two on each side). */
private fun noteCols(note: BoardNote): Int = when (note) {
    is BoardNote.Words -> MatrixFont.width(note.text.trim())
    is BoardNote.Picto -> MatrixFont.glyph(note.pictogram.glyph).width
    is BoardNote.Line -> MatrixFont.width(note.name.trim()) + 4
    BoardNote.Arrow -> MatrixFont.glyph('→').width
}

/** Columns a detail line needs: two between the pieces of a group, four between groups. */
internal fun DotPanel.notesWidth(notes: List<BoardNote>): Int {
    val groups = notes.noteGroups()
    return groups.sumOf { g -> g.sumOf(::noteCols) + 2 * (g.size - 1) } + 4 * (groups.size - 1).coerceAtLeast(0)
}

/**
 * Build 162 · a detail line in the panel's own cells: pictograms and arrows as dot glyphs, lines as small inverted
 * labels. Groups that no longer fit are left out; the words of the last one are shortened. Returns the columns used.
 */
internal fun DotPanel.notes(notes: List<BoardNote>, col: Int, row: Int, span: Int, ink: Int, dim: Int, picto: Int,
    label: (LineType) -> Int): Int {
    var at = col
    val end = col + span
    notes.noteGroups().forEachIndexed { index, group ->
        if (index > 0) at += 4
        // A group starts only where its pictograms, arrows and labels fit (its words may be shortened).
        val fixed = group.filter { it !is BoardNote.Words }.sumOf(::noteCols) + 2 * (group.size - 1) +
            if (group.any { it is BoardNote.Words }) 8 else 0
        if (at + fixed > end) return at - col
        group.forEachIndexed { k, note ->
            if (k > 0) at += 2
            val room = end - at
            val need = noteCols(note)
            if (room < 3 || (note !is BoardNote.Words && need > room)) return at - col
            when (note) {
                is BoardNote.Words -> at += text(MatrixFont.fit(note.text, room), at, row, room, ink)
                is BoardNote.Picto -> at += text(note.pictogram.glyph.toString(), at, row, need, picto)
                is BoardNote.Line -> {
                    block(at, row - 1, need, MatrixFont.CAP + 2, label(note.type))
                    text(note.name.trim(), at, row, need, 0, HardwareText.CENTER)
                    at += need
                }
                BoardNote.Arrow -> at += text("→", at, row, need, dim)
            }
        }
    }
    return at - col
}

/** Height of a digit module beside two text lines, in cells (the text's capitals are seven). */
private const val DIGIT_MODULE_CELLS = 15f

/** A destination the board should show without shortening on any phone (sixteen characters of the matrix font). */
private const val READABLE_DESTINATION = "Haltern am See B"

/** A digit module (7-segment LED or LCD) set into the panel, recorded for the segment transition. */
private fun drawDigitModule(c: Canvas, value: String, box: RectF, color: Int, background: Int, lcd: Boolean) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    if (!lcd) {
        // A smoked window in front of the LED digits.
        p.color = ColorUtils.blendARGB(background, Color.BLACK, .45f); c.drawRoundRect(box, 2f, 2f, p)
        p.color = ColorUtils.blendARGB(background, color, .06f); c.drawRoundRect(box.left + .6f, box.top + .6f, box.right - .6f, box.bottom - .6f, 2f, 2f, p)
    }
    val height = box.height() * .84f
    val width = height * 2.84f
    val x = box.right - width - (box.width() - width) / 2f; val y = box.centerY() - height / 2f
    if (lcd) {
        // Liquid-crystal digits cast their shadow onto the reflector behind the glass.
        drawDisplayDigits(c, value, x + height * .04f, y + height * .05f, height, ColorUtils.setAlphaComponent(color, 70), true)
    }
    drawDisplayDigits(c, value, x, y, height, color, lcd)
    if (BoardCellRecorder.recording) BoardCellRecorder.record(c, BoardCellKind.SEGMENT, box.left, box.top, box.right, box.bottom,
        technology = if (lcd) BoardDisplayTechnology.REFLECTIVE_LCD else BoardDisplayTechnology.SEGMENT_LED)
}
