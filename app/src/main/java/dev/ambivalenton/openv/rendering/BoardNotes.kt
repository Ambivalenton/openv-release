// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import dev.ambivalenton.openv.data.model.BoardDesign
import dev.ambivalenton.openv.data.model.BoardDisplayTechnology
import dev.ambivalenton.openv.data.model.LineType
import kotlin.math.max
import kotlin.math.min

/**
 * Build 162 · a pictogram of a display's detail line. Dot displays write it with their own cells ([glyph] in the matrix
 * font), pixel screens as blocks, modern screens as a drawn symbol; sixteen-segment modules, which cannot draw it,
 * write [segmentWord] instead.
 */
enum class BoardPictogram(val glyph: Char, val segmentWord: String) {
    STOP('', "AB"), WALK('', "FUSS"), WAIT('', "WARTEN"), TRANSFER('', "UMST"),
    DURATION('', "DAUER"), ARRIVAL('', "AN"), TRAIN('', "ZUG"), TRAM('', "TRAM"),
    BUS('', "BUS"), FERRY('', "FAEHRE"), SUN('', ""), CLOUD('', ""), RAIN('', "REGEN"),
    SNOW('', "SCHNEE"), THUNDER('', "GEWITTER"), FOG('', "NEBEL");

    companion object {
        fun of(type: LineType): BoardPictogram = when (type) {
            LineType.BUS -> BUS
            LineType.TRAM -> TRAM
            LineType.FERRY -> FERRY
            LineType.WALK -> WALK
            else -> TRAIN
        }
    }
}

/** Build 162 · one piece of a detail line. */
sealed interface BoardNote {
    /** Plain words or figures ("4 min", "14:52"). */
    data class Words(val text: String) : BoardNote
    /** A pictogram. */
    data class Picto(val pictogram: BoardPictogram) : BoardNote
    /** A line as a small label (inverted on dot displays, in the line's colour on screens). */
    data class Line(val name: String, val type: LineType) : BoardNote
    /** The step to the next part of the way. */
    data object Arrow : BoardNote
}

/** Build 162 · one detail line: [start] from the left, [end] flush right (on one line, the key figures follow the way). */
data class BoardNoteLine(val start: List<BoardNote>, val end: List<BoardNote> = emptyList()) {
    val isEmpty: Boolean get() = start.isEmpty() && end.isEmpty()
}

/**
 * Groups of a detail line, kept together when the line is shortened: a pictogram belongs to what follows it, and an
 * arrow to the part of the way it points at (a shortened line never ends in an arrow).
 */
internal fun List<BoardNote>.noteGroups(): List<List<BoardNote>> {
    val groups = ArrayList<MutableList<BoardNote>>()
    var open = false
    forEach { note ->
        if (open) groups.last() += note else groups += mutableListOf(note)
        open = note is BoardNote.Picto || note is BoardNote.Arrow
    }
    return groups
}

/**
 * Detail lines on displays that are not dot panels: sixteen-segment modules write words, pixel screens (DOS,
 * Teletext and other square boards) set pictograms as blocks, modern screens draw them as symbols and labels.
 */
