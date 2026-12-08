// SPDX-License-Identifier: GPL-3.0-or-later
package dev.ambivalenton.openv.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.ambivalenton.openv.R
import dev.ambivalenton.openv.localization.tr
import dev.ambivalenton.openv.ui.components.AppIcon
import dev.ambivalenton.openv.ui.components.DynamicSettingsTile
import dev.ambivalenton.openv.ui.components.SettingsTileKind
import dev.ambivalenton.openv.ui.components.secretHold

/**
 * Build 170/171 · the settings in eight areas, three groups on the root page (see docs/architecture.md):
 * "Deine App" – how the app is operated and how it looks (modes first, then design) – "Deine Wege" – what the
 * app finds and how it accompanies you (favourites, search & walking, on the way, departures) – and
 * "Deine Daten & Hilfe" – which data it keeps, help. Every setting has exactly one home; a page holds what changes the
 * same part of the app. The order of the entries is the order on the pages; enum names are only saved
 * navigation state, an unknown one restores the root.
 */
enum class SettingsPage(val titleKey: String, val detailKey: String="") {
    ROOT("Einstellungen"),
    // Formerly the fold-out "Modi & Extras" on the root page; Build 170: with the builder and the gestures.
    MODES("Bedienung & Modi","Planermodus, Minimalismus, Strom- und Ruhemodus, Schwarz/Weiß, App-Baukasten und Gesten"),
    /** Build 136: pages and their blocks, shown or hidden, in the person's order. */
    BUILDER("App-Baukasten","Seiten, Reihenfolge und Bausteine"),
    /** Build 135: the quieter switches of the modes page ("Weitere Einstellungen" until build 169). */
    MODES_MORE("Gesten & Schnellaktion","Schnellaktion oben, Bedienhinweise und Balken gedrückt halten"),
    DESIGN("Design & Darstellung","App-Design, Anzeigetafel, Tag & Nacht und Schrift"),
    APP_THEME("App-Design","Designs und eigene Farben"),
    BOARD("Anzeigetafel-Design","Design und Farben der Anzeigetafel"),
    SENTENCES("Übersicht-Design","Wähle, welche Angaben die Übersicht zeigt."),
    TYPOGRAPHY("Schrift & Lesbarkeit","Schriftgröße, Lesbarkeit und Formen"),
    TIMELINE("Balkendiagramm-Design","Formen, Linien und Farben deiner Verbindungen"),
    NETWORK_PLAN("Netzplan-Design","Linien, Stationen und Fahrzeuge im Favoriten-Netzplan"),
    APP_LOGO("App-Logo","Dein Symbol auf dem Startbildschirm"),
    FAVORITES("Favoriten & Netzplan","Orte, Symbole, Zeitregeln und Netzplan"),
    TRAVEL("Suche & Fußwege","Verkehrsmittel, Präferenzen, Suchtreffer und Gehtempo"),
    SEARCH("Verbindungssuche","Verkehrsmittel, Präferenzen und Vorlauf"),
    SEARCH_PRIORITY("Reihenfolge der Suchtreffer","Favoriten, bereits gesuchte Orte, Haltestellen und Adressen"),
    WALKING("Fußwege & Navigation","Gehtempo, Gehzeiten und Navigation"),
    /** Build 170: the journey companion's settings, formerly spread over search, "Weitere Einstellungen" and walking. */
    JOURNEY("Unterwegs","Reisebegleitung, Alternativen, Fahrplanhinweise und schwebende Reisekarte"),
    /** Build 170: what the board and the nearby departures show, formerly in search and in the board's design. */
    DEPARTURES("Abfahrten & Tafel","Umkreis, Quelle der Tafel, Verkehrsmittel und Wechsel der Haltestellen"),
    /** Build 170: backup, local data and data sources, formerly split between the modes and the help. */
    SERVICES("Daten & Sicherung","Sicherung, Suchverlauf, gemerkter Fahrplan und Datenquellen"),
    INFO("Info & Hilfe","Anleitungen, Begriffe und rechtliche Informationen");

    val parent: SettingsPage? get()=when(this) {
        ROOT -> null
        APP_THEME,BOARD,SENTENCES,TYPOGRAPHY,TIMELINE,NETWORK_PLAN,APP_LOGO -> DESIGN
        BUILDER,MODES_MORE -> MODES
        // "Startpunkt" is gone: the start field in Suchen offers the manual start and the GPS switch.
        SEARCH,SEARCH_PRIORITY,WALKING -> TRAVEL
        else -> ROOT
    }
    /** Build 174: every tile opens a page of its own – "Reihenfolge der Suchtreffer" no longer folds out in place. */
    val kind: SettingsTileKind get()=SettingsTileKind.PAGE
    val children: List<SettingsPage> get()=entries.filter {it.parent==this}
    /** Build 171: the heading of the root group a page starts ("Deine App", "Deine Wege", "Deine Daten & Hilfe"), if any. */
    val groupKey: String? get()=when(this) {
        MODES -> "Deine App"
        FAVORITES -> "Deine Wege"
        SERVICES -> "Deine Daten & Hilfe"
        else -> null
    }
}

@Stable class SettingsNavigationState(initial: SettingsPage=SettingsPage.ROOT) {
    // Build 169: the redirect-only pages (widget, walking in the chart, legal, help) are gone; a saved name of one of
    // them restores the root (see the saver below).
    var page by mutableStateOf(initial)
        private set
    fun open(destination: SettingsPage) {page=destination}
    /** M11: the frame a search hit points to; the page consumes it once it has scrolled there. */
    var anchor by mutableStateOf<String?>(null)
    fun openAt(destination: SettingsPage, target: String?) {open(destination);anchor=target}
    fun reset() {page=SettingsPage.ROOT}
    fun back(): Boolean {
        val parent=page.parent ?: return false
        page=parent
        return true
    }
}

@Composable fun rememberSettingsNavigationState(): SettingsNavigationState = rememberSaveable(
    saver=Saver(save={it.page.name},restore={SettingsNavigationState(SettingsPage.entries.firstOrNull {page->page.name==it} ?: SettingsPage.ROOT)})
) {SettingsNavigationState()}

@Composable internal fun SettingsMenu(page:SettingsPage,onOpen:(SettingsPage)->Unit,
    excluded:Set<SettingsPage> = emptySet(),onSecretHold:((SettingsPage)->Unit)?=null,inlineContent:@Composable (SettingsPage)->Unit={}) {
    page.children.filterNot {it in excluded}.forEachIndexed {index,child->
        child.groupKey?.let {key->
            // Build 173: in the language of the page headings – a small bloom, the name, a hairline that fades out.
            dev.ambivalenton.openv.ui.components.GroupHeading(tr(key),Modifier.padding(start=4.dp,top=if(index==0) 4.dp else 14.dp)
                .testTag("settings-group-${child.name}"))
        }
        // 2.8: three seconds on "Design & Darstellung" open the hidden window; a tap still opens the page.
        val secret=if(child==SettingsPage.DESIGN && onSecretHold!=null) Modifier.secretHold {onSecretHold(child)} else Modifier
        Box(secret) {
            DynamicSettingsTile(tr(child.titleKey),tr(child.detailKey),child.kind,{onOpen(child)},
                tag="settings-${child.name}",leading={SettingsGlyph(child,index=index)}) {inlineContent(child)}
        }
    }
}
