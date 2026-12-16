package activitytracker.store;

import activitytracker.capture.ForegroundWindow;
import activitytracker.capture.PresenceState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DatabaseTest {

    private static final Instant T0 = Instant.parse("2026-12-16T11:00:00Z");
    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");

    @TempDir
    Path dir;

    @Test
    void migratesToLatestVersionAndIsIdempotent() {
        Path file = dir.resolve("sub/tracker.db");
        try (Database db = Database.open(file)) {
            assertEquals(Database.MIGRATIONS.size(), db.schemaVersion());
        }
        try (Database db = Database.open(file)) {
            assertEquals(Database.MIGRATIONS.size(), db.schemaVersion());
        }
    }

    @Test
    void totalsByAppClipToRangeAndSortDescending() {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            ActivityRepository repo = new ActivityRepository(db, () -> BERLIN);
            ForegroundWindow word = new ForegroundWindow("WINWORD", "", "a");
            ForegroundWindow chrome = new ForegroundWindow("chrome", "", "b");

            repo.updateEnd(repo.open(word, T0), T0.plus(Duration.ofMinutes(30)));
            repo.updateEnd(repo.open(chrome, T0.plus(Duration.ofMinutes(30))), T0.plus(Duration.ofMinutes(40)));
            // ragt ueber das Ende des Zeitraums hinaus, nur 5 min zaehlen
            repo.updateEnd(repo.open(chrome, T0.plus(Duration.ofMinutes(55))), T0.plus(Duration.ofMinutes(90)));

            List<ActivityRepository.AppTotal> totals = repo.totalsByApp(T0, T0.plus(Duration.ofHours(1)));

            assertEquals(List.of(
                    new ActivityRepository.AppTotal("WINWORD", Duration.ofMinutes(30)),
                    new ActivityRepository.AppTotal("chrome", Duration.ofMinutes(15))), totals);
        }
    }

    @Test
    void totalsByDomainOnlyCountKnownDomains() {
        try (Database db = Database.open(dir.resolve("d.db"))) {
            ActivityRepository repo = new ActivityRepository(db, () -> BERLIN);
            ForegroundWindow chrome = new ForegroundWindow("chrome", "", "x");
            repo.updateEnd(repo.open(chrome.withTab("reddit.com", ""), T0), T0.plus(Duration.ofMinutes(20)));
            repo.updateEnd(repo.open(chrome.withTab("arxiv.org", ""), T0.plus(Duration.ofMinutes(20))), T0.plus(Duration.ofMinutes(50)));
            repo.updateEnd(repo.open(chrome, T0.plus(Duration.ofMinutes(50))), T0.plus(Duration.ofMinutes(55)));

            assertEquals(List.of(
                    new ActivityRepository.AppTotal("arxiv.org", Duration.ofMinutes(30)),
                    new ActivityRepository.AppTotal("reddit.com", Duration.ofMinutes(20))),
                    repo.totalsByDomain(T0, T0.plus(Duration.ofHours(1))));
            assertEquals(Duration.ofMinutes(55), repo.totalsByApp(T0, T0.plus(Duration.ofHours(1))).get(0).total());
        }
    }

    @Test
    void presenceTotalsPerState() {
        try (Database db = Database.open(dir.resolve("p.db"))) {
            PresenceRepository repo = new PresenceRepository(db, () -> BERLIN);
            repo.updateEnd(repo.open(PresenceState.ACTIVE, T0), T0.plus(Duration.ofMinutes(50)));
            repo.updateEnd(repo.open(PresenceState.IDLE, T0.plus(Duration.ofMinutes(50))), T0.plus(Duration.ofMinutes(70)));

            Instant to = T0.plus(Duration.ofHours(2));
            assertEquals(Duration.ofMinutes(50), repo.total(PresenceState.ACTIVE, T0, to));
            assertEquals(Duration.ofMinutes(20), repo.total(PresenceState.IDLE, T0, to));
        }
    }

    @Test
    void endBeforeStartIsRejectedBySchema() throws SQLException {
        try (Database db = Database.open(dir.resolve("c.db")); Statement s = db.connection().createStatement()) {
            assertThrows(SQLException.class, () -> s.execute(
                    "INSERT INTO presence (start_ms, end_ms, tz, state) VALUES (10, 5, 'UTC', 'active')"));
        }
    }

    @Test
    void splitStatementsIgnoresComments() {
        assertEquals(List.of("CREATE TABLE a (x INT)", "CREATE TABLE b (y INT)"),
                Database.splitStatements("-- Kommentar\nCREATE TABLE a (x INT);\n\nCREATE TABLE b (y INT);\n"));
    }
}
