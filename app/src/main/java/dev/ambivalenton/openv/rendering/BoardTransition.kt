// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.core.graphics.ColorUtils
import dev.ambivalenton.openv.data.model.BoardDesign
import dev.ambivalenton.openv.data.model.BoardDisplayTechnology
import kotlin.math.*

/**
 * Build 159 · how the text of a board changes, true to the display it imitates:
 * flaps fall, segments go out and light up, LED rows step upwards, discs turn, e-paper flashes,
 * a CRT beam writes, teletext builds up line by line, a terminal types and modern screens let the
 * rows glide in on a spring.
 */
enum class BoardMotion { FLAP, SEGMENT, VFD, LCD, NIXIE, LED_ROLL, FLIP_DOT, E_INK, CRT, TELETEXT, TERMINAL, SLIDE, ROLL }

/** The motion of a whole board, from its design or the display technology of its theme. */
fun boardMotion(model: BoardPresentation): BoardMotion = when (model.design) {
    BoardDesign.SPLIT_FLAP -> BoardMotion.FLAP
    BoardDesign.SEVEN_SEGMENT -> BoardMotion.SEGMENT
    BoardDesign.RETRO_LCD -> BoardMotion.LCD
    BoardDesign.NIXIE -> BoardMotion.NIXIE
    BoardDesign.DOT_MATRIX, BoardDesign.MODERN_MATRIX -> BoardMotion.LED_ROLL
    BoardDesign.FLIP_DOT -> BoardMotion.FLIP_DOT
    BoardDesign.E_PAPER -> BoardMotion.E_INK
    BoardDesign.RETRO_CRT, BoardDesign.CYBERPUNK -> BoardMotion.CRT
    BoardDesign.TELETEXT -> BoardMotion.TELETEXT
    BoardDesign.DOS -> BoardMotion.TERMINAL
    // Build 160: vacuum fluorescent and lamp cells fade (filament and gas glow), 16 segments switch, LED and plasma
    // step, colour e-paper flashes.
    BoardDesign.VFD, BoardDesign.LAMP_MATRIX, BoardDesign.PLASMA -> BoardMotion.VFD
    BoardDesign.SIXTEEN_SEGMENT -> BoardMotion.SEGMENT
    BoardDesign.RGB_LED -> BoardMotion.LED_ROLL
    BoardDesign.COLOR_E_PAPER -> BoardMotion.E_INK
    // A rollsign winds its film until the next destination stands in the window.
    BoardDesign.TRAM_ROLLSIGN -> BoardMotion.ROLL
    BoardDesign.APP_THEME -> boardMotion(model.resolvedDisplay())
    else -> BoardMotion.SLIDE
}

fun technologyMotion(technology: BoardDisplayTechnology): BoardMotion = when (technology) {
    BoardDisplayTechnology.SPLIT_FLAP -> BoardMotion.FLAP
    BoardDisplayTechnology.SEGMENT_LED -> BoardMotion.SEGMENT
    BoardDisplayTechnology.VFD, BoardDisplayTechnology.LAMP -> BoardMotion.VFD
    BoardDisplayTechnology.REFLECTIVE_LCD, BoardDisplayTechnology.TFT_LCD -> BoardMotion.LCD
    BoardDisplayTechnology.NIXIE -> BoardMotion.NIXIE
    BoardDisplayTechnology.LED_MATRIX -> BoardMotion.LED_ROLL
    BoardDisplayTechnology.PLASMA -> BoardMotion.VFD
    BoardDisplayTechnology.FLIP_DOT -> BoardMotion.FLIP_DOT
    BoardDisplayTechnology.E_INK -> BoardMotion.E_INK
    BoardDisplayTechnology.MONO_CRT, BoardDisplayTechnology.COLOR_CRT -> BoardMotion.CRT
    BoardDisplayTechnology.OLED, BoardDisplayTechnology.MICRO_LED -> BoardMotion.SLIDE
}

