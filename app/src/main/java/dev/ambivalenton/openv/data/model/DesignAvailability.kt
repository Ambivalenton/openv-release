// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

/** Build 164 · a group of board designs in the settings: designs of one kind of display stand together. */
data class BoardDesignGroup(val titleKey: String, val designs: List<BoardDesign>)

/** Build 164 · the board designs by kind: with the app first, then lit dots, segments and tubes, mechanical displays,
 * screens and paper. Every supported design is in exactly one group. */
val boardDesignGroups = listOf(
    BoardDesignGroup("Passend zur App", listOf(BoardDesign.APP_INTEGRATED, BoardDesign.APP_THEME, BoardDesign.MATERIAL)),
    BoardDesignGroup("Leuchtpunkte", listOf(BoardDesign.DOT_MATRIX, BoardDesign.MODERN_MATRIX, BoardDesign.RGB_LED, BoardDesign.LAMP_MATRIX,
        BoardDesign.VFD, BoardDesign.PLASMA)),
    BoardDesignGroup("Segmente und Röhren", listOf(BoardDesign.SEVEN_SEGMENT, BoardDesign.SIXTEEN_SEGMENT, BoardDesign.RETRO_LCD, BoardDesign.NIXIE)),
    BoardDesignGroup("Mechanisch", listOf(BoardDesign.FLIP_DOT, BoardDesign.SPLIT_FLAP, BoardDesign.TRAM_ROLLSIGN)),
    BoardDesignGroup("Bildschirme", listOf(BoardDesign.DB, BoardDesign.TELETEXT, BoardDesign.RETRO_CRT, BoardDesign.DOS)),
    BoardDesignGroup("Papier", listOf(BoardDesign.E_PAPER, BoardDesign.COLOR_E_PAPER, BoardDesign.PRINTED_SCHEDULE, BoardDesign.PLAIN)),
)

/** Real display technologies and the explicitly retained alternatives, in the order of [boardDesignGroups]. IDs remain decodable. */
val supportedBoardDesigns = boardDesignGroups.flatMap { it.designs }

/** Build 164 · [designs] in the order of [boardDesignGroups] (designs outside every group keep their place at the end). */
fun inBoardDesignOrder(designs: Collection<BoardDesign>): List<BoardDesign> =
    designs.sortedBy { design -> supportedBoardDesigns.indexOf(design).takeIf { it >= 0 } ?: Int.MAX_VALUE }
val supportedTimelineThemes=listOf(TimelineTheme.APP_THEME,TimelineTheme.ORIGINAL,TimelineTheme.VIVID,
    TimelineTheme.MONOCHROME,TimelineTheme.PASTEL,TimelineTheme.MONET,TimelineTheme.CAPSULE,TimelineTheme.SQUARED,TimelineTheme.OUTLINE)
fun normalizedTimelineTheme(theme:TimelineTheme)=theme.takeIf {it in supportedTimelineThemes}?:TimelineTheme.APP_THEME
/** Build 107: the widget's own look is fixed; the two colours offered in the settings (background, symbols) are kept. */
fun WidgetStyle.fixedFavoritePresentation()=copy(opacity=0,iconsOnly=true,showSettings=false,elevation=2,glassDepth=0,
    tileColor=null,borderColor=null,compactBackground=false,
    design=DesignOptions(containerElevation=0f,buttonElevation=2f,containerShadow=false,tileShadow=true))
