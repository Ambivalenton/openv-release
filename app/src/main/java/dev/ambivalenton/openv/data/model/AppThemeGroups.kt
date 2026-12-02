// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model
import dev.ambivalenton.openv.localization.tr
enum class AppThemeGroup(val titleKey:String,private val descriptionKey:String) {
    COSMOS("Kosmos & Forschung","Sternkarten, Spektren und Messkurven zwischen Observatorium und Labor."),
    MINERALS("Minerale & Metalle","Kristallschliff, Achatadern und gebürstetes Metall mit eigenem Materialgefühl."),
    TEXTILES("Textil & Muster","Gewebte Raster, Sashiko-Stiche und kräftige Stoffmuster zwischen Leinen und Denim."),
    ARCHITECTURE("Architektur & Räume","Arkaden, Treppen und räumliche Raster als ruhige grafische Räume."),
    CAFE("Kulinarik & Café","Espressoringe, Teezweige und Gebäcklinien in warmen und frischen Farbwelten."),
    PRINT("Druck & Grafik","Passermarken, Linolschnitt und Risografie mit klarer grafischer Handschrift."),
    SEASONS("Le quattro stagioni · Vivaldi","Vier Konzerte mit jeweils drei Sätzen: zwölf originale Titel und eigene Farbwelten."),
    FESTIVALS("Feste der Welt","Von Festen und Traditionen weltweit inspirierte Farben und Lichtmotive."),
    RAINBOWS("Regenbögen","Farbige Bänder, sanfte Übergänge und kleine Geschichten aus Licht."),
    SYSTEMS("Bildschirm-Epochen","Fenster, Glas und Kacheln aus vier Jahrzehnten Bildschirmgeschichte, frei nachempfunden."),
    CLEAN("Klar & reduziert","Linien-UI, Bento-Kacheln, E-Ink und tonale Flächen: Struktur statt Dekor."),
    // Ten design languages, listed in this order directly after "Klar & reduziert".
    NEO_BRUTAL("Neo-Brutalismus","Kräftige Konturen, harte Schlagschatten und plakative Farbflächen ohne Verläufe."),
    SOFT_RELIEF("Sanftes Relief","Weich herausgeprägte Flächen aus einem einzigen Material, beleuchtet von links oben."),
    CLAY("Knete & Clay","Pralle, weich gerundete Formen in Pastell, mit sanftem Innenlicht wie aus Knete."),
    OUTLINE("Linie & Kontur","Nur Linien, keine Füllungen: präzise Konturen auf ruhigem Grund."),
    BENTO("Bento-Raster","Klar gegliederte Kacheln mit großen Radien, feinen Fugen und einer Akzentkachel."),
    TONAL("Ton in Ton","Eine einzige Farbe in fein abgestuften Tönen – ruhig, elegant und modern."),
    COLOR_BLOCK("Farbblock & Pop","Mutige, flache Farbflächen in fröhlichen Kombinationen – ohne Muster, ohne Verläufe."),
    JAPANDI("Japandi & Stille","Warme Naturtöne, viel Weißraum und eine einzelne ruhige Geste."),
    ORGANIC("Organische Formen","Weiche, unregelmäßige Rundungen und fließende Formen – wie Kiesel, Blätter und Tropfen."),
    GLOW_EDGE("Nacht & Leuchtkante","Tiefe dunkle Flächen, haarfeine Lichtkanten und ein einzelner leuchtender Akzent."),
    // Build 127: colourful square tiles, light large type, nothing but plain planes.
    TILES("Kacheln & große Schrift","Kräftige, eckige Farbkacheln und leichte, große Schrift – flach, plakativ und ohne jeden Schatten."),
    SOFT("Weich & taktil","Soft UI und Clay: erhabene Flächen, weiche Schatten und griffige runde Formen."),
    GLASS("Glas & Licht","Milch- und Klarglas über farbigem Licht: Morgeneis, Seeglas, Polarlicht, Prisma und Pfauenauge."),
    // Build 140: the app's own blur, used throughout.
    FROST("Mattglas","Satiniertes Glas mit echter Unschärfe über weichen Farbverläufen; mit einem Foto oder Motiv unter „Hintergrund“ entfaltet es sich ganz."),
    // Build 141: long exposures behind frosted glass.
    TRAILS("Lichtspuren","Glas mit farbiger Lichtkante über leuchtenden Verläufen; Lichtbahnen, Tunnellampen und Lichtkegel liegen als Motive unter „Hintergrund“ bereit."),
    // Build 142: tubes of light.
    NEON("Neon","Leuchtröhren in satten Farben: zweifarbige Lichtkanten, weiches Glühen und tiefe Nächte – dazu ein heller Textmarker."),
    // Build 155: glass cut like a gem.
    FACETS("Facettenglas","Kantig geschliffene Ecken und klares Glas über Scherben aus farbigem Licht – wie Edelsteine, hell und dunkel."),
    BOLD("Raster & Grundform","Bauhaus, Swiss Style und Industrie: Grundformen, strenge Raster, Signalfarben und schwere Grotesk."),
    NATURE("Natur & Weite","Organische Blattformen, Leuchtkanten und ein weiter Horizont in Naturfarben."),
    PAPER("Papier & Satz","Editorial-Satz, feine Regeln, Tinte und geschichtete Papierlagen."),
    CITY("Stadt & Technik","Terminal, Blaupause, Dashboard-Kacheln und Neon für die Nachtstadt."),
    PLAY("Spiel & Fantasie","Clay-Spielzeug, Sticker, Glasblasen und 8-Bit-Pixelecken."),
    ART("Kunst & Epochen","Kunstrichtungen als Designsprachen: vom Goldenen Schnitt bis zur Pop Art."),
    RETRO("Jahrzehnte & Retro","Von 70er-Clay über 80er-Neon, 90er-Pixel und 2000er-Glanz bis zum Flat Design der 2010er."),
    GAMING("Gaming & Spielwelten","Steuerkreuz, Pixelherzen, Hexfelder und Münzen – von der Konsole bis zum Strategiespiel."),
    PETS("Haustiere","Pfotenabdrücke, Wollknäuel, Knochen und Federn – Katzen, Hunde und ihre Freunde."),
    // Build 135: the ornate end of the spectrum.
    ORNATE("Prunk & Ornament","Blattgold, Samt, Marmor und Kacheln in vergoldeten Rahmen mit verschnörkelten Ecken."),
    // Build 153: ten houses of one endless night.
    NOCTURNE("Nachtadel","Rosen auf Marmor, Kronsäle, Blutsiegel und Spiegelscherben: zehn Häuser einer ewigen Nacht, jedes mit eigener Handschrift.");
    val title get()=tr(titleKey)
    val description get()=tr(descriptionKey)
}
/** One collection per design language, between "Klar & reduziert" and "Glas & Licht". */
val designLanguageThemeGroups = listOf(
    AppThemeGroup.NEO_BRUTAL, AppThemeGroup.SOFT_RELIEF, AppThemeGroup.CLAY, AppThemeGroup.OUTLINE,
    AppThemeGroup.BENTO, AppThemeGroup.TONAL, AppThemeGroup.COLOR_BLOCK, AppThemeGroup.JAPANDI,
    AppThemeGroup.ORGANIC, AppThemeGroup.GLOW_EDGE,
)
/** Group of a design language; [ThemeLanguage.STANDARD] has none. */
val ThemeLanguage.themeGroup:AppThemeGroup? get()=when(this) {
    ThemeLanguage.STANDARD->null
    ThemeLanguage.NEO_BRUTAL->AppThemeGroup.NEO_BRUTAL;ThemeLanguage.SOFT_RELIEF->AppThemeGroup.SOFT_RELIEF
    ThemeLanguage.CLAY->AppThemeGroup.CLAY;ThemeLanguage.OUTLINE->AppThemeGroup.OUTLINE
    ThemeLanguage.BENTO->AppThemeGroup.BENTO;ThemeLanguage.TONAL->AppThemeGroup.TONAL
    ThemeLanguage.COLOR_BLOCK->AppThemeGroup.COLOR_BLOCK;ThemeLanguage.JAPANDI->AppThemeGroup.JAPANDI
    ThemeLanguage.ORGANIC->AppThemeGroup.ORGANIC;ThemeLanguage.GLOW_EDGE->AppThemeGroup.GLOW_EDGE
}

