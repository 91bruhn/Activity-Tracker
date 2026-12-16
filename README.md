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
- **Zeit nachbuchen**: Timer, Tag und zwei von drei Angaben (Start, Ende, Dauer), z.B. Start `12:00` (oder kurz `1200`)
  und Dauer `1 h 20 min`. Dauer geht auch als `80` (Minuten) oder `1:20`.
- **Bearbeiten**: Doppelklick auf einen Block oder „Bearbeiten“. Laufende Blöcke erst pausieren.
- **Leerlauf**: nach 3 Minuten ohne Maus oder Tastatur werden laufende Timer zum Zeitpunkt der letzten
  Eingabe pausiert. Bei Rückkehr laufen sie automatisch weiter, und ein Hinweis bietet an, die
  Leerlaufzeit einem Timer zuzubuchen oder sie zu verwerfen.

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

## Aufbau

- `capture`: Erfassung. `PlatformProbe` fragt das System ab, `PresenceTracker` erkennt Leerlauf,
  `ActivityRecorder` fasst gleiche Fenster zu Intervallen zusammen, `Sampler` taktet beides.
- `capture.windows`: Win32-Aufrufe per JNA (`GetForegroundWindow`, `GetLastInputInfo`).
- `store`: SQLite mit Migrationen unter `src/main/resources/db`.
- `timer`: Timer, Zeitblöcke, Nachbuchen, Summen (`TimerService`).
- `ui`: JavaFX-Fenster, Nachbuchen-Dialog, Tray-Symbol.
- `app`: Startpunkt, Einstellungen, Verdrahtung (`AppContext`).

Bekannte Grenzen: Store-Apps (z.B. Rechner, Einstellungen) erscheinen als `ApplicationFrameHost`;
bei Fenstern von Programmen mit Admin-Rechten ist der EXE-Pfad teils nicht lesbar.
