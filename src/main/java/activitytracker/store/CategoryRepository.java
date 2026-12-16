package activitytracker.store;

import activitytracker.category.Category;
import activitytracker.category.Rule;
import activitytracker.category.RuleField;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Kategorien und ihre Regeln. */
public final class CategoryRepository {

    private final Database db;

    public CategoryRepository(Database db) {
        this.db = Objects.requireNonNull(db);
    }

    public Category createCategory(String name, String color) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(
                    "INSERT INTO category (name, color) VALUES (?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, name);
                ps.setString(2, color);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new Category(keys.getLong(1), name, color);
                }
            } catch (SQLException e) {
                throw new StoreException("Kategorie \"" + name + "\" nicht angelegt (Name schon vergeben?)", e);
            }
        }
    }

    public void updateCategory(Category c) {
        execute("UPDATE category SET name = ?, color = ? WHERE id = ?", c.name(), c.color(), c.id());
    }

    /** Löscht die Kategorie samt ihrer Regeln. */
    public void deleteCategory(long id) {
        synchronized (db) {
            execute("DELETE FROM rule WHERE category_id = ?", id);
            execute("DELETE FROM category WHERE id = ?", id);
        }
    }

    public List<Category> categories() {
        synchronized (db) {
            try (Statement s = db.connection().createStatement();
                 ResultSet rs = s.executeQuery("SELECT id, name, color FROM category ORDER BY id")) {
                List<Category> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(new Category(rs.getLong(1), rs.getString(2), rs.getString(3)));
                }
                return result;
            } catch (SQLException e) {
                throw new StoreException("Kategorien nicht lesbar", e);
            }
        }
    }

    public Rule createRule(long categoryId, RuleField field, String pattern, int priority) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(
                    "INSERT INTO rule (category_id, field, pattern, priority) VALUES (?, ?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, categoryId);
                ps.setString(2, field.dbValue());
                ps.setString(3, pattern.strip());
                ps.setInt(4, priority);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new Rule(keys.getLong(1), categoryId, field, pattern, priority);
                }
            } catch (SQLException e) {
                throw new StoreException("Regel nicht angelegt", e);
            }
        }
    }

    public void deleteRule(long id) {
        execute("DELETE FROM rule WHERE id = ?", id);
    }

    public List<Rule> rules() {
        synchronized (db) {
            try (Statement s = db.connection().createStatement();
                 ResultSet rs = s.executeQuery("SELECT id, category_id, field, pattern, priority FROM rule ORDER BY id")) {
                List<Rule> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(new Rule(rs.getLong(1), rs.getLong(2), RuleField.fromDb(rs.getString(3)), rs.getString(4), rs.getInt(5)));
                }
                return result;
            } catch (SQLException e) {
                throw new StoreException("Regeln nicht lesbar", e);
            }
        }
    }

    public boolean isEmpty() {
        return categories().isEmpty();
    }

    private void execute(String sql, Object... params) {
        synchronized (db) {
            try (PreparedStatement ps = db.connection().prepareStatement(sql)) {
                for (int i = 0; i < params.length; i++) {
                    ps.setObject(i + 1, params[i]);
                }
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new StoreException("Speichern fehlgeschlagen", e);
            }
        }
    }
}
