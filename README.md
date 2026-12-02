<p align="center">
  <img src="fastlane/metadata/android/de-DE/images/icon.png" width="96" height="96" alt="App-Symbol von Öpen-V">
</p>

<h1 align="center">Öpen-V</h1>

<p align="center">
  <b>Bus und Bahn, so persönlich wie dein Alltag.</b><br>
  Deine Wege als Netzplan, Verbindungen im direkten Vergleich, Abfahrten als Anzeigetafel.<br>
  Kostenlos, werbefrei, ohne Konto und ohne Tracking.
</p>

<p align="center">
  <a href="https://github.com/Ambivalenton/openv-release/releases/tag/vorschau"><img src="https://img.shields.io/badge/Vorschau--APK-herunterladen-1f7a6b?logo=android&logoColor=white" alt="Vorschau-APK herunterladen"></a>
  <a href="https://github.com/Ambivalenton/openv-release/actions/workflows/ci.yml"><img src="https://github.com/Ambivalenton/openv-release/actions/workflows/ci.yml/badge.svg" alt="Prüfungen"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/Lizenz-GPL--3.0--or--later-475569" alt="Lizenz: GPL-3.0-or-later"></a>
  <img src="https://img.shields.io/badge/Android-8%2B-3ddc84" alt="Android 8 oder neuer">
  <img src="https://img.shields.io/badge/Tracking-keins-7c3aed" alt="Kein Tracking">
</p>

<p align="center">
  <a href="#funktionen">Funktionen</a> ·
  <a href="#bildergalerie">Bilder</a> ·
  <a href="#installieren">Installieren</a> ·
  <a href="#datenschutz-und-fahrplandaten">Datenschutz</a> ·
  <a href="#mitmachen-und-entwicklung">Mitmachen</a> ·
  <a href="#english">English</a>
</p>

<p align="center">
  <img src="docs/images/hero.webp" width="900" alt="Fünf Ansichten von Öpen-V: Netzplan der Favoriten, Planer mit Zwischenstopp, Übersicht in Sätzen, Anzeigetafel und Einstellungen">
</p>

## Auf einen Blick

Öpen-V ist für Menschen gemacht, die regelmäßig dieselben Wege mit Bus und Bahn fahren. Du legst deine Orte einmal an und siehst danach sofort, wann es losgeht, wo du umsteigst und ob sich das Warten auf die nächste Fahrt lohnt.

| | |
| :-- | :-- |
| 🧭 **Persönlich** | Lieblingsorte als Netzplan, Sätze statt Tabellen, eine App, die du dir selbst zusammenbaust |
| ⏱️ **Aktuell** | Echtzeit, Störungen, Gleiswechsel und eine Reisebegleitung für die laufende Fahrt |
| 🔒 **Privat** | Kein Konto, keine Werbung, keine Analyse-Dienste, keine Google Play Services – alles bleibt auf dem Gerät |
| 🎨 **Gestaltbar** | Rund 270 Designs in 38 Sammlungen, eigene Hintergründe, Schriften und App-Logos |
| 🧩 **Frei** | Quelloffen unter GPL-3.0-or-later, mit über 900 automatischen Tests bei jeder Änderung |

## Funktionen

