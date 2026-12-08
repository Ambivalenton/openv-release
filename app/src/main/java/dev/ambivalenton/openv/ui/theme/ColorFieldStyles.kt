// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import dev.ambivalenton.openv.data.model.FIELD_BLEND_START
import dev.ambivalenton.openv.data.model.FieldStyle
import dev.ambivalenton.openv.data.model.FieldTexture
import dev.ambivalenton.openv.data.model.WALLPAPER_GRID_COLUMNS
import dev.ambivalenton.openv.data.model.WALLPAPER_GRID_ROWS
import dev.ambivalenton.openv.data.model.WallpaperDot
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/*
 * Build 167 · the styled colour field, pure arithmetic (no Android types, so it is tested on the JVM and computed off
 * the main thread). Every pixel is mixed from the spots in Oklab, as in build 142, with three additions:
 *
 *  - Flowing (left half of the blend slider): the point at which the spots are asked is first bent by two layers of
 *    gradient noise, each fed by the one before (domain warping, as known from procedural art), plus a gentle swirl
 *    around the middle. Colours run into each other in veins and tongues; where two of them meet evenly the lightness
 *    rises a little, so the seams glow like polar light. At 25 % nothing is bent: the middle of the slider is the same
 *    picture on both sides.
 *  - A texture laid into the colour: fluted glass (vertical flutes that mirror and enlarge what lies behind them, with
 *    a light edge), contour lines (thin light lines of equal height over the field), facets (cut-glass cells, each in
 *    the colour at its centre) or silk (soft diagonal sheen in folds).
 *  - Colour strength: Oklab's a and b scaled.
 *
 * Grain is not baked in: it is drawn at screen resolution over the enlarged field (drawFieldGrain), so it stays fine.
 */

/** Pixels per grid cell for a styled field: finer than the plain one, so flutes, lines and facets stay crisp. */
internal const val STYLED_FIELD_PIXELS_PER_CELL = 24

/** ARGB pixels (row by row) of the styled field, [perCell] pixels per grid cell. */
internal fun styledFieldPixels(spots: List<WallpaperDot>, softness: Float, style: FieldStyle, perCell: Int = STYLED_FIELD_PIXELS_PER_CELL): IntArray {
    val cols = WALLPAPER_GRID_COLUMNS; val rows = WALLPAPER_GRID_ROWS
    val w = cols * perCell; val h = rows * perCell
    val out = IntArray(w * h)
    if (spots.isEmpty()) return out
    val look = style.shown
    val mixer = FieldMixer(spots, if (look.flow > 0f) FIELD_BLEND_START else softness, look)
    val lab = FloatArray(3)
    val bare = FloatArray(3)
    // Build 171: a fainter texture is the textured colour mixed back towards the plain one.
    val partly = look.texture != FieldTexture.SMOOTH && look.textureStrength < 1f
    for (y in 0 until h) for (x in 0 until w) {
        val gx = (x + .5f) / perCell; val gy = (y + .5f) / perCell
        mixer.textured(gx, gy, lab)
        if (partly) {
            mixer.mix(gx, gy, bare)
            val k = look.textureStrength
            for (i in 0..2) lab[i] = bare[i] + (lab[i] - bare[i]) * k
        }
        var light = lab[0] + look.lightness
        if (look.vignette > 0f) {
            // Distance from the middle in units of the half side (corners ≈ 1.41), eased so the middle stays untouched.
            val u = (x + .5f) / w * 2f - 1f; val v = (y + .5f) / h * 2f - 1f
            light -= look.vignette * .32f * smoothstep(.35f, 1.45f, sqrt(u * u + v * v))
        }
        out[y * w + x] = oklabToArgb(light.coerceIn(0f, 1f), lab[1] * look.vibrance, lab[2] * look.vibrance)
    }
    return out
}

private class FieldMixer(spots: List<WallpaperDot>, softness: Float, private val style: FieldStyle) {
    private val n = spots.size
    private val l = FloatArray(n); private val a = FloatArray(n); private val b = FloatArray(n)
    private val cx = FloatArray(n) { spots[it].column + .5f }; private val cy = FloatArray(n) { spots[it].row + .5f }
    private val d2 = FloatArray(n)
    /** Where the current folds: drives the fine veins of marbled flowing. */
    private var veinPhase = 0f
    /** 0 at 25 % flow (nothing bent) … 1 at 100 %. */
    private val bend = if (style.flow > 0f) ((style.flow - FIELD_BLEND_START) / (1f - FIELD_BLEND_START)).coerceIn(0f, 1f) else 0f
    // Flowing melts the colours more, not less: wide blends carried along curved currents.
    private val sigma = fieldSigma(softness) * (1f + .6f * bend)
    private val twoSigma2 = 2f * sigma * sigma
    private val s = style.seed * 17.31f
    private val midX = WALLPAPER_GRID_COLUMNS / 2f; private val midY = WALLPAPER_GRID_ROWS / 2f

