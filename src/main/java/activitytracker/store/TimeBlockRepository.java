package activitytracker.store;

import activitytracker.timer.BlockSource;
import activitytracker.timer.TimeBlock;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

public final class TimeBlockRepository {

    private static final String COLUMNS = "id, timer_id, start_ms, end_ms, source, note";

    private final Database db;
    private final Supplier<ZoneId> zone;

    public TimeBlockRepository(Database db, Supplier<ZoneId> zone) {
        this.db = Objects.requireNonNull(db);
        this.zone = Objects.requireNonNull(zone);
    }

    /** Legt einen Block an; {@code end == null} bedeutet: läuft. */
    public TimeBlock insert(long timerId, Instant start, Instant end, BlockSource source, String note) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(
                    "INSERT INTO time_block (timer_id, start_ms, end_ms, tz, source, note) VALUES (?, ?, ?, ?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, timerId);
                ps.setLong(2, start.toEpochMilli());
                setNullableInstant(ps, 3, end);
                ps.setString(4, zone.get().getId());
                ps.setString(5, source.dbValue());
                ps.setString(6, note);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new TimeBlock(keys.getLong(1), timerId, start, end, source, note);
                }
            } catch (SQLException e) {
                throw new StoreException("Zeitblock nicht gespeichert", e);
            }
        }
    }

    public void update(TimeBlock block) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(
                    "UPDATE time_block SET timer_id = ?, start_ms = ?, end_ms = ?, source = ?, note = ? WHERE id = ?")) {
                ps.setLong(1, block.timerId());
                ps.setLong(2, block.start().toEpochMilli());
                setNullableInstant(ps, 3, block.end());
                ps.setString(4, block.source().dbValue());
                ps.setString(5, block.note());
                ps.setLong(6, block.id());
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new StoreException("Zeitblock nicht aktualisiert", e);
            }
        }
    }

    public void delete(long id) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement("DELETE FROM time_block WHERE id = ?")) {
                ps.setLong(1, id);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new StoreException("Zeitblock nicht gelöscht", e);
            }
        }
    }

    public List<TimeBlock> running() {
        return query("SELECT " + COLUMNS + " FROM time_block WHERE end_ms IS NULL ORDER BY start_ms");
    }

    /** Blöcke, die [from, to) berühren, laufende eingeschlossen. Nach Start sortiert. */
    public List<TimeBlock> overlapping(Instant from, Instant to) {
        return query("SELECT " + COLUMNS + " FROM time_block WHERE start_ms < ? AND (end_ms IS NULL OR end_ms > ?) ORDER BY start_ms",
                to.toEpochMilli(), from.toEpochMilli());
    }

    private List<TimeBlock> query(String sql, long... params) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql)) {
                for (int i = 0; i < params.length; i++) {
                    ps.setLong(i + 1, params[i]);
                }
                List<TimeBlock> result = new ArrayList<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        long endMs = rs.getLong(4);
                        Instant end = rs.wasNull() ? null : Instant.ofEpochMilli(endMs);
                        result.add(new TimeBlock(rs.getLong(1), rs.getLong(2), Instant.ofEpochMilli(rs.getLong(3)), end,
                                BlockSource.fromDb(rs.getString(5)), rs.getString(6)));
                    }
                }
                return result;
            } catch (SQLException e) {
                throw new StoreException("Zeitblöcke nicht lesbar", e);
            }
        }
    }

    private static void setNullableInstant(PreparedStatement ps, int index, Instant value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setLong(index, value.toEpochMilli());
        }
    }
}
