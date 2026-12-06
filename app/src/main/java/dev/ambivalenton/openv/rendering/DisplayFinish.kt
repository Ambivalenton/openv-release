// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import android.graphics.*
import androidx.core.graphics.createBitmap
import androidx.core.graphics.scale
import dev.ambivalenton.openv.data.model.BoardDesign
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/*
 * Build 160 · the physical screen in front of a board's content. A drawn board is only the picture; a real display
 * adds what its technology does to that picture: a TFT has its black border, pixel grid, uneven backlight and cover
 * glass; a cathode-ray tube blooms, darkens towards its rounded corners and shows scanlines; electronic paper and a
 * printed timetable have the grain of paper and the shadow of their frame; a tram rollsign is film lit from behind
 * that bends around its rollers. Everything here is static and deterministic, so changes between two pictures are only
 * changes of content (the transitions compare pictures).
 */

/** The kind of screen a design is shown on, when its own artwork does not already draw one. */
internal enum class ScreenFinish { TFT, CRT, TV, E_INK, PAPER_CASE, ROLL_FILM }

internal fun screenFinish(design: BoardDesign): ScreenFinish? = when (design) {
    BoardDesign.MATERIAL, BoardDesign.DB, BoardDesign.PLAIN -> ScreenFinish.TFT
    BoardDesign.DOS, BoardDesign.RETRO_CRT -> ScreenFinish.CRT
    BoardDesign.TELETEXT -> ScreenFinish.TV
    BoardDesign.E_PAPER, BoardDesign.COLOR_E_PAPER -> ScreenFinish.E_INK
    BoardDesign.PRINTED_SCHEDULE -> ScreenFinish.PAPER_CASE
    BoardDesign.TRAM_ROLLSIGN -> ScreenFinish.ROLL_FILM
    else -> null
}

/** Paper grain: a small deterministic noise tile, drawn repeated (same picture every time). */
private val grainTile: Bitmap by lazy {
    val size = 96
    val random = Random(160)
    val pixels = IntArray(size * size) {
        val v = random.nextFloat()
        when {
            v < .45f -> Color.argb((random.nextFloat() * 11).roundToInt(), 0, 0, 0)
            v < .6f -> Color.argb((random.nextFloat() * 9).roundToInt(), 255, 255, 255)
            else -> 0
        }
    }
    createBitmap(size, size).apply { setPixels(pixels, 0, size, 0, 0, size, size) }
}

/**
 * Build 162 · the corners of the glass a board is shown behind, in dp of the drawn board: rounded with radius [size],
 * or cut off by [size] along each edge. The black border of a screen follows them, so a square frame gets a square
 * border and a rounded one a rounded border.
 */
data class BoardScreenCorner(val size: Float, val cut: Boolean = false)

/** The outline of a screen with [corner]s, [inset] inside the rectangle [w] × [h] (the corners stay concentric). */
internal fun screenOutline(w: Float, h: Float, corner: BoardScreenCorner, inset: Float = 0f): Path = Path().apply {
    val l = inset; val t = inset; val r = w - inset; val b = h - inset
    val limit = (min(r - l, b - t) / 2f).coerceAtLeast(0f)
    if (corner.cut) {
        // A chamfer moved inwards by [inset] is shorter along each edge by inset · (2 − √2).
        val k = (corner.size - inset * (2f - 1.41421356f)).coerceIn(0f, limit)
        moveTo(l + k, t); lineTo(r - k, t); lineTo(r, t + k); lineTo(r, b - k); lineTo(r - k, b); lineTo(l + k, b); lineTo(l, b - k); lineTo(l, t + k); close()
    } else {
        val radius = (corner.size - inset).coerceIn(0f, limit)
        addRoundRect(RectF(l, t, r, b), radius, radius, Path.Direction.CW)
    }
}

/**
 * Applies the screen of [design] to [image] (the board drawn at [w] × [h] dp). [corner] is the shape the board's
 * corners were clipped to (null without clipping).
 */