    init {
        spots.forEachIndexed { i, d -> val c = argbToOklab(d.color.toInt()); l[i] = c[0]; a[i] = c[1]; b[i] = c[2] }
    }

    /** The plain mix at the grid point (x, y), with the flowing bend; [out] = L, a, b. */
    fun mix(x0: Float, y0: Float, out: FloatArray) {
        var x = x0; var y = y0
        if (bend > 0f) {
            // Two layers of domain warping: q bends the field, r is read through q.
            // Low frequencies and few octaves: long, smooth currents instead of frayed edges.
            val f = .16f
            val qx = fbm(x * f + s, y * f + 3.1f, 3); val qy = fbm(x * f + 5.2f, y * f + 1.3f + s, 3)
            val rx = fbm(x * f + 1.6f * qx + 8.3f + s, y * f + 1.6f * qy + 2.8f, 3)
            val ry = fbm(x * f + 1.6f * qx + 1.2f, y * f + 1.6f * qy + 7.4f + s, 3)
            val amp = 3.6f * bend
            x += amp * rx; y += amp * ry
            veinPhase = (qx - qy) * 2.2f + rx * 1.4f
            // A gentle swirl around the middle, strongest there.
            val dx = x - midX; val dy = y - midY
            val turn = .9f * bend * exp(-(dx * dx + dy * dy) / 22f)
            val c = cos(turn); val sn = sin(turn)
            x = midX + dx * c - dy * sn; y = midY + dx * sn + dy * c
        }
        var nearest = Float.MAX_VALUE
        for (i in 0 until n) { val dx = x - cx[i]; val dy = y - cy[i]; d2[i] = dx * dx + dy * dy; if (d2[i] < nearest) nearest = d2[i] }
        var sw = 0f; var sl = 0f; var sa = 0f; var sb = 0f; var top = 0f
        for (i in 0 until n) {
            val wgt = exp(-(d2[i] - nearest) / twoSigma2)
            sw += wgt; sl += wgt * l[i]; sa += wgt * a[i]; sb += wgt * b[i]; if (wgt > top) top = wgt
        }
        // Where colours meet evenly, a seam of light (flowing only).
        val seam = if (bend > 0f && n > 1) (1f - top / sw) * .12f * bend else 0f
        // Fine marbled veins along the currents, strongest where two colours meet.
        val vein = if (bend > 0f && n > 1) {
            val v = 1f - abs(sin(veinPhase * 3.1f)); v * v * v * v * (1f - top / sw) * .1f * bend
        } else 0f
        out[0] = (sl / sw + seam + vein).coerceIn(0f, 1f); out[1] = sa / sw; out[2] = sb / sw
    }