/** One rendered state of the board: the picture, the cells drawn into it and what may change between two. */
class BoardFrame(
    val bitmap: Bitmap,
    val cells: List<BoardCell>,
    val motion: BoardMotion,
    /** Design, size and surface: two frames with different identities are swapped without a transition. */
    val identity: Any,
    val ink: Int,
    val background: Int,
    /** Build 160: where the rows lie in the picture (pixels): top of the first row, its pitch and how many rows show. */
    val rowTop: Float = 0f,
    val rowPitch: Float = 0f,
    val rowCount: Int = 0,
)

/**
 * Build 160 · the rows of two boards of the same layout (pure, unit-tested). A row shown before and after changes
 * in place, all of them together (a real board does not rebuild line by line); rows that only the new board has
 * build up after them, one after another; rows that only the old board had go out with the others.
 */
internal class RowSlots(private val top: Float, private val pitch: Float, val before: Int, val after: Int) {
    /** The row a band from [t] to [b] belongs to, or -1 for the heading, the caption and the margins. */
    fun slot(t: Float, b: Float): Int {
        if (pitch <= 0f) return -1
        val mid = (t + b) / 2f
        if (mid < top) return -1
        val s = floor((mid - top) / pitch).toInt()
        return if (s >= max(before, after)) -1 else s
    }
    /** Place of a newly shown row among the new rows (0 = the first new one), or -1. */
    fun arrival(slot: Int): Int = if (slot in before until after) slot - before else -1
    /** Borders between rows that lie inside [t]..[b] (pixels), so a band is cut into one piece per row. */
    fun borders(t: Int, b: Int): List<Int> {
        if (pitch <= 0f) return emptyList()
        return (0..max(before, after)).map { (top + it * pitch).roundToInt() }.filter { it > t + 2 && it < b - 2 }
    }
    companion object {
        /** Slots of two frames, or null when their rows do not lie in the same places. */
        fun of(old: BoardFrame, new: BoardFrame): RowSlots? =
            if (new.rowPitch > 0f && abs(old.rowPitch - new.rowPitch) < .5f && abs(old.rowTop - new.rowTop) < .5f)
                RowSlots(new.rowTop, new.rowPitch, old.rowCount, new.rowCount) else null
    }
}

/**
 * Build 165 · a message ("Verbindungen werden gesucht …") gives way to rows or the other way round: the board shows
 * the new picture at once (pure, unit-tested). The message and the rows lie across each other, so a change band by
 * band left pieces of the message standing between the new rows.
 */
internal fun messageSwap(old: BoardFrame, new: BoardFrame): Boolean =
    old.rowPitch > 0f && new.rowPitch > 0f && (old.rowCount == 0) != (new.rowCount == 0)

/** A face of a flap: the rectangle at [left]/[top] (cell size) of the old (0) or new (1) picture. */
data class FlapFace(val image: Int, val left: Int, val top: Int)

/** One part of the board that changes, with its own start and length (milliseconds). */
class TransitionUnit(
    val motion: BoardMotion,
    val left: Int, val top: Int, val right: Int, val bottom: Int,
    val start: Float,
    val duration: Float,
    val hinge: Float = (top + bottom) / 2f,
    val pitch: Float = 0f,
    /** FLAP: old face, the faces it passes on the drum, new face. */
    val faces: List<FlapFace> = emptyList(),
    /** FLIP_DOT: per column the rows whose disc turns. */
    val dots: Map<Int, IntArray> = emptyMap(),
    /** Colour behind a gliding row (SLIDE, TERMINAL). */
    val fill: Int = 0,
) {
    val width get() = right - left
    val height get() = bottom - top
}

class TransitionPlan(
    val units: List<TransitionUnit>,
    val total: Float,
    /** Segments lit in both pictures (DARKEN on light-on-dark displays, LIGHTEN on paper-like ones). */
    val common: Bitmap?,
    val darkScreen: Boolean,
    val ink: Int,
    val background: Int,
    /** Build 160: the screen without the text of the gliding rows – what shows between the old and the new text. */
    val plate: Bitmap? = null,
)

/** Longest transition; a busier board starts its cells closer together instead of taking longer. */
const val BOARD_TRANSITION_MAX_MILLIS = 2_200f
/** Characters of a split-flap drum in their mechanical order. */
const val FLAP_DRUM = " ABCDEFGHIJKLMNOPQRSTUVWXYZÄÖÜ0123456789.:-/+()"
private const val BLOCK = 4

