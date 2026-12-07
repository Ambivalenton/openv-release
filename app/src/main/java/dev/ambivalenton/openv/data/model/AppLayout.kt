// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.data.model

import kotlinx.serialization.Serializable

/** Build 136 · the three pages of the app. */
@Serializable enum class HomeTab(val titleKey: String) {
    OVERVIEW("Übersicht"), SEARCH("Suchen"), DEPARTURES("Abfahrten");
    /** The screen route the rest of the app knows the page by. */
    val route: String get() = when (this) { OVERVIEW -> "overview"; SEARCH -> "search"; DEPARTURES -> "departures" }
}

/**
 * Build 136 · a building block of a page, in the person's words: things that belong together are one block (both
 * search fields with their map and button; date, time, departure/arrival and "now"; the favourites heading with plan
 * or list). The order of the entries is the default order of each page.
 */
@Serializable enum class PageBlock(val tab: HomeTab, val titleKey: String, val detailKey: String) {
    OVERVIEW_HEADER(HomeTab.OVERVIEW, "Infotext, Fakten & Sprüche", "Ein wechselnder Satz über deinen Verbindungen"),
    OVERVIEW_JOURNEYS(HomeTab.OVERVIEW, "Verbindungen", "Deine nächsten Fahrten als Text oder Karten"),
    SEARCH_ROUTE(HomeTab.SEARCH, "Start & Ziel", "Beide Suchfelder mit Karte und Suchknopf"),
    SEARCH_TIME(HomeTab.SEARCH, "Datum & Uhrzeit", "Walzen, Abfahrt/Ankunft und „Jetzt abfahren“"),
    SEARCH_FAVORITES(HomeTab.SEARCH, "Favoriten", "Netzplan oder Liste deiner Orte"),
    SEARCH_SAVED(HomeTab.SEARCH, "Vorgemerkt", "Fahrten, die du dir vorgemerkt hast"),
    SEARCH_RECENT(HomeTab.SEARCH, "Zuletzt gesucht", "Gespeicherte Suchen zum erneuten Ansehen"),
    SEARCH_FREQUENT(HomeTab.SEARCH, "Häufig gesucht", "Deine häufigsten Routen"),
    DEPARTURES_BOARD(HomeTab.DEPARTURES, "Anzeigetafel", "Die Tafel deiner Haltestellen"),
    DEPARTURES_NEARBY(HomeTab.DEPARTURES, "Haltestellen in deiner Nähe", "Abfahrten im Umkreis"),
    DEPARTURES_OTHER(HomeTab.DEPARTURES, "Andere Haltestelle suchen", "Abfahrten an einem beliebigen Ort"),
}

/**
 * Build 136 · the "App-Baukasten": which pages the app has and in which order, and which blocks each page shows in
 * which order. One page always stays visible. Missing or unknown entries (an older or newer version) fall back to the
 * default order, so a stored layout never loses a page or a block.
 */
@Serializable data class AppLayout(
    val tabs: List<HomeTab> = HomeTab.entries,
    val hiddenTabs: Set<HomeTab> = emptySet(),
    val blocks: List<PageBlock> = PageBlock.entries,
    val hiddenBlocks: Set<PageBlock> = emptySet(),
) {
    fun normalized(): AppLayout {
        val order = (tabs + HomeTab.entries).distinct()
        // Build 170: a connection search is always reachable – the search page and its start and destination stay.
        val hidden = hiddenTabs - HomeTab.SEARCH
        val blockOrder = (blocks + PageBlock.entries).distinct()
        val hiddenBlockSet = hiddenBlocks - PageBlock.SEARCH_ROUTE
        return if (order == tabs && hidden == hiddenTabs && blockOrder == blocks && hiddenBlockSet == hiddenBlocks) this
        else copy(tabs = order, hiddenTabs = hidden, blocks = blockOrder, hiddenBlocks = hiddenBlockSet)
    }

    /** The pages in the person's order, without the hidden ones; never empty. */
    val visibleTabs: List<HomeTab> get() = normalized().let { n -> n.tabs.filter { it !in n.hiddenTabs } }

    /** All blocks of [tab] in their order, hidden ones included. */
    fun blocksOf(tab: HomeTab): List<PageBlock> = normalized().blocks.filter { it.tab == tab }

    /** The blocks [tab] shows, in their order. */
    fun visibleBlocks(tab: HomeTab): List<PageBlock> = blocksOf(tab).filter { it !in hiddenBlocks }

    fun shows(block: PageBlock): Boolean = block !in hiddenBlocks
    fun shows(tab: HomeTab): Boolean = tab in visibleTabs

    /** Hides or shows [tab]; hiding the search page or the last visible page changes nothing. */
    fun withTab(tab: HomeTab, visible: Boolean): AppLayout {
        val n = normalized()
        if (!visible && (!tab.hideable || n.visibleTabs == listOf(tab))) return n
        return n.copy(hiddenTabs = if (visible) n.hiddenTabs - tab else n.hiddenTabs + tab)
    }

    fun withTabOrder(order: List<HomeTab>): AppLayout = copy(tabs = order).normalized()

    fun withBlock(block: PageBlock, visible: Boolean): AppLayout =
        copy(hiddenBlocks = if (visible) hiddenBlocks - block else hiddenBlocks + block).normalized()

    /** The blocks of one page in a new order; the other pages keep theirs. */
    fun withBlockOrder(tab: HomeTab, order: List<PageBlock>): AppLayout {
        val n = normalized()
        val mine = (order.filter { it.tab == tab } + n.blocksOf(tab)).distinct()
        val queue = ArrayDeque(mine)
        return n.copy(blocks = n.blocks.map { if (it.tab == tab) queue.removeFirst() else it })
    }

    /** One page back to its blocks' default order and visibility. */
    fun resetPage(tab: HomeTab): AppLayout {
        val defaults = PageBlock.entries.filter { it.tab == tab }
        return withBlockOrder(tab, defaults).copy(hiddenBlocks = hiddenBlocks - defaults.toSet())
    }

    val isDefault: Boolean get() = normalized() == AppLayout()
}

/**
 * Stored choices from before the "App-Baukasten" move into it once: "Sprüche & Fakten" off hides the overview's
 * info text, "Anzeigetafel ausblenden" hides the board. The old switches are gone; their flags are reset.
 */
fun AppSettings.withLayoutMigrated(): AppSettings {
    var layout = this.layout.normalized()
    var overview = this.overview
    var board = this.board
    if (!overview.showQuotes) { layout = layout.withBlock(PageBlock.OVERVIEW_HEADER, false); overview = overview.copy(showQuotes = true) }
    if (board.hiddenInApp) { layout = layout.withBlock(PageBlock.DEPARTURES_BOARD, false); board = board.copy(hiddenInApp = false) }
    return if (layout == this.layout && overview == this.overview && board == this.board) this
    else copy(layout = layout, overview = overview, board = board)
}

/** Build 170: the search page cannot be hidden – it is the one way to a connection in every layout. */
val HomeTab.hideable: Boolean get() = this != HomeTab.SEARCH

/** Build 170: start and destination belong to the search page itself; without them it searches nothing. */
val PageBlock.hideable: Boolean get() = this != PageBlock.SEARCH_ROUTE
