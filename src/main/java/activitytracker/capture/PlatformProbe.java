package activitytracker.capture;

import java.time.Duration;
import java.util.Optional;

/**
 * Fragt das Betriebssystem ab. Pro Plattform gibt es eine Implementierung,
 * damit spaeter z.B. ein Linux-Watcher danebengesetzt werden kann.
 */
public interface PlatformProbe {

    /** Das aktuelle Vordergrundfenster, leer wenn keins ermittelt werden kann (z.B. Sperrbildschirm). */
    Optional<ForegroundWindow> foregroundWindow();

    /** Zeit seit der letzten Maus- oder Tastatureingabe. */
    Duration timeSinceLastInput();
}
