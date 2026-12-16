package activitytracker.app;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SingleInstanceTest {

    @TempDir
    Path dir;

    @Test
    void secondStartAsksRunningInstanceToShowWindow() throws Exception {
        Path db = dir.resolve("tracker.db");
        Files.writeString(SingleInstance.showRequest(db), "alt"); // Rest von früher wird ignoriert
        CountDownLatch shown = new CountDownLatch(1);
        Thread watcher = SingleInstance.watchShowRequests(db, Duration.ofMillis(20), shown::countDown);
        try {
            assertFalse(shown.await(150, TimeUnit.MILLISECONDS));
            assertTrue(SingleInstance.requestShow(db));
            assertTrue(shown.await(2, TimeUnit.SECONDS));
            assertFalse(Files.exists(SingleInstance.showRequest(db)));
        } finally {
            watcher.interrupt();
        }
    }
}
