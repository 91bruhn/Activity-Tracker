package activitytracker.store;

import activitytracker.capture.IntervalStore;
import activitytracker.capture.PresenceState;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Objects;
import java.util.function.Supplier;

public final class PresenceRepository implements IntervalStore<PresenceState> {

    private final Database db;
    private final Supplier<ZoneId> zone;

    public PresenceRepository(Database db, Supplier<ZoneId> zone) {
        this.db = Objects.requireNonNull(db);
        this.zone = Objects.requireNonNull(zone);
    }

    @Override
    public long open(PresenceState state, Instant start) {
        String sql = "INSERT INTO presence (start_ms, end_ms, tz, state) VALUES (?, ?, ?, ?)";
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, start.toEpochMilli());
                ps.setLong(2, start.toEpochMilli());
                ps.setString(3, zone.get().getId());
                ps.setString(4, state.dbValue());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return keys.getLong(1);
                }
            } catch (SQLException e) {
                throw new StoreException("Anwesenheit nicht gespeichert", e);
            }
        }
    }

    @Override
    public void updateEnd(long id, Instant end) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement("UPDATE presence SET end_ms = ? WHERE id = ?")) {
                ps.setLong(1, end.toEpochMilli());
                ps.setLong(2, id);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new StoreException("Anwesenheit nicht aktualisiert", e);
            }
        }
    }

    /** Gesamtzeit eines Zustands im Zeitraum [from, to). */
    public Duration total(PresenceState state, Instant from, Instant to) {
        String sql = """
                SELECT COALESCE(SUM(MIN(end_ms, ?) - MAX(start_ms, ?)), 0)
                FROM presence
                WHERE state = ? AND end_ms > ? AND start_ms < ?
                """;
        long f = from.toEpochMilli();
        long t = to.toEpochMilli();
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql)) {
                ps.setLong(1, t);
                ps.setLong(2, f);
                ps.setString(3, state.dbValue());
                ps.setLong(4, f);
                ps.setLong(5, t);
                try (ResultSet rs = ps.executeQuery()) {
                    return Duration.ofMillis(rs.getLong(1));
                }
            } catch (SQLException e) {
                throw new StoreException("Auswertung fehlgeschlagen", e);
            }
        }
    }

    /** Intervalle eines Zustands, die [from, to) berühren, als Paare [start, ende]. */
    public java.util.List<Instant[]> between(PresenceState state, Instant from, Instant to) {
        String sql = "SELECT start_ms, end_ms FROM presence WHERE state = ? AND end_ms > ? AND start_ms < ? ORDER BY start_ms";
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql)) {
                ps.setString(1, state.dbValue());
                ps.setLong(2, from.toEpochMilli());
                ps.setLong(3, to.toEpochMilli());
                java.util.List<Instant[]> result = new java.util.ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        result.add(new Instant[]{Instant.ofEpochMilli(rs.getLong(1)), Instant.ofEpochMilli(rs.getLong(2))});
                    }
                }
                return result;
            } catch (SQLException e) {
                throw new StoreException("Anwesenheit nicht lesbar", e);
            }
        }
    }

    /** Spätestes gespeichertes Ende, z.B. um nach einem Absturz offene Timer sinnvoll zu schließen. */
    public java.util.Optional<Instant> latestEnd() {
        synchronized (db) {
            try (Statement s = db.connection().createStatement();
                 ResultSet rs = s.executeQuery("SELECT MAX(end_ms) FROM presence")) {
                long ms = rs.getLong(1);
                return rs.wasNull() ? java.util.Optional.empty() : java.util.Optional.of(Instant.ofEpochMilli(ms));
            } catch (SQLException e) {
                throw new StoreException("Anwesenheit nicht lesbar", e);
            }
        }
    }
}
