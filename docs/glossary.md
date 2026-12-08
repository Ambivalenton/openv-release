# Verbindliche Begriffe · Öpen-V

Quelle: `localization/glossary.json`, erzeugt mit `tools/generate_glossary.py`. Neue Oberfläche und Hilfetexte verwenden diese Begriffe in beiden Sprachen. Persistierte Schlüssel und Inhalts-IDs werden dafür nicht umbenannt. Zwischenhalt (Fahrzeug) und Zwischenstopp (selbst gewähltes Ziel) bleiben verschieden.

| Deutsch | English | Bedeutung |
| --- | --- | --- |
| Übersicht | Overview | Dein nächster Weg, als lesbarer Satz oder kompakte Infokarte. Die Übersicht zeigt Verbindungen zu sichtbaren Favoriten und berücksichtigt ihre Linien und Zeitregeln. |
| Suchen | Search | Hier planst du einen Weg mit Start, Ziel, Zeit und Verkehrsmitteln. Auch dein Favoriten-Netzplan, Vormerkungen und frühere Suchen sind hier zu Hause. |
| Startpunkt | Starting point | Der Ort, an dem die Suche beginnt. Das kann deine Geräteposition, ein manuell gewählter Ort oder ein bewusst als Start gesetzter Favorit sein. |
| Ziel | Destination | Dorthin möchtest du. Ein Ziel kann eine Haltestelle, eine Adresse oder ein gespeicherter Favorit sein. Ein gefundener Ort garantiert noch keine Verbindung. |
| Haltestelle | Stop | Ein Ort zum Ein-, Aus- oder Umsteigen. Dazu zählen auch Bahnhöfe. Ein Eintrag im lokalen Verzeichnis enthält keinen aktuellen Fahrplan. |
| Verbindung | Connection | Der gesamte vorgeschlagene Weg zum Ziel. Er kann mehrere Fahrten, Fußwege und Umstiege enthalten. Eine Fahrt ist dagegen ein einzelner Fahrzeugabschnitt. |
| Favorit | Favourite | Ein Ort mit deinem Namen, Symbol und deiner Farbe. Du kannst ihn in den Netzplan setzen und mit Zeitregeln und Verkehrsfiltern versehen. |
| Netzplan | Network plan | Deine Favoriten werden zu Stationen, deine Verknüpfungen zu Linien. Das ist dein persönliches Wegenetz, kein offizieller Linienplan. Bei einer passenden angepinnten Verbindung zeigt ein Verkehrsmittel den Fortschritt des Assistenten. Sonst sind die kleinen Fahrzeuge dekorativ. |
| Linie im Netzplan | Network line | Verbindet zwei Favoriten. Beim Antippen wird zwischen ihnen gesucht. Im Bearbeiten-Modus legst du eine oder beide Suchrichtungen fest. Gemeint ist keine tatsächliche Bus- oder Bahnlinie. |
| Umstiegspunkt | Transfer point | Ein Favorit, der im Netzplan auf dem Weg zu einem anderen Ziel liegt, etwa dein Bahnhof. Die Übersicht kann über ihn weiterplanen, statt ihn als Endziel zu behandeln. |
| Ablage | Tray | Hier warten Favoriten, die noch keinen Platz im Raster haben. Unter Bearbeiten wählst du einen aus und tippst auf ein freies Rasterfeld. |
| Favorit als Start | Favourite as start | Wähle unter Favoriten-Einstellungen → Raster des Netzplans die Halte-Aktion Als aktuellen Standort festlegen. Halte danach einen Favoriten, um ab dort zu planen; erneutes Halten hebt die Auswahl auf. Dein tatsächlicher Gerätestandort wird dadurch nicht verändert. Im Planermodus ist „Als Startpunkt setzen“ voreingestellt: Der gehaltene Favorit steht dann oben als Start. |
| Favoriten-Umkreis | Favourite radius | Legt fest, wie nah du einem Favoriten sein musst, damit die App ab dort plant. Möglich sind auch Aus oder immer der nächstgelegene Favorit. Entfernung allein bestätigt keinen Bahnsteig. |
| Zeitregel | Time rule | Hebt Favoriten oder Linien zu passenden Zeiten hervor; Linien lassen sich zeitweise ausblenden. Ein zeitabhängiger Standort hilft ohne GPS und ohne manuellen Start. Hervorgehobene Wege haben in der Übersicht Vorrang. |
| Balkendiagramm | Bar chart | Verbindungen nebeneinander vergleichen, ohne Zeiten zusammenzurechnen: Jede Zeile ist ein Weg, die Abschnitte stehen für Verkehrsmittel und Gehwege. Antippen öffnet die Details. |
| Zeitstrahl | Timeline | Die Reihenfolge einer einzelnen Verbindung: losgehen, einsteigen, umsteigen, ankommen. Hier findest du verfügbare Halte, Zeiten, Gleise und Gehhinweise. |
| Zwischenhalt | Intermediate stop | Ein Halt, den dein Fahrzeug auf seiner Fahrt anfährt. Du bleibst dabei normalerweise sitzen. Nicht zu verwechseln mit einem selbst gewählten Zwischenstopp. |
| Zwischenstopp | Waypoint | Ein zusätzlicher Ort, den du selbst in deine Reise aufnimmst, etwa die Bäckerei vor der Arbeit. Eine Aufenthaltsdauer lässt sich mitplanen. |
| Umstieg | Transfer | Du wechselst das Fahrzeug. Dafür können Wartezeit, ein Fußweg und ein anderer Bahnsteig nötig sein. Prognosen und dein Gehtempo beeinflussen, ob der Anschluss erreichbar erscheint. |
| Reisebegleiter | Journey companion | Begleitet deine angepinnte Verbindung mit nächstem Halt, Umstieg, Ankunft und Alternativen. Er startet durch Anpinnen und bleibt bei minimierter Ansicht aktiv, soweit Android es zulässt. |
| Anpinnen | Pin | Startet die aktive Begleitung einer Verbindung. Es ist mehr als eine Vormerkung und legt keinen Favoriten an. Bestätigtes Entfernen auf der Reisekarte beendet die Begleitung. |
| Vormerkung | Saved connection | Ein Weg auf deiner Merkliste unter Suchen, ohne laufende Begleitung. Halte den Pin gedrückt, um ihn zu speichern. Die Vormerkung endet mit der bekannten Abfahrt oder deiner Löschung. |
| Schwebende Reisekarte | Floating journey card | Zeigt deine nächste Abfahrt, auch wenn du eine andere App geöffnet hast. Sie zeigt die bereits angepinnte Reise und braucht Androids Erlaubnis zum Einblenden. Schließen blendet nur die Karte aus; die Reise bleibt angepinnt. |
| Alternative Fahrten vorschlagen | Suggest alternative journeys | Zeigt bessere erreichbare Verbindungen kurz vor dem Start und unterwegs als Vergleich. Der Schalter steuert automatische Pop-ups; die Alternativen im angepinnten Zeitstrahl bleiben erreichbar. |
| Dein Gehtempo | Your walking pace | Damit passt Öpen-V die Gehzeitprüfung bei Suche und Umstiegen an dich an. Optional schlägt lokales Lernen ein Tempo vor. Erst dein Antippen übernimmt den Vorschlag. |
| Gehzeiten ignorieren | Ignore walking times | Blendet Fußwege aus Balken und Zeitstrahlen aus und lockert die Gehzeitprüfung. Dadurch können praktisch nicht erreichbare Umstiege erscheinen. Der tatsächliche Weg bleibt bestehen. |
| Abfahrten | Departures | Die nächsten Fahrten ab einer Haltestelle, mit Linie, Richtung und Zeit. Abfahrten sind keine vollständige Verbindung bis zu einem Ziel. |
| Anzeigetafel | Departure board | Deine Abfahrtsanzeige im gewählten Design. Die Haltestellen-Liste enthält Favoritenorte und eigene Einträge. Entfernen aus der Tafel löscht keinen Favoriten. Nächstgelegene nutzt den verfügbaren Standort. „In der Nähe“ zeigt die nächstgelegene Haltestelle, unabhängig von der Liste, bis du zur Liste zurückwechselst. |
| Fahrplanprognose | Timetable forecast | Eine Einschätzung anhand der Zeiten des Fahrplandienstes. Sie ist kein gemessener Standort und bestätigt weder Einstieg noch Ausstieg. |
| Echtzeit | Real time | Aktualisierte Angaben eines Anbieters, etwa eine erwartete Abfahrt oder ein Ausfall. Auch Echtzeit kann fehlen oder veraltet sein. Keine Meldung bedeutet nicht automatisch pünktlich. |
| Sollzeit | Scheduled time | Die im Fahrplan vorgesehene Zeit. Sie bleibt von einer aktuellen Prognose oder einer lokalen Schätzung zu unterscheiden. |
| GPS-Standort | GPS location | Eine vom Gerät gemessene Position. Sie kann ungenau sein oder ausbleiben. Der Reisebegleiter nutzt brauchbare Messungen für den Fortschritt, aber nicht als Beweis für den richtigen Bahnsteig. |
| Lokales Haltestellenverzeichnis | Local stop directory | Mitgelieferte öffentliche Haltestellendaten für schnelle Vorschläge, auch offline. Das Verzeichnis enthält keinen vollständigen Fahrplan und öffnet keinen DELFI-Navi-Zugang. |
| Fahrplandienst | Transit provider | Der Server, der Verbindungen und Abfahrten liefert. Öpen-V verwendet VRR OpenService mit Schwerpunkt Rhein-Ruhr. Abdeckung und Echtzeit hängen vom Datenbestand ab. |
| Suchverlauf | Search history | Frühere Suchwege und die bereits gesuchten Orte auf deinem Gerät. Unter Einstellungen → Daten & Sicherung löschst du den Verlauf und die zwischengespeicherten Fahrten getrennt; vorher steht jeweils da, was erhalten bleibt. |
| Export / Import | Export / Import | Sichert deinen gespeicherten Bestand als lesbare JSON-Datei oder stellt ihn wieder her. Die Datei ist unverschlüsselt und kann persönliche Orte enthalten. Import ersetzt nach Bestätigung die bisherigen Daten. |
| Open Source | Open source | Der App-Code steht unter GPL-3.0-or-later: ansehen, verändern und unter den Lizenzbedingungen weitergeben. Fremde Daten, Schriften und Server haben eigene Lizenzen oder Nutzungsbedingungen. |
| App-Design | App design | Bestimmt Farben, Flächen, Formen und Motive. Anzeigetafel, Balkendiagramm und Netzplan haben eigene Optionen. App-Theme lässt unterstützte Bereiche dem aktuellen App-Design folgen. |
| Persönliches Theme | Personal theme | Dein gespeichertes Gesamtbild mit Designeinstellungen und App-Logo. Mit der Diskette speichern, später aus der eigenen Liste anwenden oder löschen. |
| Schriftart | Font | Die Schrift für die App und ihre Übersicht. Die mitgelieferten Schriften funktionieren ohne Download. Größe und Lesbarkeit passt du separat an. |
| Kartenansicht | Card view | Zeigt dieselben gewählten Angaben der Übersicht als Infokarten. Hier sind Karten mit Text gemeint, keine Straßenkarte. |
| Infotext-Design | Info text design | Rahmen und Hintergrund für Sprüche und Fakten. Ein anderer Rahmen ändert die Gestaltung, während Textwechsel und Chronik erhalten bleiben. |
| Balkendiagramm-Design | Bar chart design | Gestaltet Balken, Linien, Beschriftungen und Fußweg-Rahmen. App-Theme folgt deinem App-Design; eigenständige Designs behalten ihre eigene Gestaltung. |
| Fußabdrücke | Footprints | Optionale Abdrücke für Fußwege im Zeitstrahl, einzuschalten unter Fußwege & Navigation. Stil, Tempo und Größe lassen sich einstellen; ausgeschaltet zeigt der Zeitstrahl eine Punktlinie. Im Balkendiagramm erscheinen Fußwege als flüssige Uhrzeit-Rahmen. |
| Textchronik | Text history | Dein Lesetagebuch mit bereits gezeigten Fakten, Gedanken, Haikus, Satiren und Bedienungstipps. Halte den Infotext gedrückt, um es zu öffnen. Alles bleibt auf dem Gerät. |
| Widget | Widget | Ein kleines Stück Öpen-V auf deinem Android-Startbildschirm: Favoriten oder Abfahrten. Der Launcher bestimmt mögliche Größen; Android kann Aktualisierungen verzögern. |
| Bedienung & Modi | Controls & modes | Planermodus, Minimalismus, Strom- und Ruhemodus und Schwarz/Weiß, dazu der App-Baukasten und Gesten & Schnellaktion mit der Langdruck-Aktion im Balkendiagramm – jede Einstellung in einem eigenen Rahmen. Die schwebende Reisekarte steht unter Unterwegs, Sichern & Übertragen unter Daten & Sicherung. |
| Ruhemodus | Quiet mode | Weniger Bewegung, ein eigenes gespeichertes Design. Ideal, wenn du die App ruhiger lesen möchtest. |
| Schwarz/Weiß | Monochrome | Zeigt App-Farben in Graustufen. Deine gespeicherten Farben und Themes bleiben erhalten. |
| Stromsparmodus | Power-saving mode | Reduziert Effekte und Abfragen. Der Reisebegleiter folgt Anbieterzeiten; gelegentliche Standortprüfungen suchen nur nach Abweichungen. GPS-bestätigte Ein- und Ausstiegsaussagen sind dabei ausgesetzt. |
| Minimalismus-Modus | Minimalism mode | Blendet Infotext und zusätzliche Suchbereiche aus und gibt der Anzeigetafel den verfügbaren Platz. Die gespeicherten Inhalte bleiben erhalten. |
| Balken gedrückt halten | Hold a bar | Du wählst die Aktion selbst: nichts tun, Kompaktansicht öffnen, vormerken, anpinnen oder Zwischenstopp hinzufügen. Ein kurzer Tipp öffnet weiterhin den Zeitstrahl. |
| Kompaktansicht | Compact view | Zeigt eine Verbindung oder die Live-Verbindung als kompakte Karte im Vollbild, mit Datenquelle und Stand. Öpen-V erstellt dabei kein Bild und teilt nichts; ein Bildschirmfoto machst nur du, wenn du möchtest. |