    /** The mix with the chosen texture laid in. */
    fun textured(x: Float, y: Float, out: FloatArray) {
        when (style.texture) {
            FieldTexture.SMOOTH -> mix(x, y, out)
            FieldTexture.FLUTED -> {
                // Vertical flutes half a cell wide: each mirrors and enlarges what lies behind it, light on its left edge.
                val width = .5f
                val u = fract(x / width)
                val centre = (floor(x / width) + .5f) * width
                mix(centre - (u - .5f) * width * 1.7f, y, out)
                out[0] = (out[0] + .075f * exp(-((u - .2f) / .11f).let { it * it }) - .06f * smoothstep(.72f, 1f, u)).coerceIn(0f, 1f)
            }
            FieldTexture.CONTOURS -> {
                mix(x, y, out)
                val height = out[0] * 2.6f + hypot2(out[1], out[2]) * 4f + .7f * fbm(x * .32f + s, y * .32f - s, 3)
                val v = fract(height * 2.2f)
                val line = 1f - smoothstep(.0f, .11f, minOf(v, 1f - v))
                out[0] = (out[0] + (if (out[0] > .66f) -.11f else .13f) * line).coerceIn(0f, 1f)
            }
            FieldTexture.FACETS -> {
                // Cut glass: jittered cells about 0.9 fields wide, each in the colour at its centre, with a hint of edge.
                val size = 1.25f
                val gx = x / size; val gy = y / size
                val ix = floor(gx).toInt(); val iy = floor(gy).toInt()
                var best = Float.MAX_VALUE; var second = Float.MAX_VALUE; var bx = 0f; var by = 0f; var bh = 0f
                for (oy in -1..1) for (ox in -1..1) {
                    val cxCell = ix + ox; val cyCell = iy + oy
                    val px = cxCell + .15f + .7f * hash(cxCell, cyCell, style.seed)
                    val py = cyCell + .15f + .7f * hash(cyCell + 911, cxCell - 37, style.seed)
                    val d = (gx - px).let { it * it } + (gy - py).let { it * it }
                    if (d < best) { second = best; best = d; bx = px; by = py; bh = hash(cxCell * 7 + 3, cyCell * 13 + 5, style.seed) }
                    else if (d < second) second = d
                }
                mix(bx * size, by * size, out)
                val edge = 1f - smoothstep(0f, .045f, sqrt(second) - sqrt(best))
                out[0] = (out[0] + (bh - .5f) * .07f - .045f * edge).coerceIn(0f, 1f)
            }
            FieldTexture.SILK -> {
                mix(x, y, out)
                val fold = sin((x * .55f + y + .9f * fbm(x * .5f + s, y * .5f)) * 2.4f)
                val sheen = fold * fold * fold
                out[0] = (out[0] + .07f * sheen).coerceIn(0f, 1f)
                out[1] *= 1f - .08f * sheen; out[2] *= 1f - .08f * sheen
            }
            FieldTexture.RIPPLES -> {
                // Rings spreading from a point (chosen by the seed): light on the rising flank, a slight lens shift.
                val ox = midX + (hash(style.seed, 11, 3) - .5f) * WALLPAPER_GRID_COLUMNS * .8f
                val oy = midY + (hash(17, style.seed, 5) - .5f) * WALLPAPER_GRID_ROWS * .8f
                val dx = x - ox; val dy = y - oy; val r = sqrt(dx * dx + dy * dy).coerceAtLeast(.001f)
                val wave = sin(r * 3.1f - .4f)
                val fade = 1f / (1f + r * .09f)
                mix(x + dx / r * .12f * wave * fade, y + dy / r * .12f * wave * fade, out)
                out[0] = (out[0] + .07f * fade * cos(r * 3.1f - .4f)).coerceIn(0f, 1f)
            }
            FieldTexture.DUNES -> {
                // Wind-shaped ridges: a gentle slope up to each crest, a steep shaded fall behind it.
                mix(x, y, out)
                val t = fract((y * .9f + x * .25f + 1.1f * fbm(x * .22f + s, y * .22f - s, 3)) * 1.2f)
                val ridge = if (t < .78f) t / .78f else (1f - t) / .22f
                out[0] = (out[0] + .085f * (ridge - .55f) - .05f * smoothstep(.78f, .84f, t) * (1f - smoothstep(.84f, 1f, t))).coerceIn(0f, 1f)
            }
            FieldTexture.WEAVE -> {
                // Linen weave: threads over and under each other in a checker, each rounded by its own light.
                mix(x, y, out)
                val k = 4.2f
                val ix = floor(x * k).toInt(); val iy = floor(y * k).toInt()
                val u = fract(x * k); val v = fract(y * k)
                val across = (ix + iy) and 1 == 0
                val round = if (across) sin(v * PI_F) else sin(u * PI_F)
                out[0] = (out[0] + .06f * (round - .6f) + (if (across) .012f else -.012f)).coerceIn(0f, 1f)
            }
            FieldTexture.MOSAIC -> {
                // Square tiles, each in the colour at its centre, with thin grout between them.
                val size = .7f
                val ix = floor(x / size); val iy = floor(y / size)
                mix((ix + .5f) * size, (iy + .5f) * size, out)
                val u = fract(x / size); val v = fract(y / size)
                val grout = 1f - smoothstep(0f, .07f, minOf(u, v, 1f - u, 1f - v))
                val tone = (hash(ix.toInt(), iy.toInt(), style.seed) - .5f) * .05f
                out[0] = (out[0] + tone - .14f * grout).coerceIn(0f, 1f)
                out[1] *= 1f - .5f * grout; out[2] *= 1f - .5f * grout
            }
            FieldTexture.HONEYCOMB -> {
                // Hexagonal cells (a honeycomb), each in its centre's colour, edges light like wax.
                val size = .62f
                val qx = x / size; val qy = y / size
                val r = 1.7320508f
                val ax = floor(qx / r + .5f) * r; val ay = floor(qy + .5f)
                val bx = (floor(qx / r) + .5f) * r; val by = floor(qy) + .5f
                val da = (qx - ax).let { it * it } + (qy - ay).let { it * it }
                val db = (qx - bx).let { it * it } + (qy - by).let { it * it }
                val (cx0, cy0) = if (da < db) ax to ay else bx to by
                mix(cx0 * size, cy0 * size, out)
                val ex = abs(qx - cx0); val ey = abs(qy - cy0)
                val edge = maxOf(ex * .8660254f + ey * .5f, ey)
                out[0] = (out[0] + .1f * smoothstep(.36f, .5f, edge) - .025f).coerceIn(0f, 1f)
            }
            FieldTexture.HALFTONE -> {
                // Printing raster: round dots on a turned grid, larger where the colour is darker.
                mix(x, y, out)
                val k = 3.4f; val c = .70710677f
                val rx = (x * c - y * c) * k; val ry = (x * c + y * c) * k
                val u = fract(rx) - .5f; val v = fract(ry) - .5f
                val radius = .16f + .36f * (1f - out[0]).coerceIn(0f, 1f)
                val dot = 1f - smoothstep(radius - .06f, radius + .02f, sqrt(u * u + v * v))
                out[0] = (out[0] + .07f - .2f * dot).coerceIn(0f, 1f)
            }
            FieldTexture.BRUSHED -> {
                // Brushed metal: fine streaks along one direction and a broad soft reflection.
                mix(x, y, out)
                val streak = noise(x * .6f + s, y * 26f) * .6f + noise(x * 1.3f, y * 61f + s) * .4f
                val reflection = sin(x * .5f + y * .12f + .6f * fbm(x * .2f, y * .2f + s, 2))
                out[0] = (out[0] + .05f * streak + .045f * reflection).coerceIn(0f, 1f)
                out[1] *= .9f; out[2] *= .9f
            }
            FieldTexture.CRACKLE -> {
                // Craquelé: the colour stays whole, fine dark cracks run between irregular cells as in old glaze.
                mix(x, y, out)
                val size = .9f
                val gx = x / size + .35f * fbm(x * .4f + s, y * .4f, 2); val gy = y / size + .35f * fbm(x * .4f, y * .4f - s, 2)
                val ix = floor(gx).toInt(); val iy = floor(gy).toInt()
                var best = Float.MAX_VALUE; var second = Float.MAX_VALUE
                for (oy in -1..1) for (ox in -1..1) {
                    val px = ix + ox + hash(ix + ox, iy + oy, style.seed + 7)
                    val py = iy + oy + hash(iy + oy + 41, ix + ox - 9, style.seed + 7)
                    val d = (gx - px).let { it * it } + (gy - py).let { it * it }
                    if (d < best) { second = best; best = d } else if (d < second) second = d
                }
                val crack = 1f - smoothstep(0f, .05f, sqrt(second) - sqrt(best))
                out[0] = (out[0] - .16f * crack + .015f).coerceIn(0f, 1f)
            }
            FieldTexture.CAUSTICS -> {
                // Light through moving water: a bright net where folded noise lines up.
                val warpX = fbm(x * .35f + s, y * .35f, 3); val warpY = fbm(x * .35f, y * .35f - s, 3)
                mix(x + .25f * warpX, y + .25f * warpY, out)
                val n1 = 1f - abs(noise(x * .9f + warpX * 1.4f + s, y * .9f + warpY * 1.4f))
                val n2 = 1f - abs(noise(x * 1.3f - warpY + 4.1f, y * 1.3f + warpX - s))
                val net = (n1 * n2).let { it * it * it * it }
                out[0] = (out[0] + .2f * net - .02f).coerceIn(0f, 1f)
            }
            FieldTexture.PINSTRIPE -> {
                // Fine diagonal lines at an even pitch, lighter on dark colours and darker on light ones. The soft
                // profile is wide enough that even the coarse preview while dragging always catches every line.
                mix(x, y, out)
                val t = fract((x + y) * 1.6f)
                val line = 1f - smoothstep(.04f, .16f, abs(t - .5f))
                out[0] = (out[0] + (if (out[0] > .6f) -.1f else .11f) * line).coerceIn(0f, 1f)
            }
            FieldTexture.SHIMMER -> {
                // Iridescence like a soap film: the hue turns a little along slow bands, the light follows.
                mix(x, y, out)
                val band = sin((x * .45f - y * .3f + 1.3f * fbm(x * .25f + s, y * .25f, 3)) * 2.2f)
                val turn = .55f * band
                val c = cos(turn); val sn = sin(turn)
                val a0 = out[1]; val b0 = out[2]
                val chroma = hypot2(a0, b0)
                // Grey colours get a faint film of their own, so the effect shows on every field.
                val lift = if (chroma < .03f) .03f - chroma else 0f
                out[1] = a0 * c - b0 * sn + lift * cos(band * 3f); out[2] = a0 * sn + b0 * c + lift * sin(band * 3f)
                out[0] = (out[0] + .04f * band).coerceIn(0f, 1f)
            }
            FieldTexture.PAPER -> {
                // Handmade paper: soft cloudy fibres and a few longer threads, very quiet.
                mix(x, y, out)
                val cloud = fbm(x * 1.4f + s, y * 1.4f - s, 4)
                val fibre = 1f - abs(noise(x * 2.6f + 1.7f * cloud, y * .7f + s))
                out[0] = (out[0] + .03f * cloud + .035f * fibre.let { it * it * it * it * it * it } - .01f).coerceIn(0f, 1f)
            }
            FieldTexture.NETWORK -> network(x, y, out)
            FieldTexture.TERRAZZO -> {
                // Terrazzo: chips of stone in the colours of the spots (and a few light and dark ones) set into a calm ground.
                mix(x, y, out)
                out[0] = (out[0] * .9f + .07f).coerceIn(0f, 1f); out[1] *= .75f; out[2] *= .75f
                val size = .62f
                val gx = x / size; val gy = y / size
                val ix = floor(gx).toInt(); val iy = floor(gy).toInt()
                for (oy in -1..1) for (ox in -1..1) {
                    val cxCell = ix + ox; val cyCell = iy + oy
                    if (hash(cxCell, cyCell, style.seed + 23) < .3f) continue
                    val px = cxCell + .5f + .6f * (hash(cxCell * 3, cyCell, style.seed) - .5f)
                    val py = cyCell + .5f + .6f * (hash(cyCell * 5, cxCell, style.seed) - .5f)
                    val dx = gx - px; val dy = gy - py
                    val angle = kotlin.math.atan2(dy, dx)
                    val k = hash(cxCell + 101, cyCell - 7, style.seed)
                    // An irregular stone: its radius wobbles with the angle.
                    val radius = (.13f + .2f * k) * (1f + .22f * sin(angle * 3f + k * 9f) + .12f * sin(angle * 5f - k * 4f))
                    if (sqrt(dx * dx + dy * dy) < radius) {
                        val pick = hash(cxCell - 13, cyCell + 29, style.seed)
                        when {
                            pick < .14f -> { out[0] = .95f; out[1] = 0f; out[2] = 0f }
                            pick < .26f -> { out[0] = .26f; out[1] *= .4f; out[2] *= .4f }
                            n > 0 -> { val i = (pick * n * 7).toInt().mod(n); out[0] = (l[i] * .92f + .04f).coerceIn(0f, 1f); out[1] = a[i] * 1.1f; out[2] = b[i] * 1.1f }
                        }
                    }
                }
            }
            FieldTexture.GRAPH -> {
                // Graph paper: fine lines every quarter field, a stronger one every field. The lines are about two pixels of
                // the field wide (thinner ones would vanish between its pixels) and the grid sits where the seed puts it.
                mix(x, y, out)
                fun lineAt(v: Float, pitch: Float, width: Float): Float { val t = fract(v / pitch); return 1f - smoothstep(width * .45f, width, minOf(t, 1f - t) * pitch) }
                val gx = x + hash(style.seed, 5, 1) * .25f; val gy = y + hash(7, style.seed, 2) * .25f
                val fine = maxOf(lineAt(gx, .25f, .045f), lineAt(gy, .25f, .045f))
                val bold = maxOf(lineAt(gx, 1f, .07f), lineAt(gy, 1f, .07f))
                val ink = if (out[0] > .6f) -1f else 1f
                out[0] = (out[0] + ink * maxOf(.07f * fine, .13f * bold)).coerceIn(0f, 1f)
            }
            FieldTexture.SCALES -> {
                // Scales of waves (seigaiha): rows of half-overlapping circles, each with three rings, lit at its crown.
                val r = .62f
                val row = floor(y / (r * .5f)).toInt()
                var cxBest = 0f; var cyBest = 0f; var dBest = -1f
                // The circle drawn last (lowest row, in front) that holds the point wins.
                for (rr in row + 2 downTo row - 1) {
                    val shift = if (rr and 1 == 0) 0f else r
                    val cyRow = rr * r * .5f
                    val col = floor((x - shift) / (2f * r) + .5f)
                    val cxRow = col * 2f * r + shift
                    val d = sqrt((x - cxRow).let { it * it } + (y - cyRow).let { it * it })
                    if (d < r && y <= cyRow) { cxBest = cxRow; cyBest = cyRow; dBest = d; break }
                }
                if (dBest < 0f) { mix(x, y, out); return }
                mix(cxBest, cyBest - r * .4f, out)
                val ring = fract(dBest / r * 3f)
                val line = 1f - smoothstep(.06f, .2f, abs(ring - .5f))
                val crown = (cyBest - y) / r
                out[0] = (out[0] + .05f * crown - .09f * line + (if (dBest > r * .94f) -.06f else 0f)).coerceIn(0f, 1f)
            }
            FieldTexture.ARCS -> {
                // Arcs (Truchet tiles): each tile joins its edges with two quarter circles, turned by the seed – the
                // bands run on and on like tracks through the field.
                mix(x, y, out)
                val size = .8f
                val gx = x / size; val gy = y / size
                val ix = floor(gx).toInt(); val iy = floor(gy).toInt()
                var u = gx - ix; val v = gy - iy
                if (hash(ix, iy, style.seed + 3) < .5f) u = 1f - u
                val d = minOf(abs(sqrt(u * u + v * v) - .5f), abs(sqrt((1f - u) * (1f - u) + (1f - v) * (1f - v)) - .5f))
                val band = 1f - smoothstep(.1f, .14f, d)
                val core = 1f - smoothstep(.0f, .05f, d)
                out[0] = (out[0] + .09f * band + .05f * core - .03f).coerceIn(0f, 1f)
                out[1] *= 1f + .15f * band; out[2] *= 1f + .15f * band
            }
            FieldTexture.BANDS -> {
                // Retro bands: broad parallel bands that bend once across the field, as on a seventies wall.
                mix(x, y, out)
                val bendX = (hash(style.seed, 2, 9) - .5f) * 2f
                val t = (x * .55f + y * .8f + 1.3f * sin(y * .38f + bendX * 2f + s * .1f)) * .9f
                val k = floor(t).toInt().mod(4)
                val u = fract(t)
                val edge = 1f - smoothstep(.0f, .04f, minOf(u, 1f - u))
                val shade = when (k) { 0 -> .08f; 1 -> .02f; 2 -> -.05f; else -> -.1f }
                out[0] = (out[0] + shade - .03f * edge).coerceIn(0f, 1f)
                out[1] *= 1f + .25f * (k - 1.5f) / 1.5f; out[2] *= 1f + .25f * (k - 1.5f) / 1.5f
            }
        }
    }

