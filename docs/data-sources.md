# Datenquellen, Abdeckung und Nutzungsbedingungen

## Wo funktioniert Öpen-V?

Öpen-V nutzt für Verbindungen, Abfahrten und Echtzeit **VRR OpenService**. Der Schwerpunkt liegt auf Rhein-Ruhr und den Verkehren, die der VRR einbindet. Eine vollständige Abdeckung Nordrhein-Westfalens, Deutschlands oder grenzüberschreitender Wege wird nicht zugesichert. Ein Adresstreffer irgendwo auf der Welt bedeutet keine verfügbare ÖPNV-Verbindung. Weitere Fahrplandienste lassen sich anbinden, siehe [timetable-services.md](timetable-services.md).

Ein manueller Start und feste Haltestellen funktionieren ohne Standortfreigabe. Neue Verbindungen, Online-Ortsvorschläge, Karten und Wetter brauchen Internet. Favoriten, Einstellungen, Texte und der mitgelieferte Haltestellenkatalog bleiben offline verfügbar. Zuletzt geladene Verbindungen und Abfahrten sind nur eine kurzzeitige Hilfe; Alter und Zeitstempel stehen dabei. Für die eigenen Haltestellen gibt es einen persönlichen Auszug des VRR-Sollfahrplans auf dem Gerät: geplante Abfahrten und Direktfahrten zwischen ihnen, auch offline, immer als „Nur Fahrplan“ gekennzeichnet. Dazu merkt sich die App die Sollzeiten, die du selbst geladen hast (siehe unten), und zeigt sie als „Gemerkter Fahrplan“ auch außerhalb des VRR-Sollfahrplans.

Echtzeitprognosen hängen vom Anbieter ab. Fehlende Prognosen bedeuten nicht, dass eine Fahrt pünktlich ist. Es gibt keine Fahrkarten, keine Buchungen und keine geprüfte barrierefreie Routenplanung.

## Dienste