/** The six collections stay together immediately above Vivaldi in the picker. */
val catalogThemeGroups = listOf(
    AppThemeGroup.COSMOS, AppThemeGroup.MINERALS, AppThemeGroup.TEXTILES,
    AppThemeGroup.ARCHITECTURE, AppThemeGroup.CAFE, AppThemeGroup.PRINT,
    AppThemeGroup.GAMING, AppThemeGroup.PETS,
)

/** The redesigned groups list their members explicitly, in the order of the picker. */
internal val languageGroupMembers:Map<AppThemeGroup,List<AppTheme>> = mapOf(
    AppThemeGroup.CLEAN to listOf(AppTheme.CLASSIC_LIGHT,AppTheme.CLASSIC_DARK,AppTheme.AMOLED_BLACK,AppTheme.LINEA_LIGHT,AppTheme.QUIET_SLATE,
        AppTheme.OAT_MILK,AppTheme.COOL_GRAPHITE,AppTheme.MONOCHROME,AppTheme.OLED_HIGH_CONTRAST,AppTheme.IRIS_PAPER,AppTheme.OCEAN_LINE),
    AppThemeGroup.SOFT to listOf(AppTheme.MINT_SILENCE,AppTheme.APRICOT_AIR,AppTheme.CANDY_CLOUD,AppTheme.PORCELAIN,AppTheme.LAVENDER_FIELDS,
        AppTheme.CHERRY_SODA,AppTheme.FROSTED_BERRY,AppTheme.MIDNIGHT_ORBIT),
    // Build 135: every member is real glass, each over its own light (GlassField).
    AppThemeGroup.GLASS to listOf(AppTheme.NORDIC_ICE,AppTheme.SEA_GLASS,AppTheme.PRISM_STUDIO,AppTheme.SMOKED_GLASS,AppTheme.BLUE_HOUR,
        AppTheme.AURORA_VEIL,AppTheme.PEACOCK),
    AppThemeGroup.FROST to listOf(AppTheme.SATIN_DAWN,AppTheme.SATIN_GLACIER,AppTheme.SATIN_MEADOW,AppTheme.SATIN_NIGHT,AppTheme.SATIN_EMBER,
        AppTheme.SATIN_ABYSS),
    AppThemeGroup.TRAILS to listOf(AppTheme.TRAIL_NIGHT,AppTheme.TRAIL_TUNNEL,AppTheme.TRAIL_STAGE,AppTheme.TRAIL_MORNING,AppTheme.TRAIL_HALL,
        AppTheme.TRAIL_SUN),
    AppThemeGroup.FACETS to listOf(AppTheme.FACET_POLAR,AppTheme.FACET_RUBY,AppTheme.FACET_SAPPHIRE,AppTheme.FACET_OBSIDIAN,
        AppTheme.FACET_CITRINE,AppTheme.FACET_ROSEQUARTZ,AppTheme.FACET_JADE),
    AppThemeGroup.NEON to listOf(AppTheme.TUBE_RAIN,AppTheme.TUBE_ACID,AppTheme.TUBE_DUSK,AppTheme.TUBE_ICE,AppTheme.TUBE_BAR,AppTheme.TUBE_MARKER),
    AppThemeGroup.BOLD to listOf(AppTheme.BAUHAUS,AppTheme.SWISS_METRO,AppTheme.TERRACOTTA,AppTheme.INDUSTRIAL),
    AppThemeGroup.NATURE to listOf(AppTheme.FOREST,AppTheme.BOTANICAL,AppTheme.CLAY_MOSAIC,AppTheme.SUNSET_POSTCARD,AppTheme.FIREFLY_NIGHT),
    AppThemeGroup.PAPER to listOf(AppTheme.PARCHMENT,AppTheme.PAPER_CUT,AppTheme.KRAFT_STUDIO,AppTheme.INK_WASH,AppTheme.NEWSPRINT,
        AppTheme.MONOCHROME_INK,AppTheme.PAPER_LIBRARY),
    AppThemeGroup.ORNATE to listOf(AppTheme.ORNATE_MIRROR,AppTheme.ORNATE_MARBLE,AppTheme.ORNATE_ZELLIGE,AppTheme.ORNATE_OPERA,
        AppTheme.ORNATE_SAPPHIRE,AppTheme.VELVET),
    AppThemeGroup.NOCTURNE to listOf(AppTheme.NOCTURNE_ROSE,AppTheme.NOCTURNE_SALON,AppTheme.NOCTURNE_CROWN,AppTheme.NOCTURNE_SIGIL,
        AppTheme.NOCTURNE_MIRROR,AppTheme.NOCTURNE_UNDERCITY,AppTheme.NOCTURNE_BARRICADE,AppTheme.NOCTURNE_WOLF,AppTheme.NOCTURNE_ABYSS,
        AppTheme.NOCTURNE_ASYLUM),
    AppThemeGroup.CITY to listOf(AppTheme.BLUEPRINT,AppTheme.SOLAR_MAP,AppTheme.ORBIT_ATLAS,AppTheme.NIGHT_TRAIN,AppTheme.SPACE_TERMINAL,
        AppTheme.COPPER_CIRCUIT,AppTheme.CYBERPUNK_NEON,AppTheme.NEON_ORIGAMI),
    AppThemeGroup.PLAY to listOf(AppTheme.TOY_CITY,AppTheme.AQUARIUM,AppTheme.STICKER_CLUB,AppTheme.CONFETTI_STUDIO,
        AppTheme.JELLY_SPACE,AppTheme.PIXEL_DAWN),
    AppThemeGroup.ART to listOf(AppTheme.REN_LUMEN,AppTheme.BAROQUE_INK,AppTheme.ROMANTIC_HAZE,AppTheme.IMPRESSION_GARDEN,AppTheme.NOUVEAU_BOTANIC,
        AppTheme.EXPRESSION_VIVID,AppTheme.CONSTRUCT_RED,AppTheme.SURREAL_DREAM,AppTheme.POP_PRINT,AppTheme.ART_DECO,AppTheme.MEMPHIS),
    // Build 109: the screen eras in the order of their year.
    AppThemeGroup.SYSTEMS to listOf(AppTheme.OS_MAC_CLASSIC,AppTheme.OS_AMIGA,AppTheme.OS_CDE,AppTheme.OS_WIN_95,AppTheme.OS_BEOS,
        AppTheme.OS_MAC_AQUA,AppTheme.OS_WIN_XP,AppTheme.OS_WIN_7,AppTheme.OS_ANDROID_HOLO,AppTheme.OS_WIN_8),
    AppThemeGroup.RETRO to listOf(AppTheme.DECADE_70,AppTheme.DECADE_80,AppTheme.SYNTHWAVE,AppTheme.DECADE_90,AppTheme.DECADE_00,
        AppTheme.AERO_SKY,AppTheme.DECADE_10,AppTheme.RETRO_ARCADE,AppTheme.VINTAGE_TRANSIT,AppTheme.POCKET_CONSOLE),
)
private val languageGroupOf:Map<AppTheme,AppThemeGroup> = languageGroupMembers.flatMap {(group,themes)->themes.map {it to group}}.toMap()