/**
 * Plans the transition from [old] to [new] (off the main thread): which cells and rows changed –
 * compared pixel by pixel – and how and when each of them moves. Null when nothing visible changed or
 * the two frames cannot be compared (other design or size).
 */
fun planBoardTransition(old: BoardFrame, new: BoardFrame): TransitionPlan? {
    if (old.identity != new.identity || old.bitmap.width != new.bitmap.width || old.bitmap.height != new.bitmap.height) return null
    if (messageSwap(old, new)) return null
    val w = new.bitmap.width; val h = new.bitmap.height
    val grid = changedBlocks(old.bitmap, new.bitmap) ?: return null
    val cols = (w + BLOCK - 1) / BLOCK; val rows = (h + BLOCK - 1) / BLOCK
    fun changed(l: Float, t: Float, r: Float, b: Float): Boolean {
        val c0 = (l / BLOCK).toInt().coerceIn(0, cols - 1); val c1 = ((r - 1) / BLOCK).toInt().coerceIn(0, cols - 1)
        val r0 = (t / BLOCK).toInt().coerceIn(0, rows - 1); val r1 = ((b - 1) / BLOCK).toInt().coerceIn(0, rows - 1)
        for (y in r0..r1) for (x in c0..c1) if (grid[y * cols + x]) return true
        return false
    }
    val covered = BooleanArray(grid.size)
    fun cover(l: Float, t: Float, r: Float, b: Float) {
        val c0 = (l / BLOCK).toInt().coerceIn(0, cols - 1); val c1 = ((r - 1) / BLOCK).toInt().coerceIn(0, cols - 1)
        val r0 = (t / BLOCK).toInt().coerceIn(0, rows - 1); val r1 = ((b - 1) / BLOCK).toInt().coerceIn(0, rows - 1)
        for (y in r0..r1) for (x in c0..c1) covered[y * cols + x] = true
    }
    // Cells of both pictures, the same place counted once (a cell may exist in one picture only).
    fun place(c: BoardCell) = "${c.kind}:${c.left.roundToInt()}:${c.top.roundToInt()}:${c.right.roundToInt()}:${c.bottom.roundToInt()}"
    val oldCells = old.cells.associateBy(::place)
    val newCells = new.cells.associateBy(::place)
    val places = (new.cells.map(::place) + old.cells.map(::place)).distinct()
    val units = ArrayList<TransitionUnit>()
    val slots = RowSlots.of(old, new)
    // Build 160: rows shown before and after change together; only new rows follow, one after another.
    fun begin(t: Float, b: Float, within: Float): Float {
        val arriving = slots?.let { it.arrival(it.slot(t, b)) } ?: -1
        return if (arriving < 0) within else ARRIVE_DELAY_MILLIS + arriving * ARRIVE_STEP_MILLIS + within
    }
    val donors = (new.cells.map { 1 to it } + old.cells.map { 0 to it }).filter { it.second.kind == BoardCellKind.FLAP }
    for (key in places) {
        val cell = newCells[key] ?: oldCells[key] ?: continue
        val l = cell.left.coerceIn(0f, w.toFloat()); val t = cell.top.coerceIn(0f, h.toFloat())
        val r = cell.right.coerceIn(0f, w.toFloat()); val b = cell.bottom.coerceIn(0f, h.toFloat())
        if (r - l < 2f || b - t < 2f) continue
        cover(l, t, r, b)
        if (!changed(l, t, r, b)) continue
        val li = l.toInt(); val ti = t.toInt(); val ri = ceil(r).toInt().coerceAtMost(w); val bi = ceil(b).toInt().coerceAtMost(h)
        val jitter = ((li * 73 + ti * 151) % 97) / 97f
        when (cell.kind) {
            BoardCellKind.FLAP -> {
                val from = oldCells[key]?.glyph ?: ' '; val to = newCells[key]?.glyph ?: ' '
                val faces = flapFaces(from, to, li, ti, ri - li, bi - ti, donors)
                val flips = faces.size - 1
                val duration = FLAP_FIRST_MILLIS + (flips - 1).coerceAtLeast(0) * FLAP_FLUTTER_MILLIS + FLAP_BOUNCE_MILLIS
                // All modules start nearly together: a slight sweep from the left and the scatter of real mechanics.
                units += TransitionUnit(BoardMotion.FLAP, li, ti, ri, bi, begin(t, b, l / w * 140f + jitter * 110f), duration,
                    hinge = cell.hinge, faces = faces)
            }
            BoardCellKind.DOTS -> {
                val motion = when (cell.technology) {
                    BoardDisplayTechnology.FLIP_DOT -> BoardMotion.FLIP_DOT
                    // Build 160: phosphor dots and bulbs do not scroll; they dim and glow up in place.
                    BoardDisplayTechnology.VFD, BoardDisplayTechnology.LAMP, BoardDisplayTechnology.PLASMA -> BoardMotion.VFD
                    // Liquid crystal turns slowly: the pixels darken and clear in place.
                    BoardDisplayTechnology.REFLECTIVE_LCD, BoardDisplayTechnology.TFT_LCD -> BoardMotion.LCD
                    else -> BoardMotion.LED_ROLL
                }
                val pitch = cell.pitch.coerceAtLeast(1f)
                if (motion == BoardMotion.VFD || motion == BoardMotion.LCD) {
                    units += TransitionUnit(motion, li, ti, ri, bi, begin(t, b, l / w * 90f + jitter * 30f),
                        motionMillis(motion) * if (cell.technology == BoardDisplayTechnology.LAMP) 1.5f else 1f)
                } else if (motion == BoardMotion.FLIP_DOT) {
                    val dots = turningDots(old.bitmap, new.bitmap, l, t, r, b, pitch)
                    if (dots.isEmpty()) continue
                    val columns = ((r - l) / pitch).roundToInt().coerceAtLeast(1)
                    val step = min(FLIP_COLUMN_MILLIS, FLIP_WAVE_MILLIS / columns)
                    units += TransitionUnit(motion, li, ti, ri, bi, begin(t, b, jitter * 40f), columns * step + FLIP_DISC_MILLIS,
                        pitch = pitch, dots = dots)
                } else {
                    val steps = ((b - t) / pitch).roundToInt().coerceIn(1, 16)
                    units += TransitionUnit(motion, li, ti, ri, bi, begin(t, b, l / w * 90f), steps * LED_STEP_MILLIS, pitch = pitch)
                }
            }
            BoardCellKind.SEGMENT, BoardCellKind.TUBE -> {
                val motion = when {
                    cell.kind == BoardCellKind.TUBE -> BoardMotion.NIXIE
                    // Liquid-crystal digits fade slowly; LED and 16-segment digits switch.
                    cell.technology == BoardDisplayTechnology.REFLECTIVE_LCD || cell.technology == BoardDisplayTechnology.TFT_LCD -> BoardMotion.LCD
                    else -> BoardMotion.SEGMENT
                }
                units += TransitionUnit(motion, li, ti, ri, bi, begin(t, b, l / w * 90f + jitter * 30f), motionMillis(motion))
            }
        }
    }
    // Everything else that changed (titles, captions, text of designs without cells): bands of rows.
    val boardMotion = when (new.motion) { BoardMotion.FLAP, BoardMotion.FLIP_DOT -> BoardMotion.SLIDE; else -> new.motion }
    val pitch = new.cells.filter { it.kind == BoardCellKind.DOTS }.map { it.pitch }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
    val bands = changedBands(grid, covered, cols, rows)
    // Bands are drawn first: their margin may reach into a moving cell, which is then drawn over it.
    val cellUnits = units.toList(); units.clear()
    // Build 160: a band reaching over several rows is cut at their borders, so each row keeps its own timing.
    val pieces = bands.flatMap { band ->
        val l = band[0] * BLOCK; val t = band[1] * BLOCK
        val r = min(w, (band[2] + 1) * BLOCK); val b = min(h, (band[3] + 1) * BLOCK)
        val cuts = listOf(t) + (slots?.borders(t, b) ?: emptyList()) + b
        cuts.zipWithNext { top, bottom -> intArrayOf(l, top, r, bottom) }
    }
    pieces.forEach { (l, t, r, b) ->
        val fill = new.bitmap.getPixel(min(w - 1, max(0, l)), min(h - 1, max(0, t)))
        val start = when (boardMotion) {
            BoardMotion.E_INK -> begin(t.toFloat(), b.toFloat(), 0f)
            // The beam and the teletext decoder really work from top to bottom.
            BoardMotion.CRT -> t.toFloat() / h * 380f
            BoardMotion.TELETEXT -> t.toFloat() / h * 420f
            else -> begin(t.toFloat(), b.toFloat(), 0f)
        }
        val duration = when (boardMotion) {
            BoardMotion.TERMINAL -> ((r - l) / max(1f, (b - t) * .62f)).coerceIn(4f, 40f) * 13f
            BoardMotion.LED_ROLL -> ((b - t) / (if (pitch > 0f) pitch else (b - t) / 7f)).roundToInt().coerceIn(1, 16) * LED_STEP_MILLIS
            else -> motionMillis(boardMotion)
        }
        units += TransitionUnit(boardMotion, l, t, r, b, start, duration, pitch = if (boardMotion == BoardMotion.LED_ROLL) pitch else 0f, fill = fill)
    }
    units += cellUnits
    if (units.isEmpty()) return null
    // A busy board (everything changes) starts its cells closer together.
    val latest = units.maxOf { it.start + it.duration }
    val squeeze = if (latest > BOARD_TRANSITION_MAX_MILLIS) {
        val longest = units.maxOf { it.duration }
        ((BOARD_TRANSITION_MAX_MILLIS - longest) / units.maxOf { it.start }.coerceAtLeast(1f)).coerceIn(0f, 1f)
    } else 1f
    val planned = if (squeeze >= 1f) units else units.map {
        TransitionUnit(it.motion, it.left, it.top, it.right, it.bottom, it.start * squeeze, it.duration, it.hinge, it.pitch, it.faces, it.dots, it.fill)
    }
    val dark = ColorUtils.calculateLuminance(new.background) < .5
    val needsCommon = planned.any { it.motion in setOf(BoardMotion.SEGMENT, BoardMotion.VFD, BoardMotion.LCD, BoardMotion.NIXIE) }
    val plated = planned.filter { it.motion == BoardMotion.SLIDE || it.motion == BoardMotion.TERMINAL || it.motion == BoardMotion.ROLL }
    return TransitionPlan(planned, planned.maxOf { it.start + it.duration }, if (needsCommon) commonPicture(old.bitmap, new.bitmap, dark) else null,
        dark, new.ink, new.background, if (plated.isEmpty()) null else cleanPlate(new.bitmap, plated))
}

