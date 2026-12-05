// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import dev.ambivalenton.openv.data.model.BoardDisplayTechnology

/** Build 159: what a glyph cell of the board is made of – the transition moves it like its hardware. */
enum class BoardCellKind {
    /** One split-flap module (two flaps folding at [BoardCell.hinge]). */
    FLAP,
    /** A field of LED, plasma or flip-dot cells with the pitch [BoardCell.pitch]. */
    DOTS,
    /** One seven-segment digit. */
    SEGMENT,
    /** One glowing tube of a nixie clock. */
    TUBE,
}

/** One cell as drawn, in pixels of the rendered bitmap. */
data class BoardCell(
    val kind: BoardCellKind,
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    /** The fold of a flap module (pixels). */
    val hinge: Float = (top + bottom) / 2f,
    /** Distance of two dots (pixels; 0 for cells without dots). */
    val pitch: Float = 0f,
    /** The character a flap shows (blank for other cells). */
    val glyph: Char = ' ',
    val technology: BoardDisplayTechnology? = null,
) {
    val width get() = right - left
    val height get() = bottom - top
}

/**
 * Build 159 · records the cells the shared primitives draw (flaps, dot fields, segment digits, nixie
 * tubes) while a board is rendered for the app. Widgets render without a recording: nothing is kept.
 */
object BoardCellRecorder {
    private const val LIMIT = 4_000
    private val active = ThreadLocal<MutableList<BoardCell>?>()

    /** Runs [block] and returns its result with the cells drawn meanwhile (in bitmap pixels). */
    fun <T> capture(block: () -> T): Pair<T, List<BoardCell>> {
        val cells = ArrayList<BoardCell>()
        val previous = active.get()
        active.set(cells)
        try { return block() to cells } finally { active.set(previous) }
    }

    internal val recording: Boolean get() = active.get() != null

    internal fun record(canvas: Canvas, kind: BoardCellKind, left: Float, top: Float, right: Float, bottom: Float,
        hinge: Float = (top + bottom) / 2f, pitch: Float = 0f, glyph: Char = ' ', technology: BoardDisplayTechnology? = null) {
        val cells = active.get() ?: return
        if (cells.size >= LIMIT) return
        val matrix = Matrix()
        @Suppress("DEPRECATION") canvas.getMatrix(matrix)
        val box = RectF(left, top, right, bottom).also { matrix.mapRect(it) }
        val fold = floatArrayOf(left, hinge).also { matrix.mapPoints(it) }[1]
        val scale = floatArrayOf(0f, 0f, pitch, 0f).also { matrix.mapVectors(it) }.let { kotlin.math.hypot(it[2], it[3]) }
        cells += BoardCell(kind, box.left, box.top, box.right, box.bottom, fold, scale, glyph, technology)
    }
}
