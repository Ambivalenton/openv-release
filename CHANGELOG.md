# Änderungen

Alle nennenswerten Änderungen an Öpen-V. Versionen folgen [Semantic Versioning](https://semver.org/lang/de/); kleine Folgeversionen zählen seit 1.2.0.1 in einer vierten Stelle von 0 bis 9, danach rückt die dritte weiter (nach 1.2.0.11 folgt 1.2.1.0, dann 1.2.1.1 …). In Klammern steht der Android-`versionCode`.

## [Unveröffentlicht]

## [1.2.5.6] (178) · 2026-12-09

- Die Wetteranzeige in der Übersicht bleibt beim Wechseln des Tabs und beim Zurückkehren in die App sichtbar, solange die Prognose zur Verbindung passt.
- Während der Fahrt prüft der Reisebegleiter weiter auf Änderungen. Er bietet einen freiwilligen Wechsel erst an, wenn du aus dem Fahrzeug bist und die Alternative einen Vorteil bringt.
- Die laufende Reise übernimmt die Übersicht vollständig. Deren Aktualisierung pausiert, bis die Übersicht wieder gebraucht wird.
- Kurze Wörter passen ihre Schriftgröße an schmale Felder an. Die Logo-Auswahl hält Namen und „Ausgewählt“ zusammen.
- Beim Öffnen des Netzplan-Editors gleiten „Favoriten“ und die Welle gemeinsam nach links. Tauschen, Bearbeiten und Löschen verwenden die Akzentfarbe, abgestufte Tiefe und dezentes Druckfeedback.
- Im Minimalmodus setzt sich der Header in der gewellten Ladekante fort. Lichtkante und Schatten folgen der Welle.

## [1.2.5.5] (177) · 2026-12-08

- Der Reisebegleiter prüft anstehende Umstiege mit der Haltestellentafel. Verspätete frühere Fahrten können dadurch als erreichbare Alternativen erscheinen.
- Bei einer früheren erreichbaren Verbindung nennt die Reisebenachrichtigung Abfahrtszeit, Einstiegshaltestelle und das bekannte Gleis.

## [1.2.5.4] (176) · 2026-12-08

- Die Wellen neben Überschriften wie „Favoriten“ und „Deine Wege“ erreichen ein Viertel ihrer bisherigen Höhe. Im Ruhemodus stehen dort gerade Linien.
- Der Zeitstrahl zeigt die Fußweg-Welle aus Build 174, wenn die optionalen Fußabdrücke aus sind.
- Beim Wischen bleiben Uhrzeit-Rahmen und Balken bündig. Fußweg-Rahmen und Uhrzeit-Chips sind 25 % schmaler und die Uhrzeiten passen sich dem Platz an.

## [1.2.5.3] (175) · 2026-12-08

- Balkendiagramm:
  - Fußwege zeigen sich jetzt als „flüssige“ Uhrzeit-Rahmen statt als Wellenlinie oder Fußabdrücke. Der Rahmen sieht aus wie die bisherigen Uhrzeit-Rahmen, sein Rand bewegt sich aber als ruhige, sichtbare Welle. Mit „Bewegung reduzieren“ steht er still.
  - Der Rahmen ist so lang wie der Fußweg auf der Zeitachse, mindestens aber so hoch wie bisher. Liegt ein Balken direkt daneben, schließt er an ihn an.
  - Lange Fußwege zeigen zwei Uhrzeiten: oben den Beginn des Gehens, unten die Abfahrt der Verbindung. Ist deren Balken lang genug, steht die Abfahrt wie bisher im Balken.
  - Fußabdrücke und ihre Einstellungen sind aus dem Balkendiagramm entfernt.
- Fußabdrücke gibt es weiterhin im Zeitstrahl. Ihre Einstellungen stehen jetzt unter „Fußwege & Navigation“; ausgeschaltet zeigt der Zeitstrahl eine Punktlinie.
- Überschriften wie „Favoriten“:
  - Die Welle ist ein ruhiges Schmuckelement und bewegt sich nur sehr langsam. An den Bildschirmrändern ist sie flach und wird zur Mitte hin höher, bis sie am Wort so hoch ist wie der Text.
  - Das Wort und ein Knopf am Zeilenende schneiden sie aus; jedes Stück endet abgerundet. Die Welle ist zur Bildschirmmitte symmetrisch.
  - Die Überschrift steht in der Mitte des Bildschirms, auch wenn rechts ein Knopf sitzt.
  - In 1.2.5.2 war die Welle auf Geräten durch einen Rechenfehler nicht zu sehen; das ist behoben.
- Ladewelle:
  - Sie ist flacher und braucht weniger Platz.
  - Auf der Seite „Verbindungen“ wird der Kopfbereich (Kopfleiste und Suchangaben) zu einer leicht getönten Fläche, die die Welle eindrückt. Ihr Rand folgt der Welle an Bergen und Tälern im gleichen Abstand und fließt daneben zurück. Das funktioniert jetzt in allen Designs.

## [1.2.5.2] (174) · 2026-12-08

- Eine Welle für die ganze App: Ladewelle, Überschriften und Fußwege zeichnen dieselbe Linie mit abgerundeten Enden und weichem Schlagschatten.
- Ladewelle:
  - Sie fließt gemächlicher, mit längeren Wellen, und erscheint sanfter.
  - Die verschobenen Inhalte federn nach dem Verschwinden etwas langsamer und mit mehr Schwung zurück.
  - Bei Problemen wird sie rötlich, dicker und langwelliger. Konnten frühere oder spätere Verbindungen nicht geladen werden, bleibt diese rötliche Welle ruhig stehen; ein Tippen auf sie versucht es erneut. Die Reihe kleiner roter Kreuze entfällt.
  - Auf der Seite „Verbindungen“ nimmt die Kopfleiste den Abdruck der Welle auf: Ihr unterer Rand folgt der Welle mit gleichbleibendem Abstand, wie eine Flüssigkeit, die von den Wellenbergen eingedrückt wird.
- Überschriften wie „Favoriten“, „Vorgemerkt“ und die Gruppen der Einstellungen stehen zentriert. Links und rechts läuft eine Welle in der Textfarbe von Rand zu Rand, die zur Mitte hin höher wird. Das Wort schneidet sie mit einem freien Rand um jeden Buchstaben aus. Blüte und auslaufende Linie entfallen.
- Fußwege im Balkendiagramm und im Zeitstrahl erscheinen als Welle. Im Balkendiagramm reicht sie bis in die Balken hinein und läuft über die Uhrzeiten dazwischen. Die Fußabdrücke bleiben wählbar: Ein Schalter oben rechts im Rahmen „Fußabdrücke“ schaltet sie ein; ausgeschaltet ist der Rahmen ausgegraut. Standard ist aus.
- Anzeigetafel:
  - Abfahrten werden jetzt ab einer Minute vor der aktuellen Uhrzeit abgefragt. So fehlt keine Abfahrt der laufenden Minute mehr, nur weil die Anfrage den Fahrplandienst ein paar Sekunden später erreicht hat.
  - Neu unter „Abfahrten & Tafel“: „Nur erreichbare Abfahrten“ (standardmäßig aus). Eingeschaltet blendet die Tafel Abfahrten aus, die du zu Fuß von deinem aktuellen Standort nicht mehr rechtzeitig erreichst, und nennt in der Fußzeile, ab wann sie zeigt. Ohne aktuellen Standort und im Umkreis von 200 m zeigt sie alle Abfahrten.
- „Reihenfolge der Suchtreffer“ öffnet eine eigene Unterseite statt eines Ausklappmenüs.

## [1.2.5.1] (173) · 2026-12-08

- Neue Ladewelle im Stil von Material 3 Expressive. Sie ist eine kräftige Welle in der Akzentfarbe, federt aus der Mitte auf und fließt wie eine Flüssigkeit. Solange sie zu sehen ist, schiebt sie die Inhalte darunter in einer weichen Bewegung etwas nach unten, etwa die Minuten und Balken im Balkendiagramm oder die Verbindungen der Übersicht.
  - Bei einem Ladefehler bekommt die Akzentfarbe einen Rotstich, die Wellen rücken enger zusammen und die Linie wird dicker.
  - Klappt alles, schimmert sie kurz grün, streckt sich zu einer geraden Linie und wird dünner, bis sie verschwindet.
  - Erst danach federn die Inhalte mit etwas Schwung zurück an ihren Platz. Mit „Bewegung reduzieren“ steht die Welle still und schiebt nichts.
- Überschriften wie „Favoriten“ oder die Gruppen der Einstellungen stehen jetzt ohne Kontur frei auf dem Hintergrund. Vor dem Titel sitzt eine kleine Blüte in der Designfarbe, die sich beim Erscheinen federnd entfaltet. Hinter dem Titel läuft eine feine Linie aus, die nach rechts verblasst. Ein weicher Schein in der Gegenfarbe hält die Schrift auch auf Bildern lesbar.
- Übersicht-Design:
  - Fünf neue Kartenlayouts: Countdown (große Minutenzahl bis zum Losgehen), Fahrkarte (mit Abriss und Perforation), Stationen (Umstiege als Linie mit Halten), Plakat (großer Titel mit Symbol als Wasserzeichen) und Linienschilder (die Linien der Fahrt als Schilderkette).
  - Die Sprechblase „Vorschau“ zeigt kein Rechteck mehr in sich.
  - Die Miniatur stellt Kartenhintergründe ohne harte Kante und dunklen Rand dar.
  - Ein Tippen auf die vergrößerte Vorschau oder daneben verkleinert sie sofort.
- Design & Darstellung: Ein Tippen auf die Vorschau der Übersicht öffnet „Übersicht-Design“.
- Hintergrund-Generator: Es gibt sechs neue Strukturen, nämlich Netzplan (Linien im 45°-Raster mit Haltestellen in den Farben des Felds), Terrazzo, Karopapier, Schuppen, Bögen und Retro-Bänder.

## [1.2.5.0] (172) · 2026-12-07

- Die Ladewelle ist jetzt eine gleichmäßig dünne, wirklich wellenförmige Linie. Vorher schwoll sie in der Mitte an und wirkte wie ein Wurm. Leichte Unregelmäßigkeiten bleiben: Die Wellenkämme rücken etwas auseinander und zusammen und sind unterschiedlich hoch. An den Enden läuft sie ruhig aus. Sie zeichnet sich in einer eigenen Ebene neu, sodass Diagramm und Listen um sie herum dabei nicht mitgezeichnet werden.
- Hintergrund: Die vier Reiter Design, Generator, Motiv und Foto haben eigene Symbole über dem Namen. Alle Namen stehen in derselben Größe vollständig da, auch bei großer Systemschrift. Die Auswahl gleitet weiterhin per Tippen oder Ziehen hin und her, das gewählte Symbol wächst dabei leicht.
- Einstellungen: Die untere Gruppe heißt „Deine Daten & Hilfe“.
- Durchschnittsfarbe eines Fotos für die Überschriften: Ein Foto, das sich nicht auslesen lässt, wird nun abgefangen. Die Überschriften richten sich dann nach der Hintergrundfarbe des Designs.

## [1.2.4.9] (171) · 2026-12-07

- Einstellungen in drei Gruppen: Oben „Deine App“ mit Bedienung & Modi und Design & Darstellung, in der Mitte „Deine Wege“, unten „Daten & Hilfe“ mit Daten & Sicherung sowie Info & Hilfe.
- Überschriften auf dem Hintergrund („Favoriten“, „Häufig gesucht“ …) stehen ohne Platte frei da. Eine feine Kontur hält sie lesbar. Ihre Farbe kommt aus den Farben des Designs und richtet sich nach dem durchschnittlichen Hintergrund, bei Bildern nach deren Mittelwert, bis der Kontrast mindestens 4,5 : 1 beträgt.
- Suche: Wird das Startfeld per Herunterziehen geöffnet und ohne Eingabe wieder geschlossen, kehrt „Mein Standort“ nur zurück, wenn vorher der Standort eingetragen war.
- Die Welle der angepinnten Reisekarte beginnt abgerundet und läuft organisch als Band mit wechselnder Stärke. Die Ladeanzeige ist jetzt ebenfalls eine geschlossene, abgerundete Welle statt Punkten. Bei Fehlern wird sie breiter und die Wellen werden kürzer. Mit „Bewegung reduzieren“ steht sie still.
- Anzeigetafel: Der Haltestellenwechsel läuft auch mit „In der Nähe“ durch die Liste. Die Abfahrten der nächsten zwei Haltestellen werden vorher im Hintergrund geladen, gewechselt wird erst, wenn sie da sind. Die Zeilen wechseln immer mit Übergang, ohne leere Zwischentafel. Das Tafel-Design zeigt den Rahmen „Verkehrsmittel“ nicht mehr; er steht in „Abfahrten & Tafel“.
- Hintergrund-Generator: Der Reiter heißt „Generator“. Die ersten Farben kommen aus dem aktuellen Design, mit ähnlichen und gegensätzlichen Tönen. Es gibt zwölf neue Strukturen: Wellenringe, Dünen, Leinen, Mosaik, Waben, Druckraster, Gebürstet, Craquelé, Wasserlicht, Nadelstreifen, Schillern und Büttenpapier. Neue Regler sind „Strukturstärke“, „Helligkeit“ und „Vignette“. „Hintergrund gestalten“ ist ein mittiger Knopf, „Übernehmen“ ein Text-FAB. Der Knopf für die freie Farbwahl trägt die gewählte Farbe als kräftige Kontur. Bestehende Farbfelder sehen unverändert aus.

## [1.2.4.8] (170) · 2026-12-07

- Einstellungen neu geordnet: Die Startseite zeigt acht Bereiche in zwei Gruppen. „Deine Wege“ umfasst Favoriten & Netzplan, Suche & Fußwege, Unterwegs sowie Abfahrten & Tafel, „Deine App“ umfasst Design & Darstellung, Bedienung & Modi, Daten & Sicherung sowie Info & Hilfe. Jede Einstellung hat genau einen Ort.
  - „Unterwegs“ bündelt, was vorher auf drei Seiten verteilt war: Alternativen, schwebende Reisekarte und Fahrplanhinweise.
  - „Abfahrten & Tafel“ enthält Umkreis, Quelle der Tafel, Verkehrsmittel und Haltestellenwechsel. Das Tafel-Design verweist dorthin und zeigt nur noch Aussehen und Farben.
  - „Bedienung & Modi“ führt Modi, App-Baukasten und „Gesten & Schnellaktion“ (vorher „Weitere Einstellungen“) zusammen.
  - „Daten & Sicherung“ steht wieder auf der Startseite: Sichern & Übertragen, lokale Daten sowie Fahrplandaten & Reichweite.
- Treffer der Einstellungssuche öffnen die Seite, rollen zum passenden Rahmen und heben ihn kurz hervor. Das gilt auch für „Größe der Favoriten-Symbole“.
- Löschen genau abgegrenzt: „Zwischengespeicherte Fahrten löschen“ entfernt nur Fahrten. Die Wettervorhersage und der gemerkte Fahrplan bleiben, der gemerkte Fahrplan hat weiter einen eigenen Knopf.
- Suchen bleibt immer erreichbar. Im App-Baukasten lassen sich die Seite „Suchen“ und das Feld „Start & Ziel“ nicht mehr ausblenden, ältere Einstellungen werden entsprechend ergänzt.
- Benachrichtigung und schwebende Reisekarte zeigen eine nur übertragene Zeit mit „ca.“. Ist die letzte Echtzeitantwort älter als zehn Minuten, nennt die Benachrichtigung ihren Stand („Live-Stand 11:30“). Karte, Zeitstrahl, Benachrichtigung und Bubble nutzen dieselbe Zeitberechnung.
- Sicherung, Format 2: Die Datei nennt die App-Version, die sie erstellt hat, und die Vorschau beim Einlesen zeigt sie an. Eine Kopie des App-Speichers wird abgelehnt, bevor etwas überschrieben wird. Favoritenpaare aus sehr alten Sicherungen werden nicht mehr übernommen, die Favoriten selbst schon. Sicherungen aus 1.2.4.6 lesen sich vollständig (Testdatei im Repository).
- „In der Nähe“ auf der Anzeigetafel bleibt, bis man „Zur Liste“ tippt, auch nach einem Neustart. Die Tafel schließt sich nicht mehr nach fünf Minuten. Nach fünf Minuten sucht sie beim nächsten Aktualisieren nur die nächstgelegene Haltestelle neu.
- Hilfe gekürzt: keine Werbezeilen, ein Eintrag für den Datenschutz. „Wo funktioniert Öpen-V?“ trennt die deutschlandweite Haltestellensuche vom Fahrplan, der aus dem VRR kommt.
- Aufgeräumt: vier nicht mehr verwendete Bausteine der Oberfläche.

## [1.2.4.7] (169) · 2026-12-07

- Altlasten bereinigt. „Fahrplandienst wählen“ unter Dienste & Daten bot nur einen einzigen Dienst an. Die Schaltfläche ist weg, ebenso der Fehler-Knopf „Zu … wechseln“. Stattdessen zeigt der Rahmen „Fahrplandaten & Reichweite“, woher die Fahrten kommen und wie weit sie reichen.
- Löschen sagt jetzt vorher, was passiert. „Suchverlauf löschen“ entfernte bisher ohne Rückfrage auch die zwischengespeicherten Fahrten und den gemerkten Fahrplan. Unter „Lokale Daten“ lassen sich Suchverlauf und zwischengespeicherte Fahrten jetzt getrennt löschen. Beide fragen nach und nennen, was erhalten bleibt; der gemerkte Fahrplan hat weiter einen eigenen Knopf. Ist nichts gespeichert, steht das auf dem Knopf.
- Einstellungssuche: „Größe der Favoriten-Symbole“ führt zum Netzplan-Design, wo die Einstellung steht. „Fahrplandienst“, „Anbieter“ oder „VRR“ führen zu „Fahrplandaten & Reichweite“, „Cache“ oder „Zuletzt gesucht“ zum neuen Löschknopf.
- Persönliche Themes speichern von der Anzeigetafel nur noch Design und Farben. Ändert man danach Haltestellen oder Verkehrsmittel der Tafel, bleibt das Theme als aktiv markiert.
- Schnellaktion oben in den Einstellungen: Die Auswahl heißt „Keine“ und „Tag & Nacht“ statt „Nichts“ und „Tag/Nacht Button“.
- Aufgeräumt: alte, nicht mehr erreichbare Einstellungsseiten und 162 nicht mehr verwendete Übersetzungen.

## [1.2.4.6] (168) · 2026-12-07

- Übersicht-Design: Der Hinweis „Vorschau · Zum Vergrößern antippen“ steht jetzt als kleine Karte direkt links neben der Vorschau und zeigt mit einer Spitze auf sie. Vorher stand er am linken Rand, und die Optionen liefen beim Scrollen unter ihm hindurch, sodass sich die Texte überlagerten. Sobald die Seite scrollt oder die Vorschau größer in die Mitte fährt, federt der Hinweis mit leichter Neigung nach links aus dem Bildschirm. Ist die Seite wieder ganz oben und die Vorschau in ihrer Ecke, federt er zurück. Auch ein Tippen auf den Hinweis vergrößert die Vorschau.
- Planer-Streckenkarte: Kein Text mehr, während die Verbindung gesucht wird, und kein „Luftlinie“-Hinweis. Die Suche läuft still im Hintergrund. Findet sie eine Verbindung, erscheint deren Abfahrts- und Ankunftszeit. Sonst bleibt die Karte ohne Feld.
- Überschriften, die frei auf dem Hintergrund stehen („Favoriten“, „Vorgemerkt“, „Zuletzt gesucht“, „Häufig gesucht“, „Anzeigetafel“, „Haltestellen in deiner Nähe“), liegen jetzt auf einer kleinen Platte im Stil der Karten darunter. Ebenso der Standorthinweis unter dem Netzplan und die Erklärung der leeren Übersicht. So bleiben sie auf jedem Hintergrund, Foto oder Muster lesbar.

## [1.2.4.5] (167) · 2026-12-07

- Farbfeld-Generator mit mehr Gestaltung: Der Regler „Farbübergang“ ist jetzt zweigeteilt und beginnt in der Mitte bei 25 %. Nach rechts verschwimmen die Farben wie bisher immer weicher („Weich“, bis 100 %). Nach links fließen sie ineinander („Fließen“, bis 100 %). Die Farbpunkte werden dabei über zwei Lagen weichen Rauschens verbogen (Domain-Warping, bekannt aus der prozeduralen Grafik). So entstehen marmorierte Farbströme mit leuchtenden Nähten und feinen Adern, wo zwei Farben aufeinandertreffen. Dazu kommen fünf Strukturen: Glatt, Riffelglas, Höhenlinien, Facetten und Seide. Jede Struktur zeigt sich als kleine Live-Vorschau des eigenen Farbfelds. „Körnung“ legt ein feines Filmkorn darüber, „Farbkraft“ dämpft oder verstärkt die Farben, und „Neu mischen“ erzeugt ein anderes Muster aus denselben Farbpunkten. Regler, Kacheln und Knopf federn. Das Bild wird außerhalb des Hauptthreads berechnet, beim Ziehen gröber und nach dem Loslassen in voller Auflösung, und blendet weich über. Mit „Bewegung reduzieren“ springen alle Bewegungen. Bestehende Farbfelder sehen unverändert aus.
- Das Farbfeld-Studio lässt sich jetzt scrollen. Eine Wischbewegung über freie Rasterpunkte setzt keinen Farbklecks mehr.
- Übersicht-Design: Die Vorschau sitzt kleiner oben rechts. Ein Tippen lässt sie federnd größer in die Mitte fahren, mit leichtem Überschwingen in jede Richtung. Dort bleibt sie zwei Sekunden und federt dann ebenso zurück in ihre Ecke. Während sie groß ist, lässt sich ihr Rahmen wie bisher antippen.

## [1.2.4.4] (166) · 2026-12-07

- Netzplan-Linien ohne Schlenker: Jede Kurve ist jetzt ein echter Kreisbogen mit demselben Radius, ob 45° oder 90°. Bisher schnitt die App an jedem Knick gleich viel von beiden Strecken ab. Dadurch wurden 45°-Knicke gut doppelt so weit ausgerundet wie rechte Winkel, und die Linien schwangen neben den Stationen aus. Moskau und Lissabon zeichnen statt einer Kurve durch alle Knickpunkte gerade Strecken mit weiten Bögen. Die Linien beulten vorher über ihren Weg hinaus aus. Fahrzeuge folgen denselben Bögen.
- Zehn neue Netzplan-Designs aus Deutschland in einer eigenen Gruppe: Hamburg, München, Frankfurt, Köln, Stuttgart, Rhein-Ruhr, Hannover, Nürnberg, Leipzig und Karlsruhe. Sie lehnen sich an die bekannten Netzpläne dieser Städte an, mit Linienfarben, Linienstärke, Kurven und Stationsform. Namen und Zeichen der Verkehrsunternehmen tragen sie nicht. Die Farben sind gerundete Annäherungen, keine amtlichen Werte. Die Auswahl steht jetzt in Gruppen mit Überschrift: „Weltstädte“, „Besondere Netzpläne“ und „Deutschland“.
- Zurück-Taste nach einer Designänderung: Wer in „Design & Darstellung“ wirklich etwas geändert hat, landet mit der System-Zurück-Taste direkt im betroffenen Bereich. Die Anzeigetafel führt zu „Abfahrten“, der Netzplan zu „Suchen“ und das Übersicht-Design zur „Übersicht“. Das Balkendiagramm führt zu den Suchtreffern, falls welche da sind, sonst zu „Suchen“. App-Design, Farben und Schrift führen zur ersten Seite der App. Auch ein offenes Design-Fenster springt so direkt dorthin. Ohne Änderung, oder wenn eine Änderung zurückgenommen wurde, geht Zurück wie bisher eine Ebene nach oben.

## [1.2.4.3] (165) · 2026-12-06

- Übersicht mit Netzplan lädt nicht mehr bei jedem Start und Tab-Wechsel neu: Steht man an einem Favoriten des Netzplans, heißen die Zeilen „Start>Ziel“ (etwa Hbf>Zuhause). Beim Wiederherstellen und Weiterzeigen suchte die App sie aber unter dem Namen eines einzelnen Favoriten, fand nichts und leerte die Übersicht, bis der Standort neu gemessen war. Solche Zeilen bleiben jetzt stehen, und der gespeicherte Stand kommt beim Start sofort wieder.
- Keine Pixelreste mehr auf Punkt-Displays: Wechselt die Bildschirmansicht von einer Meldung wie „Verbindungen werden gesucht …“ zu Zeilen oder zurück, erscheint das neue Bild ruhig in einem Schritt. Vorher rollte das Display Meldung und Zeilen streifenweise übereinander um, und Reste der Meldung blieben zwischen den neuen Zeilen stehen. Ändern sich nur Zeilen, wechseln sie wie bisher mit dem Übergang des jeweiligen Displays.
- Uhrzeit-Kapseln im Netzplan ohne Punkt: Die kleine farbige Lampe vor der Abfahrtszeit entfällt. Die Linienfarbe zeigen weiterhin Rand und Tönung der Kapsel.

## [1.2.4.2] (164) · 2026-12-06

- Übersicht ruhig beim Wechseln und Starten: Prüft die App im Hintergrund nach, während Verbindungen angezeigt werden, erscheint keine Ladelinie mehr. Bisher schob die gepunktete Linie bei jedem Tab-Wechsel und jeder minütlichen Prüfung das Display nach unten und zog es danach wieder hoch. Sie zeigt sich nur noch, wenn die Übersicht noch nichts anzeigen kann. Die Bildschirmansicht meldet dann „Verbindungen werden gesucht …“ statt „Keine Verbindung gefunden“.
- Schneller Start: Der zuletzt gezeigte Stand kommt bis zu drei Stunden lang sofort wieder (vorher 30 Minuten). Abgefahrene Verbindungen ersetzt die nächste gespeicherte. Der zuletzt bekannte Standort darf dafür bis zu einer Stunde alt sein (vorher 15 Minuten). Bis eine aktuelle Antwort sie bestätigt, bleiben die Zeilen wie bisher gedämpft.
- Bildschirmansicht ohne leeren Raum: Das Display ist genau so hoch wie seine Zeilen und Angaben. Vorher wurde es auf mindestens 220 dp aufgefüllt. Die Überschrift nennt nur die Haltestelle ohne nachgestellte Adresse oder doppelten Ortsnamen, damit sie ohne Laufschrift in die Zeile passt.
- Fahrzeuge im Netzplan: Die schnellste Stufe ist langsamer (1,6-fach statt 2,5-fach), die langsamste noch langsamer (0,12-fach statt 0,3-fach). Ein schnellerer gespeicherter Wert wird auf die neue Höchststufe begrenzt.
- Vorschau im Übersicht-Design als Mini-Bildschirm: Die Vorschau zeigt die Übersichtsseite in ihren echten Abmessungen, verkleinert als Ganzes. Text bricht also genau so um wie auf der Seite. Was nicht auf die Seite passt, wird wie auf dem Gerät am unteren Rand abgeschnitten. Die Vorschau schwebt mit Schatten über den Einstellungen, die darunter durchlaufen.
- Anzeigetafel-Designs geordnet: Die Auswahl steht in Gruppen mit Überschrift, nämlich „Passend zur App“, „Leuchtpunkte“, „Segmente und Röhren“, „Mechanisch“, „Bildschirme“ und „Papier“. Die Bildschirme der Übersicht folgen derselben Reihenfolge.

## [1.2.4.1] (163) · 2026-12-06

- Übersicht lädt beim Tab-Wechsel nicht mehr sichtbar neu: Die Zeilen bleiben stehen, während die App im Hintergrund nachfragt. Ist eine Verbindung inzwischen abgefahren, rückt sofort die nächste aus der zuletzt geladenen Antwort nach, noch bevor der Standort bestimmt oder etwas angefragt ist. Vorher verschwanden solche Zeilen, und die Bildschirmansicht zeigte kurz „Keine Verbindung gefunden“ und baute sich danach neu auf. Die Anzeige ändert sich nur, wenn die Nachfrage etwas Neues bringt, etwa eine Verspätung.
- Mehr Verbindungen im Voraus: Geladene Antworten dienen bis zu drei Stunden als Ersatz, solange ihre Verbindungen noch bevorstehen (vorher 30 Minuten). Enthält eine Antwort weniger als drei kommende Verbindungen, holt die App einmal die nächste Seite dazu. Gespeicherte Verbindungen ersetzen nie die Nachfrage; geprüft wird wie bisher nur, solange die Übersicht sichtbar ist, höchstens einmal pro Minute.
- Punkt-Displays passen sich an die Rahmenecke an: Das Raster aus LED-, Klapp-, Glühlampen-, VFD-, Plasma- und LCD-Punkten lässt an abgeschrägten Ecken die Punkte jenseits der Schräge weg und folgt an runden Ecken dem Bogen, für jedes App-Theme. Ein leuchtender Punkt wird dabei nie abgeschnitten.

## [1.2.4.0] (162) · 2026-12-06

- Netzplan mit großen Favoriten: Der Plan hält innen so viel Rand, dass auch die größte Symbolstufe samt Auswahlring und Leuchten im Rahmen bleibt, auch an runden und abgeschrägten Ecken. Ringe und Leuchten werden am Rahmen abgeschnitten, statt darüber hinauszuragen. Die Uhrzeitkapseln legen sich um Symbol und Ring herum und überdecken sie nicht mehr.
- Anzeigetafel-Design, „Anzeigeoptionen“ neu in einem eigenen Rahmen über den Designs. Darin steht nur noch Folgendes:
  - die Verkehrsmittel als Kacheln: gewählt farbig gefüllt mit Häkchen, abgewählt nur umrandet und blass, dazu ein Zähler;
  - ein Schieberegler für den automatischen Wechsel durch die Haltestellen-Liste, mit abgesetztem Punkt „Aus“ und Rastern von 10 bis 60 Sekunden. Ältere Werte werden auf die nächste Stufe gerundet.
  „Standard Material Design erzwingen“ und „Einstellungsknöpfe im Widget ausblenden“ entfallen. Die Widgets haben seit 1.0.7 keine Einstellungsknöpfe mehr.
- Netzplan-Design, neuer Rahmen über den Designs:
  - ein stufenloser Schieberegler für das Tempo der Fahrzeuge (mit Punkt „Aus“ links, die Geschwindigkeit bleibt beim Ausschalten erhalten);
  - ein Schalter für die Uhrzeitkapseln;
  - der Regler „Größe der Favoriten-Symbole“, der aus den Favoriten-Einstellungen hierher umzieht.
  Die Design-Vorschauen darunter zeigen alle drei Einstellungen sofort.
- Übersicht-Design ohne Springen: Die Vorschau steht fest oben mit gleichbleibender Höhe und passt ihren Inhalt in die Bühne ein, auch beim Wechsel von „Knapp“ zu „Ausführlich“. Darunter scrollen die Optionen für sich, oben weich ausgeblendet. „…ansicht gestalten“ und „Angaben in der Übersicht“ sind aufklappbare Bereiche mit Zusammenfassung; zugeklappt bleibt bei den Angaben die Schnellwahl „Knapp“, „Alltag“, „Ausführlich“ sichtbar.
- Bildschirmansicht zeigt alle gewählten Angaben: Unter jeder Zeile stehen auf dem Display der Weg (Starthaltestelle, Fußwege, jede Fahrt mit Verkehrsmittel-Symbol und Linie, Wartezeiten, verbunden durch Pfeile) und die Eckdaten (Umstiege oder „direkt“, Dauer, Ankunft, Wetter am Ziel). Gezeichnet wird in der Technik des Displays: Punktsymbole bei LED, Klapppunkten und anderen Punkt-Displays, Blockgrafik bei Videotext und DOS, Kurzwörter in Segmentschrift beim 16-Segment-Display, Symbole und Linienkapseln auf Bildschirmen. Passt alles in eine Zeile, bleibt es bei einer, sonst werden es zwei. Die Höhe richtet sich nach den Einstellungen, nicht nach den gerade geladenen Daten. TalkBack liest dieselben Angaben vor. Die Unterschrift „Deine Verbindungen“ entfällt.
- Schwarzer Displayrand passend zum Rahmen: Rand, Glas und Raster der Bildschirm-Displays folgen der Ecke des Gehäuses, rund, eckig oder abgeschrägt.
- Schlagschatten gleichmäßig: Der Schatten unter Tafel, Bildschirmansicht und anderen Flächen bestand aus wenigen vergrößerten Kopien, die bei breiten Flächen seitlich weit ausliefen und sichtbare Stufen bildeten. Jetzt reicht er an allen Kanten gleich weit und hat genug feine Stufen, um weich zu wirken.
- Kleinigkeiten: Die Beschriftung „Aus“ der neuen Schieberegler überdeckt die erste Stufe nicht mehr. Punkt-Displays kennen das Zeichen „ד.

## [1.2.3.9] (161) · 2026-12-05

- Tafeln besser lesbar auf jedem Bildschirm: Punkt-Displays (LED, Klapppunkte, Glühlampen, VFD, Plasma, LCD) richten ihr Raster nach der Breite aus, sodass ein Ziel von etwa 16 Zeichen neben Linie, Verspätung und Uhrzeit Platz hat; vorher setzte allein die Zeilenhöhe das Raster, und auf manchen Telefonen passten nur fünf Buchstaben. In mehreren Designs ist die zweite Zeile größer (Ziel und Gleis), etwa bei 16-Segment, Nixie und den Bildschirm-Designs.
- Laufschrift wie am echten Gerät: Ein Ziel, das nicht in sein Feld passt, läuft nach einer kurzen Pause durch und steht dann wieder am Anfang. LED-, Klapppunkt- und andere Punkt-Displays schieben Spalte für Spalte (Klapppunkte langsamer als LEDs), Videotext, DOS, Röhrenbildschirme und 16-Segment-Module springen Zeichen für Zeichen, Flachbildschirme gleiten. Glas und Raster des Displays bleiben vor dem Text. Fallblatt, Rollband, Papier, Nixie-Röhren und die App-Designs kürzen wie bisher. Die Laufschrift läuft nur, solange die Tafel sichtbar ist, und mit Ruhemodus oder Stromsparen gar nicht.
- Netzplan: Die Abfahrtszeiten an den Linien erscheinen erst, wenn sie ermittelt sind; es gibt keine „…“-Platzhalter und keine schon abgefahrenen Zeiten mehr. Während neu geladen wird, bleibt eine bekannte Zeit stehen, solange sie noch bevorsteht. Jede Zeit sitzt in einer Kapsel in der Farbe ihrer Linie, mit Lämpchen und gleich breiten Ziffern; eine Verspätung steht als eigenes rotes Abzeichen daneben, eine Zeit ohne Echtzeit behält den gestrichelten Rand. Die Kapseln springen nacheinander federnd auf, gleiten an ihren neuen Platz und lassen geänderte Ziffern wie ein Zählwerk rollen.
- Übersicht, neue Wahl der Ansicht: Ein Schieberegler mit Sprechblase wechselt zwischen „Textansicht“, „Bildschirmansicht“ und „Kartenansicht“. Darunter, im selben Rahmen, gleiten die passenden Einstellungen herein.
  - Textansicht: Schrift (öffnet dasselbe Schriftfenster mit den aufklappbaren Gruppen wie unter „Schriftart“, gilt nur für die Übersicht), Größe, Zeilenabstand, Hervorhebung (farbig, einfarbig oder schwarz-weiß) und Ausrichtung.
  - Bildschirmansicht (neu): alle Verbindungen als Zeilen eines echten Anzeigedisplays, wahlweise LED-Matrix, Vollfarb-LED, Glühlampen, Klapppunkte, VFD, Plasma, LCD, 16-Segment, Videotext, DOS oder Flachbildschirm. Dazu kommen drei Größenstufen, die das ganze Display vergrößern, und die Laufschrift zum Ein- und Ausschalten. Das Display ist genau so hoch wie seine Zeilen. Ein Ziel, dessen Verbindung noch gesucht wird, bekommt erst eine Zeile, wenn die Zeit feststeht. Ein Tipp auf eine Zeile öffnet die Verbindung.
  - Kartenansicht: Layout „Ausführlich“, „Kompakt“ (eine Zeile mit Linien, Abfahrt und Ankunft) oder „Zeitleiste“ (die Fahrt als Balken), Farben der Favoriten und Symbol ein- oder ausschalten.
- „Angaben in der Übersicht“ neu, in einem eigenen Rahmen: Statt einer Liste mit Kästchen stehen die zwölf Angaben als Pillen mit Symbol, gruppiert nach Zeiten, Orten, Unterwegs und Extras. Ein Tipp schaltet eine Angabe federnd um, das Häkchen springt hinein. Ein Zähler „4 von 12“ rollt mit. Darüber wählt eine Leiste mit springender Kapsel die Startpunkte „Knapp“, „Alltag“ oder „Ausführlich“; passt keiner mehr, steht dort „Eigene Auswahl“. Mit Ruhemodus oder Stromsparen bleibt alles still.

## [1.2.3.8] (160) · 2026-12-05

- Neue Leiste unter der Anzeigetafel: Links sitzt der Stift wie über dem Netzplan. Ein Tipp klappt ihn federnd über die ganze Zeile auf und bietet „Liste bearbeiten“ und „Design“, „Fertig“ klappt ihn wieder zu. Daneben wechselt ein Schalter zwischen „Haltestellen-Liste“ und „In der Nähe“, gebaut wie „Abfahrt | Ankunft“ (Tippen oder Wischen). Der sichtbare Countdown entfällt: „In der Nähe“ gilt weiter höchstens fünf Minuten, danach kehrt die Tafel still zur Liste zurück.
- „In der Nähe“ ruhiger: Solange die nächste Haltestelle noch gesucht wird, behält die Tafel kurz ihr Bild, statt leer aufzublitzen, und sie wird beim Wechsel nicht kleiner.
- Haltestellen-Liste neu: eine klare, gruppierte Liste ohne Farbkreise. Oben wählst du, was die Tafel zeigt (automatisch oder eine feste Haltestelle), darunter stehen deine Haltestellen mit Schalter (auf der Tafel zeigen oder ausblenden) und Papierkorb. Ausgeblendete Haltestellen sammeln sich in einer eigenen Gruppe.
- Sechs neue Anzeigetypen: VFD-Anzeige, 16-Segment-LED, Plasma-Panel, Vollfarb-LED, Farb-E-Paper und Glühlampen-Matrix.
- Alle Tafeln sehen aus wie echte Geräte. Punkt-Displays (LED, Klapppunkte, VFD, Plasma, Glühlampen, LCD) stehen in einem durchgehenden Raster mit unbeleuchteten Punkten, Leuchthof und Glas; Segment- und LCD-Uhrzeiten sitzen in eigenen Ziffernmodulen. Bildschirme haben schwarzen Rand, Pixelraster und Deckglas, Röhrenbildschirme leuchten nach und zeigen Zeilen und gewölbtes Glas. E-Paper und Aushang tragen Papierstruktur und Rahmenschatten, der Zielfilm der Straßenbahn ist von hinten beleuchtet und biegt sich um seine Rollen. Nixie-Röhren zeigen Kathodenstapel und Anodengitter, 16-Segment-Zeichen bestehen aus echten Segmentformen.
- „Display“ wählt für jedes App-Theme einen passenden echten Anzeigetyp in den Farben des Themes, vom Fallblatt bis zur Nixie-Röhre.
- Gehäuse: Der Rahmen der Tafel nimmt die Farben des App-Themes auf und hebt sich mit Schlagschatten von der Seite ab.
- Ruhigere, echtere Übergänge: Zeilen, die vorher und nachher zu sehen sind, wechseln gemeinsam an ihrem Platz; nur neue Zeilen bauen sich danach nacheinander auf. Jede Technik wechselt wie ihr Vorbild: LED-Zeilen rollen im Punktraster, VFD, Plasma und Glühlampen glimmen ab und wieder auf (Glühlampen träger), LCD dunkelt langsam um, der Zielfilm spult zum nächsten Ziel und rastet ein. Mit Ruhemodus oder Stromsparen wechselt die Tafel ohne Bewegung.

## [1.2.3.7] (159) · 2026-12-05

- Anzeigetafel, neuer Knopf „In der Nähe“: Er ersetzt „Design“ in der Leiste unter der Tafel (das Design wählst du weiter in den Einstellungen). Ein Tipp zeigt die Abfahrten der Haltestelle, die dir am nächsten liegt, unabhängig von deiner Haltestellen-Liste. Die Kapsel fließt dabei über die Leiste und federt unter dem neuen Knopf „Zur Liste“ ein; links zeigt die Leiste „In der Nähe · noch 5 Min.“. Nach fünf Minuten oder mit „Zur Liste“ kehrt die Tafel zu deiner Haltestellen-Liste zurück. Ohne Standortfreigabe gilt dein Startort.
- Echte Tafel-Übergänge: Wechselt die Tafel, bewegt sich nur, was sich ändert, und zwar wie das nachgeahmte Display. Fallblätter klappen und blättern über die Zeichen dazwischen, Segmentziffern erlöschen und leuchten neu auf, Nixie-Röhren zünden mit kurzem Flackern, Klapppunkte drehen Spalte für Spalte, LED-Zeilen rollen im Punktraster, E-Ink blitzt, Röhrenbildschirme schreiben mit dem Strahl, DOS tippt. Andere Designs gleiten mit Feder. Ein Übergang dauert höchstens 2,2 Sekunden. Mit Ruhemodus oder Stromsparen wechselt die Tafel ohne Bewegung.
- Abfahrten gemerkt: Bereits geladene Abfahrten einer Haltestelle bleiben bis zu 24 Stunden auf dem Gerät (bis 16 Haltestellen). Beim Wechsel zwischen Haltestellen oder zu „In der Nähe“ stehen sie sofort da, mit ihrem Stand in der Beschriftung. Die neue Antwort ändert nur, was sich geändert hat: Verspätungen, Ausfälle, Gleise. Eine Verspätung gilt dabei nur 20 Minuten lang; danach zeigt die Tafel wieder die Sollzeit, bis eine neue Antwort die Verspätung bestätigt. Gefragt wird wie bisher nur für die sichtbare Tafel. Eine Antwort jünger als eine Minute wird nicht wiederholt. „Zwischengespeicherte Fahrten löschen“ leert den Speicher.

## [1.2.3.6] (158) · 2026-12-05

- Übersicht sofort da: Beim Öffnen zeigt die Übersicht gleich die zuletzt geladenen Verbindungen und fragt dabei neu an. Solange die neue Antwort fehlt, sind diese Zeilen leicht abgeblendet; TalkBack sagt „Gespeicherter Stand, wird aktualisiert“. Gespeichert wird höchstens 30 Minuten lang. Bei einem Start per Standort erscheint der gespeicherte Stand nur, wenn du noch in der Nähe bist (300 m).
- Ruhigere Übersicht: Eine Zeile bleibt nicht mehr leer, wenn sich dein Standort ein paar Meter bewegt oder die gezeigte Verbindung abgefahren ist. Die nächste Verbindung aus der letzten Antwort rückt sofort nach, ohne zusätzliche Anfrage. Bei Zielen mit mehreren Wegen erscheint der erste gefundene Weg sofort, ein schnellerer ersetzt ihn danach.
- Kein Laden im Hintergrund bei geschlossener App: Die Nutzungsbedingungen des Fahrplandienstes erlauben automatische Abrufe nur für eine sichtbare Ansicht. Die nächsten Verbindungen kommen deshalb aus den Antworten, die die Übersicht ohnehin lädt (meist sechs Fahrten je Ziel).
- Wetter: Vorhersagen bleiben bis zu drei Stunden auf dem Gerät und erscheinen sofort. Ist eine älter als 30 Minuten, wird sie im Hintergrund erneuert, während die alte noch angezeigt wird. „Zwischengespeicherte Fahrten löschen“ leert auch diesen Speicher.
- Schnellere Anfragen: Startet die Übersicht ihr Laden neu, etwa wegen eines neuen Standorts, übernimmt sie die noch laufende gleiche Anfrage, statt sie abzubrechen und neu zu senden. Beim Start der App wird die Adresse des Fahrplandienstes vorab aufgelöst.
- Navigationsleiste: Ein Sprung von der linken zur rechten Seite (oder umgekehrt) zeigt die mittlere Seite nicht mehr im Vorbeiflug. Die Zielseite gleitet direkt herein, die Kapsel wandert weiter fließend über die Leiste.
- Flüssigere Bewegungen: Die Zurück-Geste zeigt ab Android 13 vorab, wohin es geht. Übersichtszeilen gleiten mit Feder an ihren Platz. Drehende Pfeile in Einstellungen und Karten kosten weniger Rechenzeit. Mit Ruhemodus oder Stromsparen bleibt alles still.

## [1.2.3.5] (157) · 2026-12-04

- Favorit hinzufügen: Unter dem Suchfeld steht keine Reihe „Zuhause, Arbeit …“ mehr. Was für ein Ort es ist, wählst du nur noch im nächsten Schritt, gleich nach der Suche. Das gilt auch in der Ersteinrichtung.
- Ersteinrichtung, Design: Neben den bisherigen sechs Designs steht jetzt ein Design aus jeder weiteren Designgruppe zur Wahl, zweispaltig und scrollbar. Unter jedem Namen steht die Gruppe. Die Vorschauen zeigen Glas, Relief, Clay und andere Materialien so, wie sie in der App aussehen; bisher wirkten Glas-Designs dort flach. Ein Tipp lässt die Kachel federnd nachgeben, das Häkchen springt hinein.
- Neue Einführung zum Netzplan unter „Suchen“: Ein Tipp auf einen Favoriten sucht sofort Verbindungen von deinem Standort dorthin, mit dem Stift gestaltest du den Plan. Sobald es eine Linie gibt, erklärt ein weiterer Hinweis: Ein Tipp auf eine Linie sucht zwischen genau diesen beiden Favoriten.
- Mehr Schwung: Die Hinweiskarten der Einführung springen federnd herein, Einstellungsseiten federn aus der Richtung, in die du gehst, und Haltestellen in der Nähe gleiten an ihren neuen Platz, wenn sich die Reihenfolge ändert. Mit Ruhemodus oder Stromsparen bleibt alles still.

## [1.2.3.4] (156) · 2026-12-04

- Reisebegleitung, nicht eingestiegen: Ist der Bus oder Zug sicher ohne dich abgefahren, sucht der Assistent sofort die nächstbeste Verbindung **von deinem aktuellen Standort** und übernimmt sie ohne Nachfrage. Die alte Fahrt lässt sich wiederherstellen. „Sicher“ heißt: Du bist nach der Abfahrt mehr als 450 m vom Einstiegshalt entfernt und fährst nicht in einem Fahrzeug auf seiner Strecke, oder du stehst weiter am Halt. Mit Echtzeit wartet der Assistent eine Minute, ohne Echtzeit sechs Minuten. Zwei frische Prüfungen im Abstand von etwa 20 Sekunden bestätigen es. Bisher begann die Suche fälschlich am Ziel des verpassten Fahrzeugs, als säße man darin.
- Ausstieg und Ankunft werden zuverlässiger erkannt:
  - Wer nach der Ankunftszeit ruhig im 200-m-Umfeld des Ausstiegshalts steht, gilt als ausgestiegen, auch ohne erkannte Schritte (Rollstuhl, Handy in der Tasche). Fährt man doch weiter, wird das zurückgenommen.
  - Fährt man nach einem unbemerkten Umstieg schon im nächsten Zug, springt die Begleitung dorthin.
  - Die Ankunft an einer Adresse zählt im Umkreis von 100 m statt 75 m, auch mit etwas ungenauerem Signal im Haus und auch dann, wenn die Begleitung noch beim letzten Fahrzeug stand.
- Welle der angehefteten Karte: Sie springt nicht mehr zwischen Grün und Orange. Angezeigt wird ein gewichteter Mittelwert aus Live-Daten und eigener Standortschätzung. Bei kleinen Abweichungen zählen fast nur die Live-Daten, bei großen der Standort stärker. Ein Unterschied unter einer Minute bleibt unsichtbar. Ein Wechsel zwischen „pünktlich“ und „verspätet“ erscheint erst, wenn er eine Minute anhält. Karte, schwebende Karte, Zeitstrahl, Benachrichtigung und Bubble zeigen dieselben Zeiten.
- Flüssigerer Seitenwechsel: Die Navigationsleiste baut sich beim Wischen nicht mehr in jedem Bild neu auf. Die Seiten werden ohne Zwischenpuffer leicht abgeblendet. Der weichgezeichnete Hintergrund hinter Glaskarten wird beim Wischen seltener neu berechnet.

## [1.2.3.3] (155) · 2026-12-02

- Balkendiagramm: Die Gesamtminuten stehen nicht mehr auf einem Band, sondern schweben mit weichem Schlagschatten über den Balken. Ihre Ecken folgen dem Design (rund, abgeschrägt, …). In Glas-Designs sehen sie aus wie die Kapsel der Navigationsleiste. Größe und Farbe richten sich wie bisher nach der Gesamtdauer.
- Neue Designgruppe „Facettenglas“ unter „Modern“: kantig geschliffene Ecken und klares Glas über farbigem Licht, in sieben hellen und dunklen Edelsteintönen (Polarschliff, Rubinkante, Saphirfacette, Obsidian, Citrinlicht, Quarzfacette, Jadeschliff). Dazu kommen die Motive „Edelsteinschliff“ und „Quarzlicht“ unter „Hintergrund“.
- Einstellungen: Das Bild für „Fußwege & Navigation“ zeigt eine ruhige, gerade Spur in der gewählten Fußabdruck-Form. Das Bild für „App-Logo“ zeigt das gewählte Logo mit wanderndem Lichtschimmer.
- Ruhigere Animationen: Fußspuren, der blinkende Doppelpunkt der Uhrzeitwahl, die Bilder in den Einstellungen und weitere schmückende Bewegungen laufen langsamer und auf jedem Gerät gleich schnell, unabhängig von der Animationsgeschwindigkeit des Systems. Steht diese auf „aus“, bleiben sie weiterhin stehen. Funktionale Bewegungen wie das Öffnen der Karte oder die Suche bleiben schnell.

## [1.2.3.2] (154) · 2026-12-02

- Gleiswechsel werden überall deutlich angezeigt, mit dem bisherigen Gleis zum Vergleich:
  - **Balkendiagramm:** Die Fahrt bekommt das bernsteinfarbene Warnband und eine Plakette „⇄ 5“, oben für den Einstieg, unten für den Ausstieg. TalkBack sagt „Gleiswechsel bei der Abfahrt: jetzt Gleis 5 statt 3“.
  - **Zeitstrahl und Umstiegskarte:** Unter dem Gleis steht „Gleiswechsel · statt 3“.
  - **Reisebegleitung:** Eine eigene Benachrichtigung meldet den Gleiswechsel, sobald er bis zu einer Stunde vor dem Einstieg oder vor einem Umstieg bekannt wird; ein erneuter Wechsel wird wieder gemeldet. Einstiegs- und Umstiegsmeldungen, die angeheftete Karte und die Umstiegszeile nennen den Wechsel ebenfalls.
- Auch ein geändertes Ankunftsgleis wird jetzt erkannt, nicht nur das Abfahrtsgleis.
- Hinweistexte der Verkehrsunternehmen wie „Gleiswechsel“, „heute von Gleis 5“ oder „abweichend von Gleis 7“ werden erkannt und wie andere Hinweise markiert.

## [1.2.3.1] (153) · 2026-12-01

- Neue Designgruppe „Nachtadel“ ganz unten unter „Prunk & Feste“: zehn Häuser einer ewigen Nacht, darunter Rose auf Marmor, Rosensalon, Kronsaal, Blutsiegel, Spiegelsplitter, Unterstadt, Barrikade, Wolfsmond, Abgrund und Asyl. Jedes Haus hat eigene Bauweise, Schrift und Farben. Dazu kommen die Motive „Rosenmarmor“ und „Blutmond“ unter „Hintergrund“.
- Hintergrund: Der Umschalter für Tag und Nacht entfällt. Bearbeitet wird immer der Hintergrund des gerade gezeigten Designs. Tag und Nacht behalten ihre Hintergründe unabhängig voneinander, und ein gespeichertes Theme nimmt beide mit. Fotos, die ein gespeichertes Theme zeigt, bleiben erhalten.
- Tag & Nacht: Eine Wischgeste, die auf „Tag ab“ oder „Nacht ab“ beginnt, scrollt die Seite. Folgen die Zeiten der Sonne, sind beide Knöpfe nur noch ausgegraut und blockieren nichts mehr.
- Farbfeld: Die Farbkreise sind am Rand und im gewählten Zustand nicht mehr abgeschnitten.
- Projektseite: README und Projektseite sind neu gestaltet, mit aktuellen Bildern. Die gemeinsamen Regeln für KI-Assistenten liegen in `.claude/` und werden über `AGENTS.md` auch von anderen Werkzeugen gefunden.

## [1.2.3.0] (152) · 2026-12-01

- Unterwegs: Haltestelle, Fahrt und Uhrzeit bilden einen gemeinsamen Lesebereich. Lange Namen und der Anschluss bekommen mehr Breite, auch bei größerer Schrift. Der nächste Halt steht direkt am Reisefortschritt.

## [1.2.2.9] (151) · 2026-12-01

- Balkendiagramm: Laufende Fußabdrücke passen ihre Schrittfolge an die Länge des Fußwegs an. Statische Spuren behalten ihre Proportionen und zeichnen beim Zoomen oder Scrollen das Ende weich nach.
- Unterwegs: Haltestelle und Zeit erhalten eigene Zeilen. Die große Reisekarte nutzt die freie Fläche und scrollt bei Bedarf. Kurz wechselnde Prognosen lassen die Ankunftsanzeige und das „ca.“ ruhiger stehen.

## [1.2.2.8] (150) · 2026-12-01

- Die Schnellaktion schaltet den gewählten Modus anhand der zuletzt gespeicherten Einstellung um. Regler und Kopfzeile verwenden die vertrauten Modus-Symbole.
- Unter „Hintergrund“ lässt sich direkt zwischen Tag und Nacht wählen. Beide Hintergründe können unabhängig von der gerade angezeigten Tageshälfte bearbeitet werden. Mit hohem Textkontrast bleibt der Hintergrund dezent sichtbar. Die Hintergrund-Optionen bleiben beim Scrollen oberhalb der Navigationsleiste.

## [1.2.2.7] (149) · 2026-12-01

- Einstellungen: Die Schnellaktion oben rechts lässt sich unter „Modi & Verhalten → Weitere Einstellungen“ konfigurieren. Die Vorschau im Regler wandelt ihr Symbol beim Ziehen.
- Design & Darstellung: „Hintergrund“ steht zwischen „Übersicht-Design“ und „Tag & Nacht“. Tag und Nacht behalten ihre eigenen Hintergründe.
- Balkendiagramm: Fußspuren und Punktlinien behalten beim seitlichen Scrollen ihr Muster und folgen flüssig der Zeitskala.

## [1.2.2.6] (148) · 2026-12-01

- Verbindungen: Die Punktlinie zeigt das Nachladen. Bei einem Fehler werden die Punkte zu kleinen roten X. Antippen versucht die betroffene Richtung erneut.
- Balkendiagramm: Fußspuren bleiben beim seitlichen Scrollen stabil. Die Zeitbeschriftungen schneiden die Spur an ihrer tatsächlichen Position aus.

## [1.2.2.5] (147) · 2026-12-01

- Fußabdrücke: Der Tempo-Regler endet nach 200 % in einer festen Spur. Die Abdrücke liegen dann in einer geraden Linie, als wäre jemand den Weg einmal gegangen, und bewegen sich nicht. Neue Installationen starten mit dieser Spur, gespeicherte Einstellungen behalten ihr Tempo.
- Einstellungen: Jede Kategorie hat auf ihrer Kachel ein eigenes, sanft animiertes Bild, etwa Schalter, Bausteine, Farben, eine Stecknadel, eine Fahrt oder Fußspuren. Die Kacheln sind etwas größer, und die Design-Seite hat mehr Abstand zwischen ihren Bereichen. Im Ruhe- und Stromsparmodus stehen die Bilder still.
- Übersicht: Jeder Satz liegt in einer eigenen Box im Stil der Übersichtskarten. Die Zeilen sind ausgewogen gesetzt, und farbige Orte und Angaben bleiben zusammen.
- Suchen: Das Startfeld „Ab …“ und die Einstellungssuche sind gefüllte Felder wie das Zielfeld. „Häufig gesucht“ und gespeicherte Suchen erscheinen als Karten im Stil des Designs.
- Planer: Die Aufenthalt-Kapsel sitzt mittig unter dem Zwischenstopp. Geöffnet wölben große „−“- und „+“-Knöpfe ihre Enden, ein Tippen zieht die Wölbung federnd zusammen. Das Ziehen innerhalb der Kapsel bleibt erhalten.

## [1.2.2.4] (146) · 2026-12-01

- Die geöffnete Designauswahl bleibt beim Wechsel zwischen Mattglas und deckenden Designs an ihrer Position.

## [1.2.2.3] (145) · 2026-11-30

- Alle 49 Motive haben eigene Grundpaletten. Die Galerie mischt helle Papiertöne, neutrales Stein- und Linsenglas, kräftige Farbkompositionen und tiefe Nachttöne. Text und Flächen passen sich der Helligkeit des gewählten Motivs an.
- Flüssiger Opal, Blattgold und Ferne Umlaufbahn erhalten individuelle Lichtreflexe und zusätzliche Tiefe.
- Übersicht: Uhrzeiten stehen in tonal gefüllten Kapseln mit eigenem Platz im Satz. Sie brechen als Einheit um. Ruhigere Hervorhebungen, klare Ziffern und ein luftiger Zeilenabstand erleichtern das Lesen.

## [1.2.2.2] (144) · 2026-11-30

- Behoben: Eine neue Weichzeichnung des Hintergrundfotos wurde erst übernommen, nachdem der Schleier bewegt worden war. Sie erscheint jetzt sofort.
- Behoben: Der Rahmen eines ausgewählten Fotos (und anderer Kacheln) wurde am Rand abgeschnitten.
- Hintergrund: Der Umschalter (Design · Farben · Motiv · Foto) bewegt sich jetzt wie die Navigationsleiste – die Kapsel dehnt sich auf dem Weg, zieht sich federnd zusammen und lässt sich auch mit dem Finger ziehen; die Beschriftungen nehmen ihre Farbe an, sobald sie darunter liegen.

## [1.2.2.1] (143) · 2026-11-30

- „Hintergrund → Motiv“ hat 49 neue Motive aus den sieben Bereichen der App-Designs. Die Schnellauswahl zeigt passende Motive zum aktiven Design. In „Alle Motive“ findest du größere, beschriftete Vorschauen.
- Beim Wischen und Antippen der Haupttabs bewegen sich Licht, Formen und Details mit unterschiedlicher Geschwindigkeit. Im Ruhemodus und bei deaktivierten Systemanimationen bleibt das Motiv stehen.
- Gespeicherte Motive aus früheren Versionen öffnen ein passendes Motiv der neuen Sammlung.

## [1.2.2.0] (142) · 2026-11-30

- Designs: Alle Hintergründe, die keine schlichten Farben oder Farbverläufe sind (Muster, Formen, Lichtszenen, Fest- und Regenbogenmotive, Bildschirm-Hintergründe, Zeichen der Designsprachen), sind aus den Designs und ihren Vorschauen herausgenommen. Jedes Design liegt nun auf einem sanften Verlauf in seinen Farben; Glas-Designs auf weichen Lichtern. Die Motive gehen nicht verloren: Sie sind unter „Hintergrund“ wählbar und erscheinen dort in den Farben des aktiven Designs.
- „Hintergrund“ neu aufgeräumt: ein federnder Schalter für Design, Farben, Motiv und Foto, ohne langen Infotext.
  - Farben: ein Farbfeld-Studio mit Raster wie beim Netzplan. Antippen setzt einen Farbklecks, Ziehen verschiebt ihn, auf einen anderen gezogen mischen sich beide; „Übernehmen“ lässt die Kleckse sich über das Raster ausbreiten und verschwimmen. Wie weich, stellt „Weichzeichnen“ frei ein. Die festen Verläufe entfallen.
  - Motiv: die früheren Motive in sechs Familien, als Auswahl und als Sammlung zum Durchblättern.
  - Foto: Fotos lassen sich frei weichzeichnen.
- Neue Gruppe „Neon“ mit sechs Designs – Neonregen, Säureglühen, Neonabend, Kaltlicht, Nachtbar und der helle Textmarker. Alle Neon-Designs (auch die bisherigen) tragen nun zweifarbige Röhrenkanten mit weichem Glühen, auch an der Kapsel der Navigationsleiste.
- Weitere Designs veredelt: In Material-, Aurora-, Neon- und Chrom-Designs wird die Navigationsleiste zu Milchglas in ihrer eigenen Farbe über der weichgezeichneten Seite, und Dialoge liegen über einer weichgezeichneten Seite.
- Planer: Der Aufenthalt ist eine einzige Kapsel am Zwischenstopp. Antippen öffnet sie federnd mit − und +; über die Zahl wischen geht Schritt für Schritt mit Ticks. Die Zahl rollt, die Kapsel füllt sich wie eine Anzeige bis zwei Stunden, × entfernt den Aufenthalt; nach kurzer Ruhe schließt sie sich von selbst. Die Ziffernleiste und das Minutenfeld entfallen.

## [1.2.1.9] (141) · 2026-11-30

- Neu: „Hintergrund“ in Design & Darstellung (zwischen „Tag & Nacht“ und „Schrift & Lesbarkeit“). Zur Wahl stehen der Hintergrund des Designs, eine schlichte Grundfarbe, Farben aus der Farbwelt des Designs oder eine eigene Farbe, acht Verläufe und eigene Fotos. Bis zu sechs Bilder bleiben gemerkt und lassen sich wechseln oder entfernen. Ein Schleier in der Grundfarbe hält Text lesbar. Ein Wechsel fließt wie eine Flüssigkeit vom angetippten Feld über den Bildschirm. Bilder werden einmal in Bildschirmgröße in der App gespeichert, ohne Berechtigung (System-Bildauswahl), und verlassen das Gerät nicht.
- Neue Gruppe „Lichtspuren“ mit sechs Designs – Nachtverkehr, Tunnellichter, Scheinwerfer, Morgenpendel, Bahnhofshalle und Sonnenstreifen: Langzeitbelichtungen hinter Mattglas. Lichtbahnen, Tunnellampen und Lichtkegel ziehen beim Blättern vorbei; Karten und Leiste tragen eine farbige Lichtkante.
- Parallaxe: Die Formen hinter Glas-Designs (jetzt auch „Glas & Licht“) und eigene Bilder bewegen sich mit der Seite, während gewischt wird – nicht mehr verzögert nach dem Seitenwechsel.
- Übersicht: Farbige Textbausteine tragen eine Kontur in der Textfarbe (weiß bei weißem Text, schwarz bei schwarzem). Uhrzeiten liegen auf einer weichen Kapsel, die bei einem neuen Satz oder einer geänderten Zeit federnd einläuft. Auf unruhigen Hintergründen bekommen alle Wörter einen leisen Schein in der Grundfarbe.
- Dialoge und Blätter: In durchscheinenden Designs liegt die Seite dahinter weichgezeichnet, und das Dialogglas ist milchig – Text liegt nicht mehr scharf auf Text (z. B. „App-Logo ändern?“). System-Dialogfenster zeichnen ihren Hintergrund ab Android 12 weich, wo das Gerät es unterstützt. Die Navigationsleiste ist eine Spur milchiger.
- Neu in den Favoriten-Einstellungen (ganz unten): „Größe der Favoriten-Symbole“ in fünf Stufen für Netzplan, Streckenliste und Übersichtskarten, mit federnder Vorschau.
- Glas-Designs: feiner Farbschimmer in den Glaskanten.

## [1.2.1.8] (140) · 2026-11-30

- Neu: Mattglas – eine app-eigene, echte Unschärfe (ab Android 12). Glas-Designs zeigen ihren Hintergrund weichgezeichnet hinter den Karten; Navigationsleiste und schwebende Reisekarte zeichnen die Seiten darunter weich. So wirken sie milchig wie satiniertes Glas, und Schrift scheint nicht mehr scharf durch. Sparsam: Der Hintergrund wird einmal weichgezeichnet (neu nur, wenn er sich ändert), die Leiste zeichnet nur ihren eigenen Streifen. Ohne Unterstützung (älteres Android) bleibt das geschlossene Milchglas.
- Neue Gruppe „Mattglas“ mit sechs Designs – Morgenschimmer, Gletscherscherben, Frühlingsbänder, Nachtfenster, Glutbänder und Tiefseeglas: klare Kugeln, Bänder und Splitter hinter satiniertem Glas, die beim Blättern federnd mit den Seiten mitziehen und stillstehen, sobald die Seiten ruhen.
- Navigationsleiste: In Glas-Designs ist die Kapsel ein Flüssigtropfen. Er klärt das Mattglas wie Wasser und vergrößert, was darunter liegt; dazu ein dunklerer Rand, eine helle Lichtkante, ein Glanzlicht, das beim Wandern vorausläuft, gebündeltes Licht am unteren Rand und ein weicher Schatten.
- Kapselfarben: eine harmonische Familie je Design. Übersicht behält den Akzent, Suchen und Abfahrten nehmen benachbarte Farben des Designs (sonst den Akzent leicht gedreht), je einen Ton heller und dunkler – keine weiten Farbsprünge mehr.
- Mischpalette neu gestaltet: Die Farbkleckse füllen die Palette bei jeder Anzahl (Wabenraster), sind gleich groß und überlappen nie; die Beschriftungen halten immer denselben Abstand zum Rand; „Überall“ ist ein funkelndes Juwel mit drehendem Farbkranz; Antippen federt.
- Behoben: Die Palette des Zeitstrahls öffnete sich in 1.2.1.7 nicht (Absturz bei elf Farbklecksen).
- Glas-Designs: Karten etwas milchiger.
- App-Logo: Zehn weitere ÖV-Stile stehen zur Auswahl, darunter Bauplan, Prisma und Relief.

## [1.2.1.7] (139) · 2026-11-30

- Neu: „Überall“ – in den Paletten von App-Design, Anzeigetafel und Zeitstrahl ein eigener, schillernder Farbklecks mit Strahlenkranz (abgesetzt von den Farbklecksen und dem Zurücksetzen-Wirbel). Er überträgt die Farben sinnvoll auf die anderen Bereiche: Hintergrund und Akzent eins zu eins, fehlende Farben werden passend ergänzt (zweiter Akzent leicht im Farbkreis gedreht, Flächen einen Hauch zum Text, lesbarer Text zum Hintergrund). Vorher zeigt ein Blatt die Farben und lässt die Bereiche einzeln abwählen; jede Palette bleibt mit ihrem Wirbel zurücksetzbar.
- Reisebegleiter: Die Welle zeichnet keine gestrichelten Linien mehr (die Fußspuren- und Pausenstriche liefen auf manchen Geräten wild). Solange die Fahrt noch nicht läuft, ist sie eine blasse, ruhige Spur; danach füllt sie sich Stück für Stück wie ein Ladebalken.
- Glas-Designs: Die Navigationsleiste ist wieder etwas durchlässiger (Milchglas mit 84 % Deckkraft); angepinnte Karten bleiben geschlossen, damit sich keine Texte überlagern.

## [1.2.1.6] (138) · 2026-11-29

- Reisebegleiter: „Schon früher eingestiegen?“ Fährst du offenbar schon, bevor die angepinnte Fahrt abfährt – mit Fahrzeuggeschwindigkeit weg vom Einstiegshalt, auf deren Strecke oder deutlich näher am Ziel –, fragt die Karte (und der geöffnete Reisebegleiter) nach, statt weiter zum Einsteigen aufzufordern. Genutzt werden auch die ungenaueren Standorte im Zug (bis 250 m), aber nur mit klar größerem Weg als ihre Ungenauigkeit; zwei Meldungen im Abstand von mindestens 15 Sekunden.
- „Ja, ich fahre schon“: Die Fahrt gilt sofort als begonnen, und die App sucht die tatsächlich genommene Verbindung ab deinem Einstiegshalt – auch eine andere Linie –, die jetzt an deiner Position vorbeikommt, und übernimmt sie mit ihren Zeiten. „Nein, ich warte noch“: Der Plan bleibt, für diese Fahrt wird zehn Minuten nicht mehr gefragt.
- Behoben: Bei einer Signallücke konnte eine zu ungenaue letzte Position die Fortschrittsberechnung in eine Endlosschleife schicken.

## [1.2.1.5] (137) · 2026-11-29

- Ortssuche: Die Tastatur verdeckt die Vorschläge nicht mehr. Feld und die ersten drei Vorschläge rücken über die Tastatur – auch wenn sie erst nach den Vorschlägen fertig eingefahren ist oder der Hinweis „Wähle einen Ort …“ dazukommt. Gilt überall (Suchen, Planer, Favoriten, Abfahrten, Anzeigetafel, Ersteinrichtung). Die Vorschlagsliste zeigt immer mindestens drei ganze Einträge und lässt den vierten hervorschauen.
- Verbindungen: Fehlen frühere oder spätere Verbindungen, steht darüber nur noch eine schmale Kapsel („Frühere Verbindungen nicht geladen“) statt eines doppelten, mehrzeiligen Satzes; die ganze Kapsel lädt erneut. Beim erneuten Laden bleibt sie stehen und zeigt das, statt zu verschwinden und wiederzukommen; scheitert es noch einmal, klappt sie nach kurzer Zeit weg (am Rand des Diagramms lässt sich weiter nachladen).
- Planer: Der Aufenthalt hängt als Lasche an der Unterkante der Zwischenstopp-Karte, in deren Farbe sobald gesetzt. Ein Tipp zieht eine Leiste heraus, deren Schieber federnd zur gewählten Dauer springt – antippen oder mit dem Finger darüberstreichen; gegenüber der Lasche lässt sich jede andere Dauer eintippen. Nach einer Schnellwahl klappt die Leiste von selbst zu.
- Planer: Der Umkehrpfeil ist neutral und schlicht – eine feine Linie mit offenen Pfeilspitzen, die sauber in Start- und Zielfeld zeigen (vorher abgeschnitten).
- Streckenkarte: Oben stehen nur noch die Uhrzeiten der nächsten Verbindung. Neue Symbole als Familie mit eigener Form je Rolle: Start ein Ring mit Kern, Zwischenstopp ein weiches Quadrat mit Nummer, Ziel eine auf der Spitze stehende Raute mit Kern; ebenso vor den Feldern.
- Glas-Designs: Was über Inhalt schwebt – angepinnte Karte (auch in der Bubble), Navigationsleiste, schwebende Reisekarte –, ist jetzt geschlossenes Milchglas mit Glanzkante; darunterliegender Text scheint nicht mehr durch.
- App-Baukasten öffnet mit der Seite, die links steht.
- App-Baukasten: Ist die Übersicht ausgeblendet, ruht eine angepinnte Fahrt als flache Karte – so hoch wie die Navigationsleiste – direkt auf der Leiste und schwebt mit ihr als Einheit ein und aus; der Seiteninhalt hält Abstand zu beiden.
- App-Logo: Die vorhandenen ÖV-Varianten sind aufgefrischt, zehn neue Stile kommen hinzu. Beim Update ersetzen passende ÖV-Logos die früheren Zug- und Symbolmotive.

## [1.2.1.4] (136) · 2026-11-29

- Neu: der **App-Baukasten** als eigener Hauptpunkt der Einstellungen zwischen „Modi & Verhalten“ und „Design & Darstellung“. Oben stehen die drei Seiten als kleine Bildschirme: gedrückt halten und ziehen ändert ihre Reihenfolge – auch in der Navigationsleiste –, der Schalter darunter blendet eine Seite aus (eine bleibt immer). Ein Tipp auf eine Seite zeigt ihre Bausteine als Karten, die sich ebenso verschieben und ein- oder ausblenden lassen; die kleinen Bildschirme bauen sich dabei federnd neu auf.
- Bausteine: Übersicht – „Infotext, Fakten & Sprüche“ und „Verbindungen“; Suchen – „Start & Ziel“ (beide Felder mit Karte und Suchknopf), „Datum & Uhrzeit“ (Walzen, Abfahrt/Ankunft, „Jetzt abfahren“), „Favoriten“, „Vorgemerkt“, „Zuletzt gesucht“, „Häufig gesucht“; Abfahrten – „Anzeigetafel“, „Haltestellen in deiner Nähe“, „Andere Haltestelle suchen“. Ausgeblendete Haltestellen in der Nähe werden gar nicht erst abgefragt; ohne „Datum & Uhrzeit“ sucht die App immer ab jetzt.
- Mit nur einer sichtbaren Seite entfällt die Navigationsleiste. Im Planermodus gibt es weiterhin nur die Suche mit Start und Ziel.
- Die Einzel-Schalter „Sprüche & Fakten“ (Übersicht-Design) und „Anzeigetafel ausblenden“ (Anzeigetafel-Design) sind im Baukasten aufgegangen; bisherige Einstellungen werden übernommen.

## [1.2.1.3] (135) · 2026-11-29

- Design-Auswahl neu geordnet: Die Sammlungen stehen in sieben Bereichen mit eigener Überschrift, von schlicht bis prunkvoll – Schlicht & klar, Modern & Material, Kräftig & grafisch, Verspielt & fröhlich, Natur & Handwerk, Retro & Epochen, Prunk & Feste.
- Glas & Licht ist durchgehend Glas: Polarlicht, Prisma und Pfauenfeder waren deckende Flächen und sind jetzt echtes Milchglas, jedes vor einem eigenen Licht – wehende Polarlichtvorhänge, Spektralbänder, ein schimmerndes Pfauenauge. Alle Glas-Designs sind milchiger und durchscheinender, mit Glanzkante oben und Lichtbrechung unten.
- Neue Sammlung „Prunk & Ornament“ mit eigener Bauweise: vergoldete Rahmen, eine feine innere Goldlinie mit verschnörkelten Ecken und eine Rosette im Hintergrund – Spiegelsaal, Marmorpalast, Zellige, Opernloge, Saphir & Silber und „Samt & Messing“.
- Neu: „Himmelsglanz“ (Glas über Himmel, Hügeln und Wasserblasen der späten 2000er), „Alte Bibliothek“ (Eiche, Ochsenblut, Goldprägung) und „Bauhaus“ (Kreis, Quadrat, Dreieck in den Grundfarben).
- Fast gleiche Designs entfernt: Bubblegum, Comic Pop, Wasserlauf, Pistazienpraline, Bambusnacht, Selvedge Denim und drei Kachel-Farben. Wer eines davon nutzte, bekommt automatisch das nächstverwandte. „Kante & Kontrast“ heißt jetzt „Raster & Grundform“, „Kacheln & Farbe“ „Kacheln & große Schrift“, „Bento & Kacheln“ „Bento-Raster“.
- Modi & Verhalten neu sortiert: Planermodus, Minimalismus, Stromsparmodus, Ruhemodus, Schwarz/Weiß. Bedienhinweise, schwebende Reisekarte und „Einen Balken gedrückt halten“ liegen im Unterpunkt „Weitere Einstellungen“, darunter mit Abstand „Sichern & Übertragen“. „Tag & Nacht“ steht jetzt unter Design & Darstellung, zwischen Übersicht-Design und Schrift & Lesbarkeit.
- Schriftauswahl: „Designstandard“ ist immer ein eigener, gerahmter Knopf mit dem „Aa“ der Designschrift und bleibt auch bei gewählter Schrift als Weg zurück erkennbar.

## [1.2.1.2] (134) · 2026-11-28

- Planermodus aufgeräumt: Datum, Uhrzeit, Abfahrt/Ankunft und „Jetzt abfahren“ stehen ganz oben, darunter die Route. Start, Zwischenstopps und Ziel haben eigene Farben aus dem Design (Start grün, Ziel korallenrot, Stopps in der Zweitfarbe) und davor ihr Symbol: ein Punkt im Ring für den Start, nummerierte Punkte für Stopps, ein Tropfen mit Fähnchen für das Ziel. Über einem gewählten Ort steht nur noch „Start“, „Zwischenstopp“ oder „Ziel“. Pfeil und Plus sind schlanker, die Abstände großzügiger.
- Das „x“ im Feld: Solange du tippst, leert es nur den Text. Ist ein Ort gewählt und die Tastatur zu, wird es ein runder Knopf, der das ganze Feld entfernt – auch Start und Ziel: Der erste bzw. letzte Zwischenstopp rückt dann an ihre Stelle. Mit nur Start und Ziel wird das Feld geleert. Der Knopf „Entfernen“ unter Zwischenstopps entfällt.
- Der Knopf „Verbindung suchen“ schwebt im Planermodus unten über der ganzen Seite, direkt über der Navigationsleiste, und ist jederzeit erreichbar; fehlt noch etwas, sagt er, was. Bei geöffneter Tastatur und beim Bearbeiten des Netzplans macht er Platz.
- Streckenkarte neu: Statt Nadeln zeigt sie dieselben Symbole wie die Felder. Die Route baut sich Stück für Stück auf – ein Symbol springt auf und sendet einen Ring aus, ein gestrichelter Bogen in den Farben beider Orte wächst zum nächsten, der erscheint, wenn der Bogen ankommt. Neue Stopps bauen sich ebenso zwischen ihren Nachbarn ein, entfernte schrumpfen weg. Die echte Strecke zeichnet sich hinter einem leuchtenden Kopf ein. Behoben: Eine unterbrochene Animation konnte eine riesige Nadel stehen lassen.
- Netzplan bearbeiten: Die Karte rückt nach oben, sobald „Abfahrt/Ankunft“ aus dem Bild ist, ohne Pause dazwischen; beim Schließen gleiten beide ineinander.
- Behoben: Nach dem Tauschen von Start und Ziel blitzte oben links auf der Karte kurz eine Nadel auf.
- Behoben: Nach dem Verlassen des Planermodus ließ sich der GPS-Standort als Start nicht mehr einschalten (der Schalter sprang zurück), bis die App neu gestartet wurde.

## [1.2.1.1] (133) · 2026-11-28

- Planermodus mit Zwischenstopps: Zwischen Start und Ziel sitzt mittig ein Plus. Ein Tipp lässt dort ein neues Feld für einen Zwischenstopp herauswachsen, zwischen allen Feldern gibt es wieder ein Plus, bis zu vier Stopps. Unter jedem Zwischenstopp legt eine kleine Uhr den Aufenthalt fest: schnelle Auswahl von 5 bis 120 Minuten oder eine eigene Minutenzahl. „Entfernen“ nimmt den Stopp wieder heraus.
- Jedes Feld lässt sich gedrückt halten und nach oben oder unten an eine neue Stelle ziehen; die anderen weichen federnd aus. Was oben landet, ist der Start, was unten landet, das Ziel. Mit TalkBack geht das über „Nach oben/unten verschieben“.
- Der Knopf „Wechseln“ zwischen den Feldern ist einem Pfeil am rechten Rand gewichen, der auf Start und Ziel zeigt. Ein Tipp dreht die Route um: Die Felder kreisen an ihren neuen Platz, Zwischenstopps in umgekehrter Reihenfolge.
- Bei zwei oder mehr Stopps bietet „Stopps in Fahrtrichtung ordnen“ eine kürzere Reihenfolge an. Rundwege (Start gleich Ziel über einen Stopp) lassen sich jetzt suchen.
- Streckenkarte: Statt nur des Ziels zeigt die Karte alle Orte als Nadeln, die beim Hinzufügen eingeschlagen werden, verbunden mit einer gestrichelten Luftlinie. Ist die Route vollständig, wird die echte Strecke der nächsten Verbindung vom Start zum Ziel eingezeichnet: Fahrten in Linienfarbe, Fußwege gepunktet, mit Abfahrt und Ankunft. Die Karte gleitet dabei zum passenden Ausschnitt. Dafür gibt es eine einzelne Abfrage, erst wenn die Route 1,5 Sekunden unverändert ist.

## [1.2.1.0] (132) · 2026-11-28

- Ortsvorschläge: Orte, die du schon gesucht hast, stehen oben, sobald deine Eingabe zu ihnen passt – direkt nach den Favoriten, schon bevor eine Online-Antwort da ist, und sie bleiben dort, wenn sie eintrifft. Was du öfter suchst, steht weiter vorn; ein Treffer im Namen zählt vor einem Treffer nur über die Stadt. Ein kleines Uhr-Abzeichen am Symbol zeigt sie an, TalkBack sagt „bereits gesucht“. Nur eindeutige Treffer rücken vor, ein Tippfehler nicht. Dieselbe Adresse aus zwei Quellen erscheint nur einmal.
- Die neue Treffergruppe „Bereits gesucht“ lässt sich unter Einstellungen → Fahrt & Navigation → Reihenfolge der Suchtreffer wie die anderen verschieben; eine bisher gespeicherte Reihenfolge bekommt sie direkt nach den Favoriten.
- Ein GPS-Standort oder Kartenpunkt aus früheren Suchen wird nicht mehr als Ort vorgeschlagen (etwa ein veraltetes „Aktueller Standort“).

## [1.2.0.11] (131) · 2026-11-28

- Gemerkter Fahrplan: Öpen-V merkt sich die Sollzeiten der Abfahrten und Verbindungen, die du lädst, und baut daraus nach und nach einen eigenen Fahrplan auf dem Gerät auf. Ohne Internet erscheinen sie als „Gemerkt aus deinen Abfragen“ bzw. „… Suchen · ohne Echtzeit“, auch an Haltestellen außerhalb des VRR-Sollfahrplans. Gemerkt wird nur, was ohnehin geladen wurde – es gibt keinen zusätzlichen Abruf. Eine Abfahrt erscheint erst, wenn sie an zwei Tagen derselben Art (Werktag, Samstag, Sonn- und Feiertag) geladen wurde; fehlt sie zweimal, fällt sie heraus. Gleise nur, wenn sie stets gleich waren. Nach sechs Wochen ohne Bestätigung tritt ein Eintrag zurück, nach vier Monaten wird er gelöscht, zum Fahrplanwechsel im Dezember beginnt es neu. Ein GPS-Standort wird nur als Haltestelle und Länge des Fußwegs gemerkt. Abschalten und Löschen unter Info & Hilfe → Dienste & Daten → „Fahrpläne merken“. Der VRR-Sollfahrplan bleibt zusätzlich erhalten.
- Start und Ziel tauschen klappt auch mit GPS-Start immer: Eine ungenaue oder bis 30 Minuten alte Position wird ebenfalls zum Ziel („Ungefährer Standort um 09:41 Uhr“); bei einer älteren Position wartet die App kurz auf eine neuere. Bisher war nach zehn Sekunden Schluss, sobald die Position nicht auf 50 m genau und jünger als fünf Minuten war.
- „Jetzt abfahren“: Jede Walze dreht nur so weit zurück, wie sie verstellt wurde. Unveränderte Minuten wackeln nur leicht wie ein Uhrwerk und so lange, bis Stunden und Tag angekommen sind.
- Das Feld „Jetzt abfahren“ wirft einen Schlagschatten im Stil des Designs (hart und versetzt bei Neo-Brutalismus und 8-Bit, knapp bei flachen Designs, sonst weich, bei Knete und organischen Formen getönt). Es fließt beim Öffnen wie ein Tropfen heraus, gibt beim Drücken wie eine Taste nach und hat einen feinen Lichtverlauf.

## [1.2.0.10] (130) · 2026-11-27

- Datum- und Uhrzeitwalzen: Die Ziffern stehen genau in der Mitte der Linse, in jeder Schrift. Bisher wurden sie mit einem festen Anteil der Schriftgröße gesetzt, was bei Schriften mit großem Zeilenraum wie Fredoka oder Baloo („Weltraumgelee“) sichtbar zu tief saß. Jetzt wird die Mitte an den tatsächlich gezeichneten Ziffern gemessen.
- Jede Design-Familie hat ihre eigene Walze: Material mit tonaler, flüssiger Linse; Glas mit Mattglasscheibe, Spiegelung und Leuchten dahinter; Lichtkante mit Verlaufsrand, der sich mit der Walze dreht; Soft UI als eingedrückte Mulde; Knete prall und federnd beim Einrasten; Neo-Brutalismus als Farbblock mit Tintenrand und hartem Schatten, der beim Einrasten stempelt; Swiss mit Akzentlinie, Editorial mit Doppellinie; Linien-UI mit Skala am Rand; Kacheln, Bento und Farbblöcke als klare Fläche; Tonal mit Tonstufen; Japandi mit einem Pinselstrich; Organisch als atmender Kiesel; E-Ink invertiert; Chrom poliert; Papier geschichtet; Stoff mit Naht; 8-Bit mit Pixelstufen in den eigenen Farben statt schwarzem Display.
- Butterweicher: Ein Wert wechselt seine Farbe genau dort, wo er die Linse kreuzt, und wächst stufenlos zur Mitte hin. Schnelle Drehungen ziehen eine feine Spur. Ein Schwung rollt weich aus und kommt ohne Nachfedern zum Stehen. Jeder durchlaufene Wert tickt spürbar, die Überträge zwischen Minute, Stunde und Tag laufen ruhiger.

## [1.2.0.9] (129) · 2026-11-27

- Persönlicher Fahrplan: Für deine eigenen Haltestellen – Favoriten, Abfahrtsliste, gewählter Start und in den letzten 30 Tagen gesuchte Orte, höchstens 24 – hält die App einen Auszug des VRR-Sollfahrplans. Ihre Abfahrten erscheinen sofort beim Öffnen, noch bevor die Live-Antwort da ist, und bleiben auch ohne Internet sichtbar: zuerst die letzten Live-Zeilen, die noch bevorstehen, danach der Sollfahrplan, jede Zeile ohne Echtzeit als „Nur Fahrplan“ gekennzeichnet. Die Live-Abfrage läuft weiter wie bisher und ersetzt die geplanten Zeiten, sobald sie antwortet. Gilt auch für Abfahrtstafel und Widget („Offline · Sollfahrplan“).
- Direktfahrten aus dem Sollfahrplan gibt es nur noch zwischen eigenen Haltestellen. Für andere Orte wäre die Liste unvollständig gewesen.
- Speicher: Statt des ganzen VRR-Fahrplans (rund 29 MB entpackt) bleibt nur dieser Auszug auf dem Gerät (meist unter 4 MB, höchstens 8 MB). Der vollständige Index wird nur zum Aufbau kurz entpackt und gleich wieder gelöscht. Eine Haltestelle, die nicht mehr dazugehört, etwa ein seit 30 Tagen nicht mehr gesuchter Ort, fällt beim nächsten Aufbau heraus. Gebaut wird nur, wenn sich die Haltestellen ändern.

## [1.2.0.8] (128) · 2026-11-27

- Nach dem Tauschen von Start und Ziel sucht „Verbindung suchen“ wieder vom angezeigten Start. Bisher verglich der Suchknopf das neue Ziel mit dem Start vor dem Tausch und meldete fälschlich „Start und Ziel sind gleich“; ein danach im Startfeld gewählter Ort wurde nicht verwendet. Ursache: Der Knopf hielt seine Aktion aus einer früheren Darstellung der Seite fest.
- Nach dem Schließen eines Zeitstrahls wechseln „Übersicht“, „Suchen“ und „Abfahrten“ wieder per Tipp.
- Der Wellenbalken markiert Fortschritt und verbleibende Strecke durchgehend, auch beim Umstieg.
- Wiederholte Suchen verwenden gespeicherte Fahrten. Bekannte Direktfahrten können aus dem lokalen VRR-Sollfahrplan kommen. Der Abfahrtsmonitor ergänzt verfügbare Echtzeitdaten.

## [1.2.0.7] (127) · 2026-11-26

- Start und Ziel tauschen in einer einzigen Bewegung: Beide Felder verwandeln sich unterwegs stufenlos in die Form ihres neuen Platzes – Ecken, Füllung und Rand, Schriftgröße und -stärke, das Orts- bzw. GPS-Symbol, „Ab“ und Pfeil des Startfelds, das Löschen-Kreuz und die Beschriftung „Ziel, Adresse oder Haltestelle“ blenden auf dem Weg über. Sie fliegen auf leichten Bögen aneinander vorbei, das aufsteigende Feld darüber mit einem weichen Schatten, und liegen am Ende deckungsgleich auf den echten Feldern, die darunter einblenden. Bisher behielten die Felder unterwegs ihre alte Form und wechselten Rahmen und Beschriftung erst beim Ankommen mit einem Ruck.
- Rotationswalzen passen sich dem Design an: Linse, Walzen und Gehäuse übernehmen dessen Eckenform (eckig, abgeschrägt, Pixel, rund …); flache Designs bekommen eine flache Linse ohne Schatten und Verlauf. Zählwerk (Retro) und Display sind jetzt selbst der Rahmen der Zeitwahl statt eines Kastens im Kasten, und „Jetzt abfahren“ wächst beim Zählwerk aus demselben Bakelit mit Messingschrift.
- Neue Design-Gruppe „Kacheln & Farbe“: neun bunte, eckige und minimale Designs – flache Kachelflächen ohne Schatten und Muster, rechte Winkel, große leichte Überschriften, kräftige Akzentfarben (Kobalt, Magenta, Smaragd, Petrol, Karmin, Anthrazit, Weiß, Limette, Signalorange); die Zeitwahl wählt dort mit einer vollfarbigen Kachel.
- Bei der Ersteinrichtung folgt „Standard“ der Hell-/Dunkeleinstellung von Android. „Seeglas“ bringt als zweite Auswahl helles, mattes Türkisglas.
- Bei aktueller Uhrzeit werden beide Punkte gemeinsam kleiner, verschwinden und wachsen wieder. Ein Zyklus dauert vier Sekunden. Bei gewählter Zeit, reduzierter Bewegung oder beim Drehen bleiben sie sichtbar.

## [1.2.0.6] (126) · 2026-11-26

- Tauschen-Knopf: Der Pfeil bleibt nach dem Tauschen in seinem Kreis. Ursache: Beim Zeichnen meinte „Mitte“ die ganze Zeichenfläche statt des eingerückten Pfeils; die halbe Drehung spiegelte ihn um den falschen Punkt nach unten rechts.
- Der Kreis hinter dem Pfeil ist jetzt flüssig: Ein Tipp drückt ihn von oben flach, beim Drehen schieben die vorbeistreichenden Pfeilspitzen ihn nach außen, an den anderen Stellen zieht er sich zusammen (sein Volumen bleibt), danach schwingt er nach und kommt zur Ruhe. Berechnet als kleine Physik (Rand mit Federn, Oberflächenspannung, Volumen), nicht als aufgesetzte Maße.
- Rotationsrollen neu gestaltet:
  - Modern: die Auswahl als schwebende Glaslinse mit Licht oben und Schatten unten; sie ist flüssig – beim Drehen dehnt sie sich in Drehrichtung, bleibt etwas zurück und schwingt beim Einrasten nach. Der eingerastete Wert springt kurz auf, ferne Werte werden auf der Walze auch schmaler.
  - Retro: ein echtes Zählwerk – Bakelitgehäuse mit Messingeinlage und vier Messingschrauben, elfenbeinfarbene Walzen mit tiefem Zylinderlicht, gezahnte Seitenräder, die sich mitdrehen, ein Messingfenster mit Schattenwurf, Glas mit Lichtreflex und Messingnieten als Doppelpunkt; jedes Einrasten ruckt wie eine Mechanik.
  - Display (Neon, Terminal, 8-Bit, Synthwave): schwarzes Glas mit Punktraster und leuchtendem Rand, unbeleuchtete „88“-Segmente hinter den Ziffern, leuchtende Ziffern mit Nachglühen, das beim Einrasten aufblitzt, Bildröhren-Vignette, Rasterlinien, leuchtende Schienen und Doppelpunkt; Synthwave mit Farbsaum.

## [1.2.0.5] (125) · 2026-11-26

- Angepinnte Karte zeigt nur noch, was gerade zählt. In der Bahn: wo und wann du ankommst und wie viele Halte es noch sind – Linie und Ankunftsgleis wiederholt sie nicht mehr, die Anschlussfahrt wartet in einer ruhigen Zeile („Weiter mit U49 um 07:18 · 5 Min. Umstieg“). Kurz vor dem Umstieg (zwei Halte oder vier Minuten vorher) rückt der Anschluss mit Gleis, Richtung und Abfahrt nach vorn, das Aussteigen schrumpft auf eine Zeile mit Ankunftsgleis. Beim Warten zählen Linie, Richtung, Gleis und die Minuten bis zur Abfahrt; auf der letzten Fahrt heißt es kurz vor dem Ziel „Gleich aussteigen“, ein Fußweg danach steht dabei. Wechsel zwischen diesen Ansichten blenden weich über, die Kartenhöhe gleitet.
- Kein Flackern mehr zwischen „07:13“ und „ca. 07:16 +3 Min.“: Die eigene GPS-Schätzung wurde bei jeder Messung neu gegen die Prognose des Fahrplandienstes gestellt; die Schwelle hängt zusätzlich von der GPS-Genauigkeit ab, die im Zug stark schwankt. Jetzt entscheidet die App mit Gedächtnis: Sie wechselt erst bei klarer Abweichung zur eigenen Schätzung, folgt ihr in Minutenschritten und kehrt erst bei klarer Übereinstimmung zur Prognose zurück. Karte, Benachrichtigung und Bubble zeigen denselben Stand.
- Die Uhrzeit steht in einer eigenen Spalte („an“, „ca. an“, „ab“ darüber, Verspätung darunter); ein „ca.“ oder „+3 Min.“ bricht den Ort nicht mehr um.
- Seite „Unterwegs“: „Dein weiterer Weg“ listet nur noch Fahrten, die oben nicht schon stehen; die Verlässlichkeit erscheint nur, wenn sie warnt; „Wie fährt die S2?“ fragt erst gegen Ende der Fahrt (dann weißt du es) statt direkt nach dem Einsteigen.

## [1.2.0.4] (124) · 2026-11-26

- Tagesrolle aufgeräumt: Wochentag und Datum stehen jetzt in einer Zeile („Di. 01.12.“, die ersten beiden Tage „Heute“ und „Morgen“), die Linse ist so hoch wie bei Stunde und Minute. Bei großer Systemschrift liefen die beiden Zeilen bisher in die Nachbartage und die Linse stand höher als die anderen. Alle Werte einer Rolle haben eine gemeinsame, passende Größe; die Ziffern wachsen mit der Systemschrift nur so weit, wie die Walze Platz hat. Die Ziffern sitzen optisch mittig in der Linse; der gewählte Wochentag trägt die Akzentfarbe, auf den Retro-Zählwerken ist der Sonntag rot wie auf einem Abreißkalender.
- „Jetzt abfahren“ zeigt wieder die Uhr mit der aktuellen Uhrzeit (sie wächst mit der Schrift). Beim Tippen dreht ihr Minutenzeiger eine Runde zurück, während die Rollen zurückspulen.
- „Abfahrt | Ankunft“ wird von „Jetzt abfahren“ nicht mehr gestaucht: Die Umschaltung behält ihre natürliche Breite, der Jetzt-Bereich nimmt den Platz daneben und bricht seinen Text notfalls in zwei Zeilen um.
- Angepinnte Fahrt: Die Welle läuft jetzt über die ganze Breite und lebt – sie atmet, plustert sich auf und zieht sich zusammen, Wellenberge wandern an ihr entlang; Tempo, Dicke und Farbe folgen der Situation (ruhig beim Warten, pochend rot beim Einsteigen, langsam grün bei pünktlicher Fahrt, unruhig bei Verspätung, in Schritten zu Fuß, flach auslaufend am Ziel). Alle zehn Sekunden und bei jeder Änderung zeigt sie kurz den Fortschritt: Ein Lichtschimmer läuft bis zur aktuellen Stelle, dort landet ein Punkt, der Rest tritt kurz zurück. Bisher war sie zu Fahrtbeginn nur ein Punkt auf einer flachen Linie. Mit „Bewegung reduzieren“ steht die Welle still und zeigt den Fortschritt dauerhaft.
- Angepinnter Zeitstrahl: Lange Haltestellennamen werden zuerst etwas kleiner und brechen sonst nur zwischen Wörtern oder nach „-“ und „/“ um – nicht mehr „Westfalenpar|k“ oder „DO-Wischling|en S“.
- „Dein weiterer Weg“: Die Strecken wurden bei großer Schrift und wenig Platz winzig klein; die Liste behält jetzt ihre Schriftgröße und wird unten abgeschnitten.
- Favoriten-Einstellungen aus dem Netzplan: Das Blatt reicht wieder bis kurz über den unteren Rand. Es hielt den Platz der ausgeblendeten Navigationsleiste frei, unten blieb ein breiter dunkler Streifen.
- Der Doppelpunkt zwischen Stunde und Minute blinkt jetzt nur noch in der Zeichenebene; die Rollen werden nicht mehr jede Sekunde neu aufgebaut (spart Energie).

## [1.2.0.3] (123) · 2026-11-26

- Neu: Rotationsrollen für Datum und Uhrzeit unter „Suchen“. Eine Rolle für den Tag (Wochentag und Datum auf dem Ziffernblatt, nach oben gedreht kommen die nächsten Tage), je eine für Stunde und Minute. Sie drehen wie Walzen, rasten mit spürbarem Ticken und einer Feder ein, nehmen beim Loslassen etwas Schwung mit und tragen über wie ein Kilometerzähler (nach :59 dreht die Stunde weiter, nach 23 Uhr der Tag). Ein Tipp auf die Tagesrolle drückt sie wie einen Knopf hinein und öffnet den Kalender, ein Tipp auf die Uhrzeit die Eingabe per Tastatur. Solange „jetzt“ gilt, laufen die Rollen mit der Uhr und der Doppelpunkt blinkt.
- Die Rollen tragen das Design: moderne Walzen mit Linse in Material-Designs, cremefarbene Zählwerkrollen mit Riffelung und Messingfenster in den Retro-Designs, leuchtende Ziffern mit Rasterlinien in Neon-, Terminal- und 8-Bit-Designs (auch Synthwave).
- „Jetzt abfahren“ springt wie bisher aus dem Rahmen, trägt die Optik der Rollen und ein Rückspul-Symbol; ein Tipp lässt alle Rollen sichtbar auf die aktuelle Zeit zurückspulen.
- Angepinnte Fahrt: Der Wellen-Fortschritt ist zurück und lebt mit der Situation – ruhig atmend vor dem Einstieg, dick, rot und pochend beim Einsteigen, dünn, grün und langsam bei pünktlicher Fahrt, orange und unruhiger bei Verspätung, in Schritten beim Gehen, orange-rot bei knappem Umstieg, gezackt und flackernd bei einer Störung, gestrichelt in der Pause; zum Ziel hin wird er ruhig. Jeder Wechsel federt, der Punkt an der Spitze landet mit einem kleinen Hüpfer. Bisher war die Welle vor der Abfahrt flach.

## [1.2.0.2] (122) · 2026-11-26

- Behoben: „Suchen“ reagierte ab und zu nicht. Ursache: Seit die Kapsel der Navigationsleiste gezogen werden kann, zählte ein Tipp, bei dem der Finger nur ein paar Pixel zur Seite rutschte, als Ziehen – die Kapsel federte zurück, der Tab wechselte nicht. Ein solcher Tipp öffnet jetzt den Tab, auf dem er begann.
- Behoben: Nach „Tauschen“ und „Aktueller Standort“ hieß es oft „Start und Ziel sind gleich“. Ursache: Hatte ein Favorit ein Zeitfenster für „Standort nach Zeit“ (auch aus der früheren Funktion „Zeitlich ausblenden“), stand er als Start ein, sobald der letzte GPS-Standort ein paar Minuten alt war – beim Tauschen wurde er so zum Ziel. Mit eingeschaltetem Standort gilt jetzt immer der gemessene Standort; Tauschen misst ihn notfalls zuerst.
- Angepinnte Ansicht: keine Laufschrift mehr. Lange Texte nehmen eine zweite Zeile, die Karte springt danach nicht zurück.
- Suchen: Der Start heißt „Ab …“ mit GPS- oder Ortssymbol und ist farbig, solange er fehlt. Der Tauschen-Knopf ist immer sichtbar (rund hinterlegt); ohne Ziel erklärt er, was zu tun ist.
- Alternativen unterwegs: Jede Karte nennt zuerst Linie und Abfahrt („Bus 310 ab 08:22“), dann Ankunft, den knappsten Umstieg („Nur 2 Min. zum Umsteigen“) und die Verlässlichkeit in Worten – auch für TalkBack. Bei großer Schrift steht eine Karte pro Zeile.
- Uhrzeiten in Ortszeit: Abfahrten und Ankünfte erscheinen immer in deutscher Ortszeit; ist das Handy auf eine andere Zeitzone gestellt, steht „Ortszeit Deutschland · Mi., 25.11.“ dabei.
- Offline-Suche: „Duesseldorf“, „Koeln“, Tippfehler wie „Hauptbanhof“ sowie „central station“, „main station“ und „airport“ werden verstanden.
- Fehlermeldungen: „Fahrplan gerade nicht erreichbar“ ist klar von „keine Fahrt zu dieser Zeit“ getrennt; die Meldung sagt, dass deine Suche für „Erneut suchen“ erhalten bleibt.
- Gleisänderung: Meldet der Fahrplandienst ein anderes Gleis, sagt die angepinnte Karte „jetzt Gleis 5 statt 3“ – fett, rot hinterlegt, mit kurzem Aufleuchten.
- Netzplan: „Rückgängig“ nennt beide Orte der gelöschten Linie und bleibt so lange, wie Android es für Bedienhilfen empfiehlt (mindestens 6 Sekunden).
- Barrierefreiheit und Datenschutz: TalkBack nennt die Favoritenfarben beim Namen; der Wetter-Hinweis (Open-Meteo erhält den Zielort) erscheint direkt beim Einschalten; vor dem Ersetzen einer Sicherung heißt der Knopf „Aktuelle Daten zuerst sichern“.

## [1.2.0.1] (121) · 2026-11-25

- Ersteinrichtung neu: Der Startbildschirm stellt „App einrichten“ in den Mittelpunkt, darüber gleitet ein kleiner Zug von Halt zu Halt. „Direkt eine Verbindung suchen“ und „Sicherung importieren“ bleiben als kleine Auswege darunter; im Ablauf selbst gibt es keinen Import mehr. Jeder Schritt hat jetzt einen „Weiter“-Knopf, der auch bei großer Schrift nicht mehr aus der Zeile gedrängt wird; „Überspringen“ erscheint nur noch, wo „Weiter“ auf eine Auswahl wartet. Kein Wort bricht mehr mitten in zwei Zeilen (bisher „Verbindunge-n“, „Übersprin-gen“): Freigaben stehen als Karten mit eigenem Knopf darunter, Beschriftungen passen sich an. Der Fortschritt oben ist jetzt ein kleiner Zeitstrahl: Ein Zug aus dem Netzplan fährt federnd von Haltestelle zu Haltestelle, erreichte Haltestellen füllen sich, und seine Farbe gleitet fließend von der Farbe einer Haltestelle zur nächsten.
- Ersteinrichtung, Startpunkt: Ohne Standortfreigabe folgt ein Schritt, in dem du einen festen Startpunkt wählst (überspringbar). Deine Suchen beginnen dann dort – die App funktioniert sofort, auch ganz ohne Berechtigungen.
- Ersteinrichtung, Modi: Ein eigener Schritt für Schwarz/Weiß, Minimalismus, Ruhemodus und Planermodus, jeweils mit seinem animierten Bild wie unter „Modi & Verhalten“.
- Farbwahl: Beim Ziehen über das Farbfeld flackerte das ganze Blatt. Ursache: Der Farbname wechselte zwischen einer und zwei Zeilen („Türkis“, „Dunkles Türkis“), dadurch sprang die Höhe. Der Name bleibt jetzt einzeilig und wird bei Bedarf etwas kleiner.
- Suchen: Beim Wechsel von „Übersicht“ zu „Suchen“ zog sich „Abfahrt | Ankunft“ beim Einrasten sichtbar zusammen. Bei großer Systemschrift stand der Schalter genau an seiner Grenze neben dem immer freigehaltenen Platz für „Jetzt abfahren“. Dieser Platz wird jetzt nur noch frei gemacht, solange die Fläche ausgeklappt ist; der Schalter weicht dann weich zur Seite.
- Verlässlichkeit: Ein Anschluss, der laut Prognose schon vor der Ankunft des Zubringers abfährt, bekam dieselbe Bestnote wie ein pünktlicher. Ursache: Hatte der Zubringer nur eine Abfahrtsprognose, wurde die daraus übertragene Ankunftsverspätung als „pünktlich“ gelesen. Übertragene Verspätungen zählen jetzt, frühe Abfahrten verkürzen die Umstiegszeit, und ein laut Prognose unerreichbarer Anschluss gilt als „sehr unsicher“.
- Einstellungssuche: Sie findet jetzt jedes Wort, das auf einer Einstellungsseite steht – auch in Beschreibungen und zusammengesetzten Wörtern. „Fuß“ findet zum Beispiel die Fußabdrücke im Balkendiagramm ebenso wie das Gehtempo. Lange Treffer zeigen den passenden Ausschnitt.
- Versionen: Kleine Folgeversionen zählen ab jetzt in einer vierten Stelle (1.2.0.1, 1.2.0.2, …).

## [1.2.0] (120) · 2026-11-25

- Zwischenstopps: Orte abseits des direkten Wegs funktionieren jetzt. Bisher wurde ein Zwischenstopp abgelehnt, sobald er hinter dem Start oder hinter dem Ziel lag („würde eine Rückfahrt erfordern“), etwa Düsseldorf auf dem Weg von Dortmund nach Herne – auch, wenn es nur ein einziger Stopp war. Ein solcher Umweg ist gewollt: Öpen-V plant ihn ein (in der optimierten Reihenfolge am Anfang bzw. am Ende) und sagt nur ruhig, dass der Ort nicht auf dem direkten Weg liegt.
- Zwischenstopps, Dialog: Das Suchfeld ist in jedem Design sichtbar (feiner Rahmen, auch in dunklen und Monospace-Designs), seine Vorschläge liegen über den Knöpfen statt darunter, der Inhalt blendet unter dem Titel und über den Knöpfen weich aus, statt abgeschnitten zu wirken. Der Aufenthalt rastet in 5-Minuten-Schritten ein und zeigt ganze Minuten (keine „29,0 Min“ mehr, kein überlaufendes Feld).
- Farbwahl auf einer Seite: Beim Mischen steht alles ohne Scrollen auf dem Bildschirm – ein kleineres Farbfeld, darunter Farbton, eine Reihe „Heller und dunkler“ und eine Reihe „Passt dazu“ (mit Akzent und zuletzt gewählten Farben). Der Hex-Code steht direkt in der Vorschau und lässt sich dort bearbeiten. Ein gewählter Vorschlag lässt die Markierungen im Feld und auf dem Regenbogen federnd an ihren Platz springen, die Vorschau gleitet in die neue Farbe, der gewählte Vorschlag wird mit einer Feder etwas größer. Auch die Auswahl-Seite scrollt nicht mehr; auf sehr kleinen Bildschirmen wird sie als Ganzes etwas verkleinert. Bisher war unter dem Farbton alles abgeschnitten und ließ sich nicht erreichen.
- Darstellung im Diagramm: Die Farbknöpfe der Uhrzeitlinie („Akzent“, „Zweitfarbe“, „Textfarbe“) und die Wege der Fußabdrücke brechen in die nächste Zeile um, statt „Textfarbe“ Buchstabe für Buchstabe untereinander zu quetschen. Die Navigationsleiste tritt auf dieser Seite zur Seite und verdeckt keine Kacheln mehr.

## [1.1.9] (119) · 2026-11-24

- Netzplan, Linien löschen: Im Bearbeitungsmodus lässt sich eine Verbindungslinie gedrückt halten. Sie zittert erst immer stärker und zerspringt dann wie Konfetti in ihrer Farbe; die Linie ist gelöscht. „Rückgängig“ unter dem Plan bringt sie zurück. Ein kurzer Tipp öffnet wie bisher das Linienmenü; mit „Bewegung reduzieren“ verschwindet die Linie ohne Konfetti.
- Netzplan, Kreuzungen: Wo sich zwei Linien kreuzen, liegt eine oben. Züge der unteren Linie fahren jetzt sichtbar unter ihr hindurch, statt über sie hinweg. Würden sich zwei Züge an einer Kreuzung treffen, bremst der, der später ankäme, sanft ab und beschleunigt wieder, sobald der andere durch ist.
- Netzplan, Fortschrittszug: Eine angepinnte Fahrt zwischen zwei Favoriten wird zuverlässiger erkannt. Bisher fehlte der Zug, wenn die Fahrt am eigenen Standort begann, der nur wenige Dutzend Meter von der gespeicherten Adresse („Zuhause“) entfernt lag, oder wenn ein Bahnhof ohne Ortsnamen gespeichert war („Hauptbahnhof“ statt „Dortmund Hbf“). Für den Netzplan gelten Adressen und der eigene Standort jetzt im Umkreis von 250 Metern als derselbe Ort, Bahnhöfe auch mit nahem Gleis oder ohne Ortsnamen; Suche und Zeitstrahl bleiben bei ihrer genauen Zuordnung.

## [1.1.8] (118) · 2026-11-24

- Behoben: Ein Tipp auf „Suchen“ landete nach kurzer Pause auf „Abfahrten“, und von „Abfahrten“ aus schien „Suchen“ gar nicht zu reagieren. Ursache war das Verhalten der verwendeten Compose-Version: Bat ein Element auf einer Seite darum, ins Bild geholt zu werden (etwa beim Fokus), rastete die Seitenleiste eine ganze Seite weiter. Solche Anfragen enden jetzt an der jeweiligen Seite; die Seiten wechseln nur noch durch Wischen oder einen Tab. Außerdem führt die Suche „Ziel ändern“ und „Start wählen“ nur noch einmal aus, statt bei jeder Rückkehr auf die Seite erneut den Fokus zu setzen, und ein Tab gilt nur dann als bereits geöffnet, wenn seine Seite tatsächlich dort steht.
- Abfahrt/Ankunft wie ein Kippschalter: Die Kapsel lässt sich mit dem Finger ziehen. Sie neigt sich erst etwas mit, rastet hinter der Mitte spürbar auf die andere Seite um und federt beim Loslassen in ihre Raste. Antippen funktioniert wie bisher.
- Navigationsleiste: Auch die Kapsel unten lässt sich ziehen. Sie rastet mit einem kurzen Ticken in jeden Tab ein, die Seiten folgen; ein schneller Wisch springt eine Raste weiter.

## [1.1.7] (117) · 2026-11-24

- Andere Verbindungen am Umstieg: Steht die angepinnte Reise an einem Bahnhof – vor dem Einsteigen, auf dem Weg dorthin oder kurz vor einem Umstieg –, zeigt die Reisekarte unten bis zu drei andere erreichbare Verbindungen. Jeder Knopf nennt die neue Ankunftszeit, die Umstiege und die geschätzte Verlässlichkeit. Antippen öffnet eine kurze Rückfrage mit „Ankunft 16:39 statt 16:33“ und der kompakten Zusammenfassung der ganzen neuen Verbindung; erst „Wechseln“ ersetzt die laufende Reisebegleitung. Die Verbindungen stammen aus der Alternativsuche, die die Reisebegleitung ohnehin regelmäßig ausführt – es entstehen keine zusätzlichen Abfragen. Angeboten werden nur Verbindungen, die höchstens drei Minuten alt sind und noch erreichbar sind.
- Verlässlichkeit (Grundgerüst): Öpen-V schätzt, wie sicher eine Verbindung wie geplant klappt – ob alle Fahrten fahren, jeder Umstieg hält und die Ankunft im Rahmen bleibt. Grundlage sind veröffentlichte Pünktlichkeitswerte je Verkehrsmittel (Fern- und Regionalverkehr, S-Bahn, Stadtbahn, Bus), Berufsverkehr, Wochenende, Nacht und Jahreszeit, die Umstiegszeit abzüglich Fußweg und – wo vorhanden – die Echtzeitprognose. Angezeigt werden fünf Stufen von „Sehr sicher“ bis „Sehr unsicher“ als kleine Balken: auf der Unterwegs-Seite und auf den Knöpfen für andere Verbindungen. Es ist eine begründete Schätzung, keine Messung; die Suche selbst bleibt unverändert. Recherche, Modell und Grenzen: docs/reliability.md.
- Eigene Rückmeldung: Auf der Unterwegs-Seite fragt eine ruhige Zeile „Wie fährt die RE1?“ mit „Pünktlich“ und „Verspätet“. Jede Fahrt zählt einmal; ab drei Rückmeldungen passt Öpen-V die Einschätzung für diese Linie (sonst für das Verkehrsmittel) zur jeweiligen Tageszeit an. Die Angaben bleiben auf dem Gerät, gehören nicht zu Sicherungen und lassen sich unter „Dienste“ löschen.

## [1.1.6] (116) · 2026-11-24

- Unterwegs übernimmt die Reise die Übersicht: Sobald der erste Abschnitt einer angepinnten Verbindung begonnen hat, löst sich die Karte aus der Liste und füllt mit einer federnden Bewegung die ganze Seite zwischen Kopfzeile und Navigationsleiste – fest, ohne Scrollen. Die übrigen Inhalte der Übersicht treten so lange zurück; in der Navigationsleiste heißt der Reiter „Unterwegs“ und zeigt ein Navigationssymbol. Ist die Reise vorbei, abgelöst oder schwebt sie als Bubble, kehrt die Übersicht ebenso federnd zurück. Auf der Seite steht unter dem aktuellen Schritt der weitere Weg (Linie, von → nach, Zeiten, Fußwege).
- Angepinnte Karte ohne Doppelungen: Der Schritt im Blick steht einmal mit Verb, Ort und Zeit („Aussteigen · Bochum Hbf · 15:42“); Linie, Ankunftsgleis und verbleibende Halte stehen ruhig darunter. Nach einem Umstieg folgt ein eigener Block „Weiter mit U35“ mit Richtung, hervorgehobenem Abfahrtsgleis, Abfahrtszeit und Umstiegszeit bzw. „Umstieg knapp“. Die Ankunft am Ziel erscheint nur einmal und rot, wenn sie sich verspätet. Bisher standen Umstiegshalt, Gleis und Ziel bis zu viermal auf der Karte.
- Kompaktansicht der angepinnten Reise: „Minimieren“ zeigt jetzt dieselbe kompakte Zusammenfassung wie beim normalen Zeitstrahl, und die Navigationsleiste taucht dabei nach unten ab.
- Wegkarte am Umstieg: Fehlt ein Fußweg in der Verbindung, fragt Öpen-V den Weg vom Ankunfts- zum Abfahrtspunkt selbst an (sofern Ein- und Ausstieg mindestens 15 Meter auseinanderliegen und die Wegführung eingeschaltet ist). Gibt es dennoch keinen Weg, zeigt die Karte statt Geschäften die Haltestellen der Umgebung als Haltestellenschilder aus dem mitgelieferten Katalog, dazu Ankunfts- und Abfahrtspunkt; die Kartenkacheln treten dafür etwas zurück.
- Behoben: Beim Zuklappen der Zwischenhalte im Zeitstrahl wanderten die Kreise nach oben, bevor sie verschwanden. Die Zeilen schrumpfen jetzt nach oben weg, die Kreise vergehen an Ort und Stelle.

## [1.1.5] (115) · 2026-11-24

- Bedienhinweise ohne Text: In den ersten Stunden der Nutzung zeigen kleine Animationen, was sich antippen, halten oder wischen lässt – das Zahnrad nickt, der Stift über dem Netzplan pulsiert, die Datums- und Zeitwahl und „Design“ unter der Anzeigetafel pulsieren leise, im Balkendiagramm füllt sich ein Halte-Ring auf der ersten Verbindung, über die Navigationsleiste gleitet ein Punkt (Seiten wischen). Jeder Hinweis endet für immer, sobald die Geste einmal genutzt wurde; nach etwa drei Stunden Nutzung (höchstens zwei Wochen) enden alle. Hinweise spielen kurz und ruhen dann einige Sekunden, ohne in der Pause zu zeichnen. Abschaltbar unter Modi & Verhalten („Bedienhinweise“); „Bedienhinweise erneut zeigen“ unter Info & Hilfe startet sie neu. Im Ruhe- und Stromsparmodus und neben einer Text-Anleitung erscheinen sie nicht.
- Netzplan-Leiste: Die Felder „Halten und schieben“, „Ziehen“ und „Tippen“ zeigen nacheinander je einen kurzen Film ihrer Geste – ein Favorit wird gehalten und in ein freies Feld getragen, eine Linie zum Nachbarn gezogen, ein Tipp öffnet eine kleine Einstellungskarte –, dann federt der Text zurück.
- Netzplan in den ersten Stunden: Im Bearbeitungsmodus zeigt ein Finger an einem echten Favoriten, wie er sich verschieben, verbinden und einstellen lässt (gestrichelter Pfeil ins freie Feld, wachsende Linie, aufspringende Karte); außerhalb zeigt ein Halte-Ring auf freier Fläche, dass Gedrückthalten die Namen zeigt.
- Behoben: Bei System-Designs wie „2001 · Hügelblau“ erschien unten in der federnden Navigationsleiste eine helle Linie, wo sich die Leiste wölbt.
- Behoben: Die schwebende Reisekarte am rechten Bildschirmrand rutschte beim Auf- und Zuklappen leicht zur Seite; sie bleibt jetzt stehen wie am linken Rand.
- Die Wegkarte am Umstieg verzichtet auf den Erklärsatz über dem Kartenausschnitt.

## [1.1.4] (114) · 2026-11-24

- Balkendiagramm, Gesamtdauer: Die Minuten-Abzeichen über den Verbindungen richten sich nach den Verbindungen im Blick. Kürzere werden leicht größer (Schrift und Fläche), längere leicht kleiner; kürzere neigen sich etwas zur Akzentfarbe, längere zu einem ruhigen Grau. Wenige Minuten Unterschied bleiben dezent, doppelt so lange Fahrten sieht man deutlich. Die kürzeste Verbindung im Blick steht in der Akzentfarbe, die längste ist klar ausgegraut – ohne zusätzliche Größe. Beim Wischen wechselt alles mit einer weichen Feder; TalkBack nennt „kürzeste im Blick“ und „längste im Blick“.
- Uhrzeitlinie einstellbar: Im Balkendiagramm-Design öffnet „Darstellung im Diagramm“ (bisher „Text & Fußabdrücke“, ein Ausklappmenü) eine eigene Unterseite; der Eintrag ist als Einstellungszeile gestaltet und steht über der Überschrift „Designs“. Der neue Rahmen „Uhrzeitlinie“ hat oben einen Schalter zum Ausblenden und eine Live-Vorschau. Wählbar sind die Uhr (passend zum Design, digital, analog, beides oder ohne), die Linie (passend zum Design, durchgezogen, gestrichelt, gepunktet, Strich-Punkt, Doppellinie, Gleis mit Schwellen, Welle, leuchtend, Verlauf, Pfeile, Pixel, Naht), Stärke, Farbe (Akzent, Zweitfarbe, Textfarbe) und Sekunden. „Passend zum Design“ gibt etwa Swiss- und Editorial-Designs eine Bahnhofsuhr, Glas und Neon eine leuchtende Linie, 8-Bit Pixel, Metro-Schienen ein Gleis und Textil eine Naht.
- „Text im Balken“ neu aufgebaut: ein Schalter zum Ein- und Ausblenden, drei Stil-Kacheln („Schlicht“, „Mit Schatten“, „Plakette“), die den Stil im aktuellen Balken-Design zeigen, und nur bei „Schlicht“ ein Regler für Größe und Deckkraft. Der bisherige Kombi-Regler mit Rastpunkten und Erklärtext entfällt; gespeicherte Einstellungen bleiben erhalten.
- Netzplan: Die Bearbeitungsleiste schwingt mit einer weicheren Feder auf, und die Felder „Halten und schieben“, „Ziehen“ und „Tippen“ federn nacheinander ein. Bisher wurden ihre Texte in jedem Bild der Animation neu vermessen und wackelten kurz und starr.
- Behoben: Beim Gedrückthalten des Netzplans erschienen die Schatten der Namensschilder erst nach den Schildern. Schild und Schatten blenden jetzt gemeinsam ein, ebenso die Abfahrtszeiten an den Linien.

## [1.1.3] (113) · 2026-11-24

- Jedes Design hat seine eigene Farbwelt: Die Farbvorschläge für Favoriten und für die Farben des Designs (Akzent, Hintergrund, Flächen, Text) kommen jetzt aus den Farbtönen des Designs selbst – sein Akzent und seine Zweitfarbe in helleren, tieferen und ruhigeren Formen, ihre Nachbarn, Gegenfarben und Dreiklang-Partner. Bisher teilten sich bis zu dreißig Designs dieselben zehn Farben. Jeder Vorschlag ist auf dem Grund des Designs lesbar (Akzente mindestens 3:1, Textfarben 7:1), Hintergründe behalten die Helligkeit des Designs, und jede Farbe trägt ihren Namen („Dunkles Blau“, „Helles Grün“).
- Schrift passt sich ihrem Platz an: Bei großer Systemschrift bleiben Beschriftungen in ihren Kapseln, Knöpfen und Feldern, statt hinauszuragen oder abgeschnitten zu werden. Ein einzelnes Wort wird kleiner, aber nie getrennt; ein langer Knopftext wie „Verbindung suchen, damit du am Mittwoch um 08:15 ankommst“ nimmt eine zweite Zeile (nur zwischen Wörtern), bevor er schwer lesbar würde. Knöpfe behalten dabei ihre Form.
- Navigationsleiste: „Übersicht“, „Suchen“ und „Abfahrten“ stehen immer innerhalb der Kapsel – auch in sechseckigen und abgeschrägten Kapseln – und in einer gemeinsamen Größe, damit kein Wort größer wirkt als sein Nachbar.
- Auch „Haltestellen-Liste“ und „Design“ unter der Anzeigetafel, die Knöpfe der angepinnten Reise, Liniennamen in der Abfahrtsliste, die Titel im Favoriten-Studio und der Hinweis im Suchfeld der Einstellungen werden bei großer Schrift kleiner statt abgeschnitten.
- Behoben: In den Auswahlblasen der Einstellungen wurden lange Wörter getrennt („Kompaktansich-t öffnen“, „Favoriten-Symbol frei bewegen“), der Umkreis-Text unter „Favoriten“ wurde unten abgeschnitten, und die Mini-Navigationsleiste in der Design-Vorschau brach „Abfahrten“ um. Auch die Übersicht-Vorschau der Ersteinrichtung bricht nur noch zwischen Wörtern. Geprüft mit doppelter Systemschrift auf allen Seiten und Einstellungen in sieben Designs.

## [1.1.2] (112) · 2026-11-24

- Farbwahl neu aufgebaut: Beim Scrollen ändert sich keine Farbe mehr. Farbfläche, Farbton- und Deckkraft-Streifen liegen nie mehr in einem scrollenden Bereich; nur die Vorschläge darunter scrollen. Bisher konnte ein Finger, der scrollen wollte, auf der Fläche landen und die Farbe verstellen.
- Eine Fläche statt drei Ebenen: Das Farbblatt hat oben immer die gewählte Farbe groß mit Namen („Dunkles Blau“, „Helles Grün“), Code und „Vorher“ zum Zurücksetzen, darunter den Umschalter „Auswahl | Mischen“ und unten „Übernehmen“ in der gewählten Farbe. „Eigene Farbe wählen“ öffnet keinen zweiten Dialog mehr; die Mischpalette führt direkt hinein.
- Mischen: Eine Lupe über dem Finger zeigt die Farbe, die der Finger verdeckt; feine Haptik an den Rändern der Fläche und bei den reinen Farbtönen. Ein Tipp in die Ecken erreicht jetzt reines Weiß, Schwarz und die volle Farbe (vorher schluckten die abgerundeten Ecken den Tipp), die Markierung bleibt auch am Rand ganz sichtbar. Der Hex-Code erklärt, welche Zeichen er erwartet.
- Bildschirm-Epochen: Die Tafel „Display“ zeigt jede Epoche auf dem Bildschirm ihrer Zeit – Röhrenmonitor in Weiß, Blau, Bernstein und Grün für 1984 bis 1997, frühe Flachbildschirme ab 2000, E-Ink für 2011 und ein heller Kachel-Bildschirm für 2012 – statt das Systemfenster der App-Theme-Tafel zu wiederholen.

## [1.1.1] (111) · 2026-11-24

- Glas-Designs schweben über farbigem Licht: Hinter den Scheiben liegen vier große, weiche Lichter in den Farbtönen des Designs (Akzent, Zweitfarbe und ihre Mischungen), sodass Karten, Leiste und Netzplan wirklich wie Glas wirken. Die Lichter bleiben nahe an der Helligkeit des Grundes; Texte darauf bleiben in jedem Glas-Design lesbar (geprüft für alle).
- Anzeigetafel mit Segmentziffern: Bei einer Verspätung stehen die Ziffern jetzt bündig mit den übrigen Zeilen und in gleicher Größe; die Verspätung folgt dahinter.

## [1.1.0] (110) · 2026-11-24

- Design-Sammlungen bauen die App jetzt grundlegend verschieden auf, nicht nur in anderen Farben. Acht Sammlungen, die bisher nur Farbe und Muster wechselten, haben eine eigene Bauweise: Kosmos aus Glas über den Sternkarten, Minerale aus poliertem Chrom mit facettierten Ecken, Textil mit gesteppten Nähten (neue Bauweise „Naht & Stoff“), Architektur im Swiss-Raster mit farbigem Kopfband und kantigen Flächen, Café als Keramik-Relief, Druck als Editorial mit feinen Regeln, Gaming in 8-Bit mit Pixelecken und Stufenschatten, Haustiere aus weicher Knete. Karten, Felder, Knöpfe, Navigationsleiste, Balkendiagramm und Anzeigetafel folgen der Bauweise; die Motive der Sammlungen bleiben darunter sichtbar.
- Netzplan „App-Theme“: Kartenblatt und Stationen sind aus dem Material des Designs gebaut – Glasscheibe mit Lichtkante und Glaskugeln, Neonröhre mit Leuchtrand, Pixel-Sprites auf Rasterpunkten, Plakat mit Tuschkontur und Versatzschatten, pralle Knete, poliertes Chrom mit Fassung, geprägtes Relief, Papierlagen, gesteppter Stoff, Linienzeichnung, Druckringe, Terminalrahmen oder Swiss-Raster. Bisher sahen Blatt und Stationen in jedem Design gleich aus. Im Ruhemodus und bei hohem Textkontrast entfallen Glanz, Leuchten und Texturen; Formen und Konturen bleiben.
- Anzeigetafel „Display“ aus dem Material der Sammlung: Textil als Stickbild (Kreuzstich-Buchstaben auf Leinen, aufgenähte Linienflicken, gesteppter Rahmen), Minerale als polierte Steinplatte mit Adern, gravierter Schrift und Facettenrand, Haustiere und dunkle Café-Designs als Letterboard (Filz mit Rillen, Steckbuchstaben, Eichenrahmen). Jedes Gaming-Design hat seinen eigenen Spielbildschirm, vom Rollenspiel-Fenster über farbige Handheld-LCDs bis zur Konsole. Wie alle Displays steht die Tafel im Helligkeitskontrast zum Design: helle Designs zeigen einen dunklen Bildschirm, dunkle einen hellen.

## [1.0.9] (109) · 2026-11-24

- App-Designs kuratiert: Alle Designs wurden mit Übersicht, beiden Anzeigetafeln, Balkendiagramm und Netzplan nebeneinander geprüft. 105 Designs, die einem Geschwister nahezu glichen, sind aus der Auswahl genommen; 240 bleiben, jede Sammlung weiterhin mit hellen und dunklen Varianten. „Weich & taktil“ geht in „Sanftes Relief“ und „Knete & Clay“ auf, der Neo-Brutalismus aus „Kante & Kontrast“ in seine eigene Sammlung. Wer ein entferntes Design nutzt, behält beim Update das nächstverwandte (gleiche Helligkeit, meist dieselbe Sammlung) samt eigener Farben; auch Tag/Nacht, Zufallsdesign und gespeicherte eigene Designs werden umgestellt.
- „Betriebssysteme“ heißt jetzt „Bildschirm-Epochen“: zehn deutlich verschiedene Oberflächen von 1984 bis 2012, nach Jahr geordnet und ohne Markennamen (etwa „2001 · Hügelblau“, „1995 · Systemgrau“).
- Anzeigetafeln „Display“ und „App-Theme“: Uhrzeiten werden nie mehr abgeschnitten („23:…+2“) – bei Verspätung bekommt die Zeit mehr Platz und wird notfalls kleiner, das Ziel weicht. Schriften mit hoher Zeilenbox (etwa Source Sans 3, Baloo 2) erscheinen in voller Größe und sitzen mittig, statt auf zwei Drittel zu schrumpfen.

## [1.0.8] (108) · 2026-11-24

- „Eigene Farbe“ neu gestaltet: eine große Farbfläche (links blass, rechts kräftig, oben hell, unten dunkel) und ein Farbton-Regenbogen folgen dem Finger sofort – das Farbrad mit Gedrückthalten und die vier Schieberegler entfallen. Deckkraft als eigener Streifen, wo eine Farbe durchscheinen darf. Oben „Vorher“ und neue Farbe nebeneinander mit Leseprobe „Aa“ (ein Tipp auf „Vorher“ setzt zurück) und das Feld für den Hex-Code. Darunter mit einem Tipp: hellere und dunklere Stufen derselben Farbe, passende Farben (Nachbarn, Gegenfarbe, Dreiklang), der Akzent des App-Designs und zuletzt gewählte Farben. Klare Knöpfe „Abbrechen“ und „Übernehmen“ (in der gewählten Farbe). TalkBack: Fläche und Streifen nennen ihre Werte und lassen sich ohne Ziehen verstellen.
- Der Zugang „Eigene Farbe wählen“ ist eine eigene Zeile mit Farbkreis und zeigt die zuletzt gemischte Farbe; im Favoriten-Dialog und in der Farbauswahl gleich.
- Mischpalette: Sie federt aus dem Knopf heraus – die Breite eilt der Höhe etwas voraus, sodass sie wie ein Tropfen aufquillt –, schwingt leicht über und kommt zur Ruhe; die Farbnäpfe ploppen nacheinander auf. Beim Schließen sammeln sich erst die Näpfe, dann zieht sich die Palette ohne Nachschwingen zurück. Sie bleibt dabei immer ganz auf dem Bildschirm. Im Ruhemodus ohne Bewegung.

## [1.0.7] (107) · 2026-11-24

- Favoriten-Widget neu gestaltet: Jeder Favorit ist eine Kachel in seiner Farbe mit Symbol und – wo Platz ist – Namen; breite Kacheln nennen auch die Haltestelle. Die Anordnung passt sich jeder Größe an: 1×1 zeigt den wichtigsten Favoriten mit Namen, flache Widgets eine Reihe, schmale hohe eine Liste, große Widgets große Kacheln mit Suchknopf. Hervorgehobene Favoriten stehen vorn in kräftiger Farbe. Widgets mit nur einer Kachelreihe scrollen nicht mehr, sondern zeigen, was hineinpasst; bisher blieb 1×1 leer und es gab nirgends Namen.
- Behoben: Die in den Einstellungen gewählten Widget-Farben (Hintergrund, Symbole) wurden beim Speichern zurückgesetzt. Die Schalter für Schatten entfallen, das Widget ist flach.
- Abfahrten-Widget neu gestaltet: echte Schrift statt einer gezeichneten Tafel. Oben Haltestelle, Stand und Aktualisieren; darunter so viele Abfahrten wie passen mit Linie in ihrer Farbe, Ziel, Abfahrtszeit, Gleis und Verspätung (ausgefallene Fahrten durchgestrichen); unten die Quelle der Fahrplandaten. Flache Widgets zeigen die nächste Abfahrt, schmale setzen das Ziel unter Linie und Zeit. Es bleiben Uhrzeiten statt eines Countdowns, weil ein Widget nicht jede Minute neu gezeichnet wird; der Stand zeigt, wie frisch die Daten sind. Ein Tipp auf eine Abfahrt öffnet ihren Zeitstrahl. Design- und Einstellungsknopf entfallen; die Anzeigetafel in der App behält ihre Designs.
- Navigationsleiste: In den Einstellungen tritt sie zur Seite; auf „Design & Darstellung“ (dort wird das App-Design gewählt) bleibt sie sichtbar. Beim Bearbeiten des Netzplans bleibt ihr Platz frei, sodass der Plan an seiner Stelle bleibt, statt nach unten zu springen.
- Beide Widgets nehmen die Farben des App-Designs für Tag und Nacht und runden ihre Ecken wie der Launcher (ab Android 12). Die Vorschauen in der Widget-Auswahl zeigen das neue Aussehen.

## [1.0.6] (106) · 2026-11-23

- Navigationsleiste: Die Auswahlkapsel landet ohne Sprung (Federimpuls statt sofortiger Stauchung). Symbole reagieren, wenn die Kapsel sie erreicht: ein kleiner Hüpfer beim Durchfahren, ein voller mit Landung am Ziel. Beim Darübergleiten nehmen sie die Farbe der Kapsel an, beim Drücken geben sie leicht nach. Zug, Lupe und Übersicht bewegen sich mit Federn statt fester Zeitkurven.
- Navigationsleiste weicht aus: In geöffneten Verbindungen (Ergebnisse, Vorschau aus Übersicht und Anzeigetafel) und beim Bearbeiten des Netzplans hebt sie sich kurz und gleitet nach unten hinaus; danach kommt sie mit einer Feder zurück, ebenso nach dem Schließen der Tastatur. Übersicht, Abfahrten, Ergebnisliste, Reisebegleitung und Einstellungen behalten sie. Ohne Leiste halten Inhalte Abstand zur Gestenleiste des Systems.
- Planermodus: Gedrückthalten eines Favoriten im Netzplan trägt ihn oben als Start ein (eigene Einstellung, voreingestellt). „In Übersicht anzeigen“ wird dort nicht angeboten, weil der Planermodus keine Übersicht hat.
- Vorschau-Releases: sachliche Beschreibung mit kurzer Änderungsliste aus den Store-Texten (Deutsch, Englisch ausklappbar) und Installationshinweis.

## [1.0.5] (105) · 2026-11-23

- Zeitstrahl der Verbindungsdetails: Linien enden genau an ihren Haltepunkten. Bisher malte jede Zeile ihr Stück Linie bis an ihren eigenen Rand – die Hinweis-Zeile vor einem Halt zog die Linie der Fahrt über den Einstiegspunkt hinaus, die Ankunftszeile ließ sie unter dem Ausstiegspunkt weiterlaufen (mit grauem Stummel vor einem Fußweg). Jetzt wird die Schiene einmal für die ganze Reise von Punkt zu Punkt gezeichnet; Fußspuren füllen genau den Weg zwischen ihren beiden Punkten. Erkannte Hinweise (etwa „Haltestelle vorübergehend verlegt“) behalten ihr Ausrufezeichen auf der Schiene – direkt vor dem Einstieg, auf dem Weg dorthin; „1 Hinweis“ statt „1 Hinweise“.
- Neu gestaltet: Jede Fahrt steht als ruhiger Block in einem Hauch ihrer Linienfarbe; Start und Ziel der Reise haben einen eigenen Ring, Zwischenhalte sitzen wie auf einem Liniennetzplan als kleine Punkte auf der Linie. Umstiege stehen als kleine Uhr-Kapsel („8 Min. Umstieg“), eine ersetzte Fahrplanzeit ist durchgestrichen.
- Bewegung: Beim Öffnen einer Verbindung zeichnet sich die Schiene von oben ein, die Punkte springen kurz auf, die Zeilen gleiten an ihren Platz. Aufgeklappte Zwischenhalte erscheinen Halt für Halt federnd; Pfeil und Beschriftung von „Zwischenhalte anzeigen“ und „Hinweise“ wechseln mit einer Feder. Im Ruhemodus bleibt alles still.
- „Abfahrt/Ankunft“: Die Kapsel schwingt beim Hereinschießen wie ein kleiner Tropfen – sie hängt zurück und dehnt sich, schwingt beim Abbremsen weiter, wieder zurück und kommt weich zur Ruhe. An der Kante der Pille wird sie gestaucht, statt hart anzuschlagen.
- Tests: Robolectrics Android-Laufzeit kommt über Gradle (mit Cache) statt bei jedem Lauf von Maven Central; gedrosselte Downloads ließen zuvor ganze CI-Läufe scheitern.

## [1.0.4] (104) · 2026-11-23

- Netzplan bearbeiten: Der ausgeklappte Bereich ist doppelt so hoch. Oben stehen die drei Gesten als schlichter Text mit Trennlinien (ohne eigene Fläche, damit sie nicht wie weitere Knöpfe wirken) – „Halten und schieben“ verschiebt, „Ziehen“ verbindet eine Linie, „Tippen“ öffnet die Einstellungen des Favoriten –, darunter wie bisher „Favoriten-Einstellungen“, „Favorit hinzufügen“ und Fertig. Der Netzplan bleibt an seinem Platz; der Bereich wächst nach oben.
- „Abfahrt/Ankunft“ fliegt dafür beim Ausklappen federnd links aus dem Bild und schießt beim Einklappen wieder herein; die Kapsel im Schalter schwingt dabei mit eigener Feder etwas weiter und zurück.
- Favoriten löschen: Hält man einen Favoriten zum Verschieben, weichen die beiden Knöpfe federnd einer roten Zone „Hierhin verschieben, um den Favoriten zu löschen“ (bei roten Designs eine andere Signalfarbe). Darüber heißt es „Loslassen zum Löschen“; der Favorit ist dann gelöscht, „Rückgängig“ holt ihn mit seinen Linien zurück.
- „Favorit löschen“ in den Einstellungen eines Favoriten steht in einem eigenen Rahmen in derselben Signalfarbe.

## [1.0.3] (103) · 2026-11-23

- Balkendiagramm bei „Ankunft“: keine Lücke mehr zwischen den Balken. Die Vorab-Suche holte die nächste spätere Verbindung ab der Ankunftszeit als Abfahrtszeit; das Diagramm lud dann „später“ erst ab dort weiter, und alle Fahrten dazwischen fehlten. Jetzt schließt die spätere Seite an die letzte noch rechtzeitig ankommende Verbindung an.
- Ladefolge der Verbindungssuche: Schon bei der Zielwahl werden die nächsten zwei Verbindungen und die letzte davor gesucht. Nach „Suchen“ stehen sie sofort da, ohne erneute Anfrage; dann folgen drei spätere und danach drei frühere, anschließend je drei in Wischrichtung. Vorher lud die Suche automatisch 15 Verbindungen in fünf Wellen und fragte die erste Seite trotz Vorab-Suche noch einmal ab.
- Frühere Verbindungen: Das erste Zeitfenster richtet sich nach dem Takt der schon geladenen Verbindungen – meist eine Anfrage statt drei (10, 30, 90 Minuten zurück).
- Gemessen mit simuliertem Dienst (800 ms je Anfrage, 20-Minuten-Takt): Vorab-Suche 0,8 s statt 1,6 s; Balken nach „Suchen“ sofort statt nach 0,8 s; Hintergrund fertig nach 1,6 s mit 2 Anfragen statt nach 8,0 s mit 10.
- Fehler bei der Suche: nur noch eine Meldung. Neben der Fehlerkarte der Suche stehen keine weiteren Zeilen; scheitern frühere und spätere Verbindungen zugleich, gibt es eine gemeinsame Zeile mit einem „Erneut versuchen“.

## [1.0.2] (102) · 2026-11-23

- Favorit hinzufügen: Das Blatt öffnet sich nicht mehr ein zweites Mal, wenn die Tastatur erscheint. Ursache war, dass das Blatt seine Bewegung bei jeder Änderung der Fensterhöhe neu anlegte; jetzt behält es seine Oberkante, nur der untere Teil weicht der Tastatur, und die Tastatur kommt erst, wenn das Blatt gelandet ist.
- Favorit hinzufügen: Suchfeld direkt unter einem einzeiligen Kopf, Treffer gleich darunter und über der Tastatur. Beim Tippen treten Rollen und „Oft gesucht“ zur Seite; Frage-Überschrift und Hinweistext entfallen.
- Vorschläge („Oft gesucht“) nur noch aus Zielen, die mindestens zweimal gesucht wurden – nie ein Favorit oder ein Ort im Umkreis von 150 m um einen Favoriten, keine Haltestellen der Anzeigetafel.
- Ersteinrichtung in drei kurzen Schritten: Freigaben (Standort und Mitteilungen mit je einem „Erlauben“), erster Favorit, Design (sechs ausgewählte Designs als Kacheln, sofort angewendet). Übersicht-, Netzplan- und Zusammenfassungsseite entfallen.
- Netzplan: Beim Öffnen der Bearbeitung bleibt der Plan auf derselben Höhe (die Werkzeugleiste belegt immer ihre offene Höhe). In der normalen Ansicht sind keine Rasterpunkte mehr zu sehen; beim Öffnen erscheinen erst Punkte, die zu Plus-Zeichen wachsen. Der Knopf „Favorit hinzufügen“ ist 10 % kleiner.
- „Fahrplandaten: VRR“ steht unter dem Seitentitel; Anzeigetafel und angeheftete Reise auf der Übersicht wiederholen es nicht mehr.

## [1.0.1] (101) · 2026-11-23

- Favoriten hinzufügen neu gestaltet – in der Ersteinrichtung und später gleich: drei ruhige Schritte statt einer vollen Seite. Erst der Ort (Suche, zuletzt gesuchte Ziele oder vorher „Zuhause“, „Arbeit“ … antippen), dann das Aussehen mit großem Live-Symbol, Name, Ortsart als große Kacheln und Farbe, dann ein „Gespeichert“-Moment mit dem nächsten Schritt („Mit „Zuhause“ verbinden“, „Noch einen Favoriten“, „Fertig“). Alle Symbole, Farben und Formen klappen direkt im Blatt auf, es öffnen sich keine weiteren Fenster; Übergänge federn, Symbol und Farbe springen bei jeder Änderung kurz an. Das Hinweisbanner über dem Netzplan entfällt.
- Ersteinrichtung: Der Startbildschirm mit „Verbindung suchen“ und „App einrichten“ erscheint wieder. Seit Build 96 lag er unter der Hauptansicht und war weder sichtbar noch bedienbar; dadurch blieben auch Tutorial, Navigationsleiste und automatischer Standort-Start aus. Start, Einrichtung und Abschluss gehen jetzt fließend ineinander über.
- Navigationsleiste: Übersicht, Suchen und Abfahrten haben in jedem farbigen Design klar verschiedene Kapselfarben (mindestens 70° Farbton auseinander), aus den Farben des Designs oder seiner Farbharmonie. Beim Wandern blendet die Kapsel über den Farbkreis statt durch Grau.
- Netzplan bearbeiten: Freie Rasterpunkte erscheinen als kleine graue Plus-Zeichen.

## [1.0.0] (100) · 2026-11-22

Erste Version.

- Favoriten mit Symbol, Farbe und Zeitregeln als eigener Netzplan; ein Tipp auf eine Strecke sucht die nächsten Verbindungen.
- Balkendiagramm mit kommenden und gerade verpassten Verbindungen, Zeitstrahl und Textübersicht als lesbarer Satz.
- Anzeigetafel in 16 Designs und Widgets für den Startbildschirm; Widgets aktualisieren sich nur bei eingeschaltetem Bildschirm.
- Reisebegleitung für eine angeheftete Fahrt mit Benachrichtigung, Störungshinweisen und erreichbaren Alternativen.
- Über hundert App-Designs, hell, dunkel und AMOLED; Deutsch und Englisch.
- Fahrplandaten von VRR OpenService, Haltestellenverzeichnis für Deutschland offline mitgeliefert.
- Test-App „Öpen-V · Vorschau“ (`dev.ambivalenton.openv.next`), die sich neben der Store-App installiert.

[Unveröffentlicht]: https://github.com/Ambivalenton/openv-release/compare/v1.1.2...HEAD
[1.1.2]: https://github.com/Ambivalenton/openv-release/compare/v1.1.1...v1.1.2
[1.1.1]: https://github.com/Ambivalenton/openv-release/compare/v1.1.0...v1.1.1
[1.1.0]: https://github.com/Ambivalenton/openv-release/compare/v1.0.9...v1.1.0
[1.0.9]: https://github.com/Ambivalenton/openv-release/compare/v1.0.8...v1.0.9
[1.0.8]: https://github.com/Ambivalenton/openv-release/compare/v1.0.7...v1.0.8
[1.0.7]: https://github.com/Ambivalenton/openv-release/compare/v1.0.6...v1.0.7
[1.0.6]: https://github.com/Ambivalenton/openv-release/compare/v1.0.5...v1.0.6
[1.0.5]: https://github.com/Ambivalenton/openv-release/compare/v1.0.4...v1.0.5
[1.0.4]: https://github.com/Ambivalenton/openv-release/compare/v1.0.3...v1.0.4
[1.0.3]: https://github.com/Ambivalenton/openv-release/compare/v1.0.2...v1.0.3
[1.0.2]: https://github.com/Ambivalenton/openv-release/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/Ambivalenton/openv-release/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/Ambivalenton/openv-release/releases/tag/v1.0.0
