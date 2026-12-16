package activitytracker.app;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SettingsTest {

    @TempDir
    Path dir;

    @AfterEach
    void clear() {
        System.clearProperty("tracker.db");
        System.clearProperty("tracker.idleMinutes");
    }

    @Test
    void defaultsWithoutFile() {
        System.setProperty("tracker.db", dir.resolve("tracker.db").toString());
        Settings s = Settings.load();
        assertEquals(Duration.ofMinutes(3), s.idleThreshold());
        assertEquals(Duration.ofSeconds(1), s.pollInterval());
    }

    @Test
    void fileNextToDatabaseAndSystemPropertyWins() throws IOException {
        System.setProperty("tracker.db", dir.resolve("tracker.db").toString());
        Files.writeString(dir.resolve(Settings.FILE_NAME), "idleMinutes=5\npollSeconds=2\n");
        assertEquals(Duration.ofMinutes(5), Settings.load().idleThreshold());
        assertEquals(Duration.ofSeconds(2), Settings.load().pollInterval());

        System.setProperty("tracker.idleMinutes", "7");
        assertEquals(Duration.ofMinutes(7), Settings.load().idleThreshold());
    }

    @Test
    void rejectsInvalidValues() throws IOException {
        System.setProperty("tracker.db", dir.resolve("tracker.db").toString());
        Files.writeString(dir.resolve(Settings.FILE_NAME), "idleMinutes=drei\n");
        assertThrows(IllegalArgumentException.class, Settings::load);
    }
}