/**
 * Build 160 · position of a rollsign's film at progress [p] (pure, unit-tested): the motor starts quickly, runs, slows
 * down to the mark and settles back a little. Returns the distance wound so far (0 to [travel]).
 */
internal fun rollPosition(p: Float, travel: Float, height: Float): Float {
    val x = p.coerceIn(0f, 1f)
    // Speed rises over the first 15 %, stays, and falls from 55 % on; the position is its integral.
    val a = .15f; val b = .55f
    val total = a / 2f + (b - a) + (1f - b) / 2f
    val run = when {
        x < a -> x * x / (2f * a)
        x < b -> a / 2f + (x - a)
        else -> { val r = (1f - x) / (1f - b); a / 2f + (b - a) + (1f - b) / 2f * (1f - r * r) }
    } / total
    val settle = if (x in .82f..1f) kotlin.math.sin(PI.toFloat() * (x - .82f) / .18f) * height * .05f else 0f
    return travel * run + settle
}

/** Blank film between two destinations on a roll, as part of the window's height. */
internal const val ROLL_GAP = .4f

/** Build 160: a new row waits until the others have begun to change, then the new rows follow one after another. */
internal const val ARRIVE_DELAY_MILLIS = 220f
internal const val ARRIVE_STEP_MILLIS = 80f