    /**
     * Build 173 · Netzplan: a little transit map over the field. Four lines run in steps of 45° from the edges through
     * the field, each in the colour of one of the spots (stronger and evened in lightness, as on a real map), with a
     * light casing; their bends and a few points between them are stations, white with a dark ring. The ground pales
     * a little, like the paper of a map. Where the lines lie depends on the seed.
     */
    private fun network(x: Float, y: Float, out: FloatArray) {
        mix(x, y, out)
        out[0] = (out[0] * .88f + .1f).coerceIn(0f, 1f); out[1] *= .7f; out[2] *= .7f
        val half = .1f; val casing = .05f; val aa = .035f
        for (k in mapLines.indices) {
            val line = mapLines[k]
            var d = Float.MAX_VALUE
            var i = 0
            while (i + 3 < line.size) { d = minOf(d, segmentDistance(x, y, line[i], line[i + 1], line[i + 2], line[i + 3])); i += 2 }
            if (d > half + casing + aa) continue
            val c = lineColour[k]
            val cased = 1f - smoothstep(half + casing - aa, half + casing, d)
            out[0] = out[0] + (.97f - out[0]) * cased; out[1] *= 1f - cased; out[2] *= 1f - cased
            val inside = 1f - smoothstep(half - aa, half, d)
            out[0] += (c[0] - out[0]) * inside; out[1] += (c[1] - out[1]) * inside; out[2] += (c[2] - out[2]) * inside
        }
        for (st in stations.indices step 2) {
            val d = sqrt((x - stations[st]).let { it * it } + (y - stations[st + 1]).let { it * it })
            if (d > .2f) continue
            val ring = 1f - smoothstep(.17f - aa, .17f, d)
            val fill = 1f - smoothstep(.11f - aa, .11f, d)
            out[0] += (.18f - out[0]) * ring; out[1] *= 1f - ring; out[2] *= 1f - ring
            out[0] += (.98f - out[0]) * fill
        }
        out[0] = out[0].coerceIn(0f, 1f)
    }

