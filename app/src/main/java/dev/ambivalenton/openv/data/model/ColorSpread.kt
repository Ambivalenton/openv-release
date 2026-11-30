// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.color.utilities.Hct

/*
 * Build 139 · "Überall verwenden": the colours chosen in one palette (app design, departure board, timeline) carry over
 * to the others. Every palette is reduced to its essence – background, surface, accent, second accent, text – and every
 * target takes what it has a place for. Accent and background map one to one; what a source does not have is thought
 * up from what it has (a second accent turned a little around the colour wheel at the same strength and lightness, a
 * surface a touch towards the text, a readable text colour for the background) or the target keeps its own.
 */

/** The colours of one palette that other palettes can use; null: the source has no such colour. */
data class ColorEssence(val accent: Long, val background: Long? = null, val surface: Long? = null,
    val secondary: Long? = null, val text: Long? = null) { companion object }

enum class SpreadTarget(val titleKey: String, val detailKey: String) {
    APP_THEME("App-Design", "Hintergrund, Flächen, Akzente und Text"),
    BOARD("Anzeigetafel", "Hintergrund, Akzent und Text"),
    TIMELINE("Zeitstrahl", "Linienfarben aus dem Akzent"),
}

private fun Long.argb() = (this and 0xffffffffL).toInt()
private fun Int.long() = toLong() and 0xffffffffL

/** Relative luminance (sRGB) of an ARGB colour. */
internal fun spreadLuminance(color: Long): Double {
    fun channel(v: Int): Double { val c = v / 255.0; return if (c <= .04045) c / 12.92 else Math.pow((c + .055) / 1.055, 2.4) }
    val c = color.argb()
    return .2126 * channel((c shr 16) and 0xff) + .7152 * channel((c shr 8) and 0xff) + .0722 * channel(c and 0xff)
}

/** The app's own readable text colours on a light or a dark ground. */
fun spreadText(background: Long): Long = if (spreadLuminance(background) < .18) 0xFFF3F2EE else 0xFF181A1C

/** A second accent: the hue turned [turn] degrees, at least moderately colourful, at the accent's lightness. */
fun spreadSecondary(accent: Long, turn: Double = 38.0): Long {
    val hct = Hct.fromInt(accent.argb())
    return Hct.from((hct.hue + turn) % 360.0, maxOf(hct.chroma, 30.0), hct.tone).toInt().long()
}

/** A surface a touch above the background, towards the text. */
fun spreadSurface(background: Long, text: Long): Long {
    val b = background.argb(); val t = text.argb(); val f = .07
    fun mix(shift: Int) = (((b shr shift) and 0xff) * (1 - f) + ((t shr shift) and 0xff) * f).toInt().coerceIn(0, 255)
    return (0xff shl 24 or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)).long()
}

/** Accent and second accent of a set of line colours: the most colourful one, then the one most different in hue. */
fun ColorEssence.Companion.fromLineColors(colors: Collection<Long>): ColorEssence? {
    val hcts = colors.distinct().map { it to Hct.fromInt(it.argb()) }
    val accent = hcts.maxByOrNull { it.second.chroma } ?: return null
    fun distance(a: Double, b: Double) = minOf(Math.abs(a - b), 360 - Math.abs(a - b))
    val second = hcts.filter { it.first != accent.first && it.second.chroma >= 16 }.maxByOrNull { distance(it.second.hue, accent.second.hue) }
    return ColorEssence(accent.first, secondary = second?.first)
}

/** The app design's colours with the essence carried in; what the essence lacks keeps the design's own colour. */
fun ColorEssence.toAppColors(base: AppThemeColors): AppThemeColors {
    val background = background ?: base.background
    val text = text ?: if (this.background != null) spreadText(background) else base.text
    return AppThemeColors(background, surface ?: if (this.background != null) spreadSurface(background, text) else base.surface,
        accent, secondary ?: spreadSecondary(accent), text)
}

fun ColorEssence.toBoardColors(base: BoardColors): BoardColors {
    val background = background ?: base.background
    val text = text ?: if (this.background != null) spreadText(background) else base.foreground
    return BoardColors(text, background, accent)
}

/**
 * Carries [essence] into the chosen [targets] of the current selection: the app design in use (when one is chosen),
 * the board design in use (starting from [boardBase], its colours now) and the timeline design in use.
 */
fun AppSettings.withSpreadColors(essence: ColorEssence, targets: Set<SpreadTarget>, boardBase: BoardColors): AppSettings {
    var next = this
    if (SpreadTarget.APP_THEME in targets) appTheme?.let { theme ->
        val colors = essence.toAppColors(appThemeColors[theme] ?: theme.defaultColors())
        next = next.copy(appThemeColors = next.appThemeColors + (theme to colors))
    }
    if (SpreadTarget.BOARD in targets) {
        val design = board.design
        val colors = essence.toBoardColors(board.customColors[design] ?: boardBase)
        next = next.copy(board = next.board.copy(customColors = next.board.customColors + (design to colors)))
    }
    if (SpreadTarget.TIMELINE in targets)
        next = next.withTimelinePalette(timelineTheme, TimelinePaletteOverride(seed = essence.accent))
    return next
}