internal fun drawBoardNotes(canvas: Canvas, model: BoardPresentation, width: Float, layout: BoardLayout, fontScale: Float) {
    if (model.noteLines <= 0 || model.notes.isEmpty() || layout.journeyLinkHeight <= 0f || model.isDesignPreview) return
    if (dotStyle(model.design) != null) return
    val lineHeight = layout.journeyLinkHeight / model.noteLines
    val bg = model.colors.background.toInt(); val ink = model.colors.foreground.toInt(); val accent = model.colors.accent.toInt()
    val dim = ColorUtils.blendARGB(ink, bg, .3f)
    val segments = hardwareTechnology(model.design) == BoardDisplayTechnology.SEGMENT_LED
    val pixel = model.design in pixelNoteBoards
    val face = model.typeface ?: model.themeTypeface ?: if (pixel) Typeface.MONOSPACE else Typeface.create("sans-serif-condensed", Typeface.NORMAL)
    val hardware = hardwareTechnology(model.design)?.let { HardwareText(canvas, it, bg, face) }
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = min(lineHeight * .62f, 11f * fontScale.coerceIn(1f, 2f)) }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    val size = paint.textSize
    val gap = size * .45f
    val left = layout.padding + 4f
    val right = width - layout.padding - 4f

    fun segmentText(notes: List<BoardNote>) = notes.joinToString(" ") { note ->
        when (note) {
            is BoardNote.Words -> note.text.replace("°", "'")
            is BoardNote.Picto -> note.pictogram.segmentWord
            is BoardNote.Line -> note.name
            BoardNote.Arrow -> ">"
        }
    }.replace(Regex(" +"), " ").trim()

    fun noteWidth(note: BoardNote): Float = when (note) {
        is BoardNote.Words -> paint.measureText(note.text)
        is BoardNote.Picto -> size * if (pixel) MatrixFont.glyph(note.pictogram.glyph).width / 7f * 1.05f else 1.1f
        is BoardNote.Line -> paint.measureText(note.name) + size * .7f
        BoardNote.Arrow -> size * .9f
    }

    fun groupWidth(group: List<BoardNote>) = group.sumOf { noteWidth(it).toDouble() }.toFloat() + gap * .5f * (group.size - 1)
    fun notesWidth(notes: List<BoardNote>): Float {
        val groups = notes.noteGroups()
        return groups.sumOf { groupWidth(it).toDouble() }.toFloat() + gap * (groups.size - 1).coerceAtLeast(0)
    }

    fun drawNote(note: BoardNote, x: Float, cy: Float, room: Float): Float {
        when (note) {
            is BoardNote.Words -> {
                paint.color = ink
                val shown = TextUtils.ellipsize(note.text, paint, room, TextUtils.TruncateAt.END).toString()
                canvas.drawText(shown, x, cy - (paint.fontMetrics.ascent + paint.fontMetrics.descent) / 2f, paint)
                return paint.measureText(shown)
            }
            is BoardNote.Picto -> {
                val w = noteWidth(note)
                if (pixel) drawPixelPictogram(canvas, note.pictogram, x, cy, size, accent)
                else drawPictogram(canvas, note.pictogram, x + w / 2f, cy, size, accent)
                return w
            }
            is BoardNote.Line -> {
                val w = min(noteWidth(note), room)
                val color = if (pixel) accent else (note.type.argb and 0xffffffffL).toInt()
                fill.color = color
                val h = size * 1.25f
                val r = if (pixel) 0f else h / 2f
                canvas.drawRoundRect(RectF(x, cy - h / 2f, x + w, cy + h / 2f), r, r, fill)
                val label = TextPaint(paint).apply {
                    this.color = if (pixel) bg else (note.type.contentArgb and 0xffffffffL).toInt()
                    typeface = Typeface.create(face, Typeface.BOLD); textAlign = Paint.Align.CENTER
                }
                val shown = TextUtils.ellipsize(note.name, label, w - size * .4f, TextUtils.TruncateAt.END).toString()
                canvas.drawText(shown, x + w / 2f, cy - (label.fontMetrics.ascent + label.fontMetrics.descent) / 2f, label)
                return w
            }
            BoardNote.Arrow -> {
                val w = noteWidth(note)
                if (pixel) drawPixelGlyph(canvas, '→', x, cy, size, dim)
                else drawArrow(canvas, x, cy, w, size, dim)
                return w
            }
        }
    }

    /** Draws [notes] from [x]; whole groups that no longer fit are left out, the last one shortened. */
    fun drawNotes(notes: List<BoardNote>, x: Float, cy: Float, room: Float) {
        var at = x
        val end = x + room
        notes.noteGroups().forEachIndexed { index, group ->
            if (index > 0) at += gap
            // A group starts only where its pictograms, arrows and labels fit (its words may be shortened).
            val fixed = group.filter { it !is BoardNote.Words }.sumOf { noteWidth(it).toDouble() }.toFloat() +
                gap * .5f * (group.size - 1) + if (group.any { it is BoardNote.Words }) size * 1.5f else 0f
            if (at + fixed > end) return
            group.forEachIndexed { k, note ->
                if (k > 0) at += gap * .5f
                if (at >= end - size * .5f) return
                at += drawNote(note, at, cy, end - at)
            }
        }
    }

    model.rows.take(layout.rows).forEachIndexed { index, _ ->
        val lines = model.notes.getOrNull(index) ?: return@forEachIndexed
        val top = layout.padding + layout.header + index * layout.rowHeight + layout.rowHeight - layout.journeyLinkHeight
        lines.take(model.noteLines).forEachIndexed { k, line ->
            val cy = top + lineHeight * (k + .5f)
            if (segments && hardware != null) {
                val endText = segmentText(line.end)
                val endWidth = if (endText.isEmpty()) 0f else hardware.width(endText, size, lineHeight * .8f) + gap
                hardware.draw(segmentText(line.start), left, cy, right - left - endWidth, size, lineHeight * .8f, dim)
                if (endText.isNotEmpty()) hardware.draw(endText, left, cy, right - left, size, lineHeight * .8f, ink, align = HardwareText.END)
                return@forEachIndexed
            }
            val endWidth = if (line.end.isEmpty()) 0f else min(notesWidth(line.end), (right - left) * .6f)
            if (line.end.isNotEmpty()) drawNotes(line.end, right - endWidth, cy, endWidth)
            drawNotes(line.start, left, cy, right - left - endWidth - if (line.end.isEmpty()) 0f else gap * 2)
        }
    }
}

