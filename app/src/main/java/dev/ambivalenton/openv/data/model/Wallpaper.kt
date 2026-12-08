// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import kotlinx.serialization.Serializable

/*
 * "Hintergrund" (Design & Darstellung): what lies behind
 * the app – the design's own backdrop, nothing but its ground colour, a colour, a gradient or a picture of the person's
 * own. Pictures are copied once, at screen size, into the app's private storage; only their file names are stored here
 * (at most [WALLPAPER_MAX_PICTURES], newest first), so the person can switch between them. Nothing leaves the device:
 * a backup carries the names only, and on another device the design's own backdrop shows until a picture is chosen.
 */

/** Build 142: COLOR is the person's own colour field (spots on a grid, spread and blurred); GRADIENT stays readable for
 * settings saved by 1.2.1.9 and is shown as such a field; MOTIF uses an illustration from the motif gallery. */
@Serializable enum class WallpaperKind { DESIGN, PLAIN, COLOR, GRADIENT, PICTURE, MOTIF }

/** Build 142 · one spot of colour on the grid of the colour field ([WALLPAPER_GRID_COLUMNS] × [WALLPAPER_GRID_ROWS]). */
@Serializable data class WallpaperDot(val column: Int, val row: Int, val color: Long)

const val WALLPAPER_GRID_COLUMNS = 6
const val WALLPAPER_GRID_ROWS = 11
const val WALLPAPER_MAX_DOTS = 24

@Serializable data class WallpaperSettings(
    val kind: WallpaperKind = WallpaperKind.DESIGN,
    /** The picture in use; kept while another kind is chosen, so it is one tap away. */
    val image: String? = null,
    /** Pictures chosen before, newest first. */
    val pictures: List<String> = emptyList(),
    val color: Long? = null,
    /** Two or three colours, top left to bottom right. */
    val gradient: List<Long> = emptyList(),
    /** How much of the design's ground colour lies over a colour, gradient or picture, so text stays readable. */
    val veil: Float = WALLPAPER_DEFAULT_VEIL,
    /** Build 142: the spots of the colour field. */
    val dots: List<WallpaperDot> = emptyList(),
    /** How far the spots spread into each other (0 = clear patches, 1 = one soft gradient). */
    val softness: Float = WALLPAPER_DEFAULT_SOFTNESS,
    /** How much a picture is blurred (0 = sharp). */
    val pictureBlur: Float = 0f,
    /** The chosen motif (ThemeMotifs.kt). */
    val motif: String? = null,
    /** Build 167: how the colour field flows, its texture, grain and colour strength. */
    val style: FieldStyle = FieldStyle(),
) {
    /** The colour field to show: the spots, or what 1.2.1.9 stored (one colour, a gradient), laid onto the grid. */
    val field: List<WallpaperDot> get() = dots.filter { it.column in 0 until WALLPAPER_GRID_COLUMNS && it.row in 0 until WALLPAPER_GRID_ROWS }
        .take(WALLPAPER_MAX_DOTS).ifEmpty {
            when {
                gradient.size >= 2 -> gradient.mapIndexed { i, c ->
                    val t = i.toFloat() / (gradient.size - 1)
                    WallpaperDot(Math.round(t * (WALLPAPER_GRID_COLUMNS - 1)), Math.round(t * (WALLPAPER_GRID_ROWS - 1)), c) }
                color != null -> listOf(WallpaperDot(WALLPAPER_GRID_COLUMNS / 2, WALLPAPER_GRID_ROWS / 2, color))
                else -> emptyList()
            }
        }
    val hasImage get() = kind == WallpaperKind.PICTURE && isWallpaperName(image)
    /** Something else than the design's own backdrop is shown. */
    val active get() = when (kind) {
        WallpaperKind.DESIGN -> false
        WallpaperKind.PLAIN -> true
        WallpaperKind.COLOR, WallpaperKind.GRADIENT -> field.isNotEmpty()
        WallpaperKind.PICTURE -> hasImage
        WallpaperKind.MOTIF -> motif != null
    }
    val shownVeil get() = veil.coerceIn(WALLPAPER_MIN_VEIL, WALLPAPER_MAX_VEIL)
    /** The person's pictures that can be shown (names the app gave itself only). */
    val gallery get() = pictures.filter(::isWallpaperName)

    fun showingDesign() = copy(kind = WallpaperKind.DESIGN)
    fun showingPlain() = copy(kind = WallpaperKind.PLAIN)
    fun showingColor(value: Long) = copy(kind = WallpaperKind.COLOR, color = value, dots = emptyList())
    fun showingGradient(colors: List<Long>) = copy(kind = WallpaperKind.GRADIENT, gradient = colors.take(3), dots = emptyList())
    /** The person's own colour field: [spots] spread with [spread] softness. */
    fun showingField(spots: List<WallpaperDot>, spread: Float, look: FieldStyle = style) =
        copy(kind = WallpaperKind.COLOR, dots = spots.distinctBy { it.column to it.row }.take(WALLPAPER_MAX_DOTS), softness = spread.coerceIn(0f, 1f),
            style = look.shown)
    fun showingMotif(id: String) = copy(kind = WallpaperKind.MOTIF, motif = id)
    fun showingPicture(name: String) = copy(kind = WallpaperKind.PICTURE, image = name,
        pictures = (listOf(name) + pictures.filter { it != name }).filter(::isWallpaperName).take(WALLPAPER_MAX_PICTURES))
    /** Without [name]; showing it, the next picture takes its place (or the design's backdrop when none is left). */
    fun withoutPicture(name: String): WallpaperSettings {
        val rest = pictures.filter { it != name }
        if (image != name) return copy(pictures = rest)
        val next = rest.firstOrNull(::isWallpaperName)
        return copy(image = next, pictures = rest, kind = if (kind == WallpaperKind.PICTURE && next == null) WallpaperKind.DESIGN else kind)
    }
    /** Pictures that fell out of the list ([WALLPAPER_MAX_PICTURES]) and may be deleted. */
    fun droppedBy(next: WallpaperSettings) = (pictures + listOfNotNull(image)).toSet() - (next.pictures + listOfNotNull(next.image)).toSet()
}