internal fun finishScreen(image: Bitmap, design: BoardDesign, w: Float, h: Float, corner: BoardScreenCorner?) {
    val finish = screenFinish(design) ?: return
    val c = Canvas(image)
    val s = image.width / w
    c.scale(s, s)
    if (corner != null && corner.size > 0f) c.clipPath(screenOutline(w, h, corner))
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    when (finish) {
        ScreenFinish.TFT -> {
            // Uneven backlight: a touch brighter in the middle, darker towards the corners.
            p.shader = RadialGradient(w * .5f, h * .46f, max(w, h) * .72f, intArrayOf(0x08ffffff, 0x00000000, 0x24000000),
                floatArrayOf(0f, .55f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            // The pixel grid, just visible: a dark seam between neighbouring pixels.
            val cell = max(3, (s * 1.2f).roundToInt())
            val grid = createBitmap(cell, cell).apply {
                for (k in 0 until cell) { setPixel(cell - 1, k, 0x0e000000); setPixel(k, cell - 1, 0x0e000000) }
            }
            p.shader = BitmapShader(grid, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
                setLocalMatrix(Matrix().apply { setScale(1f / s, 1f / s) })
            }
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            coverGlass(c, p, w, h, .7f)
            // The inactive border of the panel between picture and bezel.
            innerBorder(c, p, w, h, 2.2f, corner ?: BoardScreenCorner(4.2f), 0xff050608.toInt())
        }
        ScreenFinish.CRT, ScreenFinish.TV -> {
            bloom(image, c, w, h, if (finish == ScreenFinish.TV) 110 else 150)
            if (design != BoardDesign.RETRO_CRT) {
                // Scanlines: the beam writes lines with a dark gap between them.
                p.color = Color.argb(if (finish == ScreenFinish.TV) 46 else 38, 0, 0, 0)
                var y = 0f; val pitch = 1.25f
                while (y < h) { c.drawRect(0f, y + pitch * .55f, w, y + pitch, p); y += pitch }
            }
            if (finish == ScreenFinish.TV) {
                // The aperture grille of a colour tube: fine vertical stripes.
                p.color = Color.argb(22, 0, 0, 0)
                var x = 0f; while (x < w) { c.drawRect(x + .66f, 0f, x + 1f, h, p); x += 1f }
            }
            // The curved glass: darker towards the edges, a soft highlight top left.
            p.shader = RadialGradient(w * .5f, h * .5f, max(w, h) * .68f, intArrayOf(0x00000000, 0x00000000, 0x70000000),
                floatArrayOf(0f, .62f, 1f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            p.shader = RadialGradient(w * .3f, h * .2f, max(w, h) * .45f, intArrayOf(0x14ffffff, 0x00ffffff), null, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            // The mask around the tube's picture is black; build 162: its corners follow the frame (rounded tubes in
            // round frames, square ones in square or cut frames).
            innerBorder(c, p, w, h, 1.2f, corner ?: BoardScreenCorner(17.2f), 0xff020202.toInt())
        }
        ScreenFinish.E_INK -> {
            grain(c, p, w, h, s)
            // The panel sits a little deeper than its frame: a soft shadow along the top and left edge.
            frameShadow(c, p, w, h, 5f, 0x30000000)
        }
        ScreenFinish.PAPER_CASE -> {
            grain(c, p, w, h, s)
            // A notice case: the paper lit from above, the frame's shadow on it and the glass in front.
            p.shader = LinearGradient(0f, 0f, 0f, h, 0x0affffff, 0x14000000, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            frameShadow(c, p, w, h, 9f, 0x40000000)
            p.shader = LinearGradient(w * .55f, 0f, w * .8f, h, intArrayOf(0x00ffffff, 0x1cffffff, 0x00ffffff, 0x0cffffff, 0x00ffffff),
                floatArrayOf(0f, .18f, .36f, .52f, .7f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
        }
        ScreenFinish.ROLL_FILM -> {
            // Fluorescent tubes behind the film: two broad brighter bands; the film bends dark around its rollers.
            p.shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(0x00ffffff, 0x10ffffff, 0x04ffffff, 0x10ffffff, 0x00ffffff),
                floatArrayOf(.05f, .3f, .5f, .7f, .95f), Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, h, p); p.shader = null
            val bend = min(16f, h * .09f)
            p.shader = LinearGradient(0f, 0f, 0f, bend, 0x80000000.toInt(), 0x00000000, Shader.TileMode.CLAMP)
            c.drawRect(0f, 0f, w, bend, p)
            p.shader = LinearGradient(0f, h - bend, 0f, h, 0x00000000, 0x80000000.toInt(), Shader.TileMode.CLAMP)
            c.drawRect(0f, h - bend, w, h, p); p.shader = null
            // The edges of the film window.
            p.shader = LinearGradient(0f, 0f, 10f, 0f, 0x40000000, 0x00000000, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, 10f, h, p)
            p.shader = LinearGradient(w - 10f, 0f, w, 0f, 0x00000000, 0x40000000, Shader.TileMode.CLAMP); c.drawRect(w - 10f, 0f, w, h, p)
            p.shader = null
            coverGlass(c, p, w, h, 1f)
        }
    }
}

private fun grain(c: Canvas, p: Paint, w: Float, h: Float, s: Float) {
    p.shader = BitmapShader(grainTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
        setLocalMatrix(Matrix().apply { setScale(1f / s, 1f / s) })
    }
    c.drawRect(0f, 0f, w, h, p); p.shader = null
}

private fun frameShadow(c: Canvas, p: Paint, w: Float, h: Float, depth: Float, color: Int) {
    p.shader = LinearGradient(0f, 0f, 0f, depth, color, 0, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, w, depth, p)
    p.shader = LinearGradient(0f, 0f, depth * .7f, 0f, color, 0, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, depth * .7f, h, p)
    p.shader = null
}

/** A cover glass: one broad, soft reflection from the top left and a fine bright edge. */
private fun coverGlass(c: Canvas, p: Paint, w: Float, h: Float, strength: Float) {
    val a = (0x16 * strength).roundToInt()
    p.shader = LinearGradient(0f, 0f, w * .62f, h * .58f, intArrayOf(Color.argb(a, 255, 255, 255), 0x00ffffff), null, Shader.TileMode.CLAMP)
    c.drawPath(Path().apply { moveTo(0f, 0f); lineTo(w * .74f, 0f); lineTo(w * .2f, h * .38f); lineTo(0f, h * .46f); close() }, p)
    p.shader = null
}

/** Fills the ring between the board's edge and the screen's outline [inset] inside it (same kind of corners). */
private fun innerBorder(c: Canvas, p: Paint, w: Float, h: Float, inset: Float, corner: BoardScreenCorner, color: Int) {
    p.color = color
    val ring = Path().apply {
        fillType = Path.FillType.EVEN_ODD
        addRect(-1f, -1f, w + 1f, h + 1f, Path.Direction.CW)
        addPath(screenOutline(w, h, corner, inset))
    }
    c.drawPath(ring, p)
}

/** Phosphor bloom: a blurred copy of the picture laid over it with screen blending (bright parts glow). */
private fun bloom(image: Bitmap, c: Canvas, w: Float, h: Float, alpha: Int) {
    val small = try {
        val half = image.scale(max(1, image.width / 3), max(1, image.height / 3))
        half.scale(max(1, image.width / 8), max(1, image.height / 8)).also { half.recycle() }
    } catch (_: OutOfMemoryError) { return }
    val p = Paint(Paint.FILTER_BITMAP_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SCREEN); this.alpha = alpha }
    c.drawBitmap(small, null, RectF(0f, 0f, w, h), p)
    small.recycle()
}