/** Boards whose screens are made of square pixels: their pictograms are blocks, their labels sharp-cornered. */
private val pixelNoteBoards = setOf(BoardDesign.DOS, BoardDesign.TELETEXT, BoardDesign.RETRO_CRT, BoardDesign.CYBERPUNK)

/** A character of the matrix font as square pixels, [size] tall at cap height. */
private fun drawPixelGlyph(c: Canvas, ch: Char, x: Float, cy: Float, size: Float, color: Int) {
    val glyph = MatrixFont.glyph(ch)
    val cell = size * 1.05f / MatrixFont.CAP
    val top = cy - cell * MatrixFont.CAP / 2f
    val p = Paint().apply { this.color = color }
    for (row in 0 until MatrixFont.ROWS) for (col in 0 until glyph.width) if (glyph.lit(row, col))
        c.drawRect(x + col * cell, top + row * cell, x + (col + 1) * cell - cell * .08f, top + (row + 1) * cell - cell * .08f, p)
}

private fun drawPixelPictogram(c: Canvas, pictogram: BoardPictogram, x: Float, cy: Float, size: Float, color: Int) =
    drawPixelGlyph(c, pictogram.glyph, x, cy, size, color)

/** A slim arrow between two parts of the way. */
private fun drawArrow(c: Canvas, x: Float, cy: Float, width: Float, size: Float, color: Int) {
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = max(1f, size * .1f); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    val l = x + width * .12f; val r = x + width * .88f; val head = size * .26f
    c.drawLine(l, cy, r, cy, p)
    c.drawPath(Path().apply { moveTo(r - head, cy - head); lineTo(r, cy); lineTo(r - head, cy + head) }, p)
}

/**
 * Build 162 · the pictograms as modern symbols, centred at ([cx], [cy]) and about [size] tall: simple strokes and
 * fills in one colour, like the symbols of current passenger information screens.
 */
