package activitytracker.capture;

import java.time.Duration;
import java.util.Optional;

/** Für Systeme ohne eigene Erfassung (bisher alles ausser Windows): Timer funktionieren, Apps werden nicht erfasst. */
public final class NoOpProbe implements PlatformProbe {

    @Override
    public Optional<ForegroundWindow> foregroundWindow() {
        return Optional.empty();
    }

    @Override
    public Duration timeSinceLastInput() {
        return Duration.ZERO;
    }
}
