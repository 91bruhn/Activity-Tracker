package activitytracker.app;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Verhindert, dass die App zweimal läuft und doppelt erfasst. Die Sperre hält bis zum Prozessende. */
final class SingleInstance {

    private static FileChannel channel;
    private static FileLock lock;

    private SingleInstance() {
    }

    static synchronized boolean acquire(Path databaseFile) {
        try {
            Path lockFile = databaseFile.toAbsolutePath().resolveSibling("tracker.lock");
            Files.createDirectories(lockFile.getParent());
            channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE);
            lock = channel.tryLock();
            return lock != null;
        } catch (IOException e) {
            return false;
        }
    }
}