fun appThemeGroup(t:AppTheme):AppThemeGroup=t.themeLanguage.themeGroup ?: when {
    t.name.startsWith("COSMOS_")->AppThemeGroup.COSMOS
    t.name.startsWith("MINERAL_")->AppThemeGroup.MINERALS
    t.name.startsWith("TEXTILE_")->AppThemeGroup.TEXTILES
    t.name.startsWith("ARCH_")->AppThemeGroup.ARCHITECTURE
    t.name.startsWith("CAFE_")->AppThemeGroup.CAFE
    t.name.startsWith("PRINT_")->AppThemeGroup.PRINT
    t.name.startsWith("GAME_")->AppThemeGroup.GAMING
    t.name.startsWith("PET_")->AppThemeGroup.PETS
    t.name.startsWith("VIVALDI_")->AppThemeGroup.SEASONS
    t.name.startsWith("FESTIVAL_")->AppThemeGroup.FESTIVALS
    t.name.startsWith("RAINBOW_")->AppThemeGroup.RAINBOWS
    t.name.startsWith("OS_")->AppThemeGroup.SYSTEMS
    t.name.startsWith("TILE_")->AppThemeGroup.TILES
    else->languageGroupOf[t] ?: AppThemeGroup.CLEAN
}
/**
 * Build 135 · the picker's seven areas, from quiet to sumptuous: each gathers collections that share an attitude, so
 * the way through the designs runs from minimal and modern via bold and playful to crafted, retro and ornate.
 */
