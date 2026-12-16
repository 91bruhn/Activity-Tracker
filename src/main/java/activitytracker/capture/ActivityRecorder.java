package activitytracker.capture;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Fuehrt aufeinanderfolgende Abfragen desselben Fensters zu einem Intervall zusammen
 * (Heartbeat-Prinzip wie bei ActivityWatch).
 */
public final class ActivityRecorder {

    private final IntervalStore<ForegroundWindow> store;
    private final Duration maxGap;
    private final Duration checkpointEvery;

    private OpenInterval<ForegroundWindow> current;

    /**
     * @param maxGap          liegen zwei Abfragen weiter auseinander (z.B. nach Standby), endet das Intervall bei der letzten Abfrage
     * @param checkpointEvery wie oft das Ende eines offenen Intervalls gespeichert wird
     */
    public ActivityRecorder(IntervalStore<ForegroundWindow> store, Duration maxGap, Duration checkpointEvery) {
        this.store = Objects.requireNonNull(store);
        this.maxGap = Objects.requireNonNull(maxGap);
        this.checkpointEvery = Objects.requireNonNull(checkpointEvery);
    }

    /** Eine Abfrage, waehrend der Nutzer aktiv ist. */
    public void onSample(Instant now, Optional<ForegroundWindow> window) {
        if (current != null && Duration.between(current.end, now).compareTo(maxGap) > 0) {
            closeAt(current.end);
        }
        if (window.isEmpty()) {
            closeAt(now);
            return;
        }
        ForegroundWindow w = window.get();
        if (current != null && current.value.equals(w)) {
            current.extendTo(now, checkpointEvery, store);
            return;
        }
        // Fensterwechsel: das alte Intervall endet dort, wo das neue beginnt, damit keine Luecke entsteht.
        closeAt(now);
        current = new OpenInterval<>(store.open(w, now), w, now);
    }

    /** Schliesst das laufende Intervall, z.B. bei Leerlauf zum Zeitpunkt der letzten Eingabe. */
    public void closeAt(Instant at) {
        if (current != null) {
            current.closeAt(at, store);
            current = null;
        }
    }

    public Optional<ForegroundWindow> currentWindow() {
        return Optional.ofNullable(current).map(c -> c.value);
    }
}
