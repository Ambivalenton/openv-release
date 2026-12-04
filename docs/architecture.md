# Architektur

Öpen-V ist eine einzelne Android-App in Kotlin mit Jetpack Compose (Material 3 Expressive). Es gibt keinen eigenen Server: Die App spricht direkt mit öffentlichen Diensten und speichert alles Persönliche lokal.

## Schichten

```mermaid
flowchart TB
    subgraph ui["ui/ · Oberfläche"]
        screens["screens/ · Übersicht, Suchen, Ergebnisse, Abfahrten, Einstellungen"]
        components["components/ · Balkendiagramm, Zeitstrahl, Navigationspille, Karten"]
        network["network/ · Favoriten-Netzplan"]
        theme["theme/ · Designs, Designsprachen, Farbschema mit Überblendung"]
    end
    subgraph state["Zustand"]
        appvm["AppViewModel · Suche, Ergebnisse, Abfahrten, Einstellungen"]
        overvm["OverviewViewModel · Textübersicht"]
        pinned["PinnedJourneyController · angeheftete Reise"]
    end
    subgraph data["data/ · Daten"]
        model["model/ · Fahrten, Einstellungen, Fahrplandienst (TimetableService)"]
        repo["repository/ · TransitRepository, EFA-Adapter, Seitenlader, Caches"]
        prefs["preferences/ · DataStore"]
    end
    subgraph platform["Plattform"]
        widget["widget/ · Glance-Widgets, WorkManager"]
        tracking["tracking/ · Vordergrunddienst, Bubble"]
        location["location/ · LocationManager, ohne Play Services"]
    end
    screens --> appvm
    screens --> overvm
    components --> appvm
    appvm --> repo
    overvm --> repo
    pinned --> repo
    tracking --> pinned
    widget --> repo
    appvm --> prefs
    pinned --> location
    appvm --> location
```

