// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.data.model.*
import dev.ambivalenton.openv.rendering.isOperatingSystem

/*
 * Build 142 · the motifs the designs used to carry behind them – textures, shapes, scenes of light, festive artwork,
 * screen wallpapers and the signatures of the design languages. The designs themselves now lie on colour and
 * gradients only (drawThemeGround); every motif is a choice under "Hintergrund" and is drawn in the colours of the
 * design in use, so it always fits. Ids are stable strings ("glass:AURORA", "texture:CATALOG_STARCHART", …).
 */

enum class MotifFamily(val titleKey: String) {
    LIGHT("Licht & Glas"), SHAPES("Formen"), PATTERNS("Muster"), LANGUAGES("Designsprachen"), FEASTS("Feste & Regenbögen"), SCREENS("Bildschirm-Epochen")
}

data class WallpaperMotif(val id: String, val titleKey: String, val family: MotifFamily)

private val glassMotifTitles = mapOf(
    GlassField.AURORA to "Polarlicht", GlassField.PRISM to "Prisma", GlassField.PLUMAGE to "Pfauenauge", GlassField.SKY to "Himmelsglanz",
    GlassField.ORBS to "Kugeln", GlassField.RIBBONS to "Bänder", GlassField.SHARDS to "Splitter",
    GlassField.TRAILS to "Lichtbahnen", GlassField.TUNNEL to "Tunnellichter", GlassField.BEAMS to "Lichtkegel")

private val shapeMotifTitles = mapOf(
    LanguageBackdrop.AURORA to "Lichtband", LanguageBackdrop.HORIZON to "Ferne Sonne", LanguageBackdrop.CRESCENT to "Mondsichel",
    LanguageBackdrop.MEDALLION to "Medaillon", LanguageBackdrop.SHAPES to "Grundformen", LanguageBackdrop.DOTS to "Punktraster")

/** The seasonal artworks (festivals, rainbows, winter). */
private val seasonalMotifThemes = listOf(AppTheme.FESTIVAL_CHRISTMAS, AppTheme.FESTIVAL_DIWALI, AppTheme.FESTIVAL_EID, AppTheme.FESTIVAL_HALLOWEEN,
    AppTheme.FESTIVAL_HANUKKAH, AppTheme.FESTIVAL_HOLI, AppTheme.FESTIVAL_LUNAR, AppTheme.FESTIVAL_MUERTOS, AppTheme.FESTIVAL_NOWRUZ,
    AppTheme.FESTIVAL_VESAK, AppTheme.FESTIVAL_YULE, AppTheme.RAINBOW_CLASSIC, AppTheme.RAINBOW_SKY, AppTheme.RAINBOW_BERRY, AppTheme.RAINBOW_CITRUS,
    AppTheme.RAINBOW_MOON, AppTheme.RAINBOW_SUNSET, AppTheme.RAINBOW_TIDAL, AppTheme.RAINBOW_AMETHYST, AppTheme.RAINBOW_FERN, AppTheme.RAINBOW_SOLAR,
    AppTheme.RAINBOW_FLUID, AppTheme.RAINBOW_MEADOW, AppTheme.RAINBOW_LILAC, AppTheme.VIVALDI_INVERNO)

/** Every motif, family by family; patterns are named after a design that wore them. */
val wallpaperMotifs: List<WallpaperMotif> by lazy {
    val shown = groupedAppThemes().flatMap { it.second }
    val light = GlassField.entries.mapNotNull { f -> glassMotifTitles[f]?.let { WallpaperMotif("glass:${f.name}", it, MotifFamily.LIGHT) } }
    val shapes = shapeMotifTitles.map { (b, t) -> WallpaperMotif("backdrop:${b.name}", t, MotifFamily.SHAPES) }
    val patterns = shown.filter { it.texture != ThemeTexture.NONE && it.texture != ThemeTexture.GLASS && !it.texture.name.startsWith("OS_") && !it.isOperatingSystem }
        .distinctBy { it.texture }.map { WallpaperMotif("texture:${it.texture.name}", it.titleKey, MotifFamily.PATTERNS) }
    // Only the languages that carry a signature of their own (the others are plain).
    val languages = listOf(ThemeLanguage.SOFT_RELIEF, ThemeLanguage.CLAY, ThemeLanguage.TONAL, ThemeLanguage.JAPANDI, ThemeLanguage.ORGANIC,
        ThemeLanguage.GLOW_EDGE)
        .mapNotNull { l -> l.themeGroup?.let { g -> WallpaperMotif("language:${l.name}", g.titleKey, MotifFamily.LANGUAGES) } }
    val feasts = seasonalMotifThemes.filter { it in shown }.map { WallpaperMotif("season:${it.name}", it.titleKey, MotifFamily.FEASTS) }
    // Some screen eras had a plain desktop: only those with a picture of their own become motifs.
    val screens = shown.filter { it.isOperatingSystem && drawsSomething("screen:${it.name}") }
        .map { WallpaperMotif("screen:${it.name}", it.titleKey, MotifFamily.SCREENS) }
    light + shapes + patterns + languages + feasts + screens
}

