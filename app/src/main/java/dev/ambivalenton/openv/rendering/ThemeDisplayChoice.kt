// SPDX-FileCopyrightText: 2026 Ambivalenton
// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.rendering

import androidx.core.graphics.ColorUtils
import dev.ambivalenton.openv.color.utilities.Hct
import dev.ambivalenton.openv.data.model.*
import kotlin.math.max
import kotlin.math.min

/*
 * Build 160 · "Display" shows a real display type chosen for each app theme, in that theme's colours. The type follows
 * the character of the theme (a café gets the VFD of its till, a festival a lamp matrix, a printed theme e-paper, a
 * 90s theme 16 segments …); every type stays selectable by hand as well.
 */

/** The display type of each collection; single themes below may choose another one. */
private val groupDisplays: Map<AppThemeGroup, BoardDesign> = mapOf(
    AppThemeGroup.ARCHITECTURE to BoardDesign.SPLIT_FLAP,
    AppThemeGroup.BENTO to BoardDesign.COLOR_E_PAPER,
    AppThemeGroup.CAFE to BoardDesign.VFD,
    AppThemeGroup.CLAY to BoardDesign.FLIP_DOT,
    AppThemeGroup.COLOR_BLOCK to BoardDesign.RGB_LED,
    AppThemeGroup.FACETS to BoardDesign.MODERN_MATRIX,
    AppThemeGroup.FESTIVALS to BoardDesign.LAMP_MATRIX,
    AppThemeGroup.FROST to BoardDesign.VFD,
    AppThemeGroup.GLASS to BoardDesign.VFD,
    AppThemeGroup.GLOW_EDGE to BoardDesign.MODERN_MATRIX,
    AppThemeGroup.JAPANDI to BoardDesign.E_PAPER,
    AppThemeGroup.NEON to BoardDesign.RGB_LED,
    AppThemeGroup.NEO_BRUTAL to BoardDesign.FLIP_DOT,
    AppThemeGroup.NOCTURNE to BoardDesign.NIXIE,
    AppThemeGroup.ORGANIC to BoardDesign.COLOR_E_PAPER,
    AppThemeGroup.ORNATE to BoardDesign.NIXIE,
    AppThemeGroup.OUTLINE to BoardDesign.SIXTEEN_SEGMENT,
    AppThemeGroup.PAPER to BoardDesign.E_PAPER,
    AppThemeGroup.PETS to BoardDesign.COLOR_E_PAPER,
    AppThemeGroup.PLAY to BoardDesign.LAMP_MATRIX,
    AppThemeGroup.PRINT to BoardDesign.E_PAPER,
    AppThemeGroup.RAINBOWS to BoardDesign.RGB_LED,
    AppThemeGroup.SOFT_RELIEF to BoardDesign.RETRO_LCD,
    AppThemeGroup.SOFT to BoardDesign.COLOR_E_PAPER,
    AppThemeGroup.TEXTILES to BoardDesign.DOT_MATRIX,
    AppThemeGroup.TILES to BoardDesign.MODERN_MATRIX,
    AppThemeGroup.TONAL to BoardDesign.DB,
    AppThemeGroup.TRAILS to BoardDesign.TRAM_ROLLSIGN,
    AppThemeGroup.SYSTEMS to BoardDesign.DB,
    AppThemeGroup.ART to BoardDesign.SPLIT_FLAP,
    AppThemeGroup.BOLD to BoardDesign.SPLIT_FLAP,
    AppThemeGroup.CITY to BoardDesign.DOT_MATRIX,
    AppThemeGroup.CLEAN to BoardDesign.DOT_MATRIX,
    AppThemeGroup.COSMOS to BoardDesign.VFD,
    AppThemeGroup.GAMING to BoardDesign.RGB_LED,
    AppThemeGroup.MINERALS to BoardDesign.VFD,
    AppThemeGroup.NATURE to BoardDesign.COLOR_E_PAPER,
    AppThemeGroup.RETRO to BoardDesign.SPLIT_FLAP,
    AppThemeGroup.SEASONS to BoardDesign.COLOR_E_PAPER,
)

private fun themes(design: BoardDesign, vararg names: AppTheme) = names.map { it to design }