/**
 * Build 160 · the screen under the gliding rows without their text (no solid patch of one colour any more, which
 * showed as a block on screens with a gradient or texture): per column, the background above and below the band
 * (the median of its margin lines, so a ruling or a stray pixel does not count), blended from top to bottom.
 */
internal fun cleanPlate(picture: Bitmap, units: List<TransitionUnit>): Bitmap? = try {
    val plate = picture.copy(Bitmap.Config.ARGB_8888, true)
    for (u in units) {
        val width = u.width; val height = u.height
        if (width <= 0 || height <= 0) continue
        val lines = min(BLOCK, max(1, height / 3))
        fun medians(from: Int, step: Int): IntArray {
            val rows = Array(lines) { IntArray(width) }
            for (i in 0 until lines) picture.getPixels(rows[i], 0, width, u.left, (from + i * step).coerceIn(0, picture.height - 1), width, 1)
            return IntArray(width) { x -> rows.map { it[x] }.sortedBy { c -> ColorUtils.calculateLuminance(c) }[lines / 2] }
        }
        val above = medians(u.top, 1)
        val below = medians(u.bottom - 1, -1)
        val line = IntArray(width)
        for (y in 0 until height) {
            val f = if (height <= 1) 0f else y.toFloat() / (height - 1)
            for (x in 0 until width) line[x] = ColorUtils.blendARGB(above[x], below[x], f)
            plate.setPixels(line, 0, width, u.left, u.top + y, width, 1)
        }
    }
    plate
} catch (_: OutOfMemoryError) { null }

