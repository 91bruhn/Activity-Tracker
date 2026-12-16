package activitytracker.store;

import activitytracker.timer.Timer;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class TimerRepository {

    private final Database db;

    public TimerRepository(Database db) {
        this.db = Objects.requireNonNull(db);
    }

    public Timer create(String name, String color) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(
                    "INSERT INTO timer (name, color) VALUES (?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, name);
                ps.setString(2, color);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new Timer(keys.getLong(1), name, color, false);
                }
            } catch (SQLException e) {
                throw new StoreException("Timer \"" + name + "\" nicht angelegt (Name schon vergeben?)", e);
            }
        }
    }

    public void update(Timer timer) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(
                    "UPDATE timer SET name = ?, color = ?, archived = ? WHERE id = ?")) {
                ps.setString(1, timer.name());
                ps.setString(2, timer.color());
                ps.setInt(3, timer.archived() ? 1 : 0);
                ps.setLong(4, timer.id());
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new StoreException("Timer nicht gespeichert", e);
            }
        }
    }

    /** Alle nicht archivierten Timer in Anlage-Reihenfolge. */
    public List<Timer> active() {
        synchronized (db) {
            try (Statement s = db.connection().createStatement();
                 ResultSet rs = s.executeQuery("SELECT id, name, color, archived FROM timer WHERE archived = 0 ORDER BY id")) {
                List<Timer> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(new Timer(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getInt(4) != 0));
                }
                return result;
            } catch (SQLException e) {
                throw new StoreException("Timer nicht lesbar", e);
            }
        }
    }

    public boolean isEmpty() {
        synchronized (db) {
            try (Statement s = db.connection().createStatement();
                 ResultSet rs = s.executeQuery("SELECT COUNT(*) FROM timer")) {
                return rs.getLong(1) == 0;
            } catch (SQLException e) {
                throw new StoreException("Timer nicht lesbar", e);
            }
        }
    }
}
