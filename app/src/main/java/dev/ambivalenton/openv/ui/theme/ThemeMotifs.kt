// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import dev.ambivalenton.openv.data.model.AppThemeGroup
import dev.ambivalenton.openv.data.model.AppThemeGroup.*
import dev.ambivalenton.openv.data.model.DesignSection
import dev.ambivalenton.openv.data.model.section

internal enum class MotifForm { HAZE, CONTOURS, FOLD, LENS, RIBBON, FACET, ROUTES, TERRACES, BLOCKS, WEAVE, FAN, PIXEL, ORBITS }

internal data class WallpaperMotif(
    val id: String,
    val titleKey: String,
    val group: AppThemeGroup,
    val form: MotifForm,
    val color: Color,
    val accent: Color,
    val focus: Offset,
    val lean: Float,
    val intensity: Float,
)

private fun motif(
    id: String, title: String, group: AppThemeGroup, form: MotifForm,
    color: Long, accent: Long, x: Float, y: Float, lean: Float, intensity: Float = 1f,
) = WallpaperMotif(id, title, group, form, Color(color), Color(accent), Offset(x, y), lean, intensity)

internal val wallpaperMotifs = listOf(
    // Schlicht & klar
    motif("silk-slate", "Schieferseide", CLEAN, MotifForm.HAZE, 0xFF809DB0, 0xFFB8C5DD, .82f, .42f, -.36f, .82f),
    motif("porcelain-fold", "Porzellanfalte", TONAL, MotifForm.FOLD, 0xFFA8A4C4, 0xFFDFCCDB, .78f, .66f, .42f, .85f),
    motif("quiet-contours", "Stille Konturen", OUTLINE, MotifForm.CONTOURS, 0xFF799C9E, 0xFFB7C8AD, .90f, .72f, -.28f, .82f),
    motif("paper-moon", "Papiermond", JAPANDI, MotifForm.LENS, 0xFFB99778, 0xFFDAB193, .74f, .34f, -.20f, .84f),
    motif("bento-pebble", "Kieselraster", BENTO, MotifForm.BLOCKS, 0xFF8A9DAC, 0xFFB1BAA4, .72f, .68f, .08f, .82f),
    motif("chalk-light", "Kreidelicht", CLEAN, MotifForm.TERRACES, 0xFFADACA7, 0xFFD1BEB0, .34f, .83f, -.58f, .78f),
    // Modern & Material
    motif("glacier-edge", "Gletscherkante", GLASS, MotifForm.FACET, 0xFF75B8D5, 0xFFB9C9F0, .77f, .32f, .45f),
    motif("satin-cloud", "Satinschleier", FROST, MotifForm.RIBBON, 0xFF9A9BC9, 0xFFD7B5D9, .40f, .62f, -.43f, .92f),
    motif("blue-hour-tracks", "Blaue Stunde", TRAILS, MotifForm.ROUTES, 0xFF5C9CD1, 0xFFD0A8E3, .64f, .66f, -.72f, 1.04f),
    motif("violet-afterimage", "Violettes Nachbild", NEON, MotifForm.RIBBON, 0xFFA785EB, 0xFF77C8D1, .78f, .71f, .72f, 1.15f),
    motif("soft-alabaster", "Alabasterrelief", SOFT_RELIEF, MotifForm.LENS, 0xFFD1B5A2, 0xFFE9DAC5, .82f, .59f, .37f),
    motif("tidal-fold", "Gezeitenfalte", ORGANIC, MotifForm.FOLD, 0xFF67ABB4, 0xFFACC5AC, .21f, .69f, -.56f),
    motif("night-halo", "Nachtkranz", GLOW_EDGE, MotifForm.ORBITS, 0xFF779BDF, 0xFFB99CDD, .82f, .31f, .22f),
    motif("opal-blocks", "Opalkacheln", TILES, MotifForm.BLOCKS, 0xFF73B7A2, 0xFFD2AD9D, .36f, .68f, -.22f),
    motif("dew-veil", "Taunebel", SOFT, MotifForm.HAZE, 0xFF89BEA5, 0xFFB6A9DB, .27f, .50f, .69f),
    motif("liquid-opal", "Flüssiger Opal", GLASS, MotifForm.LENS, 0xFF83C5C6, 0xFFD6ABCD, .22f, .38f, -.64f, 1.08f),
    motif("prism-rain", "Prismenregen", FROST, MotifForm.FACET, 0xFF9F9FD9, 0xFF83C7BE, .31f, .77f, -.81f, 1.08f),
    // Kräftig & grafisch
    motif("concrete-terrace", "Betonterrasse", ARCHITECTURE, MotifForm.TERRACES, 0xFF909EAF, 0xFFCAA585, .73f, .68f, .52f),
    motif("signal-coral", "Signalkoralle", NEO_BRUTAL, MotifForm.FACET, 0xFFC7686C, 0xFFDEAD72, .82f, .59f, -.19f, 1.16f),
    motif("ochre-division", "Ockerschnitt", COLOR_BLOCK, MotifForm.FAN, 0xFFCC965E, 0xFFA4ADB7, .23f, .77f, -.58f),
    motif("transit-diagram", "Linienwechsel", BOLD, MotifForm.ROUTES, 0xFF6A9FAD, 0xFFCC8F76, .35f, .52f, .66f),
    motif("riso-shift", "Riso-Versatz", PRINT, MotifForm.CONTOURS, 0xFF9A78A9, 0xFFD29586, .72f, .62f, -.72f),
    motif("elevated-track", "Hochbahn", CITY, MotifForm.TERRACES, 0xFF697EAC, 0xFF8DBAB2, .22f, .52f, -.24f),
    motif("amber-interchange", "Bernsteinweiche", CITY, MotifForm.ROUTES, 0xFFC49161, 0xFF77A4CD, .81f, .77f, .24f, 1.10f),
    // Verspielt & fröhlich
    motif("apricot-clay", "Aprikosenknete", CLAY, MotifForm.LENS, 0xFFD79B93, 0xFFE5BD8D, .30f, .70f, .52f),
    motif("jelly-bubbles", "Geleeblasen", PLAY, MotifForm.LENS, 0xFFBD8ADB, 0xFF77C4C1, .80f, .75f, -.20f, 1.18f),
    motif("pixel-garden", "Pixelgarten", GAMING, MotifForm.PIXEL, 0xFF79A389, 0xFFC1AAE1, .75f, .76f, .87f),
    motif("paw-trails", "Pfotenpfad", PETS, MotifForm.CONTOURS, 0xFFBA9B89, 0xFFE3B9AB, .27f, .61f, .70f),
    motif("pastel-spectrum", "Pastellspektrum", RAINBOWS, MotifForm.RIBBON, 0xFFD194B1, 0xFF85BDD1, .20f, .54f, -.24f),
    motif("marshmallow", "Wolkenzucker", PLAY, MotifForm.FOLD, 0xFFD49BC7, 0xFFD0B6E9, .69f, .48f, .82f, .92f),
    // Natur & Handwerk
    motif("salt-marsh", "Salzwiese", NATURE, MotifForm.FOLD, 0xFF8EA486, 0xFFB6C7AB, .24f, .77f, .20f),
    motif("dune-light", "Dünenlicht", NATURE, MotifForm.FAN, 0xFFC39A71, 0xFFCFBDA1, .79f, .81f, .30f),
    motif("rice-paper", "Reispapier", PAPER, MotifForm.FOLD, 0xFFBDB18D, 0xFFD3C5AC, .78f, .46f, -.74f, .86f),
    motif("indigo-thread", "Indigofaden", TEXTILES, MotifForm.WEAVE, 0xFF7587BD, 0xFFAFBACD, .36f, .70f, -.31f),
    motif("smoky-quartz", "Rauchquarz", MINERALS, MotifForm.FACET, 0xFFAE888D, 0xFFCCB4A9, .76f, .72f, .82f),
    motif("matcha-foam", "Matchaschaum", CAFE, MotifForm.HAZE, 0xFF8DA676, 0xFFE3D2AB, .30f, .56f, -.82f),
    motif("far-orbit", "Ferne Umlaufbahn", COSMOS, MotifForm.ORBITS, 0xFF888BCB, 0xFF8ABDBF, .26f, .44f, -.64f),
    motif("linen-watermark", "Wasserzeichen in Leinen", TEXTILES, MotifForm.WEAVE, 0xFFB2A387, 0xFFCBBBD1, .76f, .65f, .75f, .85f),
    // Retro & Epochen
    motif("phosphor-window", "Phosphorfenster", SYSTEMS, MotifForm.PIXEL, 0xFF6DAF98, 0xFF77ACCA, .28f, .54f, -.78f, 1.05f),
    motif("chrome-wave", "Chromwelle", RETRO, MotifForm.RIBBON, 0xFF7DA3DD, 0xFFCE8BB1, .50f, .69f, .05f, 1.14f),
    motif("deco-arcade", "Art-déco-Arkade", ART, MotifForm.FAN, 0xFFBD956F, 0xFF7CAFA8, .75f, .74f, -.72f),
    motif("sunset-window", "Sonnenfenster", RETRO, MotifForm.BLOCKS, 0xFFCD876C, 0xFFDCB579, .35f, .67f, .66f, 1.09f),
    motif("bloom-study", "Studie in Flieder", ART, MotifForm.HAZE, 0xFFAE92C4, 0xFFD2ACBF, .73f, .60f, -.56f),
    // Prunk & Feste
    motif("gold-leaf", "Blattgold", ORNATE, MotifForm.FAN, 0xFFC8A06A, 0xFFD8BCA2, .78f, .60f, .68f),
    motif("velvet-light", "Samtlicht", ORNATE, MotifForm.FOLD, 0xFF9E6B9E, 0xFFC8988F, .28f, .69f, .74f, 1.04f),
    motif("vivaldi-mist", "Vivaldis Morgennebel", SEASONS, MotifForm.TERRACES, 0xFF9CAABD, 0xFFD9C2BD, .35f, .76f, .19f),
    motif("summer-movement", "Sommersatz", SEASONS, MotifForm.HAZE, 0xFFCC946C, 0xFFDABF8A, .80f, .37f, -.18f),
    motif("lantern-silk", "Laternenseide", FESTIVALS, MotifForm.LENS, 0xFFC88183, 0xFFDDB975, .65f, .45f, .77f, 1.07f),
    motif("festive-light-fan", "Festlicher Lichtfächer", FESTIVALS, MotifForm.FAN, 0xFFAD8BE1, 0xFFDC9D88, .22f, .82f, -.11f, 1.15f),
)

