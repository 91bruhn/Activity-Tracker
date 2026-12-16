package activitytracker.capture;

import java.time.Instant;

/**
 * Speichert offene Intervalle. Beim Öffnen ist das Ende gleich dem Start; danach wird
 * das Ende regelmäßig nachgezogen. So gehen bei einem Absturz höchstens die Sekunden
 * seit dem letzten Nachziehen verloren.
 */
public interface IntervalStore<T> {

    long open(T value, Instant start);

    void updateEnd(long id, Instant end);
}
