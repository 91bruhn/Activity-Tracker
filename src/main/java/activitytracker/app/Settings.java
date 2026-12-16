package activitytracker.app;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Properties;

/**
 * Einstellungen. Sie stehen in {@code settings.properties} neben der Datenbank, z.B.
 * {@code %LOCALAPPDATA%\ActivityTracker\settings.properties} mit der Zeile {@code idleMinutes=5}.
 * Eine System-Property mit Praefix {@code tracker.} (z.B. {@code -Dtracker.idleMinutes=5}) hat Vorrang.
 *
 * @param idleThreshold   ab wann keine Eingabe als Leerlauf gilt (Standard 3 min)
 * @param pollInterval    wie oft das System abgefragt wird
 * @param checkpointEvery wie oft offene Intervalle gespeichert werden
 * @param databaseFile    Pfad zur SQLite-Datei
 * @param extensionPort   Port, an den die Browser-Erweiterung meldet (Standard 5612)
 * @param storeUrls       volle URLs speichern statt nur der Domain (Standard aus)
 */
public record Settings(Duration idleThreshold, Duration pollInterval, Duration checkpointEvery, Path databaseFile,
                       int extensionPort, boolean storeUrls) {

    static final String FILE_NAME = "settings.properties";

    /** Liegen zwei Abfragen weiter als das auseinander, war der Rechner z.B. im Standby. */
    public Duration maxGap() {
        return pollInterval.multipliedBy(10).plusSeconds(5);
    }

    public static Settings load() {
        String db = System.getProperty("tracker.db");
        Path dbFile = db != null ? Path.of(db) : defaultDatabaseFile();
        Properties file = readFile(dbFile.toAbsolutePath().resolveSibling(FILE_NAME));
        return new Settings(
                Duration.ofMinutes(number("idleMinutes", 3, file)),
                Duration.ofSeconds(number("pollSeconds", 1, file)),
                Duration.ofSeconds(number("checkpointSeconds", 15, file)),
                dbFile,
                (int) number("extensionPort", 5612, file),
                Boolean.parseBoolean(System.getProperty("tracker.storeUrls", file.getProperty("storeUrls", "false")).strip()));
    }

    private static long number(String key, long fallback, Properties file) {
        String value = System.getProperty("tracker." + key, file.getProperty(key));
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            long n = Long.parseLong(value.strip());
            if (n <= 0) {
                throw new NumberFormatException();
            }
            return n;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Einstellung " + key + " muss eine positive ganze Zahl sein, nicht \"" + value + "\"");
        }
    }

    private static Properties readFile(Path file) {
        Properties p = new Properties();
        if (Files.isRegularFile(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                p.load(r);
            } catch (IOException e) {
                throw new UncheckedIOException("Einstellungen nicht lesbar: " + file, e);
            }
        }
        return p;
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
