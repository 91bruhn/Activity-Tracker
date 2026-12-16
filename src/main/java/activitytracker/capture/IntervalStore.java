package activitytracker.capture;

import java.time.Instant;

/**
 * Speichert offene Intervalle. Beim Oeffnen ist das Ende gleich dem Start; danach wird
 * das Ende regelmaessig nachgezogen. So gehen bei einem Absturz hoechstens die Sekunden
 * seit dem letzten Nachziehen verloren.
 */
public interface IntervalStore<T> {

    long open(T value, Instant start);

    void updateEnd(long id, Instant end);
}
