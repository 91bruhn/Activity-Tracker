package activitytracker.capture;

import java.time.Duration;
import java.time.Instant;

/** Wird informiert, wenn der Nutzer in den Leerlauf geht oder zurueckkommt (fuer Timer ab Meilenstein 2). */
public interface PresenceListener {

    /** Leerlauf erkannt. {@code lastInput} ist der Zeitpunkt der letzten Eingabe, nicht der Zeitpunkt der Erkennung. */
    default void idleStarted(Instant lastInput) {
    }

    /** Nutzer ist wieder aktiv, nach {@code idleFor} Leerlauf. */
    default void activeAgain(Instant at, Duration idleFor) {
    }
}
