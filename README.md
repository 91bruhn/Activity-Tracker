# Activity-Tracker

Ein lokaler Zeit- und Aktivitäts-Tracker für Windows, geschrieben in Java.

- Benannte Timer (z.B. Fokus, Ablenkung, lockere Arbeit), parallel startbar und pausierbar
- Zeiten nachträglich buchen, immer mit Uhrzeit (z.B. 12:00 bis 13:20 Mittagspause)
- Leerlauf-Erkennung über Maus und Tastatur (Standard: 3 Minuten)
- Erkennung der aktiven App und, per Browser-Erweiterung, der besuchten Domain
- Dashboard als JavaFX-Fenster mit 24-h-Ring

Alle Daten bleiben lokal in einer SQLite-Datei.

Der Status der Meilensteine steht in [docs/ROADMAP.md](docs/ROADMAP.md).

## Starten

Voraussetzung: JDK 21 oder neuer und Maven. Maven muss selbst mit diesem JDK laufen;
`mvn -v` zeigt unter „Java version“, welches es nimmt. Steht dort 11 oder 17, vorher `JAVA_HOME` umstellen,
z.B. in Git Bash auf ein JDK aus IntelliJ:

```
ls ~/.jdks                                   # vorhandene JDKs anzeigen
export JAVA_HOME="$HOME/.jdks/<jdk-ordner>"  # z.B. openjdk-25
mvn -v                                       # sollte jetzt 21 oder neuer zeigen
```

Dann:

```
mvn test                                          # Tests
mvn compile javafx:run                            # App mit Fenster und Tray-Symbol starten
mvn compile exec:java -Dexec.args="--report"      # Zeiten von heute pro App auf der Konsole
```

Das Fenster schließen versteckt es nur; die Erfassung läuft im Tray weiter. Beenden über
Rechtsklick auf das Tray-Symbol, „Beenden“. Laufende Timer werden dabei pausiert.

## Bedienung

- **Timer**: Start und Pause pro Timer, mehrere dürfen gleichzeitig laufen. „Heute gesamt“ zählt
  überlappende Zeit nur einmal. Neue Timer über „+ Timer“, nicht mehr gebrauchte über „…“, „Archivieren“.
- **Gerade** (rechts im Reiter Timer): welches Programm, bei Browsern welche Seite, gerade erfasst wird,
  wie lange schon ohne Unterbrechung und wie lange heute insgesamt. Ein Tab-Wechsel innerhalb derselben
  Domain zählt weiter, ein anderes Programm oder Leerlauf beginnt neu. Darunter die größten Posten des Tages.
- **Zeit nachbuchen**: Timer, Tag und zwei von drei Angaben (Start, Ende, Dauer), z.B. Start `12:00` (oder kurz `1200`)
  und Dauer `1 h 20 min`. Dauer geht auch als `80` (Minuten) oder `1:20`.
- **Bearbeiten**: Doppelklick auf einen Block oder „Bearbeiten“, in der Tagesansicht Klick auf den Block. Im Dialog löscht „Löschen“ den Block nach einer Rückfrage. Laufende Blöcke erst pausieren.
- **Tagesansicht** (zweiter Reiter): 24-h-Ring mit Mitternacht oben. Außen deine Timer-Blöcke,
  parallele Timer nebeneinander; innen die erfassten Apps und Domains, eingefärbt nach Kategorie (umschaltbar
  auf „Apps und Domains“), Leerlauf grau; die rote Linie ist jetzt. Unter jedem Timer zeigt ein Balken,
  wie sich seine Zeit auf die Kategorien verteilt, z.B. wie viel Ablenkung in „Fokus“ steckte.
  In der Mitte die Timer-Summe des Tages. Ziehen auf dem äußeren Ring legt einen Block an (auf 5 Minuten
  gerundet), Klick auf einen Block bearbeitet ihn. Mit ◀ ▶ und dem Kalender wechselst du den Tag.
  Das Mausrad zoomt in den Ring (bis 1600 %, mit feinerer Skala und feinerem Einrasten), rechte oder mittlere
  Maustaste verschiebt den Ausschnitt, „Ganzer Tag“ zeigt wieder alles. ⟳ lädt die Ansicht neu; das passiert
  auch beim Wechsel auf den Reiter und alle 30 Sekunden. Zeigt die Ansicht heute, springt sie nach
  Mitternacht von selbst auf den neuen Tag.