    /** The network's lines as flat lists of points (x0, y0, x1, y1, …) and its stations, built once per field. */
    private val mapLines: List<FloatArray>
    private val stations: FloatArray
    private val lineColour: List<FloatArray>

    init {
        val lines = ArrayList<FloatArray>(); val stops = ArrayList<Float>()
        val cols = WALLPAPER_GRID_COLUMNS.toFloat(); val rows = WALLPAPER_GRID_ROWS.toFloat()
        val dirX = floatArrayOf(1f, .70710677f, 0f, -.70710677f, -1f, -.70710677f, 0f, .70710677f)
        val dirY = floatArrayOf(0f, .70710677f, 1f, .70710677f, 0f, -.70710677f, -1f, -.70710677f)
        val seed = style.seed
        for (k in 0 until 4) {
            // Start on one side (each line on another), heading into the field.
            var px: Float; var py: Float; var dir: Int
            when (k) {
                0 -> { px = -.5f; py = 1.5f + hash(k, 1, seed) * (rows * .45f); dir = 0 }
                1 -> { px = .8f + hash(k, 2, seed) * (cols - 1.6f); py = -.5f; dir = 2 }
                2 -> { px = cols + .5f; py = rows * .5f + hash(k, 3, seed) * (rows * .4f); dir = 4 }
                else -> { px = .8f + hash(k, 4, seed) * (cols - 1.6f); py = rows + .5f; dir = 6 }
            }
            val points = ArrayList<Float>(); points.add(px); points.add(py)
            for (step in 0 until 9) {
                val length = 1.2f + 2.6f * hash(k * 31 + step, step * 7 + 1, seed)
                px += dirX[dir] * length; py += dirY[dir] * length
                points.add(px); points.add(py)
                val inside = px in 0f..cols && py in 0f..rows
                if (inside && step % 2 == 0) { stops.add(px); stops.add(py) }
                if (px < -1f || py < -1f || px > cols + 1f || py > rows + 1f) break
                // Turn by 45° now and then; never back into itself.
                val turn = hash(k * 17 + step, step * 13 + 5, seed)
                dir = (dir + when { turn < .3f -> -1; turn > .7f -> 1; else -> 0 }).mod(8)
                // Keep heading into the field when close to an edge.
                if (px < .6f && dirX[dir] < 0f) dir = 0
                if (px > cols - .6f && dirX[dir] > 0f) dir = 4
                if (py < .6f && dirY[dir] < 0f) dir = 2
                if (py > rows - .6f && dirY[dir] > 0f) dir = 6
            }
            lines.add(points.toFloatArray())
        }
        mapLines = lines; stations = stops.toFloatArray()
        // Each line in the colour of a spot; with fewer spots the hue turns on. Lightness evened, chroma raised.
        lineColour = (0 until 4).map { k ->
            val i = k % n.coerceAtLeast(1)
            var la = if (n > 0) a[i] else .1f; var lb = if (n > 0) b[i] else .05f
            if (k >= n) { val turn = (k / n.coerceAtLeast(1)) * 1.9f; val c = cos(turn); val sn = sin(turn); val ta = la * c - lb * sn; lb = la * sn + lb * c; la = ta }
            val chroma = hypot2(la, lb)
            val wanted = maxOf(chroma * 1.25f, .11f)
            if (chroma < .001f) { la = wanted; lb = 0f } else { la *= wanted / chroma; lb *= wanted / chroma }
            floatArrayOf(((if (n > 0) l[i] else .6f) * .4f + .36f).coerceIn(.42f, .7f), la, lb)
        }
    }
}

