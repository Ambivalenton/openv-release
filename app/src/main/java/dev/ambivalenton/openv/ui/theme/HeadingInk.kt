// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import androidx.core.graphics.scale
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp

/*
 * Build 171 · free-standing headings ("Favoriten", "Häufig gesucht" …) stand on the page without a plate again. Their
 * colour follows the background: of the design's own colours, the one that stands out most against the average of
 * what lies behind (the design's ground, a colour field, a picture, a motif) – an accent when one is clearly
 * readable, otherwise a neutral of the design, even its ground colour when the picture behind is the opposite of it.
 * An outline in the colour that stands out most against the text keeps the edge clean over details of the picture.
 * The average is taken once per background (off the main thread for pictures), so nothing flickers while scrolling.
 */

/** Text and outline colour of a free-standing heading. */
data class HeadingInk(val fill: Color, val outline: Color)

/** Contrast an accent needs to be chosen over a neutral: comfortable for large type (WCAG AA for normal text). */
internal const val HEADING_ACCENT_CONTRAST = 4.5

/**
 * The heading colours for a backdrop whose average colour is [backdrop] (null: the design's own ground). Candidates are
 * the design's colours only: accents (primary, secondary, tertiary) are preferred when one reaches
 * [HEADING_ACCENT_CONTRAST]; otherwise the neutral (text, ground, surface, inverse) with the most contrast wins.
 * The outline is the design colour that stands out most against the chosen text colour.
 */
fun headingInk(scheme: ColorScheme, backdrop: Color?): HeadingInk {
    val behind = (backdrop ?: scheme.background).compositeOver(scheme.background)
    val accents = listOf(scheme.primary, scheme.secondary, scheme.tertiary)
    val neutrals = listOf(scheme.onBackground, scheme.background, scheme.surface, scheme.onSurface, scheme.inverseSurface,
        scheme.inverseOnSurface)
    val accent = accents.maxBy { contrastRatio(it, behind) }
    val fill = if (contrastRatio(accent, behind) >= HEADING_ACCENT_CONTRAST) accent
        else (accents + neutrals).maxBy { contrastRatio(it, behind) }
    val outline = (neutrals + accents).maxBy { contrastRatio(it, fill) }
    return HeadingInk(fill, outline)
}

/** The average colour of a backdrop [look] as it is drawn over [ground] (veil included); null for the design's own. */
internal fun wallpaperAverage(look: WallpaperLook?, ground: Color, pictureAverage: Color?): Color? {
    val raw = when (look) {
        null -> return null
        is WallpaperLook.Plain -> return ground
        is WallpaperLook.Solid -> look.color
        is WallpaperLook.Gradient -> averageOf(look.colors)
        is WallpaperLook.Picture, is WallpaperLook.Field -> pictureAverage ?: return null
        is WallpaperLook.Motif -> wallpaperMotif(look.id)?.let { lerp(lerp(it.ground, it.color, .22f), it.accent, .08f) } ?: return null
    }
    return lerp(raw.compositeOver(ground), ground, look.veil.coerceIn(0f, 1f))
}

/** Plain mean of [colors] in sRGB – the eye reads a blurred field roughly like this. */
internal fun averageOf(colors: List<Color>): Color = if (colors.isEmpty()) Color.Unspecified
    else Color(colors.sumOf { it.red.toDouble() }.toFloat() / colors.size, colors.sumOf { it.green.toDouble() }.toFloat() / colors.size,
        colors.sumOf { it.blue.toDouble() }.toFloat() / colors.size)

/** The mean colour of a picture, read from a small copy (call off the main thread). */
internal fun averageOf(image: ImageBitmap): Color {
    // Build 172: a picture decoded straight to the graphics memory (HARDWARE) cannot be read pixel by pixel; a small
    // readable copy is made first.
    val bitmap = image.asAndroidBitmap()
    val source = if (bitmap.config == android.graphics.Bitmap.Config.HARDWARE) bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else bitmap
    val small = source.scale(16, 16)
    val pixels = IntArray(16 * 16); small.getPixels(pixels, 0, 16, 0, 0, 16, 16)
    if (small !== source) small.recycle()
    if (source !== bitmap) source.recycle()
    var r = 0L; var g = 0L; var b = 0L
    for (p in pixels) { r += p shr 16 and 0xFF; g += p shr 8 and 0xFF; b += p and 0xFF }
    val n = pixels.size * 255f
    return Color(r / n, g / n, b / n)
}