internal fun drawPictogram(c: Canvas, pictogram: BoardPictogram, cx: Float, cy: Float, size: Float, color: Int) {
    val s = size * .5f
    val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color; style = Paint.Style.STROKE; strokeWidth = max(1f, size * .11f); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
    fun cloud(dy: Float) {
        c.drawCircle(cx - s * .42f, cy + dy + s * .05f, s * .32f, fill)
        c.drawCircle(cx + s * .05f, cy + dy - s * .18f, s * .45f, fill)
        c.drawCircle(cx + s * .5f, cy + dy + s * .08f, s * .3f, fill)
        c.drawRoundRect(RectF(cx - s * .74f, cy + dy + s * .02f, cx + s * .8f, cy + dy + s * .38f), s * .18f, s * .18f, fill)
    }
    when (pictogram) {
        BoardPictogram.STOP -> {
            c.drawCircle(cx, cy - s * .25f, s * .62f, stroke)
            c.drawLine(cx, cy + s * .37f, cx, cy + s, stroke)
            val h = s * .3f
            c.drawLine(cx - h * .7f, cy - s * .25f - h, cx - h * .7f, cy - s * .25f + h, stroke)
            c.drawLine(cx + h * .7f, cy - s * .25f - h, cx + h * .7f, cy - s * .25f + h, stroke)
            c.drawLine(cx - h * .7f, cy - s * .25f, cx + h * .7f, cy - s * .25f, stroke)
        }
        BoardPictogram.WALK -> {
            c.drawCircle(cx + s * .12f, cy - s * .78f, s * .2f, fill)
            c.drawLine(cx + s * .05f, cy - s * .45f, cx - s * .1f, cy + s * .2f, stroke)
            c.drawLine(cx - s * .1f, cy + s * .2f, cx - s * .45f, cy + s, stroke)
            c.drawLine(cx - s * .1f, cy + s * .2f, cx + s * .35f, cy + s * .55f, stroke)
            c.drawLine(cx + s * .35f, cy + s * .55f, cx + s * .3f, cy + s, stroke)
            c.drawLine(cx + s * .02f, cy - s * .3f, cx - s * .45f, cy - s * .05f, stroke)
            c.drawLine(cx + s * .02f, cy - s * .3f, cx + s * .45f, cy - s * .05f, stroke)
        }
        BoardPictogram.WAIT -> {
            val w = s * .55f
            c.drawLine(cx - w, cy - s * .9f, cx + w, cy - s * .9f, stroke)
            c.drawLine(cx - w, cy + s * .9f, cx + w, cy + s * .9f, stroke)
            c.drawPath(Path().apply {
                moveTo(cx - w * .8f, cy - s * .9f); lineTo(cx + w * .8f, cy - s * .9f); lineTo(cx, cy)
                lineTo(cx + w * .8f, cy + s * .9f); lineTo(cx - w * .8f, cy + s * .9f); lineTo(cx, cy); close()
            }, stroke)
            c.drawPath(Path().apply { moveTo(cx - w * .5f, cy + s * .85f); lineTo(cx + w * .5f, cy + s * .85f); lineTo(cx, cy + s * .35f); close() }, fill)
        }
        BoardPictogram.TRANSFER -> {
            val head = s * .32f
            c.drawLine(cx - s * .8f, cy - s * .38f, cx + s * .8f, cy - s * .38f, stroke)
            c.drawPath(Path().apply { moveTo(cx + s * .8f - head, cy - s * .38f - head); lineTo(cx + s * .8f, cy - s * .38f); lineTo(cx + s * .8f - head, cy - s * .38f + head) }, stroke)
            c.drawLine(cx - s * .8f, cy + s * .38f, cx + s * .8f, cy + s * .38f, stroke)
            c.drawPath(Path().apply { moveTo(cx - s * .8f + head, cy + s * .38f - head); lineTo(cx - s * .8f, cy + s * .38f); lineTo(cx - s * .8f + head, cy + s * .38f + head) }, stroke)
        }
        BoardPictogram.DURATION -> {
            c.drawCircle(cx, cy, s * .85f, stroke)
            c.drawLine(cx, cy, cx, cy - s * .5f, stroke)
            c.drawLine(cx, cy, cx + s * .38f, cy + s * .2f, stroke)
        }
        BoardPictogram.ARRIVAL -> {
            c.drawLine(cx - s * .5f, cy - s * .9f, cx - s * .5f, cy + s * .95f, stroke)
            c.drawPath(Path().apply {
                moveTo(cx - s * .5f, cy - s * .9f); lineTo(cx + s * .75f, cy - s * .6f); lineTo(cx - s * .5f, cy - s * .2f); close()
            }, fill)
        }
        BoardPictogram.TRAIN, BoardPictogram.TRAM -> {
            val body = RectF(cx - s * .62f, cy - s * .62f, cx + s * .62f, cy + s * .55f)
            c.drawRoundRect(body, s * .28f, s * .28f, fill)
            // Windscreen and lamps in a darker shade of the symbol, readable on any screen colour.
            stroke.strokeWidth = max(1f, size * .07f)
            val window = Paint(stroke).apply { this.color = ColorUtils.blendARGB(color, 0xff000000.toInt(), .55f) }
            c.drawRoundRect(RectF(cx - s * .42f, cy - s * .42f, cx + s * .42f, cy - s * .02f), s * .08f, s * .08f, window)
            c.drawCircle(cx - s * .32f, cy + s * .28f, s * .08f, window); c.drawCircle(cx + s * .32f, cy + s * .28f, s * .08f, window)
            stroke.strokeWidth = max(1f, size * .1f)
            c.drawLine(cx - s * .35f, cy + s * .62f, cx - s * .6f, cy + s, stroke)
            c.drawLine(cx + s * .35f, cy + s * .62f, cx + s * .6f, cy + s, stroke)
            if (pictogram == BoardPictogram.TRAM) {
                c.drawLine(cx, cy - s * .62f, cx, cy - s * .82f, stroke)
                c.drawLine(cx - s * .35f, cy - s * .95f, cx + s * .35f, cy - s * .82f, stroke)
            }
        }
        BoardPictogram.BUS -> {
            c.drawRoundRect(RectF(cx - s * .9f, cy - s * .6f, cx + s * .9f, cy + s * .4f), s * .2f, s * .2f, fill)
            val window = Paint(stroke).apply { strokeWidth = max(1f, size * .07f); this.color = ColorUtils.blendARGB(color, 0xff000000.toInt(), .55f) }
            c.drawLine(cx - s * .7f, cy - s * .25f, cx + s * .55f, cy - s * .25f, window)
            c.drawCircle(cx - s * .5f, cy + s * .55f, s * .2f, fill); c.drawCircle(cx + s * .5f, cy + s * .55f, s * .2f, fill)
        }
        BoardPictogram.FERRY -> {
            c.drawPath(Path().apply {
                moveTo(cx - s * .95f, cy + s * .1f); lineTo(cx + s * .95f, cy + s * .1f); lineTo(cx + s * .6f, cy + s * .65f)
                lineTo(cx - s * .6f, cy + s * .65f); close()
            }, fill)
            c.drawRect(cx - s * .35f, cy - s * .45f, cx + s * .3f, cy + s * .1f, fill)
            c.drawLine(cx - s * .9f, cy + s * .92f, cx + s * .9f, cy + s * .92f, stroke)
        }
        BoardPictogram.SUN -> {
            c.drawCircle(cx, cy, s * .42f, fill)
            for (k in 0 until 8) {
                val a = Math.toRadians(k * 45.0)
                val ca = kotlin.math.cos(a).toFloat(); val sa = kotlin.math.sin(a).toFloat()
                c.drawLine(cx + ca * s * .66f, cy + sa * s * .66f, cx + ca * s * .95f, cy + sa * s * .95f, stroke)
            }
        }
        BoardPictogram.CLOUD -> cloud(0f)
        BoardPictogram.RAIN, BoardPictogram.SNOW, BoardPictogram.THUNDER -> {
            cloud(-s * .4f)
            when (pictogram) {
                BoardPictogram.RAIN -> for (k in -1..1) c.drawLine(cx + k * s * .4f, cy + s * .25f, cx + k * s * .4f - s * .12f, cy + s * .7f, stroke)
                BoardPictogram.SNOW -> for (k in -1..1) c.drawCircle(cx + k * s * .42f, cy + s * .5f + (k and 1) * s * .2f, s * .11f, fill)
                else -> c.drawPath(Path().apply {
                    moveTo(cx + s * .1f, cy + s * .05f); lineTo(cx - s * .2f, cy + s * .5f); lineTo(cx + s * .05f, cy + s * .5f)
                    lineTo(cx - s * .12f, cy + s * .98f); lineTo(cx + s * .32f, cy + s * .38f); lineTo(cx + s * .06f, cy + s * .38f); close()
                }, fill)
            }
        }
        BoardPictogram.FOG -> for (k in -1..1) c.drawLine(cx - s * (.85f - (k and 1) * .15f), cy + k * s * .45f, cx + s * .85f, cy + k * s * .45f, stroke)
    }
}