/** Distance from (x, y) to the segment (x0, y0)–(x1, y1). */
private fun segmentDistance(x: Float, y: Float, x0: Float, y0: Float, x1: Float, y1: Float): Float {
    val vx = x1 - x0; val vy = y1 - y0
    val t = (((x - x0) * vx + (y - y0) * vy) / (vx * vx + vy * vy).coerceAtLeast(1e-6f)).coerceIn(0f, 1f)
    return hypot2(x - (x0 + t * vx), y - (y0 + t * vy))
}

private const val PI_F = 3.1415927f

private fun fract(v: Float) = v - floor(v)
private fun smoothstep(e0: Float, e1: Float, v: Float): Float { val t = ((v - e0) / (e1 - e0)).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }

/** A stable pseudo-random number 0 … 1 for a lattice point. */
private fun hash(x: Int, y: Int, seed: Int): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1274126177
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xffffff) / 16777215f
}

/** Gradient noise (Perlin style), roughly −1 … 1. */
private fun noise(x: Float, y: Float): Float {
    val ix = floor(x).toInt(); val iy = floor(y).toInt()
    val fx = x - ix; val fy = y - iy
    fun grad(gx: Int, gy: Int, dx: Float, dy: Float): Float {
        val angle = hash(gx, gy, 0) * 6.2831855f
        return cos(angle) * dx + sin(angle) * dy
    }
    val ux = fx * fx * fx * (fx * (fx * 6f - 15f) + 10f); val uy = fy * fy * fy * (fy * (fy * 6f - 15f) + 10f)
    val n00 = grad(ix, iy, fx, fy); val n10 = grad(ix + 1, iy, fx - 1f, fy)
    val n01 = grad(ix, iy + 1, fx, fy - 1f); val n11 = grad(ix + 1, iy + 1, fx - 1f, fy - 1f)
    val nx0 = n00 + (n10 - n00) * ux; val nx1 = n01 + (n11 - n01) * ux
    return (nx0 + (nx1 - nx0) * uy) * 1.41f
}