internal val wallpaperMotifsBySection = wallpaperMotifs.groupBy { it.group.section }
private val wallpaperMotifsById = wallpaperMotifs.associateBy { it.id }

internal fun featuredWallpaperMotifs(group: AppThemeGroup): List<WallpaperMotif> {
    val section = wallpaperMotifsBySection.getValue(group.section)
    val fromGroup = section.filter { it.group == group }
    val fromOtherSections = DesignSection.entries.filterNot { it == group.section }
        .map { wallpaperMotifsBySection.getValue(it).first() }
    return (fromGroup.take(2) + section.filterNot { it.group == group }.take(1) + fromOtherSections).take(4)
}

/** The saved string stays readable when updating the app or restoring an older export. */
internal fun wallpaperMotif(id: String?): WallpaperMotif? {
    if (id == null) return null
    wallpaperMotifsById[id]?.let { return it }
    val replacement = when (id) {
        "glass:AURORA" -> "satin-cloud"
        "glass:PRISM", "glass:SHARDS" -> "glacier-edge"
        "glass:PLUMAGE", "glass:ORBS" -> "liquid-opal"
        "glass:SKY", "backdrop:HORIZON" -> "dune-light"
        "glass:RIBBONS", "backdrop:AURORA" -> "pastel-spectrum"
        "glass:TRAILS", "glass:TUNNEL", "glass:BEAMS", "texture:ROUTES", "texture:CIRCUITS" -> "blue-hour-tracks"
        "backdrop:CRESCENT" -> "paper-moon"
        "backdrop:MEDALLION" -> "gold-leaf"
        "backdrop:SHAPES", "backdrop:DOTS" -> "bento-pebble"
        "language:SOFT_RELIEF" -> "soft-alabaster"
        "language:CLAY" -> "apricot-clay"
        "language:TONAL" -> "porcelain-fold"
        "language:JAPANDI" -> "paper-moon"
        "language:ORGANIC" -> "tidal-fold"
        "language:GLOW_EDGE" -> "night-halo"
        "texture:CATALOG_STARCHART", "texture:CATALOG_ECLIPSE", "texture:CATALOG_CRATERS",
        "texture:STARS", "texture:ORBITS" -> "far-orbit"
        "texture:CATALOG_FACETS", "texture:CATALOG_AGATE", "texture:CATALOG_MARBLE",
        "texture:CATALOG_BRUSHED", "texture:CATALOG_TERRAZZO" -> "smoky-quartz"
        "texture:CATALOG_TARTAN", "texture:CATALOG_HERRINGBONE", "texture:CATALOG_SASHIKO",
        "texture:CATALOG_WEAVE", "texture:CATALOG_IKAT" -> "indigo-thread"
        "texture:CATALOG_ARCADES", "texture:CATALOG_ISOMETRIC", "texture:CATALOG_COLONNADE",
        "texture:CATALOG_STAIRCASE", "texture:CONCRETE" -> "concrete-terrace"
        "texture:CATALOG_COFFEE_RINGS", "texture:CATALOG_TEA_SPRIGS" -> "matcha-foam"
        "texture:CATALOG_PAWS", "texture:CATALOG_BONES", "texture:CATALOG_YARN" -> "paw-trails"
        "texture:CATALOG_DPAD", "texture:CATALOG_PIXEL_HEARTS", "texture:PIXELS" -> "pixel-garden"
        "texture:LEAVES", "texture:FIREFLIES" -> "salt-marsh"
        "texture:DUNES" -> "dune-light"
        "texture:DECO" -> "deco-arcade"
        "texture:VELVET" -> "velvet-light"
        "texture:PAPER", "texture:KRAFT", "texture:NEWSPRINT" -> "rice-paper"
        else -> when {
            id.startsWith("season:RAINBOW_") -> "pastel-spectrum"
            id.startsWith("season:VIVALDI_") -> "vivaldi-mist"
            id.startsWith("season:FESTIVAL_") -> "lantern-silk"
            id.startsWith("screen:OS_") -> "phosphor-window"
            id.startsWith("texture:") -> "quiet-contours"
            else -> return null
        }
    }
    return wallpaperMotifsById.getValue(replacement)
}