<table>
  <tr>
    <td width="34%"><img src="docs/images/netzplan.jpg" alt="Favoriten als Netzplan mit Linien zwischen Zuhause, Arbeit und weiteren Orten"></td>
    <td>
      <h3>Deine Orte als Netzplan</h3>
      Zuhause, Arbeit, Uni oder Lieblingscafé werden zu Stationen eines eigenen Liniennetzes. Ein Tipp auf eine Strecke sucht sofort die nächsten Fahrten, kleine Züge zeigen, was gerade unterwegs ist.
      <h3>Verbindungen im Vergleich</h3>
      Ein Balkendiagramm stellt kommende und gerade verpasste Verbindungen nebeneinander – mit Umstiegen, Fußwegen, Fahrtdauer und Warnungen wie Gleiswechseln auf einen Blick.
    </td>
  </tr>
  <tr>
    <td><img src="docs/images/planer.jpg" alt="Planer mit Start, Zwischenstopp mit 20 Minuten Aufenthalt, Ziel und Streckenkarte"></td>
    <td>
      <h3>Suchen und Planen</h3>
      Start und Ziel, Datum und Uhrzeit auf mechanischen Walzen, Abfahrt oder Ankunft mit einem Wisch. Im <b>Planermodus</b> kommen Zwischenstopps mit Aufenthalt und eine Streckenkarte dazu.
      <h3>Gemerkter Fahrplan</h3>
      Was du an mehreren Tagen geladen hast, bleibt ohne Internet als Sollzeit sichtbar – nur auf dem Gerät, ohne zusätzliche Abrufe.
    </td>
  </tr>
  <tr>
    <td><img src="docs/images/reisebegleitung.jpg" alt="Reisebegleitung: Ankunft am Ziel, nächster Einstieg mit Gleis, Umstieg und Zeitstrahl der laufenden Fahrt"><br><br><img src="docs/images/benachrichtigung.jpg" alt="Benachrichtigung der Reisebegleitung mit Ankunft, nächstem Einstieg und Gleis"></td>
    <td>
      <h3>Reisebegleitung</h3>
      Eine angeheftete Fahrt bleibt im Blick: Ankunft am Ziel, nächster Einstieg mit Gleis, Umstieg und die verbleibenden Halte. Hinweise zu Umstiegen, Verspätungen, Gleiswechseln und Alternativen kommen rechtzeitig – in der App, als Benachrichtigung und auf Wunsch als schwebende Karte über anderen Apps.
    </td>
  </tr>
  <tr>
    <td><img src="docs/images/uebersicht.jpg" alt="Übersicht mit Sätzen zu den nächsten Fahrten, Uhrzeiten und Gleis"></td>
    <td>
      <h3>Übersicht in Sätzen</h3>
      Statt einer Tabelle erzählt die Übersicht, was als Nächstes ansteht: wann du losmusst, an welchem Gleis du einsteigst und wie das Wetter am Ziel wird.
    </td>
  </tr>
  <tr>
    <td><img src="docs/images/anzeigetafel.jpg" alt="Anzeigetafel für Bochum Hbf im Fallblatt-Stil"></td>
    <td>
      <h3>Abfahrten als Anzeigetafel</h3>
      Die Haltestelle in der Nähe als Fallblatt, LED, LCD oder E-Paper – mit Linie, Ziel, Gleis und Verspätung. Dazu Widgets für den Startbildschirm.
    </td>
  </tr>
  <tr>
    <td><img src="docs/images/einstellungen.jpg" alt="Einstellungen mit animierten Symbolen für jede Kategorie"></td>
    <td>
      <h3>Aufgeräumte Einstellungen</h3>
      Jede Kategorie mit eigenem, animiertem Symbol, eine Suche über alle Einstellungen und Modi für jeden Bedarf: Planermodus, Minimalismus, Strom- und Ruhemodus, Schwarz/Weiß.
    </td>
  </tr>
</table>

### Deine App, dein Stil

<table>
  <tr>
    <td width="25%"><img src="docs/images/design.jpg" alt="Design-Einstellungen mit Vorschau von App-Design, Anzeigetafel und Balkendiagramm"></td>
    <td width="25%"><img src="docs/images/farbfeld.jpg" alt="Farbfeld: eigene Farbtupfer auf einem Raster werden zu einem Verlauf"></td>
    <td width="25%"><img src="docs/images/baukasten.jpg" alt="App-Baukasten: Seiten und Bausteine ein- und ausblenden und ordnen"></td>
    <td width="25%"><img src="docs/images/app-logo.jpg" alt="Auswahl alternativer App-Logos"></td>
  </tr>
  <tr>
    <td align="center"><b>Designs</b><br><sub>Von schlicht bis prunkvoll, getrennt für Tag und Nacht</sub></td>
    <td align="center"><b>Hintergründe</b><br><sub>Farbfeld, Motive oder eigenes Foto</sub></td>
    <td align="center"><b>App-Baukasten</b><br><sub>Seiten und Bausteine nach Wahl</sub></td>
    <td align="center"><b>App-Logos</b><br><sub>Das Symbol auf deinem Startbildschirm</sub></td>
  </tr>
</table>

Deutsch und Englisch, große Schrift, hoher Kontrast und TalkBack werden durchgehend unterstützt.

## Bildergalerie

<p align="center">
  <img src="docs/images/netzplan.jpg" width="130" alt="Netzplan">
  <img src="docs/images/planer.jpg" width="130" alt="Planer">
  <img src="docs/images/reisebegleitung.jpg" width="130" alt="Reisebegleitung">
  <img src="docs/images/uebersicht.jpg" width="130" alt="Übersicht">
  <img src="docs/images/anzeigetafel.jpg" width="130" alt="Anzeigetafel">
  <img src="docs/images/einstellungen.jpg" width="130" alt="Einstellungen">
</p>
<p align="center">
  <img src="docs/images/modi.jpg" width="130" alt="Modi und Verhalten">
  <img src="docs/images/design.jpg" width="130" alt="Design und Darstellung">
  <img src="docs/images/farbfeld.jpg" width="130" alt="Farbfeld">
  <img src="docs/images/baukasten.jpg" width="130" alt="App-Baukasten">
  <img src="docs/images/app-logo.jpg" width="130" alt="App-Logo">
</p>

## Installieren