/** Themes whose own character asks for another display than their collection's. */
private val themeDisplays: Map<AppTheme, BoardDesign> = listOf(
    // Architecture
    themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.ARCH_CUBES), themes(BoardDesign.VFD, AppTheme.ARCH_NIGHTWALK),
    themes(BoardDesign.COLOR_E_PAPER, AppTheme.ARCH_DRAFT), themes(BoardDesign.MODERN_MATRIX, AppTheme.ARCH_GLAZING),
    // Art
    themes(BoardDesign.NIXIE, AppTheme.ART_DECO, AppTheme.BAROQUE_INK), themes(BoardDesign.VFD, AppTheme.ROMANTIC_HAZE, AppTheme.NOUVEAU_BOTANIC),
    themes(BoardDesign.COLOR_E_PAPER, AppTheme.IMPRESSION_GARDEN), themes(BoardDesign.RGB_LED, AppTheme.EXPRESSION_VIVID, AppTheme.POP_PRINT),
    themes(BoardDesign.FLIP_DOT, AppTheme.CONSTRUCT_RED), themes(BoardDesign.PLASMA, AppTheme.SURREAL_DREAM),
    themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.MEMPHIS),
    // Bold
    themes(BoardDesign.FLIP_DOT, AppTheme.BAUHAUS), themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.INDUSTRIAL),
    // Café
    themes(BoardDesign.NIXIE, AppTheme.CAFE_ESPRESSO, AppTheme.CAFE_CACAO), themes(BoardDesign.LAMP_MATRIX, AppTheme.CAFE_RAMEN),
    // Shop displays: e-paper price labels, the till's LCD, the plasma menu screen and the order number sign.
    themes(BoardDesign.COLOR_E_PAPER, AppTheme.CAFE_PATISSERIE), themes(BoardDesign.RETRO_LCD, AppTheme.CAFE_PISTACHIO),
    themes(BoardDesign.PLASMA, AppTheme.CAFE_HIBISCUS), themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.CAFE_UDON),
    // City
    themes(BoardDesign.RGB_LED, AppTheme.CYBERPUNK_NEON, AppTheme.NEON_ORIGAMI), themes(BoardDesign.SEVEN_SEGMENT, AppTheme.COPPER_CIRCUIT),
    themes(BoardDesign.PLASMA, AppTheme.ORBIT_ATLAS), themes(BoardDesign.VFD, AppTheme.SOLAR_MAP),
    themes(BoardDesign.RETRO_CRT, AppTheme.SPACE_TERMINAL, AppTheme.BLUEPRINT),
    // Clean
    themes(BoardDesign.DB, AppTheme.CLASSIC_LIGHT, AppTheme.AQUA_ATLAS, AppTheme.FROST_LAGOON),
    themes(BoardDesign.MODERN_MATRIX, AppTheme.AMOLED_BLACK, AppTheme.OCEAN_LINE, AppTheme.OLED_HIGH_CONTRAST),
    themes(BoardDesign.FLIP_DOT, AppTheme.BRUTALIST, AppTheme.CITRUS_CLUB, AppTheme.LIME_PUNCH),
    themes(BoardDesign.RGB_LED, AppTheme.BUBBLEGUM, AppTheme.COMIC_POP),
    themes(BoardDesign.E_PAPER, AppTheme.COOL_GRAPHITE, AppTheme.LINEA_LIGHT, AppTheme.MONOCHROME, AppTheme.QUIET_SLATE),
    themes(BoardDesign.COLOR_E_PAPER, AppTheme.IRIS_PAPER, AppTheme.OAT_MILK), themes(BoardDesign.LAMP_MATRIX, AppTheme.KITE_POST),
    themes(BoardDesign.VFD, AppTheme.LILAC_GLASS), themes(BoardDesign.SPLIT_FLAP, AppTheme.ORIGAMI), themes(BoardDesign.RETRO_LCD, AppTheme.RIBBON_PLAY),
    // Cosmos
    themes(BoardDesign.PLASMA, AppTheme.COSMOS_CHART, AppTheme.COSMOS_MARS), themes(BoardDesign.NIXIE, AppTheme.COSMOS_ECLIPSE),
    themes(BoardDesign.RGB_LED, AppTheme.COSMOS_PRISM), themes(BoardDesign.RETRO_CRT, AppTheme.COSMOS_PULSAR, AppTheme.COSMOS_RADIO),
    themes(BoardDesign.E_PAPER, AppTheme.COSMOS_SELENE), themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.COSMOS_SPECTRUM),
    // Facets
    themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.FACET_RUBY), themes(BoardDesign.LAMP_MATRIX, AppTheme.FACET_CITRINE),
    themes(BoardDesign.VFD, AppTheme.FACET_JADE),
    // Festivals
    themes(BoardDesign.PLASMA, AppTheme.FESTIVAL_HALLOWEEN), themes(BoardDesign.RGB_LED, AppTheme.FESTIVAL_HOLI, AppTheme.FESTIVAL_MUERTOS),
    themes(BoardDesign.VFD, AppTheme.FESTIVAL_HANUKKAH), themes(BoardDesign.NIXIE, AppTheme.FESTIVAL_YULE),
    // Frost and glass
    themes(BoardDesign.NIXIE, AppTheme.SATIN_EMBER), themes(BoardDesign.MODERN_MATRIX, AppTheme.SMOKED_GLASS),
    themes(BoardDesign.RGB_LED, AppTheme.PRISM_STUDIO),
    // Gaming
    themes(BoardDesign.RETRO_LCD, AppTheme.GAME_HANDHELD), themes(BoardDesign.RETRO_CRT, AppTheme.GAME_CONSOLE_NIGHT, AppTheme.GAME_SPACE_SHOOTER),
    themes(BoardDesign.LAMP_MATRIX, AppTheme.GAME_PLATFORMER), themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.GAME_RACING),
    themes(BoardDesign.SEVEN_SEGMENT, AppTheme.GAME_SPEEDRUN), themes(BoardDesign.VFD, AppTheme.GAME_STEALTH, AppTheme.GAME_WINTER_LEVEL),
    themes(BoardDesign.NIXIE, AppTheme.GAME_TAVERN, AppTheme.GAME_LOOT_GOLD), themes(BoardDesign.PLASMA, AppTheme.GAME_DUNGEON),
    themes(BoardDesign.FLIP_DOT, AppTheme.GAME_CARD_DUEL, AppTheme.GAME_PUZZLE),
    themes(BoardDesign.SPLIT_FLAP, AppTheme.GAME_HEX_STRATEGY, AppTheme.GAME_BOARD_NIGHT),
    themes(BoardDesign.COLOR_E_PAPER, AppTheme.GAME_COZY_FARM), themes(BoardDesign.MODERN_MATRIX, AppTheme.GAME_VR),
    // Glow edge
    themes(BoardDesign.PLASMA, AppTheme.GLOW_EMBER), themes(BoardDesign.LAMP_MATRIX, AppTheme.GLOW_GOLD),
    themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.GLOW_SIGNAL),
    // Minerals
    themes(BoardDesign.SEVEN_SEGMENT, AppTheme.MINERAL_TITANIUM), themes(BoardDesign.PLASMA, AppTheme.MINERAL_BASALT),
    themes(BoardDesign.MODERN_MATRIX, AppTheme.MINERAL_OBSIDIAN), themes(BoardDesign.NIXIE, AppTheme.MINERAL_AGATE, AppTheme.MINERAL_ROSEGOLD),
    themes(BoardDesign.E_PAPER, AppTheme.MINERAL_CARRARA), themes(BoardDesign.COLOR_E_PAPER, AppTheme.MINERAL_TERRAZZO),
    // Nature
    themes(BoardDesign.FLIP_DOT, AppTheme.CLAY_MOSAIC), themes(BoardDesign.LAMP_MATRIX, AppTheme.FIREFLY_NIGHT),
    themes(BoardDesign.TRAM_ROLLSIGN, AppTheme.FOREST), themes(BoardDesign.SPLIT_FLAP, AppTheme.SUNSET_POSTCARD),
    // Neon, brutal, nocturne, organic, ornate
    themes(BoardDesign.VFD, AppTheme.TUBE_ICE, AppTheme.NOCTURNE_ABYSS, AppTheme.ORGANIC_NIGHTBLOOM), themes(BoardDesign.PLASMA, AppTheme.TUBE_DUSK, AppTheme.NOCTURNE_UNDERCITY),
    themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.BRUTAL_NIGHTSHIFT), themes(BoardDesign.COLOR_E_PAPER, AppTheme.BRUTAL_COPYSHOP, AppTheme.ORNATE_ZELLIGE),
    themes(BoardDesign.LAMP_MATRIX, AppTheme.ORNATE_OPERA),
    // Outline and paper
    themes(BoardDesign.E_PAPER, AppTheme.LINE_PENCIL), themes(BoardDesign.COLOR_E_PAPER, AppTheme.LINE_REDPEN, AppTheme.PAPER_CUT),
    themes(BoardDesign.RGB_LED, AppTheme.LINE_NEONWIRE), themes(BoardDesign.SPLIT_FLAP, AppTheme.KRAFT_STUDIO),
    // Play
    themes(BoardDesign.RGB_LED, AppTheme.JELLY_SPACE), themes(BoardDesign.RETRO_LCD, AppTheme.PIXEL_DAWN),
    themes(BoardDesign.VFD, AppTheme.AQUARIUM), themes(BoardDesign.COLOR_E_PAPER, AppTheme.STICKER_CLUB),
    // Print
    themes(BoardDesign.COLOR_E_PAPER, AppTheme.PRINT_RISO), themes(BoardDesign.PLASMA, AppTheme.PRINT_DARKROOM),
    themes(BoardDesign.RETRO_CRT, AppTheme.PRINT_INTERFERENCE), themes(BoardDesign.SPLIT_FLAP, AppTheme.PRINT_AIRMAIL, AppTheme.PRINT_POSTAGE),
    // Retro
    themes(BoardDesign.RETRO_CRT, AppTheme.DECADE_80, AppTheme.SYNTHWAVE), themes(BoardDesign.SIXTEEN_SEGMENT, AppTheme.DECADE_90),
    themes(BoardDesign.VFD, AppTheme.DECADE_00, AppTheme.AERO_SKY), themes(BoardDesign.DB, AppTheme.DECADE_10),
    themes(BoardDesign.RETRO_LCD, AppTheme.POCKET_CONSOLE), themes(BoardDesign.RGB_LED, AppTheme.RETRO_ARCADE),
    // Soft
    themes(BoardDesign.VFD, AppTheme.MIDNIGHT_ORBIT, AppTheme.SOFT_GRAPHITE, AppTheme.SOFT_MIDNIGHT),
    // Systems: the old desktops on their monitors
    themes(BoardDesign.RETRO_CRT, AppTheme.OS_WIN_95, AppTheme.OS_MAC_CLASSIC, AppTheme.OS_AMIGA, AppTheme.OS_ATARI, AppTheme.OS_BEOS,
        AppTheme.OS_NEXTSTEP, AppTheme.OS_OS2, AppTheme.OS_CDE),
    // Textiles and trails
    themes(BoardDesign.VFD, AppTheme.TEXTILE_SILK), themes(BoardDesign.DOT_MATRIX, AppTheme.TRAIL_NIGHT),
    themes(BoardDesign.LAMP_MATRIX, AppTheme.TRAIL_TUNNEL),
).flatten().toMap()

