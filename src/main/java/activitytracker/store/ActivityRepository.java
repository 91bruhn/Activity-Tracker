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
        String sql = "INSERT INTO activity (start_ms, end_ms, tz, app, exe, title, domain, url) VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, start.toEpochMilli());
                ps.setLong(2, start.toEpochMilli());
                ps.setString(3, zone.get().getId());
                ps.setString(4, w.app());
                ps.setString(5, w.exePath());
                ps.setString(6, w.title());
                ps.setString(7, w.domain().isEmpty() ? null : w.domain());
                ps.setString(8, w.url().isEmpty() ? null : w.url());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            } catch (SQLException e) {
                throw new StoreException("Aktivität nicht gespeichert", e);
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
                throw new StoreException("Aktivität nicht aktualisiert", e);
            }
        }
    }

    /** Summe pro App im Zeitraum [from, to), Intervalle am Rand werden abgeschnitten. Größte zuerst. */
    public List<AppTotal> totalsByApp(Instant from, Instant to) {
        return totalsBy("app", "1 = 1", from, to);
    }

    /** Summe pro Domain im Zeitraum [from, to), nur Zeiten mit bekannter Domain. Größte zuerst. */
    public List<AppTotal> totalsByDomain(Instant from, Instant to) {
        return totalsBy("domain", "domain IS NOT NULL", from, to);
    }

    private List<AppTotal> totalsBy(String column, String filter, Instant from, Instant to) {
        String sql = "SELECT " + column + ", SUM(MIN(end_ms, ?) - MAX(start_ms, ?)) AS ms FROM activity"
                + " WHERE end_ms > ? AND start_ms < ? AND " + filter
                + " GROUP BY " + column + " ORDER BY ms DESC";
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

    /** Alle Aktivitäten, die [from, to) berühren, nach Start sortiert. */
    public List<ActivitySpan> between(Instant from, Instant to) {
        String sql = "SELECT start_ms, end_ms, app, domain, title FROM activity WHERE end_ms > ? AND start_ms < ? ORDER BY start_ms";
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql)) {
                ps.setLong(1, from.toEpochMilli());
                ps.setLong(2, to.toEpochMilli());
                List<ActivitySpan> result = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        String domain = rs.getString(4);
                        result.add(new ActivitySpan(Instant.ofEpochMilli(rs.getLong(1)), Instant.ofEpochMilli(rs.getLong(2)),
                                rs.getString(3), domain == null ? "" : domain, rs.getString(5)));
                    }
                }
                return result;
            } catch (SQLException e) {
                throw new StoreException("Aktivitäten nicht lesbar", e);
            }
        }
    }

    public record ActivitySpan(Instant start, Instant end, String app, String domain, String title) {

        /** Domain, falls bekannt, sonst App-Name. */
        public String key() {
            return domain.isEmpty() ? app : domain;
        }
    }

    /** {@code app} ist je nach Auswertung der App-Name oder die Domain. */
    public record AppTotal(String app, Duration total) {
    }
}
