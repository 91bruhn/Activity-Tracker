package activitytracker.capture;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Entscheidet aus der Zeit seit der letzten Eingabe, ob der Nutzer aktiv ist oder im Leerlauf,
 * und speichert die Wechsel als Intervalle.
 *
 * <p>Leerlauf beginnt rueckwirkend beim Zeitpunkt der letzten Eingabe: wer um 12:00 aufsteht,
 * ist ab 12:00 im Leerlauf, auch wenn das erst um 12:03 erkannt wird.
 */
public final class PresenceTracker {

    private final IntervalStore<PresenceState> store;
    private final Duration idleThreshold;
    private final Duration maxGap;
    private final Duration checkpointEvery;
    private final List<PresenceListener> listeners = new CopyOnWriteArrayList<>();

    private OpenInterval<PresenceState> current;

    public PresenceTracker(IntervalStore<PresenceState> store, Duration idleThreshold, Duration maxGap,
                           Duration checkpointEvery) {
        this.store = Objects.requireNonNull(store);
        this.idleThreshold = Objects.requireNonNull(idleThreshold);
        this.maxGap = Objects.requireNonNull(maxGap);
        this.checkpointEvery = Objects.requireNonNull(checkpointEvery);
    }

    public void addListener(PresenceListener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    /** Eine Abfrage. {@code sinceLastInput} kommt vom Betriebssystem. */
    public void onSample(Instant now, Duration sinceLastInput) {
        Instant lastInput = now.minus(sinceLastInput);
        boolean idleNow = sinceLastInput.compareTo(idleThreshold) >= 0;

        // Lange Luecke zwischen zwei Abfragen: der Rechner war im Standby. Das offene Intervall endet bei der letzten Abfrage.
        if (current != null && Duration.between(current.end, now).compareTo(maxGap) > 0) {
            current.closeAt(current.end, store);
            current = null;
        }

        if (current == null) {
            Instant start = idleNow ? lastInput : now;
            PresenceState state = idleNow ? PresenceState.IDLE : PresenceState.ACTIVE;
            current = new OpenInterval<>(store.open(state, start), state, start);
            current.extendTo(now, checkpointEvery, store);
            return;
        }

        if (current.value == PresenceState.ACTIVE && idleNow) {
            switchTo(PresenceState.IDLE, lastInput, now);
            listeners.forEach(l -> l.idleStarted(lastInput));
        } else if (current.value == PresenceState.IDLE && !idleNow) {
            Instant idleStart = current.start;
            switchTo(PresenceState.ACTIVE, lastInput, now);
            Duration idleFor = Duration.between(idleStart, lastInput);
            listeners.forEach(l -> l.activeAgain(lastInput, idleFor));
        } else {
            current.extendTo(now, checkpointEvery, store);
        }
    }

    private void switchTo(PresenceState next, Instant at, Instant now) {
        Instant switchAt = at.isBefore(current.start) ? current.start : at;
        current.closeAt(switchAt, store);
        current = new OpenInterval<>(store.open(next, switchAt), next, switchAt);
        current.extendTo(now, checkpointEvery, store);
    }

    public boolean isIdle() {
        return current != null && current.value == PresenceState.IDLE;
    }

    /** Beginn des laufenden Leerlaufs, sonst {@code null}. */
    public Instant idleSince() {
        return isIdle() ? current.start : null;
    }

    public void closeAt(Instant at) {
        if (current != null) {
            current.closeAt(at, store);
            current = null;
        }
    }
}