/** The display type the "Display" board shows for [theme]: always one of [supportedBoardDesigns]. */
fun themeDisplayDesign(theme: AppTheme): BoardDesign {
    themeDisplays[theme]?.let { return it }
    val group = appThemeGroup(theme)
    if (group == AppThemeGroup.SEASONS) return when {
        theme.name.startsWith("VIVALDI_ESTATE") -> BoardDesign.LAMP_MATRIX
        theme.name.startsWith("VIVALDI_AUTUNNO") -> BoardDesign.NIXIE
        theme.name.startsWith("VIVALDI_INVERNO") -> BoardDesign.VFD
        else -> BoardDesign.COLOR_E_PAPER
    }
    if (group == AppThemeGroup.PETS) return when {
        theme.name.startsWith("PET_DOG") || theme == AppTheme.PET_PUPPY -> BoardDesign.FLIP_DOT
        theme.name.startsWith("PET_CAT") -> BoardDesign.LAMP_MATRIX
        theme == AppTheme.PET_PARROT || theme == AppTheme.PET_GOLDFISH -> BoardDesign.RGB_LED
        else -> BoardDesign.COLOR_E_PAPER
    }
    return groupDisplays[group] ?: if (theme.dark) BoardDesign.DOT_MATRIX else BoardDesign.DB
}