enum class DesignSection(private val titleKey:String,private val descriptionKey:String,val groups:List<AppThemeGroup>) {
    QUIET("Schlicht & klar","Ruhige Flächen, viel Luft und nichts, was ablenkt.",
        listOf(AppThemeGroup.CLEAN,AppThemeGroup.TONAL,AppThemeGroup.OUTLINE,AppThemeGroup.JAPANDI,AppThemeGroup.BENTO)),
    MODERN("Modern & Material","Glas, Licht, Relief und weiche Formen von heute.",
        listOf(AppThemeGroup.GLASS,AppThemeGroup.FROST,AppThemeGroup.TRAILS,AppThemeGroup.FACETS,AppThemeGroup.NEON,AppThemeGroup.SOFT_RELIEF,AppThemeGroup.ORGANIC,AppThemeGroup.GLOW_EDGE,AppThemeGroup.TILES,AppThemeGroup.SOFT)),
    BOLD("Kräftig & grafisch","Harte Kanten, starke Kontraste und große Gesten.",
        listOf(AppThemeGroup.NEO_BRUTAL,AppThemeGroup.COLOR_BLOCK,AppThemeGroup.BOLD,AppThemeGroup.PRINT,AppThemeGroup.ARCHITECTURE,AppThemeGroup.CITY)),
    PLAYFUL("Verspielt & fröhlich","Knete, Spielzeug, Tiere und viel Farbe.",
        listOf(AppThemeGroup.CLAY,AppThemeGroup.PLAY,AppThemeGroup.GAMING,AppThemeGroup.PETS,AppThemeGroup.RAINBOWS)),
    CRAFTED("Natur & Handwerk","Papier, Stoff, Stein, Natur, Genuss und Sternenhimmel.",
        listOf(AppThemeGroup.NATURE,AppThemeGroup.PAPER,AppThemeGroup.TEXTILES,AppThemeGroup.MINERALS,AppThemeGroup.CAFE,AppThemeGroup.COSMOS)),
    RETRO("Retro & Epochen","Jahrzehnte, Bildschirme und Kunstgeschichte.",
        listOf(AppThemeGroup.RETRO,AppThemeGroup.SYSTEMS,AppThemeGroup.ART)),
    SPLENDID("Prunk & Feste","Gold und Ornament, Musik und Feste aus aller Welt.",
        listOf(AppThemeGroup.ORNATE,AppThemeGroup.SEASONS,AppThemeGroup.FESTIVALS,AppThemeGroup.NOCTURNE));
    val title get()=tr(titleKey)
    val description get()=tr(descriptionKey)
}

/** The area a collection belongs to. */
val AppThemeGroup.section:DesignSection get()=DesignSection.entries.first {this in it.groups}

fun groupedAppThemes(quiet:Boolean=false):List<Pair<AppThemeGroup,List<AppTheme>>> {
    // Build 109: retired near copies stay stored-compatible but leave the picker (ThemeCuration.kt).
    val themes=if(quiet)quietAppThemes else AppTheme.entries.filter {!it.retired}
    return DesignSection.entries.flatMap {it.groups}.map { group ->
        group to themes.filter { appThemeGroup(it) == group }
            .sortedBy { if (group == AppThemeGroup.SEASONS) vivaldiOrder(it)
                else languageGroupMembers[group]?.indexOf(it)?.takeIf { i -> i >= 0 } ?: it.ordinal }
    }.filter { it.second.isNotEmpty() }
}

private fun vivaldiOrder(t:AppTheme):Int {
    val season=when {t.name.contains("PRIMAVERA")->0;t.name.contains("ESTATE")->1;t.name.contains("AUTUNNO")->2;else->3}
    val movement=when {t.name.endsWith("_III")->2;t.name.endsWith("_II")->1;else->0}
    return season*3+movement
}
