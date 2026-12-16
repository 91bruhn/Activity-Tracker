package activitytracker.store;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Die lokale SQLite-Datei. Migrationen liegen unter {@code src/main/resources/db} und werden
 * ueber {@code PRAGMA user_version} nachgehalten.
 */
public final class Database implements AutoCloseable {

    /** Reihenfolge = Versionsnummer. Neue Migrationen nur hinten anhaengen. */
    static final List<String> MIGRATIONS = List.of("db/V1__schema.sql");

    private final Connection connection;

    private Database(Connection connection) {
        this.connection = connection;
    }

    public static Database open(Path file) {
        try {
            Path parent = file.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Connection c = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
            try (Statement s = c.createStatement()) {
                s.execute("PRAGMA journal_mode = WAL");
                s.execute("PRAGMA foreign_keys = ON");
            }
            Database db = new Database(c);
            db.migrate();
            return db;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (SQLException e) {
            throw new StoreException("Datenbank konnte nicht geoeffnet werden: " + file, e);
        }
    }

    public synchronized int schemaVersion() {
        try (Statement s = connection.createStatement(); ResultSet rs = s.executeQuery("PRAGMA user_version")) {
            return rs.getInt(1);
        } catch (SQLException e) {
            throw new StoreException("Schema-Version nicht lesbar", e);
        }
    }

    private synchronized void migrate() throws SQLException {
        int version = schemaVersion();
        for (int i = version; i < MIGRATIONS.size(); i++) {
            String sql = readResource(MIGRATIONS.get(i));
            connection.setAutoCommit(false);
            try (Statement s = connection.createStatement()) {
                for (String statement : splitStatements(sql)) {
                    s.execute(statement);
                }
                s.execute("PRAGMA user_version = " + (i + 1));
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    /** Trennt an Semikolons; Kommentarzeilen werden entfernt. Reicht fuer unsere einfachen Migrationen. */
    static List<String> splitStatements(String sql) {
        StringBuilder cleaned = new StringBuilder();
        for (String line : sql.split("\\R")) {
            if (!line.strip().startsWith("--")) {
                cleaned.append(line).append('\n');
            }
        }
        return java.util.Arrays.stream(cleaned.toString().split(";"))
                .map(String::strip)
                .filter(s -> !s.isEmpty())
                .toList();
    }

    private static String readResource(String name) {
        try (InputStream in = Database.class.getClassLoader().getResourceAsStream(name)) {
            if (in == null) {
                throw new IllegalStateException("Migration fehlt: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    Connection connection() {
        return connection;
    }

    @Override
    public synchronized void close() {
        try {
            connection.close();
        } catch (SQLException e) {
            throw new StoreException("Datenbank konnte nicht geschlossen werden", e);
        }
    }
}