/**
 * The colours of [design] for [theme]: the theme's accent (or its secondary colour, if the accent is grey) becomes the
 * colour of the display's light, ink or panel, the way that hardware can show it – diodes glow bright and saturated,
 * flaps and rollsigns take a deep tinted ground, e-paper keeps its paper, plasma and nixie tubes stay close to the
 * orange of their gas. [colors] are the theme's own colours, including the user's changes to them.
 */
fun themeDisplayColors(theme: AppTheme, design: BoardDesign, colors: AppThemeColors = theme.defaultColors()): BoardColors {
    val accent = Hct.fromInt(colors.accent.toInt()); val secondary = Hct.fromInt(colors.secondary.toInt())
    // A grey accent hands over to the secondary colour; two greys give a neutral (white) light.
    val seed = if (accent.chroma >= 12) accent else if (secondary.chroma >= 12) secondary else null
    val second = if (secondary.chroma >= 12) secondary else seed
    fun hct(h: Hct?, chroma: Double, tone: Double): Long =
        (if (h == null) Hct.from(80.0, 0.0, tone) else Hct.from(h.hue, chroma, tone)).toInt().toLong() and 0xffffffffL
    /** Emitted light: the hue at high chroma and the given tone. */
    fun light(h: Hct?, tone: Double, chroma: Double = 60.0) = hct(h, max(h?.chroma ?: 0.0, chroma), tone)
    /** A ground or ink: the hue with at most [chroma]. */
    fun tint(h: Hct?, chroma: Double, tone: Double) = hct(h, min(h?.chroma ?: 0.0, chroma), tone)
    fun mix(a: Long, b: Long, t: Float) = (ColorUtils.blendARGB(a.toInt(), b.toInt(), t).toLong() or 0xff000000L) and 0xffffffffL
    fun deep(h: Hct?, low: Double, high: Double, tone: Double, fallback: Long) =
        if (h == null) fallback else hct(h, h.chroma.coerceIn(low, high), tone)
    return when (design) {
        BoardDesign.SPLIT_FLAP -> BoardColors(mix(0xFFF4F1E8, light(seed, 94.0, 20.0), .15f), tint(seed, 12.0, 13.0), light(seed, 82.0, 42.0))
        BoardDesign.DOT_MATRIX, BoardDesign.SEVEN_SEGMENT -> BoardColors(light(seed, 74.0), tint(seed, 7.0, 5.0), light(seed, 90.0, 36.0))
        BoardDesign.MODERN_MATRIX -> BoardColors(light(seed, 78.0), tint(seed, 9.0, 6.0), light(second, 88.0, 40.0))
        BoardDesign.SIXTEEN_SEGMENT -> BoardColors(light(seed, 68.0, 66.0), tint(seed, 9.0, 6.0), light(seed, 85.0, 50.0))
        BoardDesign.FLIP_DOT -> BoardColors(mix(light(seed, 86.0, 50.0), 0xFFFFE14D, .4f), tint(seed, 6.0, 9.0),
            mix(light(second, 90.0, 30.0), 0xFFF5F4C8, .45f))
        BoardDesign.PLASMA -> BoardColors(mix(0xFFFF8A2E, light(seed, 70.0), .28f), mix(0xFF0C0604, tint(seed, 10.0, 5.0), .5f),
            mix(0xFFFFC27A, light(seed, 86.0, 40.0), .25f))
        BoardDesign.RGB_LED -> BoardColors(mix(0xFFFFF1D6, light(seed, 94.0, 16.0), .12f), tint(seed, 5.0, 3.0), light(seed, 76.0, 64.0))
        BoardDesign.LAMP_MATRIX -> BoardColors(mix(0xFFFFC56E, light(seed, 80.0), .3f), tint(seed, 9.0, 8.0), mix(0xFFFFE3B0, light(seed, 92.0, 30.0), .25f))
        BoardDesign.VFD -> BoardColors(light(seed, 84.0, 45.0), tint(seed, 14.0, 6.0), hct(seed, 26.0, 95.0))
        BoardDesign.NIXIE -> BoardColors(mix(0xFFFFA04D, light(seed, 72.0), .22f), tint(seed, 9.0, 7.0), light(second, 84.0, 30.0))
        BoardDesign.RETRO_LCD -> BoardColors(tint(seed, 12.0, 14.0), tint(seed, 10.0, 74.0), tint(seed, 16.0, 16.0))
        BoardDesign.E_PAPER -> BoardColors(0xFF191919, tint(seed, 5.0, 95.0), tint(seed, 40.0, 30.0))
        BoardDesign.COLOR_E_PAPER -> BoardColors(0xFF151515, mix(0xFFF2F0E8, tint(seed, 8.0, 95.0), .35f),
            if (seed == null) ePaperInks[0] else ePaperInk(hct(seed, max(seed.chroma, 40.0), 50.0)))
        BoardDesign.DB -> BoardColors(0xFFFFFFFF, deep(seed, 24.0, 48.0, 20.0, 0xFF091C40), mix(0xFFFFDA65, light(second, 86.0, 50.0), .35f))
        BoardDesign.TRAM_ROLLSIGN -> BoardColors(0xFFF5F0D6, deep(seed, 16.0, 36.0, 24.0, 0xFF173932), mix(0xFFD5DB9C, light(second, 84.0, 40.0), .4f))
        BoardDesign.RETRO_CRT -> BoardColors(light(seed, 84.0, 50.0), tint(seed, 10.0, 6.0), hct(seed, 25.0, 95.0))
        else -> BoardColors(light(seed, 80.0), tint(seed, 8.0, 6.0), light(second, 88.0, 40.0))
    }
}