/** Older settings had one background. Until a half is edited, it still uses that background. */
fun AppSettings.wallpaperFor(night: Boolean): WallpaperSettings =
    (if (night) dayNight.nightWallpaper else dayNight.dayWallpaper) ?: wallpaper

fun AppSettings.withWallpaper(night: Boolean, change: (WallpaperSettings) -> WallpaperSettings): AppSettings {
    val edited = change(wallpaperFor(night))
    return copy(dayNight = if (night) dayNight.copy(nightWallpaper = edited) else dayNight.copy(dayWallpaper = edited))
}

internal fun AppSettings.wallpaperPictureNames(): Set<String> =
    listOf(wallpaperFor(false), wallpaperFor(true)).flatMap { it.gallery + listOfNotNull(it.image) }.toSet()

const val WALLPAPER_DEFAULT_VEIL = .38f
const val WALLPAPER_DEFAULT_SOFTNESS = .55f
const val WALLPAPER_MIN_VEIL = 0f
const val WALLPAPER_MAX_VEIL = .85f
const val WALLPAPER_MAX_PICTURES = 6

/** Only names the app gave itself: no paths, so a restored backup can never point outside the app's storage. */
fun isWallpaperName(name: String?): Boolean = name != null && Regex("wall-[0-9]{1,19}\\.jpg").matches(name)

/*
 * Build 167 · the colour field beyond its spots. The blend slider is split: from its middle (25 %) to the right the
 * spots melt softer and softer (the Gaussian of build 142), to the left they flow into each other – their positions are
 * bent by layered noise (domain warping), so the colours run like marbled ink or polar light with glowing seams. A
 * texture can be laid into the field (fluted glass, contour lines, facets, silk), a fine grain over it, and the colour
 * strength turned up or down. [seed] gives another pattern of the same spots.
 */
/** Build 167: the first five; build 171: twelve more (stored by name, so the order may grow at the end). */
@Serializable enum class FieldTexture { SMOOTH, FLUTED, CONTOURS, FACETS, SILK,
    RIPPLES, DUNES, WEAVE, MOSAIC, HONEYCOMB, HALFTONE, BRUSHED, CRACKLE, CAUSTICS, PINSTRIPE, SHIMMER, PAPER,
    /** Build 173. */ NETWORK, TERRAZZO, GRAPH, SCALES, ARCS, BANDS }

@Serializable data class FieldStyle(
    /** 0 = no flowing; else 0.25 (as calm as the middle of the slider) … 1 (strongly marbled). */
    val flow: Float = 0f,
    /** Fine grain over the field (0 … 1). */
    val grain: Float = 0f,
    /** Colour strength (0.5 muted … 1.5 vivid). */
    val vibrance: Float = 1f,
    val texture: FieldTexture = FieldTexture.SMOOTH,
    val seed: Int = 0,
    /** Build 171: how strongly the texture shows (0.2 faint … 1 full). */
    val textureStrength: Float = 1f,
    /** Build 171: lightness of the whole field (−0.3 darker … +0.3 lighter), in Oklab. */
    val lightness: Float = 0f,
    /** Build 171: edges darkened towards the corners (0 … 1), like light falling into the middle. */
    val vignette: Float = 0f,
) {
    val shown: FieldStyle get() = copy(flow = if (flow <= 0f) 0f else flow.coerceIn(FIELD_BLEND_START, 1f), grain = grain.coerceIn(0f, 1f),
        vibrance = vibrance.coerceIn(FIELD_VIBRANCE_MIN, FIELD_VIBRANCE_MAX),
        textureStrength = textureStrength.coerceIn(FIELD_TEXTURE_STRENGTH_MIN, 1f),
        lightness = lightness.coerceIn(-FIELD_LIGHTNESS_RANGE, FIELD_LIGHTNESS_RANGE), vignette = vignette.coerceIn(0f, 1f))
    /** The field looks as before build 167 (only the Gaussian blend). */
    val plain: Boolean get() = shown.let { it.flow == 0f && it.texture == FieldTexture.SMOOTH && it.vibrance == 1f &&
        it.lightness == 0f && it.vignette == 0f }
}

const val FIELD_TEXTURE_STRENGTH_MIN = .2f
const val FIELD_LIGHTNESS_RANGE = .3f

/** Where both halves of the blend slider start: in its middle. */
const val FIELD_BLEND_START = .25f
const val FIELD_VIBRANCE_MIN = .5f
const val FIELD_VIBRANCE_MAX = 1.5f

/** The split slider's position (−1 … 0 … 1) for a softness and a flow: left flows, right melts. */
fun fieldBlendPosition(softness: Float, flow: Float): Float =
    if (flow > 0f) -((flow - FIELD_BLEND_START) / (1f - FIELD_BLEND_START)).coerceIn(0f, 1f)
    else ((softness - FIELD_BLEND_START) / (1f - FIELD_BLEND_START)).coerceIn(0f, 1f)

/** Softness and flow for a slider [position]; both sides start at 25 % in the middle. */
fun fieldBlendValues(position: Float): Pair<Float, Float> {
    val p = position.coerceIn(-1f, 1f)
    val amount = FIELD_BLEND_START + (1f - FIELD_BLEND_START) * kotlin.math.abs(p)
    return if (p < 0f) FIELD_BLEND_START to amount else amount to 0f
}