fun wallpaperMotif(id: String?): WallpaperMotif? = id?.let { i -> wallpaperMotifs.firstOrNull { it.id == i } }

/** The motifs offered first: the scenes of light, then one of each other family. */
val featuredMotifs: List<WallpaperMotif> get() =
    wallpaperMotifs.filter { it.family == MotifFamily.LIGHT }.take(6) + MotifFamily.entries.drop(1).mapNotNull { f -> wallpaperMotifs.firstOrNull { it.family == f } }

/** Draws motif [id] filling this scope in the colours of the design in use; [drift] moves the scenes of light. */
internal fun DrawScope.drawWallpaperMotif(id: String, bg: Color, primary: Color, secondary: Color, drift: Float = 0f) {
    val dark = bg.luminance() < .3f
    val kind = id.substringBefore(':'); val name = id.substringAfter(':')
    when (kind) {
        "glass" -> GlassField.entries.firstOrNull { it.name == name }?.let { drawGlassField(it, bg, primary, secondary, dark, drift) }
        "backdrop" -> LanguageBackdrop.entries.firstOrNull { it.name == name }?.let { drawBackdropMotif(it, bg, primary, secondary) }
        "texture" -> ThemeTexture.entries.firstOrNull { it.name == name }?.let { texture ->
            val ink = if (texture in setOf(ThemeTexture.CIRCUITS, ThemeTexture.ROUTES)) primary else secondary
            drawTextureMotif(texture, ink, bg, dark)
        }
        "language" -> ThemeLanguage.entries.firstOrNull { it.name == name }?.let { language ->
            AppTheme.entries.firstOrNull { it.themeLanguage == language && it.dark == dark }?.let { drawThemeLanguageBackdrop(it, bg, primary, secondary) }
        }
        "season" -> AppTheme.entries.firstOrNull { it.name == name }?.let { drawSeasonalThemeArtwork(it, secondary, motif = true) }
        "screen" -> AppTheme.entries.firstOrNull { it.name == name }?.let { drawSystemWallpaper(it, bg, primary, secondary) }
    }
}

private fun DrawScope.drawTextureMotif(texture: ThemeTexture, ink: Color, bg: Color, dark: Boolean) {
    when (texture) {
        ThemeTexture.GRID -> {
            val step = 32.dp.toPx(); val line = ink.copy(alpha = .065f)
            var x = 0f; while (x < size.width) { drawLine(line, Offset(x, 0f), Offset(x, size.height), 1f); x += step }
            var y = 0f; while (y < size.height) { drawLine(line, Offset(0f, y), Offset(size.width, y), 1f); y += step }
        }
        ThemeTexture.PAPER, ThemeTexture.CONCRETE -> {
            val dot = (if (dark) Color.White else Color.Black).copy(alpha = .035f)
            val step = 8.dp.toPx(); var y = 3f; var row = 0
            while (y < size.height && row < 600) { var x = (row % 3) * 3f; while (x < size.width) { drawCircle(dot, .65f, Offset(x, y)); x += step }; y += step; row++ }
        }
        ThemeTexture.WOOD -> { var y = 0f; while (y < size.height) { drawLine(Color(0xFFD8B878).copy(alpha = .055f), Offset(0f, y), Offset(size.width, y + 12.dp.toPx()), 1f); y += 10.dp.toPx() } }
        else -> drawDecorativeThemeTexture(texture, ink, buildFullThemeBackdrop(texture, Size(size.width, size.height)), bg)
    }
}

/** Whether motif [id] leaves any mark on a small dark ground (checked once, when the catalogue is built). */
private fun drawsSomething(id: String): Boolean = runCatching {
    val w = 48; val h = 96
    val image = androidx.compose.ui.graphics.ImageBitmap(w, h)
    val ground = Color(0xFF15161B)
    androidx.compose.ui.graphics.drawscope.CanvasDrawScope().draw(androidx.compose.ui.unit.Density(1f), androidx.compose.ui.unit.LayoutDirection.Ltr,
        androidx.compose.ui.graphics.Canvas(image), Size(w.toFloat(), h.toFloat())) {
        drawRect(ground); drawWallpaperMotif(id, ground, Color(0xFFFF7AC6), Color(0xFF6FD8FF))
    }
    val pixels = IntArray(w * h); image.readPixels(pixels)
    pixels.any { it != pixels[0] }
}.getOrDefault(true)