private fun hypot2(a: Float, b: Float) = sqrt(a * a + b * b)

/** [octaves] of [noise], each rotated a little against the one before (no lattice streaks). */
private fun fbm(x0: Float, y0: Float, octaves: Int = 4): Float {
    var x = x0; var y = y0; var amp = .5f; var sum = 0f
    repeat(octaves) {
        sum += amp * noise(x, y)
        val nx = 1.6f * x + 1.2f * y; val ny = -1.2f * x + 1.6f * y
        x = nx + 1.7f; y = ny + 9.2f; amp *= .5f
    }
    return sum * 1.6f
}

/* Oklab (Björn Ottosson) for sRGB colours, without objects per pixel. */

internal fun argbToOklab(argb: Int): FloatArray {
    fun lin(c: Int): Float { val v = c / 255f; return if (v <= .04045f) v / 12.92f else ((v + .055f) / 1.055f).toDouble().pow(2.4).toFloat() }
    val r = lin((argb shr 16) and 0xff); val g = lin((argb shr 8) and 0xff); val b = lin(argb and 0xff)
    val l = cbrt(.4122214708f * r + .5363325363f * g + .0514459929f * b)
    val m = cbrt(.2119034982f * r + .6806995451f * g + .1073969566f * b)
    val s = cbrt(.0883024619f * r + .2817188376f * g + .6299787005f * b)
    return floatArrayOf(.2104542553f * l + .7936177850f * m - .0040720468f * s,
        1.9779984951f * l - 2.4285922050f * m + .4505937099f * s,
        .0259040371f * l + .7827717662f * m - .8086757660f * s)
}