1. Unter [**Releases → Vorschau**](https://github.com/Ambivalenton/openv-release/releases/tag/vorschau) die aktuelle APK `OpenV-Vorschau_…apk` herunterladen.
2. Auf dem Smartphone öffnen und die Installation erlauben (Android 8 oder neuer, ARM64).
3. Die Vorschau heißt „Öpen-V · Vorschau“ und lässt sich neben einer späteren Store-Version installieren. Neue Vorschauen installieren sich als Update.

Die Veröffentlichung bei Google Play ist in Vorbereitung.

## Datenschutz und Fahrplandaten

- **Keine Konten, keine Werbung, kein Tracking.** Favoriten, Einstellungen und gelernte Fahrpläne bleiben auf dem Gerät und lassen sich jederzeit löschen oder als Datei sichern.
- **Fahrplandaten** kommen von **VRR OpenService**; die Auskunft deckt damit das Rhein-Ruhr-Gebiet ab. Ein Haltestellenverzeichnis für ganz Deutschland ist offline enthalten.
- **Sparsamer Umgang mit dem Dienst:** Abfragen nur auf Anfrage oder solange eine Ansicht sichtbar ist, höchstens drei gleichzeitig, kein Massenabruf, keine Weitergabe der Daten als Bild oder Text – und eine sichtbare Quellenangabe.

[Datenschutzerklärung](https://ambivalenton.github.io/openv-release/privacy/) · [Datenquellen und Nutzungsbedingungen](docs/data-sources.md) · [Fahrplandienste](docs/timetable-services.md)

Öpen-V ist ein unabhängiges Projekt und keine offizielle App eines Verkehrsverbunds oder Verkehrsunternehmens.

## Mitmachen und Entwicklung

Fehlerberichte, Ideen, Übersetzungen und Code sind willkommen: [Fehler melden](https://github.com/Ambivalenton/openv-release/issues/new?template=bug_report.yml) · [Idee vorschlagen](https://github.com/Ambivalenton/openv-release/issues/new?template=feature_request.yml) · [Mitmachen](CONTRIBUTING.md) · [Sicherheit](SECURITY.md)

<details>
<summary><b>Selbst bauen</b></summary>

Benötigt: JDK 17 oder neuer, Android SDK Platform 36 und Build-Tools 36.0.0.

```bash
python3 tools/check_release.py           # Versionen, Lizenzköpfe, Texte und Generatoren
./gradlew :app:testDebugUnitTest         # automatische Tests
./gradlew :app:assemblePreview           # Vorschau-APK
```

Details: [Entwicklung](docs/development.md) · [Release](docs/release.md)
</details>

<details>
<summary><b>Technik und Aufbau</b></summary>

- Kotlin, Jetpack Compose mit Material 3 Expressive, minSdk 26, targetSdk 36
- Ein Fahrplandienst hinter einer austauschbaren Schnittstelle (EFA-JSON)
- Eigene Zeichnungen für Netzplan, Balkendiagramm, Anzeigetafel, Glas- und Lichteffekte
- Über 900 Tests mit Robolectric, Lint und eigene Prüfskripte in GitHub Actions

Weiterlesen: [Architektur](docs/architecture.md) · [Verlässlichkeit](docs/reliability.md) · [Begriffe](docs/glossary.md) · [Schriften](docs/fonts.md) · [Änderungen](CHANGELOG.md)
</details>

## Lizenz und Kontakt

Öpen-V ist freie Software unter der [GPL-3.0-or-later](LICENSE). Hinweise zu verwendeten Bibliotheken, Schriften und Daten: [Drittanbieter-Lizenzen](THIRD_PARTY_NOTICES.md).

Erik Tomczyk (Ambivalenton) · [oepenvapp@gmail.com](mailto:oepenvapp@gmail.com) · [Issues](https://github.com/Ambivalenton/openv-release/issues)

---

## English

**Öpen-V** is a free, ad-free Android app for buses and trains (GPL-3.0-or-later). Your favourite places become your own network map, journeys are compared side by side in a bar chart, and nearby departures appear as a classic departure board. It needs no account, contains no tracking and keeps everything on your device.

- **Personal:** favourites as a network map, an overview written in sentences, a planner with stops and stays, and an app layout you build yourself
- **Up to date:** real-time data, disruptions, platform changes and a journey companion
- **Yours to style:** around 270 designs in 38 collections, your own backgrounds, fonts and app icons
- **Coverage:** journey planning uses VRR OpenService for the Rhine-Ruhr region; an offline stop directory for all of Germany is included

Download the preview APK from [Releases](https://github.com/Ambivalenton/openv-release/releases/tag/vorschau) (Android 8+, ARM64). [Privacy policy](https://ambivalenton.github.io/openv-release/privacy/) · [Contributing](CONTRIBUTING.md) · [Licence](LICENSE)
