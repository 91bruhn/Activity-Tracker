package activitytracker.app;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Einstellungen. Vorerst ueber System-Properties, z.B. {@code -Dtracker.idleMinutes=5}.
 *
 * @param idleThreshold   ab wann keine Eingabe als Leerlauf gilt (Standard 3 min)
 * @param pollInterval    wie oft das System abgefragt wird
 * @param checkpointEvery wie oft offene Intervalle gespeichert werden
 * @param databaseFile    Pfad zur SQLite-Datei
 */
public record Settings(Duration idleThreshold, Duration pollInterval, Duration checkpointEvery, Path databaseFile) {

    /** Liegen zwei Abfragen weiter als das auseinander, war der Rechner z.B. im Standby. */
    public Duration maxGap() {
        return pollInterval.multipliedBy(10).plusSeconds(5);
    }

    public static Settings fromSystemProperties() {
        long idleMinutes = Long.getLong("tracker.idleMinutes", 3);
        long pollSeconds = Long.getLong("tracker.pollSeconds", 1);
        long checkpointSeconds = Long.getLong("tracker.checkpointSeconds", 15);
        String db = System.getProperty("tracker.db");
        return new Settings(
                Duration.ofMinutes(idleMinutes),
                Duration.ofSeconds(pollSeconds),
                Duration.ofSeconds(checkpointSeconds),
                db != null ? Path.of(db) : defaultDatabaseFile());
    }

    /** Windows: %LOCALAPPDATA%\ActivityTracker\tracker.db, sonst ~/.activity-tracker/tracker.db. */
    static Path defaultDatabaseFile() {
        String localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            return Path.of(localAppData, "ActivityTracker", "tracker.db");
        }
        return Path.of(System.getProperty("user.home"), ".activity-tracker", "tracker.db");
    }
}