internal fun oklabToArgb(lightness: Float, a: Float, b: Float): Int {
    val l = (lightness + .3963377774f * a + .2158037573f * b).let { it * it * it }
    val m = (lightness - .1055613458f * a - .0638541728f * b).let { it * it * it }
    val s = (lightness - .0894841775f * a - 1.2914855480f * b).let { it * it * it }
    fun gamma(v: Float): Int {
        val c = v.coerceIn(0f, 1f)
        val e = if (c <= .0031308f) 12.92f * c else 1.055f * c.toDouble().pow(1 / 2.4).toFloat() - .055f
        return (e * 255f).roundToInt().coerceIn(0, 255)
    }
    val r = gamma(4.0767416621f * l - 3.3077115913f * m + .2309699292f * s)
    val g = gamma(-1.2684380046f * l + 2.6097574011f * m - .3413193965f * s)
    val bl = gamma(-.0041960863f * l - .7034186147f * m + 1.7076147010f * s)
    return (0xff shl 24) or (r shl 16) or (g shl 8) or bl
}

/** Lightness difference of two ARGB colours in Oklab (for tests and checks). */
internal fun oklabDistance(x: Int, y: Int): Float {
    val p = argbToOklab(x); val q = argbToOklab(y)
    return sqrt((p[0] - q[0]).let { it * it } + (p[1] - q[1]).let { it * it } + (p[2] - q[2]).let { it * it })
}
