package activitytracker.capture;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * Führt aufeinanderfolgende Abfragen desselben Fensters zu einem Intervall zusammen
 * (Heartbeat-Prinzip wie bei ActivityWatch).
 */
public final class ActivityRecorder {

    private final IntervalStore<ForegroundWindow> store;
    private final Duration maxGap;
    private final Duration checkpointEvery;

    private OpenInterval<ForegroundWindow> current;
    private volatile Focus focus;

    /**
     * Woran gerade gearbeitet wird und seit wann, ohne Unterbrechung. Anders als die gespeicherten Intervalle
     * beginnt das nicht bei jedem Titelwechsel neu: ein anderer Tab auf derselben Domain oder ein anderes
     * Word-Dokument zählt weiter. Endet bei Leerlauf, Standby oder wenn ein anderes Programm vorne ist.
     */
    public record Focus(String app, String domain, Instant since) {

        public String key() {
            return domain.isEmpty() ? app : domain;
        }
    }

    /**
     * @param maxGap          liegen zwei Abfragen weiter auseinander (z.B. nach Standby), endet das Intervall bei der letzten Abfrage
     * @param checkpointEvery wie oft das Ende eines offenen Intervalls gespeichert wird
     */
    public ActivityRecorder(IntervalStore<ForegroundWindow> store, Duration maxGap, Duration checkpointEvery) {
        this.store = Objects.requireNonNull(store);
        this.maxGap = Objects.requireNonNull(maxGap);
        this.checkpointEvery = Objects.requireNonNull(checkpointEvery);
    }

    /** Eine Abfrage, während der Nutzer aktiv ist. */
    public void onSample(Instant now, Optional<ForegroundWindow> window) {
        if (current != null && Duration.between(current.end, now).compareTo(maxGap) > 0) {
            closeAt(current.end);
        }
        if (window.isEmpty()) {
            closeAt(now);
            return;
        }
        ForegroundWindow w = window.get();
        Focus f = focus;
        if (f == null || !f.app().equals(w.app()) || !f.domain().equals(w.domain())) {
            focus = new Focus(w.app(), w.domain(), now);
        }
        if (current != null && current.value.equals(w)) {
            current.extendTo(now, checkpointEvery, store);
            return;
        }
        // Fensterwechsel: das alte Intervall endet dort, wo das neue beginnt, damit keine Lücke entsteht.
        closeInterval(now);
        current = new OpenInterval<>(store.open(w, now), w, now);
    }

    /** Schliesst das laufende Intervall, z.B. bei Leerlauf zum Zeitpunkt der letzten Eingabe. */
    public void closeAt(Instant at) {
        focus = null;
        closeInterval(at);
    }

    private void closeInterval(Instant at) {
        if (current != null) {
            current.closeAt(at, store);
            current = null;
        }
    }

    /** Aktueller Fokus; leer bei Leerlauf oder wenn kein Fenster erkannt wird. Darf aus jedem Thread gelesen werden. */
    public Optional<Focus> currentFocus() {
        return Optional.ofNullable(focus);
    }

    public Optional<ForegroundWindow> currentWindow() {
        return Optional.ofNullable(current).map(c -> c.value);
    }
}
