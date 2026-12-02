// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
    val ground: Color,
    val color: Color,
    val accent: Color,
    val focus: Offset,
    val lean: Float,
    val intensity: Float,
) {
    val dark: Boolean get() = ground.luminance() < .3f
    val previewInk: Color get() = if (dark) Color(0xFFF3EDF8) else Color(0xFF211C25)
}

private fun motif(
    id: String, title: String, group: AppThemeGroup, form: MotifForm,
    ground: Long, color: Long, accent: Long, x: Float, y: Float, lean: Float, intensity: Float = 1f,
) = WallpaperMotif(id, title, group, form, Color(ground), Color(color), Color(accent), Offset(x, y), lean, intensity)

internal val wallpaperMotifs = listOf(
    // Schlicht & klar
    motif("silk-slate", "Schieferseide", CLEAN, MotifForm.HAZE, 0xFFDFE7EB, 0xFF809DB0, 0xFFB8C5DD, .82f, .42f, -.36f, .82f),
    motif("porcelain-fold", "Porzellanfalte", TONAL, MotifForm.FOLD, 0xFFF7F0F6, 0xFFA8A4C4, 0xFFDFCCDB, .78f, .66f, .42f, .85f),
    motif("quiet-contours", "Stille Konturen", OUTLINE, MotifForm.CONTOURS, 0xFF242A31, 0xFF799C9E, 0xFFB7C8AD, .90f, .72f, -.28f, .82f),
    motif("paper-moon", "Papiermond", JAPANDI, MotifForm.LENS, 0xFFF6EBDD, 0xFFB99778, 0xFFDAB193, .74f, .34f, -.20f, .84f),
    motif("bento-pebble", "Kieselraster", BENTO, MotifForm.BLOCKS, 0xFFD6DEE0, 0xFF8A9DAC, 0xFFB1BAA4, .72f, .68f, .08f, .82f),
    motif("chalk-light", "Kreidelicht", CLEAN, MotifForm.TERRACES, 0xFFEEEAE2, 0xFFADACA7, 0xFFD1BEB0, .34f, .83f, -.58f, .78f),
    // Modern & Material
    motif("glacier-edge", "Gletscherkante", GLASS, MotifForm.FACET, 0xFFDEF0F8, 0xFF75B8D5, 0xFFB9C9F0, .77f, .32f, .45f),
    motif("satin-cloud", "Satinschleier", FROST, MotifForm.RIBBON, 0xFF2C253A, 0xFF9A9BC9, 0xFFD7B5D9, .40f, .62f, -.43f, .92f),
    motif("blue-hour-tracks", "Blaue Stunde", TRAILS, MotifForm.ROUTES, 0xFF11243B, 0xFF5C9CD1, 0xFFD0A8E3, .64f, .66f, -.72f, 1.04f),
    motif("violet-afterimage", "Violettes Nachbild", NEON, MotifForm.RIBBON, 0xFF30214D, 0xFFD388FF, 0xFF56DFC9, .78f, .71f, .72f, 1.48f),
    motif("soft-alabaster", "Alabasterrelief", SOFT_RELIEF, MotifForm.LENS, 0xFFF4ECE0, 0xFFD1B5A2, 0xFFE9DAC5, .82f, .59f, .37f),
    motif("tidal-fold", "Gezeitenfalte", ORGANIC, MotifForm.FOLD, 0xFFD5EEE9, 0xFF67ABB4, 0xFFACC5AC, .21f, .69f, -.56f),
    motif("night-halo", "Nachtkranz", GLOW_EDGE, MotifForm.ORBITS, 0xFF111727, 0xFF779BDF, 0xFFB99CDD, .82f, .31f, .22f),
    motif("opal-blocks", "Opalkacheln", TILES, MotifForm.BLOCKS, 0xFFDFE9E1, 0xFF73B7A2, 0xFFD2AD9D, .36f, .68f, -.22f),
    motif("dew-veil", "Taunebel", SOFT, MotifForm.HAZE, 0xFFE9F4EB, 0xFF89BEA5, 0xFFB6A9DB, .27f, .50f, .69f),
    motif("liquid-opal", "Flüssiger Opal", GLASS, MotifForm.LENS, 0xFFE8DFF3, 0xFF62B9BA, 0xFFC59ADE, .22f, .38f, -.64f, 1.24f),
    motif("prism-rain", "Prismenregen", FROST, MotifForm.FACET, 0xFF263358, 0xFFA59EF3, 0xFF7AE2CD, .31f, .77f, -.81f, 1.26f),
    // Build 155 · "Facettenglas".
    motif("gem-facets", "Edelsteinschliff", FACETS, MotifForm.FACET, 0xFF141A2E, 0xFFB39CFF, 0xFF6FE0D2, .70f, .36f, .58f, 1.30f),
    motif("quartz-light", "Quarzlicht", FACETS, MotifForm.FACET, 0xFFF4ECF2, 0xFFD196B8, 0xFF9FB8E8, .26f, .70f, -.46f, 1.12f),
    // Kräftig & grafisch
    motif("concrete-terrace", "Betonterrasse", ARCHITECTURE, MotifForm.TERRACES, 0xFFDBDBD8, 0xFF909EAF, 0xFFCAA585, .73f, .68f, .52f),
    motif("signal-coral", "Signalkoralle", NEO_BRUTAL, MotifForm.FACET, 0xFFF5C2B5, 0xFFD75265, 0xFFE5AD43, .82f, .59f, -.19f, 1.38f),
    motif("ochre-division", "Ockerschnitt", COLOR_BLOCK, MotifForm.FAN, 0xFFEFCD90, 0xFFC77D3F, 0xFF8C96B0, .23f, .77f, -.58f, 1.20f),
    motif("transit-diagram", "Linienwechsel", BOLD, MotifForm.ROUTES, 0xFFDEEFEA, 0xFF6A9FAD, 0xFFCC8F76, .35f, .52f, .66f),
    motif("riso-shift", "Riso-Versatz", PRINT, MotifForm.CONTOURS, 0xFFF0DAEB, 0xFF8553B9, 0xFFDC776C, .72f, .62f, -.72f, 1.30f),
    motif("elevated-track", "Hochbahn", CITY, MotifForm.TERRACES, 0xFF263B48, 0xFF697EAC, 0xFF8DBAB2, .22f, .52f, -.24f),
    motif("amber-interchange", "Bernsteinweiche", CITY, MotifForm.ROUTES, 0xFF31221E, 0xFFE0A965, 0xFF85BFFF, .81f, .77f, .24f, 1.17f),
    // Verspielt & fröhlich
    motif("apricot-clay", "Aprikosenknete", CLAY, MotifForm.LENS, 0xFFF8DDCB, 0xFFD48785, 0xFFF3B376, .30f, .70f, .52f, 1.12f),
    motif("jelly-bubbles", "Geleeblasen", PLAY, MotifForm.LENS, 0xFFE6DAF6, 0xFFAB55D7, 0xFF53BFB8, .80f, .75f, -.20f, 1.38f),
    motif("pixel-garden", "Pixelgarten", GAMING, MotifForm.PIXEL, 0xFF21352D, 0xFF8BCB79, 0xFFC4A7F2, .75f, .76f, .87f, 1.35f),
    motif("paw-trails", "Pfotenpfad", PETS, MotifForm.CONTOURS, 0xFFF2E2D6, 0xFFBA9B89, 0xFFE3B9AB, .27f, .61f, .70f),
    motif("pastel-spectrum", "Pastellspektrum", RAINBOWS, MotifForm.RIBBON, 0xFFF7DCEB, 0xFFD765A3, 0xFF58B2D2, .20f, .54f, -.24f, 1.34f),
    motif("marshmallow", "Wolkenzucker", PLAY, MotifForm.FOLD, 0xFFFCE6DF, 0xFFD49BC7, 0xFFD0B6E9, .69f, .48f, .82f, .92f),
    // Natur & Handwerk
    motif("salt-marsh", "Salzwiese", NATURE, MotifForm.FOLD, 0xFFDFE9D7, 0xFF8EA486, 0xFFB6C7AB, .24f, .77f, .20f),
    motif("dune-light", "Dünenlicht", NATURE, MotifForm.FAN, 0xFFF4DEC0, 0xFFC39A71, 0xFFCFBDA1, .79f, .81f, .30f),
    motif("rice-paper", "Reispapier", PAPER, MotifForm.FOLD, 0xFFF7F2DD, 0xFFBDB18D, 0xFFD3C5AC, .78f, .46f, -.74f, .86f),
    motif("indigo-thread", "Indigofaden", TEXTILES, MotifForm.WEAVE, 0xFF253659, 0xFF819CE2, 0xFFB8CADB, .36f, .70f, -.31f, 1.08f),
    motif("smoky-quartz", "Rauchquarz", MINERALS, MotifForm.FACET, 0xFF392C34, 0xFFAE888D, 0xFFCCB4A9, .76f, .72f, .82f),
    motif("matcha-foam", "Matchaschaum", CAFE, MotifForm.HAZE, 0xFFE0EAC5, 0xFF8DA676, 0xFFE3D2AB, .30f, .56f, -.82f),
    motif("far-orbit", "Ferne Umlaufbahn", COSMOS, MotifForm.ORBITS, 0xFF151C36, 0xFF888BCB, 0xFF8ABDBF, .26f, .44f, -.64f),
    motif("linen-watermark", "Wasserzeichen in Leinen", TEXTILES, MotifForm.WEAVE, 0xFFEFE2D2, 0xFFB2A387, 0xFFCBBBD1, .76f, .65f, .75f, .85f),
    // Retro & Epochen
    motif("phosphor-window", "Phosphorfenster", SYSTEMS, MotifForm.PIXEL, 0xFF15332B, 0xFF75D7A5, 0xFF7CAED8, .28f, .54f, -.78f, 1.18f),
    motif("chrome-wave", "Chromwelle", RETRO, MotifForm.RIBBON, 0xFFDFE5F5, 0xFF6699D8, 0xFFCC6B98, .50f, .69f, .05f, 1.28f),
    motif("deco-arcade", "Art-déco-Arkade", ART, MotifForm.FAN, 0xFF302C27, 0xFFBD956F, 0xFF7CAFA8, .75f, .74f, -.72f),
    motif("sunset-window", "Sonnenfenster", RETRO, MotifForm.BLOCKS, 0xFFF5C79C, 0xFFCE765D, 0xFFECC273, .35f, .67f, .66f, 1.18f),
    motif("bloom-study", "Studie in Flieder", ART, MotifForm.HAZE, 0xFFEBE1F2, 0xFFAE92C4, 0xFFD2ACBF, .73f, .60f, -.56f),
    // Prunk & Feste
    motif("gold-leaf", "Blattgold", ORNATE, MotifForm.FAN, 0xFF32251D, 0xFFC8A06A, 0xFFD8BCA2, .78f, .60f, .68f),
    motif("velvet-light", "Samtlicht", ORNATE, MotifForm.FOLD, 0xFF372235, 0xFFBA78AB, 0xFFCF9284, .28f, .69f, .74f, 1.16f),
    motif("vivaldi-mist", "Vivaldis Morgennebel", SEASONS, MotifForm.TERRACES, 0xFFE5EDF2, 0xFF9CAABD, 0xFFD9C2BD, .35f, .76f, .19f),
    motif("summer-movement", "Sommersatz", SEASONS, MotifForm.HAZE, 0xFFF8DDB6, 0xFFE08661, 0xFFF3C26E, .80f, .37f, -.18f, 1.24f),
    motif("lantern-silk", "Laternenseide", FESTIVALS, MotifForm.LENS, 0xFF482831, 0xFFE77B83, 0xFFF1C168, .65f, .45f, .77f, 1.31f),
    motif("festive-light-fan", "Festlicher Lichtfächer", FESTIVALS, MotifForm.FAN, 0xFF2E2251, 0xFFB699F4, 0xFFFF9E87, .22f, .82f, -.11f, 1.40f),
    // Build 153 · "Nachtadel".
    motif("rose-marble", "Rosenmarmor", NOCTURNE, MotifForm.FOLD, 0xFF0F241A, 0xFFB52A43, 0xFFC9A55A, .70f, .40f, .58f, 1.22f),
    motif("blood-moon", "Blutmond", NOCTURNE, MotifForm.ORBITS, 0xFF150A10, 0xFFA3233A, 0xFFD9C6B0, .74f, .28f, -.30f, 1.18f),
)

internal val wallpaperMotifsBySection = wallpaperMotifs.groupBy { it.group.section }
private val wallpaperMotifsById = wallpaperMotifs.associateBy { it.id }

internal fun featuredWallpaperMotifs(group: AppThemeGroup): List<WallpaperMotif> {
    val fromGroup = wallpaperMotifsBySection.getValue(group.section).first { it.group == group }
    val examples = listOf("porcelain-fold", "blue-hour-tracks", "pastel-spectrum", "concrete-terrace")
        .map(wallpaperMotifsById::getValue)
    return (listOf(fromGroup) + examples).distinctBy { it.id }.take(4)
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
