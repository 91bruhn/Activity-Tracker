# Activity-Tracker

Ein lokaler Zeit- und Aktivitäts-Tracker für Windows, geschrieben in Java.

- Benannte Timer (z.B. Fokus, Ablenkung, lockere Arbeit), parallel startbar und pausierbar
- Zeiten nachträglich buchen, immer mit Uhrzeit (z.B. 12:00 bis 13:20 Mittagspause)
- Leerlauf-Erkennung über Maus und Tastatur (Standard: 3 Minuten)
- Erkennung der aktiven App und, per Browser-Erweiterung, der besuchten Domain
- Dashboard als JavaFX-Fenster mit 24-h-Ring

Alle Daten bleiben lokal in einer SQLite-Datei.

Der Status der Meilensteine steht in [docs/ROADMAP.md](docs/ROADMAP.md).

## Starten (Meilenstein 1)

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
mvn compile exec:java                             # Erfassung starten, beenden mit Strg+C
mvn compile exec:java -Dexec.args="--report"      # Zeiten von heute pro App
```

`compile` gehört dazu: `exec:java` allein übersetzt den Code nicht.

Einstellungen per System-Property, z.B. `mvn compile exec:java -Dtracker.idleMinutes=5`:

| Property | Standard | Bedeutung |
| --- | --- | --- |
| `tracker.idleMinutes` | 3 | Minuten ohne Eingabe bis Leerlauf |
| `tracker.pollSeconds` | 1 | Abfrage-Intervall |
| `tracker.checkpointSeconds` | 15 | wie oft offene Intervalle gespeichert werden |
| `tracker.db` | `%LOCALAPPDATA%\ActivityTracker\tracker.db` | Pfad zur Datenbank |

## Aufbau

- `capture`: Erfassung. `PlatformProbe` fragt das System ab, `PresenceTracker` erkennt Leerlauf,
  `ActivityRecorder` fasst gleiche Fenster zu Intervallen zusammen, `Sampler` taktet beides.
- `capture.windows`: Win32-Aufrufe per JNA (`GetForegroundWindow`, `GetLastInputInfo`).
- `store`: SQLite mit Migrationen unter `src/main/resources/db`.
- `app`: Startpunkt und Einstellungen.

Bekannte Grenzen: Store-Apps (z.B. Rechner, Einstellungen) erscheinen als `ApplicationFrameHost`;
bei Fenstern von Programmen mit Admin-Rechten ist der EXE-Pfad teils nicht lesbar.