| Dienst | Zweck | Umgang |
| --- | --- | --- |
| **VRR OpenService** (EFA-JSON: StopFinder, Trip, DM, AddInfo) | Verbindungen, Abfahrten, Echtzeit, Meldungen | Einzelne, nutzerbezogene Abfragen; Regeln unten |
| **DELFI-Haltestellenverzeichnis (zHV)** | Haltestellenvorschläge, auch offline | In der App mitgeliefert (`app/src/main/assets/stops/`), reproduzierbar mit `tools/build_stop_catalog.py`; Eingaben gehen dabei an keinen Server |
| **Verkehrsverbund Rhein-Ruhr AöR · VRR-Sollfahrplan (CC BY)** | Geplante Abfahrten und Direktfahrten der eigenen Haltestellen im Gültigkeitszeitraum des Feeds | Komprimiert mitgelieferter SQLite-Index mit Verkehrstagen und Ausnahmen (ausgewählte, verdichtete Daten aus dem GTFS-Feed). Auf dem Gerät bleibt nur ein Auszug für höchstens 24 eigene Haltestellen (Favoriten, Abfahrtsliste, gewählter Start, in den letzten 30 Tagen gesuchte Orte), höchstens 8 MiB; der vollständige Index wird nur für den Aufbau kurz entpackt und danach gelöscht. [Quelle und Lizenz](https://www.opendata-oepnv.de/ht/de/organisation/verkehrsverbuende/vrr/openvrr/datensaetze) |
| **Photon** (komoot) | Orts- und Adresssuche | Eingabepause, höchstens eine neue Anfrage pro Sekunde, zehn Minuten Suchcache |
| **OpenStreetMap** | Kartenkacheln | Nur benötigte Kacheln, sichtbare Attribution, erkennbarer Client, Cache; keine Massendownloads |
| **Valhalla · FOSSGIS** | Genaue Gehführung | Begrenzte Anfragen und Cache; öffentlicher Dienst ohne garantierte Kapazität |
| **Open-Meteo** | Wetter am Ziel | Anfangs aus; nach dem Einschalten gerundete Zielkoordinaten. Eine Vorhersage gilt 30 Minuten als aktuell und wird bis drei Stunden auf dem Gerät gehalten; ist sie älter als 30 Minuten, wird sie beim nächsten Bedarf im Hintergrund erneuert, nie nach Zeitplan; nichtkommerzielle Nutzung |

Alle Anfragen tragen einen erkennbaren User-Agent mit Kontaktadresse (`NetworkClient.userAgent`).

## Nutzungsbedingungen von VRR OpenService

Der VRR hat die Nutzung von OpenService für Öpen-V ohne gesonderten Produktivzugang bestätigt, solange das Anfragevolumen klein bleibt. Er hat dabei diese Bedingungen genannt; die rechte Spalte zeigt, wie Öpen-V sie einhält.

| Bedingung | Umsetzung |
| --- | --- |
| Daten nur im Rahmen einzelner, nutzerbezogener Live-Abfragen; kein systematischer oder massenhafter Abruf | Jede Abfrage geht auf eine Handlung oder eine sichtbare Ansicht zurück. Der Haltestellenkatalog stammt aus dem DELFI-Verzeichnis, nicht vom VRR. Die Vorab-Suche beim Wählen eines Ziels gilt nur für genau diese Anfrage und ist auf acht Abrufe begrenzt. Ebenso die Streckenvorschau des Planermodus: eine Abfrage der nächsten Verbindung, erst wenn Start, Zwischenstopps und Ziel vollständig sind und 1,5 s unverändert bleiben, höchstens acht Abrufe, dieselbe Route nicht erneut innerhalb von fünf Minuten, nicht im Stromsparmodus. Der gemerkte Fahrplan entsteht nur aus Antworten, die ohnehin für eine Ansicht geladen wurden, und stellt nie eine eigene Anfrage. Ebenso der Übersichtsspeicher (ab 1.2.3.6): Die Übersicht zeigt beim Öffnen sofort die zuletzt geladenen Verbindungen (ab 1.2.4.2 aus einem Stand von höchstens drei Stunden, nur noch bevorstehende Verbindungen) und fragt wie bisher neu an; gespeicherte Antworten ersetzen nie eine Anfrage und lösen keine aus. Ab 1.2.4.1 dienen die kommenden Verbindungen einer geladenen Antwort bis zu drei Stunden als Ersatz, wenn die gezeigte abgefahren ist. Enthält eine Antwort, die die sichtbare Übersicht ohnehin anfragt, weniger als drei kommende Verbindungen, wird einmal ihre nächste Seite gelesen. Bei geschlossener App wird nichts geladen. Ebenso der Abfahrtsspeicher (ab 1.2.3.7): Bereits geladene Abfahrten einer Haltestelle (bis 16 Haltestellen, höchstens 24 Stunden) erscheinen beim Wechsel sofort; die sichtbare Tafel fragt wie bisher neu an, eine Antwort jünger als eine Minute wird nicht wiederholt. Der Speicher fragt nie selbst an. |
| Automatische Aktualisierungen bedarfsgerecht | In der App nur, solange die Ansicht sichtbar ist: Übersicht alle 60 s und Abfahrten alle 30 s (auch „In der Nähe“: höchstens fünf Minuten nach dem Tippen, danach zurück zur Haltestellen-Liste). Ergebnisse fragen bei anstehenden Fahrten bis zu zwei Haltestellentafeln alle drei Minuten ab (fünf im Stromsparmodus). Eine vollständige Verbindungssuche folgt bei Bedarf nach 15 Minuten oder per manuellem Aktualisieren. Eine angeheftete Reise etwa einmal pro Minute, nur mit sichtbarer Benachrichtigung. Widgets alle 15 Minuten, aber nur bei eingeschaltetem Bildschirm; beim Entsperren wird ein Stand nachgeladen, der älter als 15 Minuten ist (`WidgetRefreshScheduler`). |
| Keine Weitergabe der Daten als Bild oder Text ohne Abstimmung | Kein Teilen und kein Bildexport von Fahrplandaten; das lange Drücken im Diagramm öffnet eine Kompaktansicht. Persönliche Sicherungen enthalten nur die eigenen Suchangaben, keine Fahrtantworten. |
| Abrufe können technisch begrenzt werden | Höchstens drei gleichzeitige Anfragen, identische laufende Anfragen werden gebündelt. Eine Anfrage, deren Ansicht gerade neu lädt, läuft 1,5 s weiter, damit die gleiche Anfrage sie übernimmt statt neu zu senden. Kurze Caches. HTTP 429 und 503 mit `Retry-After` lösen eine Pause für den Host aus; Sekundenwerte und HTTP-Daten werden beachtet, lange Pausen nicht verkürzt. |
| Quellcode-Lizenz getrennt von der Schnittstellennutzung | Der Code steht unter GPL-3.0-or-later. Die Nutzung der Schnittstelle richtet sich allein nach den Bedingungen des Anbieters; README und Lizenzhinweise sagen das ausdrücklich. |

Sichtbare Quellenangabe: „Fahrplandaten: VRR“ in Benachrichtigungen und Widgets sowie ein Link zu den Nutzungsbedingungen in der App.

Die lokalen Grenzen sind keine vom VRR zugesagte Quote und keine Verfügbarkeitsgarantie. Bei deutlich wachsendem Anfragevolumen oder erweitertem Datenexport wird die Nutzung erneut mit dem VRR abgestimmt.

## VRR-Sollfahrplan aktualisieren

`python3 tools/build_regional_timetable.py google_transit.zip app/src/main/assets/timetable` erstellt den regionalen Index aus dem veröffentlichten GTFS-ZIP der Verkehrsverbund Rhein-Ruhr AöR. `schedule.json` enthält Ausgabeversion, Gültigkeit und Prüfsummen. Die aktuelle Ausgabe trägt die Feedversion 20261013 und endet am 28. Februar 2027. Das Datumsfenster und die Verkehrstage begrenzen die lokale Ausgabe. Abweichende Fahrten, Adressen, Umstiege und Randfälle deckt die Onlinesuche ab. Ohne Live-Antwort zeigt die Abfahrtstafel die letzten Live-Zeilen, die noch bevorstehen, und danach den Sollfahrplan (`mergeScheduledDepartures`); jede Zeile ohne Echtzeit trägt „Nur Fahrplan“, eine Live-Antwort ersetzt sie wieder.

## Gemerkter Fahrplan

Öpen-V baut auf dem Gerät nach und nach einen eigenen Sollfahrplan aus dem, was der Nutzer ohnehin lädt (`LearnedTimetable`). Er ist vom Fahrplandienst unabhängig und soll langfristig den fest mitgelieferten VRR-Auszug ablösen.

- **Herkunft:** nur Abfahrtstafeln und Verbindungen, die eine Ansicht gerade geladen hat. Es gibt keinen Vorabruf, kein Nachladen für den Speicher und keinen Abruf im Hintergrund; Ausschalten ändert die Zahl der Anfragen nicht (Test `Build131LearnedFlowTest`).
- **Inhalt:** nur geplante Zeiten (Linie, Richtung, Gleis, Uhrzeit, Verkehrstagsart Werktag/Samstag/Sonn- und Feiertag) je Haltestelle mit bundesweiter DHID, dazu bis 400 gezeigte Verbindungen. Echtzeit und Meldungen werden nicht gespeichert; ein GPS- oder Kartenpunkt als Start oder Ziel nur als Haltestelle und Fußweglänge (`withoutPositions`), eine neue Suche von einem Punkt in deren Reichweite setzt ihren eigenen Ort ein.
- **Bestätigung:** Eine Abfahrt zählt erst, wenn sie an zwei verschiedenen Tagen geladen wurde. Fehlt sie zweimal in einer Tafel, die ihren Zeitraum abdeckt, fällt sie heraus. Nach sechs Wochen ohne Bestätigung tritt sie zurück, nach vier Monaten wird sie gelöscht; ein Fahrplanwechsel (zweiter Sonntag im Dezember) beginnt neu.
- **Anzeige:** nur ohne Live-Antwort und immer als „Gemerkt … · ohne Echtzeit“ gekennzeichnet; Gleise nur, wenn sie übereinstimmend beobachtet wurden. Eine Live-Antwort ersetzt sie sofort.
- **Grenzen:** höchstens 20.000 Abfahrten und 400 Verbindungen, privater Speicher ohne Android-Sicherung, kein Export, kein Teilen. Einstellungen → Daten & Sicherung → „Fahrpläne merken“ schaltet ab und löscht.

Die VRR-Bedingungen erlauben Daten aus einzelnen, nutzerbezogenen Abfragen. Das Merken wiederholt nur, was der Nutzer bereits gesehen hat; eine ausdrückliche Bestätigung des VRR für diese lokale Speicherung steht noch aus und wird vor einer Ausweitung eingeholt.

## Quellen

- VRR OpenService und Dokumentation: <https://www.opendata-oepnv.de/ht/de/api>
- Nutzungsvereinbarung API: <https://www.opendata-oepnv.de/ht/de/standards/nutzungsvereinbarung-api>
- Photon: <https://photon.komoot.io/>
- OpenStreetMap Tile Usage Policy: <https://operations.osmfoundation.org/policies/tiles/>
- FOSSGIS-Routing: <https://routing.openstreetmap.de/about.html>
- Open-Meteo Terms: <https://open-meteo.com/en/terms>

---

### English summary

Öpen-V uses VRR OpenService (Rhine-Ruhr focus) for journeys, departures and real time; the bundled DELFI stop directory works offline. The app remembers the planned times of boards and connections the user loaded anyway (no extra requests, confirmed on two days, deleted after four months, on the device only). The overview shows its last connections (at most 30 minutes old) at once and asks again as before; saved answers never replace or cause a request, and nothing is loaded while the app is closed. Weather forecasts stay on the device for up to three hours and are renewed in the background only when needed after 30 minutes. Requests are user-initiated or tied to a visible screen; widgets refresh every 15 minutes only while the screen is on. No timetable data are exported as images or text, backups contain only the user's own queries, at most three requests run in parallel, identical requests are shared (an abandoned one lingers 1.5 s for the same request) and `Retry-After` is honoured. The software licence (GPL-3.0-or-later) is separate from the provider's terms of use.