- **Kategorien** (dritter Reiter): Regeln ordnen Apps und Domains Kategorien zu, z.B. Domain `reddit.com`
  zu „Ablenkung“ oder App `WINWORD` zu „Schreiben“. Vier Kategorien mit üblichen Regeln sind voreingestellt
  und frei änderbar. Eine Domain-Regel gilt auch für Unterdomains, „Fenstertitel enthält“ passt auf Teile des
  Titels. Bei mehreren passenden Regeln gewinnt die höhere Priorität, sonst Fenstertitel vor Domain vor App.
  Rechts stehen die größten noch nicht zugeordneten Posten der letzten 7 Tage, „Zuordnen“ legt die Regel mit
  einem Klick an. Regeln wirken rückwirkend auf alle Tage.
- **Leerlauf**: nach 3 Minuten ohne Maus oder Tastatur werden laufende Timer zum Zeitpunkt der letzten
  Eingabe pausiert. Bei Rückkehr laufen sie automatisch weiter, und ein Hinweis bietet an, die
  Leerlaufzeit einem Timer zuzubuchen oder sie zu verwerfen.

## Browser-Erweiterung (Domains wie reddit.com)

Die Erweiterung meldet der laufenden App die Adresse des aktiven Tabs, nur an `127.0.0.1`.
Gespeichert wird standardmäßig nur die Domain, nicht die volle URL. Private Fenster werden nie gemeldet.

**Chrome** (gilt auch für Edge):

1. `chrome://extensions` öffnen, oben rechts „Entwicklermodus“ einschalten.
2. „Entpackte Erweiterung laden“ und den Ordner `browser-extension/chrome` wählen.

**Firefox**:

1. `about:debugging#/runtime/this-firefox` öffnen, „Temporäres Add-on laden“ und
   `browser-extension/firefox/manifest.json` wählen.
2. In `about:addons` bei „Activity-Tracker“ unter „Berechtigungen“ den Zugriff auf `127.0.0.1` erlauben,
   falls Firefox ihn nicht schon beim Laden erteilt hat.

Ein temporäres Add-on verschwindet beim Neustart von Firefox. Dauerhaft geht es, wenn man die Erweiterung
bei Mozilla als „nicht gelistet“ signieren lässt; das ist ein späterer Schritt.

Ob es funktioniert, zeigt das Fenster oben unter der Gesamtzeit („Browser-Erweiterung: chrome meldete vor 3 s“).
Die Zeiten pro Domain stehen im Report (`--report`) und später im Dashboard.

## Einstellungen

Datei `%LOCALAPPDATA%\ActivityTracker\settings.properties` (neben der Datenbank), z.B.:

```
idleMinutes=5
```

| Schlüssel | Standard | Bedeutung |
| --- | --- | --- |
| `idleMinutes` | 3 | Minuten ohne Eingabe bis Leerlauf |
| `pollSeconds` | 1 | Abfrage-Intervall |
| `checkpointSeconds` | 15 | wie oft offene Intervalle gespeichert werden |
| `extensionPort` | 5612 | Port für die Browser-Erweiterung (bei Änderung auch in der Erweiterung anpassen) |
| `storeUrls` | false | `true` speichert die volle URL statt nur der Domain |

## Aufbau

- `capture`: Erfassung. `PlatformProbe` fragt das System ab, `PresenceTracker` erkennt Leerlauf,
  `ActivityRecorder` fasst gleiche Fenster zu Intervallen zusammen, `Sampler` taktet beides.
- `capture.windows`: Win32-Aufrufe per JNA (`GetForegroundWindow`, `GetLastInputInfo`).
- `capture.browser`: Empfänger für die Browser-Erweiterung (`TabServer`) und Zuordnung der Domain zum Fenster (`BrowserTabs`).
- `browser-extension`: die Erweiterung für Chrome und Firefox (gleiches Skript, eigene `manifest.json`).
- `store`: SQLite mit Migrationen unter `src/main/resources/db`.
- `timer`: Timer, Zeitblöcke, Nachbuchen, Summen (`TimerService`).
- `category`: Kategorien, Regeln und Zuordnung (`Categorizer`, `CategoryService`).
- `dashboard`: Daten und Geometrie für den 24-h-Ring (`DayData`, `RingMath`).
- `ui`: JavaFX-Fenster, Tagesansicht (`DayRing`, `DashboardView`), Kategorien (`CategoriesView`), Nachbuchen-Dialog, Tray-Symbol.
- `app`: Startpunkt, Einstellungen, Verdrahtung (`AppContext`).

Bekannte Grenzen: Store-Apps (z.B. Rechner, Einstellungen) erscheinen als `ApplicationFrameHost`;
bei Fenstern von Programmen mit Admin-Rechten ist der EXE-Pfad teils nicht lesbar.
