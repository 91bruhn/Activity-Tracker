package activitytracker.app;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Verhindert, dass die App zweimal läuft und doppelt erfasst. Die Sperre hält bis zum Prozessende.
 *
 * <p>Ein zweiter Start legt die Datei {@code show.request} neben die Sperre und beendet sich. Die laufende
 * Instanz bemerkt die Datei, löscht sie und holt ihr Fenster nach vorn.
 */
final class SingleInstance {

    private static final Logger LOG = Logger.getLogger(SingleInstance.class.getName());
    static final String SHOW_REQUEST = "show.request";

    private static FileChannel channel;
    private static FileLock lock;

    private SingleInstance() {
    }

    static synchronized boolean acquire(Path databaseFile) {
        try {
            Path lockFile = lockFile(databaseFile);
            Files.createDirectories(lockFile.getParent());
            channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            lock = channel.tryLock();
            return lock != null;
        } catch (IOException e) {
            return false;
        }
    }

    /** Bittet die laufende Instanz, ihr Fenster zu zeigen. */
    static boolean requestShow(Path databaseFile) {
        try {
            Files.writeString(showRequest(databaseFile), Long.toString(System.currentTimeMillis()));
            return true;
        } catch (IOException e) {
            LOG.log(Level.FINE, "show.request nicht schreibbar", e);
            return false;
        }
    }

    /** Prüft im Hintergrund regelmäßig auf Anfragen eines zweiten Starts und ruft dann {@code onShow} auf. */
    static Thread watchShowRequests(Path databaseFile, Duration interval, Runnable onShow) {
        Path request = showRequest(databaseFile);
        Thread t = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                if (consume(request)) {
                    onShow.run();
                }
                try {
                    Thread.sleep(interval.toMillis());
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "show-request-watch");
        t.setDaemon(true);
        try {
            Files.deleteIfExists(request); // alte Anfrage von vor dem Start ignorieren
        } catch (IOException ignored) {
            // nicht schlimm, dann öffnet sich das Fenster einmal mehr
        }
        t.start();
        return t;
    }

    static boolean consume(Path request) {
        try {
            return Files.deleteIfExists(request);
        } catch (IOException e) {
            return false;
        }
    }

    private static Path lockFile(Path databaseFile) {
        return databaseFile.toAbsolutePath().resolveSibling("tracker.lock");
    }

    static Path showRequest(Path databaseFile) {
        return databaseFile.toAbsolutePath().resolveSibling(SHOW_REQUEST);
    }
}
