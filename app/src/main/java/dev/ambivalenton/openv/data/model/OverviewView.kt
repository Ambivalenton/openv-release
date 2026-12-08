// SPDX-License-Identifier: GPL-3.0-or-later

package dev.ambivalenton.openv.data.model

import dev.ambivalenton.openv.localization.tr
import kotlinx.serialization.Serializable

/** Build 161 · how the overview shows the connections to the favourites. */
@Serializable
enum class OverviewView {
    /** A sentence per favourite in a box ("Fließtext"). */
    TEXT,
    /** All favourites as rows of a real display type (LED matrix, VFD, LCD, …). */
    SCREEN,
    /** A card per favourite. */
    CARDS;

    val title: String get() = when (this) {
        TEXT -> tr("Textansicht")
        SCREEN -> tr("Bildschirmansicht")
        CARDS -> tr("Kartenansicht")
    }
}

/** Build 161 · how the text view marks places and times. */
@Serializable
enum class OverviewHighlight {
    /** Each favourite in its own colour (as before). */
    COLOR,
    /** One colour for all: the theme's accent. */
    ACCENT,
    /** Black and white: weight only. */
    MONO;

    val title: String get() = when (this) {
        COLOR -> tr("Farbig")
        ACCENT -> tr("Einfarbig")
        MONO -> tr("Schwarz-Weiß")
    }
}

/** Build 161 · the card view's layout. */
@Serializable
enum class OverviewCardLayout {
    /** Destination with all chosen details as tiles (as before). */
    DETAILED,
    /** One line: destination, departure and arrival. */
    COMPACT,
    /** The journey as a bar of its parts between departure and arrival. */
    TIMELINE,
    /** Build 173: the minutes until it is time to go, large, beside destination and lines. */
    COUNTDOWN,
    /** Build 173: a ticket – departure on the stub, destination and arrival behind the perforation. */
    TICKET,
    /** Build 173: the stations of the journey one below the other on a line in the colours of the rides. */
    STATIONS,
    /** Build 173: a poster – the destination as a large headline on the favourite's colour, the times below. */
    POSTER,
    /** Build 173: the rides as line signs one after another, each with its departure. */
    SIGNS;

    val title: String get() = when (this) {
        DETAILED -> tr("Ausführlich")
        COMPACT -> tr("Kompakt")
        TIMELINE -> tr("Zeitleiste")
        COUNTDOWN -> tr("Countdown")
        TICKET -> tr("Fahrkarte")
        STATIONS -> tr("Stationen")
        POSTER -> tr("Plakat")
        SIGNS -> tr("Linienschilder")
    }
}

/**
 * Build 161 · settings of the text view. [fontId] is one of the app's fonts (null: the font the app uses); [size] and
 * [spacing] are steps (0 small … 3 / 2 large).
 */
@Serializable
data class OverviewTextStyle(
    val fontId: String? = null,
    val size: Int = 1,
    val spacing: Int = 1,
    val highlight: OverviewHighlight = OverviewHighlight.COLOR,
    val centered: Boolean = false,
) {
    val sizeFactor: Float get() = OVERVIEW_TEXT_SIZES[size.coerceIn(0, OVERVIEW_TEXT_SIZES.lastIndex)]
    val spacingFactor: Float get() = OVERVIEW_TEXT_SPACING[spacing.coerceIn(0, OVERVIEW_TEXT_SPACING.lastIndex)]
}

val OVERVIEW_TEXT_SIZES = listOf(.88f, 1f, 1.14f, 1.3f)
val OVERVIEW_TEXT_SPACING = listOf(.86f, 1f, 1.18f)

/** Build 161 · settings of the screen view: the display type, its text size (0…2) and whether long texts run. */
@Serializable
data class OverviewScreenStyle(
    val design: BoardDesign = BoardDesign.DOT_MATRIX,
    val size: Int = 0,
    val ticker: Boolean = true,
) {
    val fontScale: Float get() = OVERVIEW_SCREEN_SIZES[size.coerceIn(0, OVERVIEW_SCREEN_SIZES.lastIndex)]
    /** A design no longer offered (or stored by a newer version) falls back to the LED matrix. */
    val shownDesign: BoardDesign get() = if (design in OVERVIEW_SCREENS) design else BoardDesign.DOT_MATRIX
}

val OVERVIEW_SCREEN_SIZES = listOf(1f, 1.15f, 1.3f)

/**
 * Build 161 · the display types the screen view offers: real displays that show lines of text. Split-flap modules,
 * nixie tubes, roller blinds and paper show only fixed or short contents and are left out. Build 164: in the order of the
 * board designs' groups.
 */
val OVERVIEW_SCREENS = inBoardDesignOrder(listOf(BoardDesign.DOT_MATRIX, BoardDesign.RGB_LED, BoardDesign.LAMP_MATRIX, BoardDesign.FLIP_DOT,
    BoardDesign.VFD, BoardDesign.PLASMA, BoardDesign.RETRO_LCD, BoardDesign.SIXTEEN_SEGMENT, BoardDesign.TELETEXT,
    BoardDesign.DOS, BoardDesign.MATERIAL))

/** Build 161 · settings of the card view. */
@Serializable
data class OverviewCardStyle(
    val layout: OverviewCardLayout = OverviewCardLayout.DETAILED,
    /** Places and times in the favourite's colours; otherwise in the text colour. */
    val colored: Boolean = true,
    /** The favourite's symbol at the start of the card. */
    val icon: Boolean = true,
)

/** Build 161 · the view in use; settings saved before it existed keep their card view or text. */
val OverviewSettings.shownView: OverviewView get() = view ?: if (cards) OverviewView.CARDS else OverviewView.TEXT

/** Build 161 · switches the view; the older card flag follows, so earlier code paths stay consistent. */
fun OverviewSettings.withView(next: OverviewView): OverviewSettings = copy(view = next, cards = next == OverviewView.CARDS)
