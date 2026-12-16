package activitytracker.capture;

import java.time.Duration;
import java.time.Instant;

/** Ein noch offenes, bereits gespeichertes Intervall. Nur fuer die Tracker in diesem Paket. */
final class OpenInterval<T> {

    final long id;
    final T value;
    final Instant start;
    Instant end;
    private Instant lastCheckpoint;

    OpenInterval(long id, T value, Instant start) {
        this.id = id;
        this.value = value;
        this.start = start;
        this.end = start;
        this.lastCheckpoint = start;
    }

    /** Verlaengert das Intervall und schreibt das Ende, wenn seit dem letzten Schreiben {@code every} vergangen ist. */
    void extendTo(Instant newEnd, Duration every, IntervalStore<T> store) {
        end = newEnd;
        if (Duration.between(lastCheckpoint, newEnd).compareTo(every) >= 0) {
            store.updateEnd(id, end);
            lastCheckpoint = end;
        }
    }

    /** Schliesst das Intervall endgueltig. Ein Ende vor dem Start wird auf den Start gesetzt. */
    void closeAt(Instant closeAt, IntervalStore<T> store) {
        end = closeAt.isBefore(start) ? start : closeAt;
        store.updateEnd(id, end);
    }
}
