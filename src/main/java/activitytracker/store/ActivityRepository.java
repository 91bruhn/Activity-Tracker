package activitytracker.store;

import activitytracker.capture.ForegroundWindow;
import activitytracker.capture.IntervalStore;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

public final class ActivityRepository implements IntervalStore<ForegroundWindow> {

    private final Database db;
    private final Supplier<ZoneId> zone;

    public ActivityRepository(Database db, Supplier<ZoneId> zone) {
        this.db = Objects.requireNonNull(db);
        this.zone = Objects.requireNonNull(zone);
    }

    @Override
    public long open(ForegroundWindow w, Instant start) {
        String sql = "INSERT INTO activity (start_ms, end_ms, tz, app, exe, title) VALUES (?, ?, ?, ?, ?, ?)";
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, start.toEpochMilli());
                ps.setLong(2, start.toEpochMilli());
                ps.setString(3, zone.get().getId());
                ps.setString(4, w.app());
                ps.setString(5, w.exePath());
                ps.setString(6, w.title());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            } catch (SQLException e) {
                throw new StoreException("Aktivitaet nicht gespeichert", e);
            }
        }
    }

    @Override
    public void updateEnd(long id, Instant end) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement("UPDATE activity SET end_ms = ? WHERE id = ?")) {
                ps.setLong(1, end.toEpochMilli());
                ps.setLong(2, id);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new StoreException("Aktivitaet nicht aktualisiert", e);
            }
        }
    }

    /** Summe pro App im Zeitraum [from, to), Intervalle am Rand werden abgeschnitten. Groesste zuerst. */
    public List<AppTotal> totalsByApp(Instant from, Instant to) {
        String sql = """
                SELECT app, SUM(MIN(end_ms, ?) - MAX(start_ms, ?)) AS ms
                FROM activity
                WHERE end_ms > ? AND start_ms < ?
                GROUP BY app
                ORDER BY ms DESC
                """;
        long f = from.toEpochMilli();
        long t = to.toEpochMilli();
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql)) {
                ps.setLong(1, t);
                ps.setLong(2, f);
                ps.setLong(3, f);
                ps.setLong(4, t);
                List<AppTotal> result = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new AppTotal(rs.getString(1), Duration.ofMillis(rs.getLong(2))));
                    }
                }
                return result;
            } catch (SQLException e) {
                throw new StoreException("Auswertung fehlgeschlagen", e);
            }
        }
    }

    public record AppTotal(String app, Duration total) {
    }
}