internal const val FLAP_FIRST_MILLIS = 120f
internal const val FLAP_FLUTTER_MILLIS = 72f
internal const val FLAP_BOUNCE_MILLIS = 150f
internal const val FLIP_COLUMN_MILLIS = 13f
internal const val FLIP_DISC_MILLIS = 120f
/** Longest wave across one dot field: wide fields turn their columns faster. */
internal const val FLIP_WAVE_MILLIS = 1_400f
internal const val LED_STEP_MILLIS = 42f

internal fun motionMillis(motion: BoardMotion): Float = when (motion) {
    BoardMotion.SEGMENT -> 260f
    BoardMotion.VFD -> 340f
    BoardMotion.LCD -> 460f
    BoardMotion.NIXIE -> 520f
    BoardMotion.E_INK -> 820f
    BoardMotion.CRT -> 300f
    BoardMotion.TELETEXT -> 1f
    BoardMotion.SLIDE -> 560f
    BoardMotion.ROLL -> 980f
    else -> 300f
}

/**
 * The faces a module shows on its way from [from] to [to] (pure, unit-tested): the drum turns
 * forward, so "1" to "4" passes "2" and "3". At most five faces in between – a real module flutters
 * faster than one can read. Each face is a cell of the same size somewhere on the board that shows
 * that character (old or new picture); without one the module goes straight on.
 */
fun flapFaces(from: Char, to: Char, left: Int, top: Int, width: Int, height: Int, donors: List<Pair<Int, BoardCell>>): List<FlapFace> {
    val start = FlapFace(0, left, top); val end = FlapFace(1, left, top)
    val a = FLAP_DRUM.indexOf(from.uppercaseChar()); val b = FLAP_DRUM.indexOf(to.uppercaseChar())
    if (a < 0 || b < 0 || a == b) return listOf(start, end)
    val distance = (b - a + FLAP_DRUM.length) % FLAP_DRUM.length
    val shown = min(distance - 1, 5)
    if (shown <= 0) return listOf(start, end)
    val sized = donors.filter { (_, c) -> abs(c.width - width) <= 1.5f && abs(c.height - height) <= 1.5f && (c.left.roundToInt() != left || c.top.roundToInt() != top) }
    val between = (1..shown).mapNotNull { step ->
        val glyph = FLAP_DRUM[(a + (distance * step) / (shown + 1)) % FLAP_DRUM.length]
        sized.firstOrNull { it.second.glyph.uppercaseChar() == glyph }?.let { (image, c) -> FlapFace(image, c.left.roundToInt(), c.top.roundToInt()) }
    }
    return listOf(start) + between + end
}