Abhängigkeiten werden mit [Koin](https://insert-koin.io/) in `OpenVApp` verdrahtet. Alle UI-Zustände fließen als `StateFlow` von den ViewModels zu Compose; eine Ansicht hält keinen eigenen Fahrplanzustand.

## Eine Suche von Tipp bis Balken

```mermaid
sequenceDiagram
    participant U as Nutzer:in
    participant VM as AppViewModel
    participant P as JourneyBatchPager
    participant R as TransitRepository (EFA)
    participant N as NetworkClient
    participant S as VRR OpenService
    U->>VM: Ziel wählen
    VM->>R: Vorab-Suche: nächste zwei und die letzte davor
    U->>VM: Suchen
    VM-->>U: Balken der Vorab-Suche sofort (ohne neue Anfrage)
    VM->>P: drei spätere, dann drei frühere
    P->>R: journeyPage
    R->>N: Trip-Request
    N->>S: höchstens 3 parallel, identische gebündelt
    S-->>N: JSON (bei 429/503: Pause nach Retry-After)
    N-->>VM: Fahrten
    loop beim Wischen
        VM->>P: je drei in Wischrichtung
    end
```

Die Ladefolge ist in `JourneyBatchPager.kt` festgelegt (`CONNECTION_WAVES`, `completeWaves`): Vorab-Suche bei der Zielwahl mit den nächsten zwei Verbindungen auf der gesuchten Seite und der nächsten auf der anderen; nach „Suchen“ drei weitere auf der gesuchten Seite, dann drei auf der anderen; danach je drei in Wischrichtung. Ohne Vorab-Suche ist die erste Seite drei Verbindungen auf der gesuchten Seite. Bei „Ankunft“ schließt die spätere Seite an die letzte noch rechtzeitig ankommende Verbindung an. Frühere Verbindungen schauen so weit zurück, wie der Takt der geladenen Verbindungen nahelegt (`fetchHistoricalConnections`, `cadenceHint`). Antworten einer älteren Suche verändern den aktuellen Zustand nie (`historyGeneration`).

## Wichtige Bausteine

| Baustein | Datei | Aufgabe |
| --- | --- | --- |
| Fahrplandienst | `data/model/TimetableService.kt` | Beschreibung des angesprochenen Dienstes; Auswahl per `openv.timetable` |
| EFA-Adapter | `data/repository/EfaTransitRepository.kt` | StopFinder, Trip, DM, AddInfo → App-Modelle |
| Netzwerk | `data/repository/NetworkClient.kt` | Parallelitätsgrenze, Bündelung, `Retry-After`, User-Agent |
| Seitenlader | `data/repository/JourneyBatchPager.kt` | Ladefolge des Balkendiagramms, Identitäten ohne Duplikate |
| Reisebegleitung | `data/repository/PinnedJourneyController.kt`, `tracking/` | Aktualisierung, Fortschritt, Alternativen, Benachrichtigung |
| Widgets | `widget/WidgetRefreshScheduler.kt` | 15-Minuten-Takt nur bei eingeschaltetem Bildschirm, Nachladen beim Entsperren |
| Haltestellen offline | `data/repository/StaticStopCatalog.kt`, `assets/stops/` | DELFI-Verzeichnis als FTS-Katalog |
| Ortsvorschläge | `data/repository/FastPlaceSearch.kt`, `PlaceSearchRanking.kt` | Lokaler Index (Favoriten, gesuchte Orte, Abfahrtsliste) sofort, dann Fahrplandienst, Photon, Katalog; Reihenfolge nach Treffergruppen (`SearchResultGroup`, in den Einstellungen verschiebbar). Seit 1.2.1.0 die Gruppe „Bereits gesucht“ (`searchedPlaces`: Ziele, Zwischenhalte und Starte des Verlaufs nach Häufigkeit, ohne GPS- und Kartenpunkte) direkt nach den Favoriten, nur bei Treffern ohne Tippfehlertoleranz; innerhalb nach Namenstreffer, dann Nutzung; Uhr-Abzeichen am Symbol |
| Designs | `ui/theme/` | Farbschema, Designsprachen; Farbwechsel blenden 460 ms über |
| Texte | `localization/`, `ui/…/tr()` | Deutsche Vorlagen, englischer Katalog aus `localization/en.json` |

## Favoriten hinzufügen (ab 1.0.1)

Ein Ablauf für das Blatt „Favorit hinzufügen“ und die Ersteinrichtung (`ui/dialogs/FavoriteStudio.kt`, Zustand `FavoriteDraft` in `data/model/FavoriteCreation.kt`):

1. **Ort** – das Suchfeld steht oben, seine Treffer direkt darunter (über der Tastatur). Ohne Eingabe: Rollen („Zuhause“, „Arbeit“ …; die Suche fragt dann nach diesem Ort) und „Oft gesucht“ – Ziele, die mindestens zweimal gesucht wurden, ohne Favoriten und Orte im Umkreis von 150 m um einen Favoriten.
2. **Aussehen** – großes Live-Symbol, Name, Ortsart als Kacheln, Farbe; „Alle Symbole“ und „Mehr“ klappen im Blatt auf, es öffnet sich kein weiteres Fenster.
3. **Gespeichert** – der Favorit ist bereits gespeichert; angeboten werden Verbinden (mit „Zuhause“ oder dem nächsten Favoriten), „Noch einen Favoriten“ und „Fertig“.

Was die Person selbst gewählt hat, ersetzt kein Vorschlag (getippter Name, angetippte Rolle). Das Blatt behält seine Höhe; nur der Inhalt wechselt mit einer Feder. Zeitregeln, Verkehrsfilter und Rolle im Netzplan stehen beim Bearbeiten eines Favoriten.

## Netzplan bearbeiten (ab 1.0.4)

Die Werkzeugleiste (`ui/network/NetworkEditBar.kt`) belegt immer die Höhe ihrer Zeile; geöffnet ist sie doppelt so hoch und reicht mit dem Gesten-Band nach oben über die Zeile „Abfahrt/Ankunft“, die dafür zur Seite fliegt (`ScheduleControls(modeAway)`). Die Kapsel darin hängt an zwei weichen Federn (je Ende eine, `CapsuleSway`), die die Beschleunigung der Zeile spüren: Sie dehnt sich, schwingt nach und wird an der Kante gestaucht, ohne harte Grenze. So bleibt der Netzplan an seinem Platz. Beim Verschieben eines Favoriten teilen Leiste und Plan einen `NetworkDeleteZone`-Zustand: Die Leiste zeigt die Lösch-Zone und meldet ihre Lage, der Plan prüft beim Ziehen, ob der Finger darüber ist, und löscht beim Loslassen dort (mit „Rückgängig“).

Ab 1.1.9: Gedrückthalten einer Linie im Bearbeitungsmodus (`NetworkPlanActions.onEdgeDelete`) lässt sie zittern (`lineTremble`, über die Long-Press-Zeit) und in Konfetti zerspringen (`PlanConfetti.kt`: `confettiAlong`, `drawConfetti`, eigene Ebene nur während des Flugs); entfernt wird über `removeEdge`, „Rückgängig“ wie beim Menü. Kreuzungen (`PlanTraffic.kt`): `lineCrossings` ermittelt aus den abgetasteten Bahnen, welche Linie oben liegt (spätere Zeichenreihenfolge); Fahrzeuge der unteren Linie werden unter dem Band der oberen ausgeschnitten (`addUnderpass`). `PlanTraffic` gibt jedem Fahrzeuglauf eine eigene Uhr und bremst den später ankommenden vor einer belegten Kreuzung weich ab; fortgeschrieben im Zeichnen, ohne eigene Bildschleife. Der Fortschrittszug ordnet Favoriten über `planFavoriteOnJourney` zu (Adressen und Standort 250 m, Bahnhof mit nahem Gleis oder ohne Ortsnamen); Routing und Zeitstrahl behalten `planPlaceMatches`.

## Zeitstrahl der Verbindungsdetails (ab 1.0.5)

`ui/components/ModernRouteTimeline.kt`. Die Schiene wird einmal für die ganze Reise gezeichnet, nicht Zeile für Zeile: `railPlan` legt rein aus der Reise fest, welche Punkte es gibt (Einstieg, Ausstieg, Zwischenhalt, erkannter Hinweis; erster und letzter Punkt als Start/Ziel) und was zwischen zwei Punkten läuft (Fahrt, Fußweg, Umstieg/Warten, unsicherer Anschluss). Die Zeilen melden nach dem Layout nur, wo ihr Punkt liegt (`TimelineRail`); `RailCanvas` verbindet die gemeldeten Punkte. Eine Linie endet dadurch immer an ihrem Punkt, egal was zwischen zwei Punkten steht. Hinweise vor einer Fahrt liegen auf dem Weg zu ihrem Einstieg, nie auf der Linie der Fahrt. Die Löcher der Punkte werden ausgestanzt (eigene Ebene, `BlendMode.Clear`) und zeigen den echten Untergrund. Fußspuren (`WalkRail`) füllen genau den Abstand zwischen den Punkten eines Fußwegs. Beim ersten Öffnen einer Verbindung zeichnet sich die Schiene ein (einmal je Verbindung, nicht bei Aktualisierungen); im Ruhemodus entfällt jede Bewegung.

## Navigationsleiste (ab 1.0.6)

`ui/components/ExpressivePillNavigation.kt`, `PillPhysics.kt`, `PillDestinationIcon.kt`. Die Auswahlkapsel hat eine schnelle Vorder- und eine weichere Hinterkante; ihre Landung ist ein Federimpuls, kein Sprung. Jedes Symbol hüpft, wenn die Mitte der Kapsel es erreicht (beim Durchfahren kleiner), nimmt beim Darübergleiten die Farbe der Kapsel an und gibt beim Drücken nach – alles Federn, nur in der Zeichenebene. Wo die Leiste ausweicht, entscheidet `navigationPillAside`: in geöffneten Verbindungen und beim Bearbeiten des Netzplans, nicht in Übersicht, Abfahrten, Ergebnisliste, Reisebegleitung und Einstellungen (ein Tipp auf einen Reiter verlässt sie sofort). Ohne Leiste liefert `LocalNavigationClearance` den Abstand zur Gestenleiste des Systems.

Ab 1.1.8: Jede Seite des Home-Pagers trägt `bringIntoViewResponder(HomePageBringIntoView)`. Anfragen, etwas ins Bild zu holen (Fokus, Textfelder, aufgedeckte Einträge), enden an der Seite; der Pager der eingesetzten Compose-Foundation (1.11-Beta über Material 3) würde sonst eine ganze Seite weiter einrasten. Seiten wechseln nur durch Wischen oder `goToPage`; ein Tab gilt nur als offen, wenn seine Seite ruht. Kapseln (Abfahrt/Ankunft, Navigationsleiste) lassen sich ziehen: `DetentDrag`/`Modifier.detentSwipe` in `DetentSwipe.kt` (Neigung zum Finger, Umrasten hinter der Mitte mit Hysterese, Wisch-Impuls).

## Widgets (ab 1.0.7)

`widget/`. Beide Widgets bestehen aus echten Glance-Elementen statt aus gezeichneten Bildern: Flächen sind Form-Drawables, die der Launcher einfärbt (`WidgetDesign.kt`, Ecken ab Android 12 wie die des Launchers), Farben kommen aus dem App-Design für Tag und Nacht. Die Anordnung rechnen reine Funktionen aus der tatsächlichen Größe aus und sind für alle üblichen Größen getestet: `favoritePlan` (Spalten, Kachelart Symbol/Symbol mit Name/breit mit Haltestelle, Kopf mit Suche nur bei Platz; eine Kachelreihe scrollt nie) und `boardWidgetPlan` (flach: nächste Abfahrt; sonst Kopf, Zeilen, Quelle; zweizeilig nur, wenn noch drei Zeilen passen; schmale Widgets setzen das Ziel unter Linie und Zeit). Das Abfahrten-Widget zeigt Uhrzeiten, keinen Countdown: Widgets werden nicht jede Minute neu gezeichnet. `Build107WidgetTest` rendert beide Widgets aus ihren echten RemoteViews und prüft Planer und Inhalte.

## Farbauswahl (ab 1.0.8, neu aufgebaut in 1.1.2)

`ui/components/ColorStudio.kt`, `ColorPickerSheet.kt`, `MixingPaletteOverlay.kt`. Grundregel: Was zum Mischen berührt wird (Farbfläche, Farbton-, Deckkraft-Streifen; `ColorMixer`), liegt nie in einem scrollenden Container – nur `ColorMixerExtras` (Hex-Code, Vorschläge, zuletzt gewählt) scrollt darunter. So kann Scrollen keine Farbe ändern und Mischen reagiert sofort; `Build112ColorTest` prüft beides (kein Scroll-Vorfahr, Wischen über die Vorschläge lässt die Farbe unverändert). Das Farbblatt ist eine Fläche: `ColorHero` (gewählte Farbe, `colorName`, Code, „Vorher“), `ColorModeSwitch` („Auswahl“ | „Mischen“, Seitenwechsel mit Feder), `ApplyColorButton` in der gewählten Farbe; der Dialog „Eigene Farbe“ (`ColorStudioDialog`, weiter erreichbar als `AdvancedColorDialog`) nutzt dieselben Teile. Der Zustand liegt in `ColorDraft` (HSV und Deckkraft, übersteht Drehen). Die Farbfläche nimmt Berührungen auf dem ungerundeten Rahmen an (Ecken erreichbar), Markierung und Lupe werden außerhalb des Ausschnitts gezeichnet. `colorName` benennt Farben aus HCT-Farbton, Chroma und Tone („Dunkles Blau“, „Rosa“, „Grau“). Vorschläge kommen aus HCT: `colorToneSteps` und `colorHarmonies`. Mit App-Design kommen die angebotenen Farben aus der Farbwelt des Designs (`data/model/ThemeColorWorld.kt`): zehn Akzente aus Akzent und Zweitfarbe, ihren Nachbarn, Gegenfarben und Dreiklang (Tone je nach Helligkeit des Designs, ≥ 3:1 auf seinem Grund), fünf Gründe im Tone des eigenen Hintergrunds (Standard zuerst), zehn Textfarben ≥ 7:1 und zwanzig Favoritenfarben; deterministisch, Namen aus `colorName` (leerer `nameKey`). `Build113PaletteTest` prüft alle Designs. Die Mischpalette öffnet mit zwei Federn und nacheinander einsetzenden Näpfen.

Ab 1.2.0 scrollt keine Seite der Farbwahl: `ColorMixPage` (Farbfeld bekommt die Resthöhe, 96–220 dp; Farbton, ggf. Deckkraft; `CompactSwatchRow` „Heller und dunkler“ und „Passt dazu“ in je einer Zeile, Kreise passen sich der Breite an) dient Blatt und Dialog; der Hex-Code ist in `ColorHero` eingebettet (`InlineHex`). Die Auswahl-Seite liegt in `ShrinkToFit`, das zu hohe Inhalte als Ganzes verkleinert statt zu scrollen. Daumen in Feld und Leisten folgen gewählten Farben mit Federn, unter dem Finger sofort.

## Design-Katalog (ab 1.0.9)

`data/model/ThemeCuration.kt`. Zurückgezogene Designs bleiben als Enum-Einträge (gespeicherte Einstellungen, Tafeln und Tests nennen sie beim Namen), erscheinen aber nicht mehr in `groupedAppThemes` – und damit weder in der Auswahl noch bei Zufallsdesign oder Tag/Nacht-Gegenstück. `retiredAppThemes` ordnet jedem einen behaltenen Nachfolger gleicher Helligkeit zu (nie einen weiteren zurückgezogenen); `curatedThemes` stellt beim Laden aktives Design, eigene Farben (die des aktiven Designs ziehen mit), letztes Zufallsdesign, Tag/Nacht-, Ruhemodus- und gespeicherte eigene Designs um. Die Sammlung „Bildschirm-Epochen“ nennt keine Marken; ihre Reihenfolge steht in `languageGroupMembers`. Zur Prüfung rendert `DesignAtlasTest` (nur mit `OPENV_ATLAS=all` oder Gruppennamen) je Sammlung einen Bogen mit Übersicht, beiden Tafeln, Balkendiagramm und Netzplan nach `audit/atlas`.

## Bauweisen und Netzplan-Material (ab 1.1.0)

Eine Sammlung ändert den Aufbau der App, nicht nur ihre Farben: Jedes Design nennt eine `DesignLanguage` (Füllung, Kontur, Schatten, Kopfzeile, Hintergrund, Typografie; `data/model/DesignLanguage.kt`, `ui/theme/LanguageMaterials.kt`), die Karten, Felder, Knöpfe, Navigationsleiste, Balken (`AppChartArtwork.kt`) und die Tafel-Technik bestimmt. Die Sammlungen Kosmos (Glas), Minerale (Chrom), Textil (`STITCH`, „Naht & Stoff“: Webstruktur und Steppnaht innen an jeder Kante), Architektur (Swiss), Café (Soft UI), Druck (Editorial), Gaming (8-Bit) und Haustiere (Clay) haben je eine; ihre Katalogmotive bleiben unter dem Licht der Bauweise sichtbar. Der Netzplan „App-Theme“ baut Blatt und Stationen im passenden Material (`ui/network/PlanMaterials.kt`, `PlanFinish`): `drawSheetUnder`/`drawSheetOver` um die Füllung, `stationBody` für jede Station, `stationSymbol` für die Symbolfarbe. Alles sind statische Vektoren ohne Weichzeichner; Ruhemodus und hoher Textkontrast lassen Glanz, Leuchten und Texturen weg. Die Tafel „Display“ bekommt für Textil, Minerale, Haustiere (und dunkle Café-Designs) eigene Materialien (`DisplayMaterial.EMBROIDERY`, `ENGRAVED`, `LETTERBOARD` in `rendering/ThemeDisplayProfiles.kt`, gezeichnet in `ThemeDisplayBoards.kt`: Kreuzstich aus dem Matrix-Alphabet, gravierte Schrift mit Schatten und Glanzkante, Großbuchstaben mit Schlagschatten), jedes Gaming-Design einen eigenen Spielbildschirm und jede Bildschirm-Epoche den Bildschirm ihres Jahres – Röhre bis 1997, Flachbildschirm ab 2000, E-Ink 2011 (`collectionDisplay`). Glas-Designs (`DesignLanguage.GLASS`) bekommen hinter den Scheiben ein Lichtfeld (`drawGlassField`, `glassFieldColors`): vier weiche Lichter in den Farbtönen des Designs, im HCT-Tone nahe am Grund, damit Text darauf mindestens 4,5:1 (Akzent 3:1) behält – `Build111GlassTest` prüft das für alle Glas-Designs. `DesignGalleryTest` (nur mit `OPENV_GALLERY=all`, `sample`, Sammlungs- oder Designnamen, Gradle-Option `--rerun`) rendert die echte App je Design – Übersicht, Netzplan, Abfahrten – nach `audit/gallery`. Ab 1.2.1.3 hat jedes Mitglied von „Glas & Licht“ ein eigenes Lichtmotiv (`GlassField`: Polarlichtvorhänge, Spektralbänder, Pfauenauge, Himmel mit Hügeln und Blasen für „Himmelsglanz“; sonst die vier Lichter); die Glasfüllung ist durchscheinender (hell 55 %, dunkel 62 %) und trägt oben eine Glanzlinie, unten eine schwache Lichtbrechung. Die Bauweise `ORNATE` („Ornament & Gold“) zeichnet einen vergoldeten Rand (`ornateGilt` aus `ornateMetal`: das Gold oder Silber unter Akzent- und Zweitfarbe), innen eine feine Goldlinie mit Eckvoluten (`drawOrnateFrame`, im Ruhemodus nur die Linie) und als Hintergrund eine Rosette (`LanguageBackdrop.MEDALLION`); „Bauhaus“ hat Kreis, Quadrat und Dreieck (`SHAPES`).

## Design-Bereiche (ab 1.2.1.3)

Die Auswahl gliedert die Sammlungen in sieben Bereiche (`DesignSection` in `data/model/AppThemeGroups.kt`): Schlicht & klar, Modern & Material, Kräftig & grafisch, Verspielt & fröhlich, Natur & Handwerk, Retro & Epochen, Prunk & Feste. Jede Sammlung gehört genau einem Bereich (`AppThemeGroup.section`); `groupedAppThemes` liefert die Sammlungen in dieser Reihenfolge, `AppThemePicker` setzt vor jeden Bereich eine Überschrift (`DesignSectionHeader`). Fast gleiche Designs werden objektiv gesucht (gleiche Bauweise, Abstand von Grund- und Akzentfarbe in OKLab) und über `retiredAppThemes` dem nächstverwandten zugeordnet.

## Ersteinrichtung

Ab 1.2.0.1 ist „App einrichten“ die Hauptaktion des Startbildschirms; „Direkt eine Verbindung suchen“ und „Sicherung importieren“ stehen klein darunter. Die Schritte (`OnboardingStage` in `data/model/Onboarding.kt`): Freigaben (Standort, Mitteilungen – erst auf den Knopf), **Startpunkt** (nur ohne Standortfreigabe: ein fester Ort, `originMode = MANUAL`, damit die Suche sofort funktioniert), erster Favorit, **Modi** (Schwarz/Weiß, Minimalismus, Ruhemodus, Planermodus mit den animierten Bildern aus „Modi & Verhalten“), Design (sechs ausgewählte Designs). Der Entwurf merkt sich die Stufe selbst (`OnboardingDraft.stage`); entfällt der Startpunkt, weil die Freigabe später erteilt wird, übernimmt die nächste Stufe. Der Fortschritt (`OnboardingProgress`) ist ein Zeitstrahl mit einer Haltestelle je Stufe; ein Zug aus `drawVehicleCar` fährt per Feder zur aktuellen Haltestelle, seine Farbe ist zwischen den Haltestellenfarben (`onboardingStopColors`: der Akzent, um den Farbkreis gedreht) interpoliert. Die Knopfleiste (`OnboardingBar`) gibt „Weiter“ immer zuerst Platz; „Überspringen“ erscheint nur, wo „Weiter“ auf eine Auswahl wartet. Startbildschirm und Einrichtung sind eine Ebene des App-Overlays (`AppDialog`, `ui/onboarding/OnboardingWizard.kt`) über Hauptansicht und Navigationsleiste. Ein normal eingefügtes Element läge unter der deckenden Hauptansicht (Fehler von Build 96 bis 100). Nach dem Abschluss blendet die Ebene aus.

## Blätter und Tastatur

`DirectModalSheet` misst seine Höhe am größten bisher gesehenen Fenster. Öffnet sich die Tastatur, bleibt die Oberkante des Blatts stehen und nur der untere Teil weicht aus; die Bewegung wird nicht neu angelegt, das Blatt fährt also nicht ein zweites Mal ein.

## Balkendiagramm: Dauer und Uhrzeitlinie

Die Minuten-Abzeichen (`TimelineDurationHeader`, `DurationLook.kt`) messen jede Verbindung am Durchschnitt der Verbindungen, die mindestens zur Hälfte im Blick sind: Größe ±16 % und Farbneigung (Akzent für kürzer, Grau für länger, bis 45 %) folgen einer weichen tanh-Kurve, damit kleine Unterschiede dezent bleiben. Die kürzeste und die längste im Blick (mindestens zwei, mindestens eine Minute Unterschied, Gleichstand teilt die Markierung) stehen in der Akzentfarbe bzw. klar ausgegraut, ohne zusätzliche Größe; Schriftfarbe nach Kontrast. Größe und Farbe ändern sich mit Federn (Ruhemodus: sofort). Die Uhrzeitlinie (`TimelineNowLine.kt`) liest `AppSettings.nowLine` (`NowLinePreferences`: sichtbar, Uhr, Linie, Stärke, Farbe, Sekunden); `AUTO` löst `nowLineFor` aus dem Balken-Stil bzw. der Bauweise des App-Designs auf. Gezeichnet wird alles als statischer Vektor (`drawNowStroke`, `drawAnalogClock`), getaktet nur durch die Sekundenuhr. Die Einstellungen liegen auf einer eigenen Unterseite des Balkendiagramm-Designs (`TimelineDisplaySheet`: Uhrzeitlinie, Text im Balken, Fußabdrücke), deren Eintrag als Einstellungszeile über der Überschrift „Designs“ steht. Ausblenden mit Schatten: Wer eine Fläche mit `shapeShadow` oder Sprachschatten über `graphicsLayer { alpha }` einblendet, setzt `CompositingStrategy.ModulateAlpha` – sonst schneidet der Zwischenpuffer in Flächengröße den Schatten ab, bis die Einblendung endet.

## Bedienhinweise (erste Stunden)

`data/model/GestureHints.kt` speichert in `StoredState.gestureHints` Beginn, Nutzungszeit im Vordergrund (pro Besuch beim Wechsel in den Hintergrund addiert, je Besuch höchstens sechs Stunden) und gelernte Gesten. `ui/hints/GestureHints.kt`: `rememberGestureHints` (in `MainActivity` bereitgestellt; aus bei Ruhe-/Stromsparmodus, abgeschaltetem Schalter, unfertiger Einrichtung), `Modifier.gestureHint(key, PULSE|HOLD|SWIPE)` – spielt etwa eine Sekunde, ruht dann per `delay` (keine Bilder), beobachtet die Geste im `Initial`-Durchlauf ohne sie zu verbrauchen und meldet sie gelernt. Nie neben einer laufenden Text-Anleitung. Im Netzplan (`ui/hints/PlanHints.kt`) zeigt eine Ebene ohne Eingaben nacheinander Verschieben, Verbinden, Tippen bzw. Halten für die Namen an einem echten Favoriten; gelernt beim tatsächlichen `onMove`, `onConnect`, Tippen im Bearbeitungsmodus bzw. Halten. Die Gesten-Filme der Netzplan-Leiste (`ui/hints/GestureDemos.kt`, `drawGestureDemo`) laufen unabhängig davon, solange die Leiste offen ist (nicht mit reduzierter Bewegung).

## Farben der Navigationskapsel

Übersicht behält die Akzentfarbe des Designs. Suchen und Abfahrten nehmen Farben des Designs (Palette und kuratierte Farbfamilie), die mindestens 70° Farbton entfernt liegen, sonst die Farbharmonie des Akzents (Triade, dann ±150°). Zwischen zwei Seiten blendet die Kapsel in OkLCh über den Farbkreis (`ui/components/PillColors.kt`). Monochrome Designs behalten drei Graustufen.

## Laufende Reise (ab 1.1.6)

`data/model/PinnedJourneyBrief.kt` verdichtet die angepinnte Reise auf das Nötige, jedes genau einmal: Schritt im Blick (`BOARD`, `ALIGHT`, `WALK`, `ARRIVE`) mit Ort, Zeit (aus `projectSessionTimes`, also derselbe Zeitstand wie Zeitstrahl, Benachrichtigung und Bubble), Linie, Gleis und Resthalte; die Anschlussfahrt (`BriefBoarding`) mit Gleis, Abfahrt und Umstiegsstatus; Ankunft und deren Änderung; eine kurze Warnzeile. `PinnedJourneyBriefView` zeichnet daraus Karte und Seite. `underWay(now)` (erster Abschnitt begonnen) schaltet in `MainActivity` die Übernahme: Reiter „Unterwegs“ mit `ic_navigation`, `OverviewScreen(takeover = true)` tauscht die Liste per `SharedTransitionLayout`/`AnimatedContent` gegen die feste Seite (`sharedBounds` „pinned-journey“, Feder 0,8/280). Als Bubble bleibt die Übersicht. Kompaktblätter blenden die Navigationsleiste über `RequestPillAside()` aus. Umstiegskarten (`TransferNavigationCard`) fragen ohne Fußweg-Abschnitt selbst einen Weg an (`rememberTransferWalk`); ohne Weg zeichnet `WalkingRouteMap(transit = true)` Haltestellen aus `StaticStopCatalog.nearby` (Umkreis 350 m) auf gedämpften Kacheln.

Seit 1.2.0.5 ist die Karte situationsabhängig (`BriefStage`, `BriefPhase` in `PinnedJourneyBriefView`): Während einer Fahrt nur Ankunftsort, Zeit und Resthalte, die Anschlussfahrt in einer ruhigen Zeile; kurz vor dem Umstieg (höchstens zwei Halte oder vier Minuten, Halte nur wenn bekannt) rückt der Anschluss mit Gleis nach vorn und das Aussteigen schrumpft auf eine Zeile; beim Warten Linie, Richtung, Gleis und Minuten bis zur Abfahrt; auf der letzten Fahrt „Gleich aussteigen“ und der Fußweg danach. Die Zeit steht in einer eigenen Spalte (Beschriftung „an/ab“, „ca.“ darin, immer vorhandene Zeile darunter), damit Verspätung oder Schätzung nichts umbrechen. Die Seite listet unter „Dein weiterer Weg“ nur Fahrten, die die Karte nicht schon zeigt, und die Verlässlichkeit nur, wenn sie warnt; die Frage „Wie fährt …?“ kommt gegen Ende einer Fahrt (`BriefStage.SOON`) oder bei einer fälligen, noch nicht abgefahrenen. Die eigene GPS-Ankunftsschätzung entscheidet `holdLocalArrival` einmal je Fix mit Gedächtnis (`LocalArrivalHold` in der Sitzung, `decideLocalArrivalHold`): Umschalten erst bei klarer Abweichung, Folgen in Minutenschritten (aufholen erst ab zwei Minuten), Rückkehr zum Fahrplandienst erst bei klarer Übereinstimmung; `projectSessionTimes` liest nur diese Entscheidung. So sehen Karte, Benachrichtigung und Bubble denselben ruhigen Stand.

## Verlässlichkeit und andere Verbindungen (ab 1.1.7)

`data/reliability/` schätzt die Verlässlichkeit einer Verbindung (Modell, Startwerte und Quellen: [reliability.md](reliability.md)). `rateTrip` übersetzt eine `Trip` in Fahrten (Modus aus Linientyp und -name, Echtzeit nur bei Prognose), `rateJourney` faltet Verspätungsverteilungen je Umstieg auf einem Minutenraster und liefert Prozent und Stufe. Eigene Rückmeldungen liegen in `StoredState.reliability` (`ReliabilityMemory`, höchstens 300 Schlüssel, nicht in Sicherungen, beim Import erhalten). Die Alternativsuche der Reisebegleitung (`findReachableAlternative`) gibt neben der besten auch bis zu drei erreichbare Verbindungen zurück; der Controller veröffentlicht sie als `PinnedJourneyState.choices` (nicht gespeichert, an die Sitzung gebunden) und übernimmt eine gewählte mit `adoptChoice` – ohne weitere Abfrage, nur solange sie frisch und erreichbar ist. Die Karte zeigt sie über `JourneyChoicesRow`, wenn der Schritt an einem Bahnhof liegt (`choicePoint`); `LocalJourneyChoiceActions` (in `MainActivity`) liefert Wechsel, Rückmeldung und Gedächtnis, in der Bubble fehlt es und damit auch die Knöpfe.

## Rotationsrollen und Reisewelle (ab 1.2.0.3)

Die Zeitwahl der Suche (`SplitDateTimePicker`) besteht aus drei Rollen (`ui/components/TimeWheels.kt`): Tag (366 Tage ab heute), Stunde und Minute. Der autoritative Wert ist die Minute ab heute 0 Uhr (`wheelTotal`/`wheelTime`, Ortszeit); jede Rolle hat nur ihre Anzeigeposition (`RollerState`), ein Schritt einer Rolle ändert den Wert, die anderen folgen per Feder zum nächsten passenden Index (`nearestIndex`, Übertrag wie beim Kilometerzähler). „Jetzt“ setzt den Wert auf null, die Rollen spulen um die ganze Differenz zurück. Aussehen nach Design (`wheelLook`): MODERN, MECHANICAL (Retro), DIGITAL (Neon, Terminal, 8-Bit). Ein Tipp öffnet Kalender bzw. Zeiteingabe; TalkBack hat je Rolle Aktionen für früher/später. Seit 1.2.0.6: `rollerHousing` (Gehäuse je Look), flüssige Linse aus `RollerState.velocity` (Finger beim Ziehen, Walze beim Fliegen/Einrasten), `pop` je eingerastetem Wert; der Tauschen-Knopf hat einen flüssigen Körper (`LiquidRing`: Randpunkte mit Feder, Oberflächenspannung, Volumenerhalt; angetrieben von den projizierten Pfeilspitzen `SpaceArrow.tips`). Seit 1.2.0.7: Linse, Walzen und Gehäuse über `AppVisuals.corner` in der Eckenform des Designs, flache Designs mit flacher Linse; Gehäuse (Zählwerk, Display) ist der Rahmen selbst (`frameShape`). Der Tausch von Start und Ziel ist ein Morph (`SwapGhostOverlay`): jedes Übergangsbild mischt die Ruhe-Optik beider Felder (`FieldLook`), fliegt auf einem Bogen und wird am Ende per `swapReveal` an die echten Felder übergeben. Seit 1.2.0.10: `RollerSkin` je Design-Familie (`rollerSkin`: Sammlungssprache vor Designsprache) mit eigener Linse (`drawLensBody`/`drawLensOverlay` in `RollerSkins.kt`), Schriftstärke, Flüssigkeit und Nachbargröße; Werte werden zweimal gezeichnet, durch die Linse geteilt (innen in `lensInk`), und wachsen stufenlos zur Linse; die Ziffernmitte misst `digitCenter` an der gerasterten Tinte von „14“ (Pfadgrenzen enthalten Kontrollpunkte); Schwung: kritisch gedämpfte Feder, Tick je durchlaufenem Wert. Seit 1.2.0.8 lesen die Handler der Suchseite (`startSearch`, `swapPlaces`, `performSwap`) Start, GPS-Zustand und Callbacks über `rememberUpdatedState`: Compose behält Funktionsreferenzen wie `::startSearch` aus einer früheren Komposition, ein einfacher Wert darin wäre veraltet. Seit 1.2.0.4 zeigt jede Rolle genau eine Zeile (`RollerLabel`: Tag als „Di. 01.12.“, Wort und Datum auf einer Grundlinie), alle Linsen stehen auf gleicher Höhe; die Ziffern wachsen mit der Systemschrift höchstens bis zur Zeilenhöhe der Walze, und alle Werte einer Rolle teilen eine Größe, bei der der breiteste mögliche Wert passt. In der Zeile darunter hat „Abfahrt | Ankunft“ Vorrang: Der „Jetzt“-Bereich nimmt den Rest neben der Pille in natürlicher Breite (`nowAreaWidth`, mindestens 30 %), sein Text bricht notfalls um.

Der Fortschritt angepinnter Fahrten ist `JourneyWave` (`ui/components/JourneyWave.kt`): `pinnedWaveMood` wählt eine von neun Stimmungen (`WaveMood`) aus Schritt, Status, Alarm, Störung, Verspätung und Umstiegspuffer; Farbe, Dicke, Höhe, Wellenlänge und Tempo folgen mit Federn, die Phase läuft durchgehend (kein Sprung bei Tempowechsel), die Höhe des Slots ist fest. Seit 1.2.0.4 läuft die Welle über die ganze Breite: Sie atmet (Tiefe und Dauer je Stimmung, Herzschlag bei den dringenden), Wellenberge wandern entlang, ein Oberton driftet langsam. Den Fortschritt zeigt sie periodisch (`progressReveal`, alle `WAVE_REVEAL_EVERY` s und bei jeder Änderung): Lichtschimmer bis zur Position, Punkt auf der Welle, der Rest tritt zurück; mit „Bewegung reduzieren“ dauerhaft und ohne Bewegung.

## Ortszeit (ab 1.2.0.2)

Alle Fahrplanzeiten (Anzeige, Zeitwahl, Verlässlichkeit, Hinweise) laufen in `transitZone` (Europe/Berlin, `data/model/Models.kt`), unabhängig von der Gerätezone; `clockTime` formatiert darin. Weicht die Gerätezone ab, liefert `transitZoneNote` „Ortszeit Deutschland · Mi., 25.11.“ für Ergebnisse und angepinnte Karte. Gerätebezogenes (Tag/Nacht, Zeitfenster der Favoriten, Sicherungen) bleibt in der Gerätezone. Die Unit-Tests laufen in Europe/Berlin (`user.timezone` in `app/build.gradle.kts`).

## Einstellungssuche (ab 1.2.0.1)

Die Suche in den Einstellungen (`ui/screens/SettingsSearch.kt`) kennt zuerst Namen und Synonyme (`settingsSearchIndex`), danach jeden Text, der auf einer Einstellungsseite steht. `tools/generate_settings_search.py` folgt dafür von den Seiten-Composables aus (`PAGES` im Skript) den Aufrufen durch den App-Code und sammelt alle `tr("…")`-Texte nach `ui/screens/SettingsSearchTexts.kt`; Texte, die auf mehr als drei Seiten vorkommen (Knöpfe), fallen heraus. Ein Wort zählt am Anfang, am Wortanfang und innerhalb zusammengesetzter Wörter; kurze Texte werden zum Titel des Treffers, lange erscheinen als Ausschnitt unter dem Seitennamen. Nach Änderungen an Einstellungstexten den Generator ausführen.

## Persönlicher Fahrplan und Caches (ab 1.2.0.9)

Drei Schichten, jede begrenzt:

- **Persönlicher Fahrplan** (`RegionalTimetable`): Die APK enthält den VRR-Sollfahrplan komprimiert. Auf dem Gerät liegt nur ein Auszug für die eigenen Haltestellen (`personalTimetablePlaces`: Favoriten, Abfahrtsliste, gewählter Start, Suchen der letzten 30 Tage; höchstens 24, höchstens 8 MiB, sonst weichen die unwichtigsten). `AppViewModel` ruft `prepare` auf, sobald sich die Menge der Haltestellen ändert (2 s beruhigt); der volle Index wird dafür im Cache entpackt und danach gelöscht. Linien über zwei eigene Haltestellen behalten alle Halte (Zwischenhalte einer Direktfahrt), sonst nur die Halte an eigenen Haltestellen. Abfragen (`direct`, `departures`) beantworten nur eigene Haltestellen, weil nur diese vollständig sind.
- **Verbindungsansichten** (`JourneySearchCache`, acht Ansichten, 30 Minuten) und **wiederkehrende Direktfahrten** (`RegularRouteMemory`, 64 Einträge, 14 Tage): wiederholte Suchen zeigen sofort Balken; anstehende Fahrten werden über bis zu zwei Haltestellentafeln aktualisiert, eine volle Suche folgt nach 15 Minuten.
- **Abfahrten**: Eine eigene Haltestelle zeigt beim Öffnen sofort ihre geplanten Abfahrten (`StationBoard.scheduled`); die Live-Antwort ersetzt sie. Scheitert die Abfrage, verbindet `mergeScheduledDepartures` die letzten Live-Zeilen, die noch bevorstehen, mit dem Sollfahrplan danach. Dasselbe gilt für die gemeinsame Tafel und das Widget (`DepartureBoardState.scheduled`, „Offline · Sollfahrplan“). Zeilen ohne Echtzeit tragen „Nur Fahrplan“.

## Gemerkter Fahrplan (ab 1.2.0.11)

`LearnedTimetable` (`data/repository/LearnedTimetable.kt`) ist ein vom Fahrplandienst unabhängiger, lokal wachsender Sollfahrplan; langfristig soll er den mitgelieferten VRR-Auszug ersetzen. SQLite in `noBackupFilesDir/learned-timetable.db` (keine Android-Sicherung), alle Zugriffe auf IO hinter einem Mutex in einer Transaktion; Fehler (voller Speicher) werden geschluckt und lassen Live-Daten unberührt.

- **Lernen nur aus Geladenem:** `observeDepartures` bekommt jede geladene Live-Tafel vor dem Ansichtsfilter (`DepartureBoardRepository`, `AppViewModel.loadBoard`/`updateBoardTimes`), `observeJourneys` die gezeigten Live-Verbindungen (Sammler auf `state.trips`, 1,5 s beruhigt; ohne Zwischenstopps, ohne Fußwege allein, nie eigene Pläne `LEARNED_TRIP_SOURCE`/`REGIONAL_TRIP_SOURCE`). Es gibt keinen eigenen Abruf; `Build131LearnedFlowTest` vergleicht die Anfragezahl mit und ohne Merken.
- **Schlüssel:** Abfahrt = Station (`learnedStationKey`: DHID, sonst Dienst-ID), Linie, Richtung (`boardLine`/`boardDirection`), Verkehrstagsart (`serviceDay`: Werktag, Samstag, Sonn-/Feiertag bundesweit + NRW), Minute des Tages in Ortszeit; dazu `timetablePeriod` (Fahrplanwechsel am zweiten Sonntag im Dezember). Gespeichert wird nur die Sollzeit, das Gleis nur, solange alle Beobachtungen übereinstimmen.
- **Bestätigung und Alterung:** sichtbar ab zwei verschiedenen Tagen (`LEARNED_CONFIRM_DAYS`); zwei Fehltage in Tafeln, die den Zeitraum abdecken (ohne die letzten 20 Minuten), nehmen eine Abfahrt heraus; nach 42 Tagen ohne Beobachtung unsichtbar, nach 120 Tagen gelöscht; höchstens 20.000 Abfahrten und 400 Verbindungen (`prune`).
- **Verbindungen:** `rememberJourney` speichert die Fahrt nur mit Sollanteil (`plannedOnly`); ein GPS- oder Kartenpunkt als Start oder Ziel wird durch seine Haltestelle und die Fußweglänge ersetzt (`withoutPositions`, Spalten `origin_reach`/`dest_reach`). `journeys` findet sie für denselben Start (Station oder 300 m; ein Punkt innerhalb des gemerkten Fußwegs ×1,25 + 150 m, höchstens 1,5 km), dieselbe Tagesart und drei Stunden ab der gewünschten Zeit, verschiebt sie per Ortszeit auf das Datum (`shiftedByDays`, sommerzeitfest) und setzt den neuen Ort ein (`atPositions`).
- **Anzeige:** nur wenn keine Live-Antwort da ist: Tafel und Widget nach dem VRR-Sollfahrplan (`DepartureBoardState.learned`, „Gemerkter Fahrplan“), Suche gemeinsam mit dem Sollfahrplan (`mergePlannedJourneys`, gleiche Fahrt nur einmal) als „Gemerkt aus deinen Suchen · ohne Echtzeit“. Live-Antworten ersetzen sie.
- **Bedienung:** `LearnedTimetableSettings` unter Dienste & Daten („Fahrpläne merken“, Zähler, Löschen); Ausschalten löscht, „Suchverlauf löschen“ mit Cache ebenso.

## Planermodus (ab 1.2.1.1)

Die Route ist eine Liste `PlannerPlace` (`data/model/PlannerRoute.kt`): erste Zeile Start, letzte Ziel, dazwischen bis zu vier Zwischenstopps mit Aufenthalt (`stayMinutes`). Reine Funktionen verändern sie (`plannerInserted`, `plannerRemoved`, `plannerMoved`, `plannerReversed`, `plannerWithPlace`, `plannerWithStay`); `plannerProblem` nennt von oben, was fehlt (Start, Ziel, leerer Stopp, zwei gleiche Orte in Folge; ein Rundweg über einen Stopp ist erlaubt), `plannerQuery` baut die Suche mit `waypointOrder = MANUAL` und den Aufenthalten. `AppViewModel.performSearch` prüft „Start = Ziel“ nur ohne Zwischenstopps. `SearchScreen` hält die Liste (`plannerRoute`, `plannerRouteSaver`); ihr letzter Ort ist zugleich `destination`.

`PlannerRouteEditor` ordnet die Felder in einem eigenen Layout an: Jede Zeile steht an ihrem Platz (`plannerSlots`) plus einer federnden Verschiebung. Beim Festschreiben (`commit`) wird jede Zeile zuerst dort gehalten, wo sie zu sehen ist, und federt dann an den neuen Platz; so springt beim Umsortieren, Umdrehen und Loslassen nichts. Neue Stopps wachsen aus dem Plus (`growth`), entfernte schrumpfen. Gedrückthalten (eigene Geste über dem ruhenden Feld; ein Tippen öffnet es, das Löschkreuz bleibt frei) hebt eine Zeile an, die anderen weichen zu ihren Plätzen in der gedachten Reihenfolge aus (`plannerDropIndex`). TalkBack bietet je Zeile „Nach oben/unten verschieben“ und „Start/Zwischenstopp/Ziel entfernen“. Der Pfeil am rechten Rand dreht die Route um; jede Zeile kreist dabei auf einem Bogen an ihren neuen Platz. „Stopps in Fahrtrichtung ordnen“ (`plannerOptimized`, lokal mit `WaypointOrderOptimizer`) erscheint nur, wenn es eine andere Reihenfolge gibt.

`PlannerRouteMap` zeigt Start, Stopps und Ziel mit eigenen Symbolen (`PlannerSymbols.kt`: Punkt im Ring, nummerierte Punkte, Tropfen mit Fähnchen) in den Rollenfarben `plannerRoleColors()` (Start und Ziel aus festen Grundtönen, mit `harmonizeColor` an die Primärfarbe angelehnt und je hell/dunkel getönt, Stopps in der Zweitfarbe; farblose Designs bleiben grau, die Form unterscheidet). Die Felder tragen dieselben Symbole und Töne. Die Karte baut sich entlang der Reihenfolge auf: Ein Symbol springt auf und sendet einen Ring aus, ein gestrichelter Bogen wächst in 420 ms zum nächsten Ort, der beim Ankommen erscheint; neue Stopps ebenso, entfernte schrumpfen. Alle diese Bewegungen laufen in einem eigenen `rememberCoroutineScope`, nicht im `LaunchedEffect`: Ein Neustart des Effekts lässt kein Symbol halb fertig stehen (früher blieb so eine „riesige“ Nadel in der Luft). Sobald die Route vollständig ist und ruht, fragt `AppViewModel.previewPlannerRoute` einmal die nächste Verbindung ab (`PlannerPreview`, Schlüssel `plannerPreviewKey`, fünf Minuten gültig, nicht im Stromsparmodus); deren echter Weg (`plannerRouteLines`: Fahrzeugweg, sonst Halt zu Halt, nie erfunden) zeichnet sich vom Start zum Ziel ein. Die Ansicht gleitet zur passenden Ausschnitt (`plannerMapCamera`), Kacheln anderer Zoomstufen bleiben bis zum Ersatz skaliert stehen. Im Planermodus behält die Karte mindestens 280 dp Höhe (`searchActionPlacement(minimumMap)`). Ab 1.2.1.2 stehen Zeitwahl und Abfahrt/Ankunft im Planermodus über der Route und bleiben beim Netzplan-Bearbeiten stehen (`rememberSearchEditorMotion(withRow = false)`); der Suchknopf `PlannerSearchButton` schwebt über der ganzen Seite über der Navigationsleiste (die Liste endet darüber) und weicht Tastatur und Netzplan-Bearbeitung. Jede Zeile hat im Feld ein „x“, das nach der Wahl eines Orts und geschlossener Tastatur das Feld entfernt (`plannerRemoved`: der Nachbar wird Start bzw. Ziel; bei nur zwei Zeilen wird geleert); beim Tippen leert es nur den Text.

## Favoriten-Suche, Designauswahl, Netzplan-Einführung, Federn (ab 1.2.3.5)

- **Favorit hinzufügen:** Der Such-Schritt (`FavoritePlaceStep`) zeigt nur noch Suchfeld und „Oft gesucht“. Die Art des Orts wird einmal im Aussehen-Schritt gewählt; eine vorher gewählte Art bleibt beim Zurückgehen erhalten (`FavoriteDraft.withPlace`).
- **Designauswahl der Ersteinrichtung:** `onboardingDesigns` = Standard, die sechs bisherigen Stimmungen, dann je Gruppe aus `groupedAppThemes()` ein Gesicht (`onboardingGroupFaces`, sonst das erste Design). Ein `LazyVerticalGrid` unter festem Titel baut nur sichtbare Kacheln. Die Vorschau rendert mit der Bewegungseinstellung der Einrichtung statt fest im Ruhemodus – sonst fehlen Glasfeld und Glanz (`appThemeBackground`, `languageInnerMaterial` prüfen `reduceMotion`) – und nutzt `AppCard`, also dieselbe Karte wie die App.
- **Netzplan-Einführung:** `TutorialPaths.networkPlan` (Favorit, Stift) und `networkLine` (Linie) folgen auf `search` (`TutorialPaths.searchPage`). Die Ziele sind unsichtbare 44-dp-Anker am ersten Favoriten und in der Mitte der längsten Linie, nur außerhalb des Bearbeitens. Ein Pfad startet erst, wenn alle seine Ziele sichtbar sind; ohne Linie erscheint der Linienhinweis also nicht.
- **Federn:** Hinweiskarte der Einführung (Überschwingen je Schritt), Einstellungsseiten (Feder, Richtung nach Tiefe), Haltestellen in der Nähe (`animateItem`). Alle Federn entfallen bei `reduceMotion`.

## Nicht eingestiegen, Ausstieg, ruhige Welle, flüssiger Seitenwechsel (ab 1.2.3.4)

- **Verpasster Einstieg** (`data/model/MissedBoarding.kt`): `missedBoardingRide` prüft nur die nächste noch nicht gefahrene Fahrt. Sie gilt als verpasst, wenn
  - die Person nach der Abfahrt (1 Min. mit Prognose, 6 Min. ohne) mehr als 450 m plus Genauigkeit vom Einstiegshalt entfernt ist und nicht als Fahrzeug im Korridor genau dieser Fahrt unterwegs ist (das wäre eine Fahrtabweichung, siehe `RideTimingDeviation.kt`), oder
  - sie mit genauen Fixes (≤ 75 m) ruhig am Halt steht.
- **Bestätigung und Ersatz**: `observeMissedBoarding` braucht zwei frische Anbieterantworten im Abstand von mindestens 20 s. Solange ein Verdacht läuft, weckt `telemetryTick` den Abruf nach 20 s, und die Ersatzsuche läuft bei jedem Abruf (`MISSED_BOARDING_SEARCH_MILLIS`). Nach der Bestätigung ersetzt `PinnedJourneyController.refreshOnce` die Fahrt mit `automaticallyReplaceMissedJourney` (bisher ungenutzt). Die alte Fahrt wird archiviert; ein Hinweis nennt die neue Linie und Abfahrt.
- **Suchstart**: `assistantCurrentRide` nimmt eine als verpasst beobachtete Fahrt nie mehr per Fahrplan als „gerade gefahren“ an. `pinnedRecoveryQuery` beginnt außerhalb des Bahnhofsumfelds am aktuellen Standort.
- **Ausstieg** (`GpsJourneyTracking.kt`):
  - Zwei ruhige, aufeinanderfolgende Fixes im 200-m-Umfeld des Ausstiegshalts, frühestens eine Minute nach der Ankunftszeit, beenden die Fahrt ohne Schritte. Fehlende Geschwindigkeit zählt nicht als Stillstand, ein manuelles „Noch im Fahrzeug“ hat Vorrang.
  - Von einer Fahrt aus wird auch die Fahrt nach dem Umstiegsweg betrachtet. Fährt man dort klar als Fahrzeug über 300 m hinaus, rückt der Cursor dorthin.
  - Beides bleibt über `reviseAlighting` widerrufbar.
- **Ankunft** (`pinnedArrivalPhase`): Der Zielzaun einer Adresse misst 100 m, Fixes bis 65 m Genauigkeit zählen. Ist das letzte Fahrzeug abgefahren, genügt das ruhige Stehen im Zielzaun, auch wenn der Cursor noch zurückliegt.
- **Gewichteter Mittelwert** (`blendedArrival` in `JourneyTimeProjection.kt`):
  - Live-Prognose und eigene Standortschätzung werden gemischt. Bis zur Positionsunsicherheit wiegt der Standort 15 %, 6 Min. darüber hinaus 85 %, dazwischen stetig.
  - Eine Live-Prognose wird nie verkürzt.
  - `decideLocalArrivalHold` hält dieses Mittel und zeigt es erst ab 1 Min. Unterschied. Unter 30 s kehrt es zur Live-Zeit zurück; danach folgt es in Minutenschritten.
- **Ruhige Welle** (`steadyWaveMood`, `WaveMoodMemory` in `JourneyWave.kt`): Zwischen „pünktlich“, „verspätet“ und „gleich am Ziel“ wechselt die Welle erst, wenn der neue Zustand eine Minute anhält. Ein Zustand je Reise gilt für alle Oberflächen. Echte Ereignisse (Einsteigen, Störung, Fußweg, Pause) erscheinen sofort.
- **Seitenwechsel**:
  - Die Navigationspille liest die Seitenposition nur noch beim Zeichnen (Animatables über `snapshotFlow`). Farben von Symbolen und Beschriftungen ändern sich in 1/16-Tab-Schritten (`PILL_INK_STEPS`).
  - Das Abblenden der Seiten nutzt `CompositingStrategy.ModulateAlpha` statt eines Puffers je Seite.
  - Die Weichzeichnung hinter Glaskarten wird beim Wischen nur alle Viertelseiten erneuert (`FROST_REBLUR_PAGES`).
  - Die Wirkung ist aus dem Code abgeleitet, nicht auf einem Gerät gemessen.

## Schwebende Minuten, Facettenglas, ruhiges Tempo (ab 1.2.3.3)

- Gesamtminuten: `TimelineDurationHeader` hat kein Band mehr. Die Zeile liegt mit `zIndex(1f)` über dem Diagramm und schneidet nur seitlich ab, damit der Schatten nach unten fallen darf. `DurationBadge` zeichnet die Form über `appCorner(10.dp)` und `themedPillPath`, in Glas-Designs ohne Ruhemodus als Flüssigtropfen (`drawLiquidDrop`, wie die Kapsel der Navigationsleiste). Der Schatten besteht aus mehreren weichen Konturen statt einer rechteckigen Maske. Farben (`durationColors`) und Größe (`DurationLook.scale`) bleiben unverändert.
- „Facettenglas“ (`AppThemeGroup.FACETS`, Bereich Modern): sieben Themes `FACET_*`, alle `ThemeShape.CUT` und `DesignLanguage.GLASS`, je mit eigenem Lichtfeld (`glassField`), eigener Schrift und Farbfamilie. Die Motive `gem-facets` und `quartz-light` gehören zur Gruppe.
- Einstellungsbilder: Die Fußwege-Spur läuft gerade nach oben, abwechselnd links und rechts, in `footprints.style`. Die App-Logo-Kachel zeigt das Launcher-Bild des gewählten Logos (`LocalCurrentAppLogo`, bereitgestellt von `SettingsScreen`, sonst `LauncherIconManager.current()`). Darüber läuft ein Lichtstreif mit Saum in der Primärfarbe.
- Ruhiges Tempo (`CalmMotion.kt`): Android skaliert Animationen mit der System-Animationsgeschwindigkeit. Hersteller und Entwickleroptionen setzen sie unterschiedlich, deshalb liefen schmückende Schleifen je Gerät verschieden schnell. `calmDurationMillis` teilt die Dauer durch diese Skala (`MotionDurationScale`) und durch `CALM_PACE` (0,8). Selbst getaktete Schleifen (Fußspuren, Reisewelle, Laufband) multiplizieren mit `CALM_PACE`. Skala 0 („Animationen aus“) hält weiterhin an. Federn und Übergänge bei Bedienung sind nicht betroffen.

## Gleiswechsel (ab 1.2.3.2)

- Quelle: `TripSegment.plannedDeparturePlatform` und `plannedArrivalPlatform` sind nur gesetzt, wenn der Anbieter aktuelles und Fahrplan-Gleis sendet und beide sich unterscheiden. Ein fehlendes Gleis gilt nie als Wechsel.
- `data/model/PlatformChanges.kt` ist die einzige Stelle für Erkennung und Formulierung (`PlatformChange.text` „jetzt Gleis 5 statt 3“, `sentence` für TalkBack und Hinweise). Balkendiagramm, Zeitstrahl, Umstiegskarte, angeheftete Karte, Benachrichtigungen und TalkBack übernehmen den Text von dort.
- Balkendiagramm: `journeyWarningMarks` vereint Hinweise und Gleiswechsel für das Warnband und TalkBack; `PlatformChangeBadge` liegt oben (Einstieg) oder unten (Ausstieg) im Balken, wenn er hoch genug ist.
- Hinweistexte: `NoticeEffect.PLATFORM_CHANGED` mit festen Begriffen. Ein Hinweis einer Fahrt ohne Halt- oder Gleisnamen gilt für ihren Einstieg.
- Reisebegleitung: `platformChangeAlert` meldet einen Wechsel bis 60 Minuten vor Einstieg oder Umstieg, einmal je neuem Gleis. Die kurzfristigen Ein-, Aus- und Umstiegsmeldungen haben Vorrang und nennen den Wechsel selbst.

## Nachtadel, Hintergrund je Tageshälfte (ab 1.2.3.1)

- `AppThemeGroup.NOCTURNE` ist die letzte Sammlung in `DesignSection.SPLENDID`. Ihre zehn `NOCTURNE_*`-Designs nutzen verschiedene `DesignLanguage`s (Ornament, Editorial, Glas mit `GlassField.SHARDS`, Terminal, Brutal, Flach, Lichtkante, Neon). Zwei helle Häuser dienen als Tag-Gegenstück für `counterpartTheme`. Die Gründe bleiben Farbe und Verlauf. Die Motive `rose-marble` und `blood-moon` gehören zur Sammlung.
- `WallpaperFrame` hat keinen eigenen Tag/Nacht-Schalter mehr: Er bearbeitet `wallpaperFor(dayNightIsNight)` und nennt die Hälfte nur als Hinweis. `personalDesign()` speichert `dayWallpaper` und `nightWallpaper`, und `withPersonalDesign()` stellt sie wieder her. Ältere Themes ohne Hintergründe behalten die aktuellen. `PersonalDesign.wallpaperPictureNames()` schützt Fotos gespeicherter Themes vor dem Löschen; beim Entfernen eines Themes werden nur Fotos gelöscht, die sonst niemand mehr zeigt.
- `DayNightFrame` verbraucht keine Berührungen mehr: Gelten die Zeiten nicht, sind `ScheduleTimeField`s einfach deaktiviert, sodass Wischgesten die Seite scrollen.

## Feste Fußspur, Kategoriebilder, Übersichtsboxen (ab 1.2.2.5)

- `FootprintPreferences.still` ist die letzte Stufe des Tempo-Reglers (`FOOTPRINT_STILL_STOP`, nach 200 %). `WalkingFootprintTrack` und `RollingWalkingTrack` zeichnen dann die gerade Spur ohne Animationsschleife. `AppSettings()` startet mit `FIRST_START_FOOTPRINTS`. Gespeicherte Einstellungen ohne das Feld lesen `still = false` und behalten ihr Tempo.
- `SettingsGlyph` (`ui/screens/SettingsGlyphs.kt`) zeichnet je `SettingsPage` ein Canvas-Bild. Es zeichnet sich einmal federnd ein und läuft dann in einer langsamen `rememberInfiniteTransition`. Der Takt wird nur in der Zeichenphase gelesen. Bei `reduceMotion` steht das Bild in einer festen Pose. `DynamicSettingsTile` nimmt das Bild als `leading` auf; TalkBack liest weiter Titel und Beschreibung.
- Die Übersichtssätze liegen in `OverviewStoryBox`, der Karte der Übersicht. `OverviewStoryText` rechnet Kontrast und Kapseln dann gegen die Kartenfarbe (`ground`, `boxed`). Zeilen setzt `OVERVIEW_LINE_BREAK` (Balanced). `keptTogether` bindet farbige Teile bis 24 Zeichen mit geschützten Leerzeichen.
- Die Aufenthalt-Kapsel im Planer ist ein gezeichneter Umriss (`stayCapsulePath`): Rumpf 32 dp, Enden bis 48 dp. Öffnen wölbt die Enden, ein Tippen auf „−“/„+“ zieht das jeweilige Ende federnd ein.

## Gründe, Motive, Farbfeld, Neon (ab 1.2.2.0)

- **Gründe der Designs:** `appThemeBackground` zeichnet für das Design nur noch `drawThemeGround` (sanfter Diagonalverlauf; Glas über weichen Lichtern in den Farben seiner Familie, mit Parallaxe; TINT/GLOW-Verläufe). Muster, Formen, Lichtszenen, Fest-/Regenbogenmotive, Systemhintergründe und Sprachzeichen sind aus Designs, Vorschauen und Panelen (`appPanelDecoration`) entfernt. `Build142LogicTest` prüft für jedes sichtbare Design, dass sein Grund keine harte Kante hat.
- **Motive** (`ui/theme/ThemeMotifs.kt`): `wallpaperMotifs` in `MotifFamily` (Licht & Glas, Formen, Muster, Designsprachen, Feste & Regenbögen, Bildschirm-Epochen), Ids wie `glass:AURORA`, `texture:CATALOG_STARCHART`, `screen:OS_WIN_XP`; `drawWallpaperMotif` zeichnet sie in den Farben des aktiven Designs (`drawBackdropMotif`, `drawSeasonalThemeArtwork(motif = true)`, …). `WallpaperKind.MOTIF`.
- **Farbfeld** (`WallpaperDot` auf 6 × 11 Raster, `WallpaperSettings.dots/softness`): `colourField` berechnet je Punkt eine Gauß-Gewichtung (σ aus der Weichheit, relativ zum nächsten Klecks, Mischung in Oklab) in ein kleines Bild (10 px je Feld), das geglättet vergrößert gezeichnet wird – keine Unschärfe zur Laufzeit. Studio `ColorFieldStudio` (Setzen, Ziehen, Mischen per Oklab, Entfernen, „Übernehmen“ mit Ausbreit-Animation von klaren Flecken zum Verlauf). 1.2.1.9-Verläufe werden als Feld gelesen (`field`).
- **Foto-Weichzeichnen:** `pictureBlur`; `softened` verkleinert, zweifacher Kastenweichzeichner, geglättet vergrößert (einmal, außerhalb des Hauptthreads).
- **Neon** (`AppThemeGroup.NEON`, `TUBE_*`): NEON-Rand als zweifarbiger Verlauf, doppeltes Glühen (`languageShadow` GLOW), Innenschein (`languageInnerMaterial`), Kapsel mit Röhrenglühen. `frostedChrome` umfasst nun auch MATERIAL, AURORA, NEON, CHROME (Leiste über Unschärfe mit 84 % Deckung, Dialoge über weichgezeichneter Seite).
- **Ab 1.2.2.2:** `rememberWallpaperStage` startet auch bei neuem Inhalt gleichen Schlüssels (neu weichgezeichnetes Foto, neues Farbfeld) neu; die Ausbreitung läuft in eigenem Scope und bleibt nie halb stehen. `BackgroundSwitch`: Kapsel aus schneller Vorder- und weicher Hinterkante (`lead`/`trail`), ziehbar.
- **Planer-Aufenthalt:** `PlannerStayRow` als Kapsel (−/+, Wischen über die Zahl, `plannerStaySteps`, rollende Zahl, Füllstand, Selbstschließen nach 2,4 s, TalkBack-Aktionen „Aufenthalt verlängern/verkürzen“).

## Hintergrund, Lichtspuren, Übersichtssätze (ab 1.2.1.9)

- **Hintergrund** (`data/model/Wallpaper.kt`, `AppSettings.wallpaper`): `WallpaperKind` DESIGN, PLAIN, COLOR, GRADIENT, PICTURE; Bilder als Dateinamen (`isWallpaperName`, keine Pfade – auch nicht aus Sicherungen), höchstens sechs (`showingPicture`, `withoutPicture`, `droppedBy` zum Löschen). `ui/theme/Wallpaper.kt`: `WallpaperFiles` dekodiert einmal in Bildschirmgröße (ImageDecoder ab Android 9, sonst BitmapFactory mit inSampleSize) und legt JPEG + Vorschaubild im privaten Ordner ab. `rememberWallpaperStage` (MainActivity, `LocalWallpaperStage`) löst die Wahl auf (Bild im Hintergrund geladen) und lässt einen Wechsel mit einer Feder (`progress`) von der angetippten Kachel (`origin`) aus fließen: `appThemeBackground(capture = true)` zeichnet den alten Hintergrund und darüber den neuen in `liquidFront` (Kreis mit abklingenden Wellen) samt `drawLiquidMeniscus`; gelesen im Zeichen-Cache, also nur während des Wechsels neu gezeichnet. Hoher Textkontrast zeigt den schlichten Grund. Glas-Designs nehmen jeden Hintergrund in ihren weichgezeichneten Hintergrund auf; ohne Aufnahme wird `backdropReady` zurückgesetzt (keine alten Bilder hinter Karten). Auswahl: `WallpaperFrame` (Kacheln, Schleier-Regler, `PickVisualMedia` ohne Berechtigung, eigene Farbe über `ColorStudioDialog`).
- **Parallaxe:** `FrostSource.drift` ist jetzt direkt die Seitenposition (`derivedStateOf`), keine nachlaufende Feder; alle Glasfelder (`GlassField.drifts`) und Bilder folgen ihr beim Wischen.
- **Lichtspuren** (`AppThemeGroup.TRAILS`, `TRAIL_*`): `GlassField.TRAILS/TUNNEL/BEAMS` (`drawTrailScene`, Farben `trailColors`, Linien `drawLightLine` aus Schein, Kern und weißem Kern); `LanguageInk.edgeLight` färbt Glaskanten (Karten, Leiste) in den Lichtfarben.
- **Übersichtssätze** (`OverviewStoryText`): vier gleich gesetzte Texte übereinander – Schein in Grundfarbe auf unruhigem Hintergrund, Kontur (Strich in Textfarbe) nur um farbige Teile (`overviewMarks`), Kapseln hinter Uhrzeiten aus dem `TextLayoutResult`, federnd bei neuem Satz (`overviewStorySeen`), oben der lesbare Text (nur er für TalkBack).
- **Dialoge:** `AppOverlayHost` zeichnet bei durchscheinenden Designs (`frostedDialogs`) die Seiten hinter Dialogen weich (`BlurEffect` im `graphicsLayer`, mit der Sichtbarkeit des Scrims) und macht das Dialogglas milchig (`FrostedLayer(.9)` nach den übernommenen Locals, `dialogGlass` für Container). Systemfenster: `FrostedWindowEffect` (`FLAG_BLUR_BEHIND`, `blurBehindRadius`). Dialoge des Hauptfensters laufen über `AppAlertDialog`.
- **Favoriten-Symbole:** `AppSettings.favoriteIconScale` (Stufen `favoriteIconScales`) skaliert Netzplan-Knoten (`nodePx`, größer höchstens ein Feld und 8 %), Streckenliste und Übersichtskarten.

## Mattglas: app-eigene Unschärfe (ab 1.2.1.8)

- `ui/theme/FrostedGlass.kt`: `FrostSource` hält zwei `GraphicsLayer` des Hauptfensters (`LocalFrostSource`, angelegt in `MainActivity`). **Hintergrund:** `appThemeBackground(capture = true)` am Scaffold zeichnet bei Glas-Designs (`frostedCards`) den Hintergrund zusätzlich in eine Ebene mit `BlurEffect` (30 dp) – nur wenn sich der Zeichen-Cache neu aufbaut (Design, Größe, Drift). Glaskarten (`AppCard`) zeichnen über `Modifier.frostedGlass` den Ausschnitt hinter sich (`GlobalPositionAwareModifierNode` folgt beim Scrollen): eine Texturzeichnung je Karte, keine Unschärfe je Karte. **Seiten:** `frostPagesCapture` am `AppOverlayHost` zeichnet die Seiten über eine Ebene; Flächen darüber (`LocalFrostAbove`: Navigationsleiste, ruhende und schwebende Reisekarte; `frostedChrome` = durchscheinende Designs) zeichnen nur ihren Streifen mit Rand weichgezeichnet (22 dp, eigene Ebene). Keine Ebene enthält sich selbst: Karten in den Seiten nutzen nur den Hintergrund, nur Flächen außerhalb nutzen die Seiten; andere Fenster (Dialoge) nie (`owner`-Prüfung).
- Ohne Unterstützung (`supported`: Android 12+, Hardware-Rendering; Softwarezeichnung zur Laufzeit geprüft) und bei hohem Textkontrast wird nichts aufgenommen; die Flächen bleiben deckendes Milchglas (Leiste 0,84). Mit Unschärfe: Leiste 0,58, Reisekarte 0,80; gelingt die Zeichnung in einem Bild nicht, schließt die Leiste sich auf 0,84.
- Gruppe „Mattglas“ (`AppThemeGroup.FROST`, `SATIN_*`): Glas-Sprache vor `GlassField.ORBS/RIBBONS/SHARDS` (`drawSatinScene`, Farben `satinColors` nahe am Grundton, Text bleibt AA-lesbar). `FrostSource.drift` ist die Seitenposition, der eine Feder folgt (`FROST_DRIFT_*`); die Formen verschieben sich je Tiefe (Parallaxe), Bänder wiegen, Splitter drehen – nur solange die Seiten sich bewegen, nicht bei reduzierter Bewegung.
- Navigationsleiste: In Glas-Designs ist die Kapsel ein Flüssigtropfen (`drawLiquidDrop`): mit Unschärfe zeigt er die Seiten schwächer weichgezeichnet (11 dp) und 1,14-fach vergrößert (Linse), darüber Körper in Kapselfarbe, Randverdunklung, Kaustik unten, vorauslaufendes Glanzlicht, Fresnel-Rand, Kontaktschatten.
- Kapselfarben (`harmoniousCapsuleHues`): Akzent, dann eigene Farben des Designs 12–55° daneben (sonst ±14–16° gedreht), Ton je Seite 0/+5/−5.
- Mischpalette (`MixingPaletteGeometry.kt`): Wabenraster für beliebig viele Kleckse (hoch und quer), gleiche Größe, Abstandstest in `Build140PaletteTest`; Beschriftung auf dem Bogen mit festem Randabstand (`drawPaletteWellLabel`), „Überall“ als Juwel (`drawSpreadWell`).

## Farben überall verwenden (ab 1.2.1.7)

- `ColorSpread.kt`: Jede Palette (App-Design, Anzeigetafel, Zeitstrahl) wird auf einen Kern reduziert (`ColorEssence`: Hintergrund, Fläche, Akzent, zweiter Akzent, Text). `withSpreadColors` trägt ihn in die gewählten Ziele der aktuellen Auswahl; Fehlendes wird abgeleitet (`spreadSecondary`, `spreadSurface`, `spreadText`) oder bleibt beim Ziel. Die Mischpalette zeigt dafür einen eigenen Klecks („Überall“, `palette-spread`), das Blatt `ColorSpreadDialog` lässt Ziele abwählen.
- Schwebende Flächen: `FrostedLayer(pane)` – angepinnte Karten 1,0 (geschlossen), Navigationsleiste 0,84 (mit Mattglas ab 1.2.1.8 durchlässiger, siehe oben).

## Früher eingestiegen? (ab 1.2.1.6)

- `EarlyBoarding.kt` ergänzt die strenge, automatische Erkennung eines anderen Kurses (`RideTimingDeviation.kt`) um einen korrigierbaren Verdacht: Die nächste noch nicht bestiegene Fahrt liegt noch vor ihrer Abfahrt (kurz danach nur abseits ihres Korridors), und zwei Standorte (bis 250 m Genauigkeit, mindestens 15 s auseinander) zeigen Fahrzeugtempo weg vom Einstiegshalt – auf dem Korridor oder deutlich näher am Ziel. Der Controller veröffentlicht den Verdacht in `PinnedJourneyState.earlyBoarding`; Karte und Reisebegleiter fragen.
- „Ja“ (`confirmEarlyBoarding`) markiert die Fahrt als begonnen und legt eine bestätigte, manuelle `RideDeviationObservation` an (geschätzte Einstiegszeit in `firstObservedAt`); die vorhandene Suche (`findObservedRide`/`matchObservedRide`) nimmt dann auch eine andere Linie vom selben Halt. „Nein“ (`declineEarlyBoarding`) unterdrückt die Frage für diese Fahrt zehn Minuten.

## Ortsvorschläge über der Tastatur (ab 1.2.1.5)

- `PlaceSuggestionReveal` (im gemeinsamen `PlaceSearchField`) hält Feld und die ersten drei Vorschläge sichtbar. Es prüft neu, sobald die Tastatur zur Ruhe kommt (`WindowInsets.ime`, 120 ms ohne Änderung) oder sich die Vorschläge ändern – nie beim Scrollen von Hand. Passt nicht alles, haben die Vorschläge Vorrang. Ein Gastgeber, der über der Tastatur nicht schrumpft, wird um den verdeckten Teil weiter gebeten.
- Die Vorschlagsliste ist mindestens drei Einträge hoch und zeigt den vierten an.

## Schwebende Flächen in Glas-Designs (ab 1.2.1.5)

- `FrostedLayer` (in `LanguageMaterials.kt`) für alles, was über Inhalt schwebt: angepinnte Karte, Navigationsleiste, schwebende Reisekarte. Darin werden die Füllungen der Designsprache (`LanguageInk.floating`) und die durchsichtigen Container des Farbschemas zu deckendem Milchglas (`Color.frosted`). Ohne echte Unschärfe des Hintergrunds lässt jede Resttransparenz Schrift scharf durchscheinen; deshalb deckend.

## App-Baukasten (ab 1.2.1.4)

`AppLayout` (`data/model/AppLayout.kt`, in `AppSettings.layout`) hält die Reihenfolge der Seiten (`HomeTab`) und ihrer Bausteine (`PageBlock`) sowie die ausgeblendeten. `normalized()` ergänzt fehlende Einträge in Standardreihenfolge und hält immer eine Seite sichtbar; `withLayoutMigrated()` übernimmt beim Laden die früheren Schalter „Sprüche & Fakten“ (`overview.showQuotes`) und „Anzeigetafel ausblenden“ (`board.hiddenInApp`) und setzt sie zurück. `MainActivity` baut den Pager aus `layout.visibleTabs` (Planermodus: nur die Suche): Seiten heißen nicht mehr 0/1/2, sondern werden über `pageOf(tab)`/`tabAt(page)` gefunden; `openHome(tab)` beantwortet eine ausgeblendete Seite mit der Suche. Ändert sich die Liste, bleibt die sichtbare Seite stehen (`requestScrollToPage`). Bei nur einer Seite gibt es keine Navigationsleiste (`singlePage`). Suche, Übersicht und Abfahrten rufen ihre Abschnitte als lokale Funktionen in der Reihenfolge von `visibleBlocks(tab)` auf; „Datum & Uhrzeit“ bleibt im Block „Start & Ziel“ eingebettet (zwischen Feldern und Karte, im Planer darüber), solange es direkt darauf folgt (`timeAttached`), sonst ist es ein eigenes Element. Ein Baustein ohne Sicht fragt nichts ab (Haltestellen in der Nähe); ohne Zeitwahl gilt „ab jetzt“. Seiten ohne sichtbare Bausteine zeigen `EmptyPageHint`. Die Einstellungsseite (`AppBuilderSettings`) nutzt `DragReorder`: gedrückt halten (oder der Griff) hebt ein Element an, Nachbarn weichen per Feder aus, sobald es ihre Mitte passiert (FLIP über Versätze in einem eigenen Layout), losgelassen federt es an seinen Platz; TalkBack verschiebt mit „Nach oben/unten“ bzw. „Weiter nach vorn/hinten“.

Ab 1.2.1.5: Ist die Übersicht ausgeblendet, gibt es keine Seite für die angepinnte Fahrt. `PinnedHoverCard(docked = true)` sitzt dann in derselben Spalte wie die Navigationsleiste direkt darüber (Höhe `PillNavigationBox`); beide teilen Bewegung und gemessene Höhe, die Seiten halten so Abstand zu beiden.

## Leitlinien

- **Aktualität vor allem:** Sollzeit, Prognose, tatsächliche Zeit und lokale Schätzung bleiben getrennt; fehlende Echtzeit heißt nicht pünktlich.
- **Datenschutz:** kein Konto, keine Analyse, keine proprietären SDKs. Bewegungs- und Standortdaten verlassen das Gerät nicht, außer als nötige Koordinaten einer Anfrage.
- **Energie:** ereignisgesteuert statt Dauerschleifen; Sensoren und Standort werden abgemeldet, sobald niemand sie braucht.
- **Barrierefreiheit:** große Schrift, TalkBack und Kontraste werden mit Robolectric-Tests geprüft.
- **Schrift im festen Rahmen:** Feste Beschriftungen in Kapseln, Knöpfen und Kacheln nutzen `FittedText` statt Ellipse. Mehrzeilig (`maxLines` ≥ 2) bricht nur zwischen Wörtern und verkleinert nur, wenn ein Wort sonst nicht passt; einzeilig (`maxLines = 1`) bleibt eine Zeile bis zur Lesegrenze `readingFloor` (80 %, mindestens 11 sp), danach nimmt Text mit Leerzeichen eine zweite Zeile, ein einzelnes Wort wird nur kleiner – Rahmen und Knöpfe behalten ihre Größe. Die Navigationsleiste rechnet den Platz unter dem Symbol in der ruhenden Kapsel samt Eckenform (`capsuleSideInset`: rund, abgeschrägt, Sechseck) und gibt allen Beschriftungen eine gemeinsame Größe (`sharedLabelSize`). Ellipsen bleiben Ortsnamen und anderen Nutzerdaten in Listen vorbehalten. Compose' eigenes `TextAutoSize.StepBased` trennt mehrzeilig auch mitten im Wort und wird darum nur noch einzeilig (`softWrap = false`) verwendet. `Build113FontTest` prüft bei doppelter Schrift; `DesignGalleryTest` nimmt mit `OPENV_FONT_SCALE` (etwa 2.0) die echte App auf, und `fontAudit` (`OPENV_FONT_AUDIT=1`, Designs über `OPENV_GALLERY`) geht alle drei Seiten und die Einstellungen zwei Ebenen tief durch und meldet jedes getrennte Wort und jeden abgeschnittenen Text (über 2 px) nach `audit/fonts.txt`.

