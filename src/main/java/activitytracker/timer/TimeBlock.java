package activitytracker.timer;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Ein Zeitblock eines Timers. {@code end} ist {@code null}, solange der Timer läuft.
 * Die Dauer wird immer aus Start und Ende berechnet.
 */
public record TimeBlock(long id, long timerId, Instant start, Instant end, BlockSource source, String note) {

    public TimeBlock {
        Objects.requireNonNull(start);
        Objects.requireNonNull(source);
        if (end != null && end.isBefore(start)) {
            throw new IllegalArgumentException("Ende liegt vor dem Start");
        }
    }

    public boolean isRunning() {
        return end == null;
    }

    /** Ende, bei laufenden Blöcken {@code now}. */
    public Instant endOr(Instant now) {
        return end != null ? end : (now.isBefore(start) ? start : now);
    }

    /** Dauer innerhalb von [from, to); laufende Blöcke zählen bis {@code now}. */
    public Duration overlap(Instant from, Instant to, Instant now) {
        Instant s = start.isAfter(from) ? start : from;
        Instant e = endOr(now).isBefore(to) ? endOr(now) : to;
        return e.isAfter(s) ? Duration.between(s, e) : Duration.ZERO;
    }
}