/** Which 4 × 4 px blocks differ between two pictures of the same size (null: nothing differs). */
internal fun changedBlocks(old: Bitmap, new: Bitmap): BooleanArray? {
    val w = new.width; val h = new.height
    val cols = (w + BLOCK - 1) / BLOCK; val rows = (h + BLOCK - 1) / BLOCK
    val grid = BooleanArray(cols * rows)
    val a = IntArray(w); val b = IntArray(w)
    var any = false
    for (y in 0 until h) {
        old.getPixels(a, 0, w, 0, y, w, 1); new.getPixels(b, 0, w, 0, y, w, 1)
        val row = (y / BLOCK) * cols
        var x = 0
        while (x < w) {
            if (a[x] != b[x]) { grid[row + x / BLOCK] = true; any = true; x = (x / BLOCK + 1) * BLOCK } else x++
        }
    }
    return if (any) grid else null
}

/**
 * Changed blocks outside the recorded cells, joined into bands of rows (pure, unit-tested): rows one
 * block apart belong together; each band spans the changed columns. At most 40 bands – a board that
 * changes everywhere moves in fewer, larger bands.
 */
internal fun changedBands(grid: BooleanArray, covered: BooleanArray, cols: Int, rows: Int): List<IntArray> {
    val bands = ArrayList<IntArray>()
    var current: IntArray? = null
    var gap = 0
    for (y in 0 until rows) {
        var minX = Int.MAX_VALUE; var maxX = -1
        for (x in 0 until cols) { val i = y * cols + x; if (grid[i] && !covered[i]) { if (x < minX) minX = x; maxX = x } }
        if (maxX < 0) { if (current != null && ++gap > 1) { bands += current; current = null }; continue }
        gap = 0
        val band = current
        if (band == null) current = intArrayOf(minX, y, maxX, y)
        else { band[0] = min(band[0], minX); band[2] = max(band[2], maxX); band[3] = y }
    }
    current?.let { bands += it }
    // Margin of one block, inside the picture.
    bands.forEach { it[0] = max(0, it[0] - 1); it[1] = max(0, it[1] - 1); it[2] = min(cols - 1, it[2] + 1); it[3] = min(rows - 1, it[3] + 1) }
    while (bands.size > 40) {
        val i = (0 until bands.size - 1).minByOrNull { bands[it + 1][1] - bands[it][3] } ?: break
        val a = bands[i]; val b = bands.removeAt(i + 1)
        a[0] = min(a[0], b[0]); a[2] = max(a[2], b[2]); a[3] = max(a[3], b[3])
    }
    return bands
}

/** Per column of a dot field the rows whose disc shows another side in [new] (centre pixel compared). */
internal fun turningDots(old: Bitmap, new: Bitmap, l: Float, t: Float, r: Float, b: Float, pitch: Float): Map<Int, IntArray> {
    val columns = ((r - l) / pitch).roundToInt().coerceAtLeast(1)
    val lines = ((b - t) / pitch).roundToInt().coerceAtLeast(1)
    val result = HashMap<Int, IntArray>()
    for (c in 0 until columns) {
        val x = (l + (c + .5f) * pitch).toInt().coerceIn(0, new.width - 1)
        val turning = (0 until lines).filter { row ->
            val y = (t + (row + .5f) * pitch).toInt().coerceIn(0, new.height - 1)
            old.getPixel(x, y) != new.getPixel(x, y)
        }
        if (turning.isNotEmpty()) result[c] = turning.toIntArray()
    }
    return result
}

/** What is lit in both pictures: unchanged segments stay lit through the change. */
private fun commonPicture(old: Bitmap, new: Bitmap, dark: Boolean): Bitmap? = try {
    old.copy(Bitmap.Config.ARGB_8888, true).also { copy ->
        Canvas(copy).drawBitmap(new, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(if (dark) PorterDuff.Mode.DARKEN else PorterDuff.Mode.LIGHTEN) })
    }
} catch (_: OutOfMemoryError) { null }
