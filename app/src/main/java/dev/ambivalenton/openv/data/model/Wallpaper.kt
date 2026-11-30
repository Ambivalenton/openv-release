// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import kotlinx.serialization.Serializable

/*
 * Build 141 · "Hintergrund" (Design & Darstellung, between "Tag & Nacht" and "Schrift & Lesbarkeit"): what lies behind
 * the app – the design's own backdrop, nothing but its ground colour, a colour, a gradient or a picture of the person's
 * own. Pictures are copied once, at screen size, into the app's private storage; only their file names are stored here
 * (at most [WALLPAPER_MAX_PICTURES], newest first), so the person can switch between them. Nothing leaves the device:
 * a backup carries the names only, and on another device the design's own backdrop shows until a picture is chosen.
 */

@Serializable enum class WallpaperKind { DESIGN, PLAIN, COLOR, GRADIENT, PICTURE }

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
) {
    val hasImage get() = kind == WallpaperKind.PICTURE && isWallpaperName(image)
    /** Something else than the design's own backdrop is shown. */
    val active get() = when (kind) {
        WallpaperKind.DESIGN -> false
        WallpaperKind.PLAIN -> true
        WallpaperKind.COLOR -> color != null
        WallpaperKind.GRADIENT -> gradient.size >= 2
        WallpaperKind.PICTURE -> hasImage
    }
    val shownVeil get() = veil.coerceIn(WALLPAPER_MIN_VEIL, WALLPAPER_MAX_VEIL)
    /** The person's pictures that can be shown (names the app gave itself only). */
    val gallery get() = pictures.filter(::isWallpaperName)

    fun showingDesign() = copy(kind = WallpaperKind.DESIGN)
    fun showingPlain() = copy(kind = WallpaperKind.PLAIN)
    fun showingColor(value: Long) = copy(kind = WallpaperKind.COLOR, color = value)
    fun showingGradient(colors: List<Long>) = copy(kind = WallpaperKind.GRADIENT, gradient = colors.take(3))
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

const val WALLPAPER_DEFAULT_VEIL = .38f
const val WALLPAPER_MIN_VEIL = 0f
const val WALLPAPER_MAX_VEIL = .85f
const val WALLPAPER_MAX_PICTURES = 6

/** Only names the app gave itself: no paths, so a restored backup can never point outside the app's storage. */
fun isWallpaperName(name: String?): Boolean = name != null && Regex("wall-[0-9]{1,19}\\.jpg").matches(name)

/** A gradient to choose from; the name is read by TalkBack. */
data class WallpaperGradient(val nameKey: String, val colors: List<Long>)

/** Curated gradients: light, deep and in between, each calm enough to read on (with the veil). */
val wallpaperGradients = listOf(
    WallpaperGradient("Morgenrot", listOf(0xFFFFD1B8, 0xFFF79AA8, 0xFFB7A2E8)),
    WallpaperGradient("Lagune", listOf(0xFF0E5C74, 0xFF2BA6A0, 0xFFA8E6CF)),
    WallpaperGradient("Pfirsich", listOf(0xFFFFF1E0, 0xFFFFC8A8)),
    WallpaperGradient("Flieder", listOf(0xFFE7D6FF, 0xFFB9A3F2, 0xFF7C6FD6)),
    WallpaperGradient("Wiese", listOf(0xFFE6F9B8, 0xFF9EDFA5, 0xFF5BB8A4)),
    WallpaperGradient("Polarnacht", listOf(0xFF0B1A2A, 0xFF1D3B53, 0xFF2E6A6F)),
    WallpaperGradient("Abendhimmel", listOf(0xFF1F2A5A, 0xFF5B3A7E, 0xFFE0828F)),
    WallpaperGradient("Glut", listOf(0xFF2A0E0A, 0xFF7A2418, 0xFFE88A3A)),
)
