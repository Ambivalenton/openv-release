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
enum class BoardMotion { FLAP, SEGMENT, VFD, LCD, NIXIE, LED_ROLL, FLIP_DOT, E_INK, CRT, TELETEXT, TERMINAL, SLIDE }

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
    BoardDesign.APP_THEME -> model.appStyle?.let(::displayTechnologyFor)?.let(::technologyMotion) ?: BoardMotion.SLIDE
    else -> BoardMotion.SLIDE
}

fun technologyMotion(technology: BoardDisplayTechnology): BoardMotion = when (technology) {
    BoardDisplayTechnology.SPLIT_FLAP -> BoardMotion.FLAP
    BoardDisplayTechnology.SEGMENT_LED -> BoardMotion.SEGMENT
    BoardDisplayTechnology.VFD -> BoardMotion.VFD
    BoardDisplayTechnology.REFLECTIVE_LCD, BoardDisplayTechnology.TFT_LCD -> BoardMotion.LCD
    BoardDisplayTechnology.NIXIE -> BoardMotion.NIXIE
    BoardDisplayTechnology.LED_MATRIX, BoardDisplayTechnology.PLASMA -> BoardMotion.LED_ROLL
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
)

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
    val rowOf = HashMap<Int, Int>()
    fun rowIndex(top: Float): Int = rowOf.getOrPut((top / max(8f, h / 40f)).toInt()) { rowOf.size }
    val donors = (new.cells.map { 1 to it } + old.cells.map { 0 to it }).filter { it.second.kind == BoardCellKind.FLAP }
    for (key in places) {
        val cell = newCells[key] ?: oldCells[key] ?: continue
        val l = cell.left.coerceIn(0f, w.toFloat()); val t = cell.top.coerceIn(0f, h.toFloat())
        val r = cell.right.coerceIn(0f, w.toFloat()); val b = cell.bottom.coerceIn(0f, h.toFloat())
        if (r - l < 2f || b - t < 2f) continue
        cover(l, t, r, b)
        if (!changed(l, t, r, b)) continue
        val li = l.toInt(); val ti = t.toInt(); val ri = ceil(r).toInt().coerceAtMost(w); val bi = ceil(b).toInt().coerceAtMost(h)
        val order = rowIndex(t)
        val jitter = ((li * 73 + ti * 151) % 97) / 97f
        when (cell.kind) {
            BoardCellKind.FLAP -> {
                val from = oldCells[key]?.glyph ?: ' '; val to = newCells[key]?.glyph ?: ' '
                val faces = flapFaces(from, to, li, ti, ri - li, bi - ti, donors)
                val flips = faces.size - 1
                val duration = FLAP_FIRST_MILLIS + (flips - 1).coerceAtLeast(0) * FLAP_FLUTTER_MILLIS + FLAP_BOUNCE_MILLIS
                units += TransitionUnit(BoardMotion.FLAP, li, ti, ri, bi, l / w * 260f + order * 55f + jitter * 90f, duration,
                    hinge = cell.hinge, faces = faces)
            }
            BoardCellKind.DOTS -> {
                val motion = if (cell.technology == BoardDisplayTechnology.FLIP_DOT) BoardMotion.FLIP_DOT else BoardMotion.LED_ROLL
                val pitch = cell.pitch.coerceAtLeast(1f)
                if (motion == BoardMotion.FLIP_DOT) {
                    val dots = turningDots(old.bitmap, new.bitmap, l, t, r, b, pitch)
                    if (dots.isEmpty()) continue
                    val columns = ((r - l) / pitch).roundToInt().coerceAtLeast(1)
                    val step = min(FLIP_COLUMN_MILLIS, FLIP_WAVE_MILLIS / columns)
                    units += TransitionUnit(motion, li, ti, ri, bi, order * 70f, columns * step + FLIP_DISC_MILLIS,
                        pitch = pitch, dots = dots)
                } else {
                    val steps = ((b - t) / pitch).roundToInt().coerceIn(1, 16)
                    units += TransitionUnit(motion, li, ti, ri, bi, order * 70f + l / w * 120f, steps * LED_STEP_MILLIS, pitch = pitch)
                }
            }
            BoardCellKind.SEGMENT, BoardCellKind.TUBE -> {
                val motion = if (cell.kind == BoardCellKind.TUBE) BoardMotion.NIXIE else BoardMotion.SEGMENT
                units += TransitionUnit(motion, li, ti, ri, bi, order * 30f + l / w * 140f, motionMillis(motion))
            }
        }
    }
    // Everything else that changed (titles, captions, text of designs without cells): bands of rows.
    val boardMotion = when (new.motion) { BoardMotion.FLAP, BoardMotion.FLIP_DOT -> BoardMotion.SLIDE; else -> new.motion }
    val pitch = new.cells.filter { it.kind == BoardCellKind.DOTS }.map { it.pitch }.sorted().let { if (it.isEmpty()) 0f else it[it.size / 2] }
    val bands = changedBands(grid, covered, cols, rows)
    // Bands are drawn first: their margin may reach into a moving cell, which is then drawn over it.
    val cellUnits = units.toList(); units.clear()
    bands.forEachIndexed { index, band ->
        val l = band[0] * BLOCK; val t = band[1] * BLOCK
        val r = min(w, (band[2] + 1) * BLOCK); val b = min(h, (band[3] + 1) * BLOCK)
        val fill = new.bitmap.getPixel(min(w - 1, max(0, l)), min(h - 1, max(0, t)))
        val start = when (boardMotion) {
            BoardMotion.E_INK -> 0f
            BoardMotion.CRT -> t.toFloat() / h * 380f
            BoardMotion.TELETEXT -> t.toFloat() / h * 640f
            else -> index * 45f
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
    return TransitionPlan(planned, planned.maxOf { it.start + it.duration }, if (needsCommon) commonPicture(old.bitmap, new.bitmap, dark) else null,
        dark, new.ink, new.background)
}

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
