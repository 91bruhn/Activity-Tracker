package activitytracker.capture;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.UnaryOperator;
import java.util.logging.Level;
import java.util.logging.Logger;

/** Fragt das System in festen Abständen ab und verteilt das Ergebnis an die Tracker. */
public final class Sampler {

    private static final Logger LOG = Logger.getLogger(Sampler.class.getName());

    private final PlatformProbe probe;
    private final PresenceTracker presence;
    private final ActivityRecorder activity;
    private final Clock clock;
    private final Duration interval;
    private final UnaryOperator<ForegroundWindow> enricher;
    private ScheduledExecutorService executor;

    public Sampler(PlatformProbe probe, PresenceTracker presence, ActivityRecorder activity, Clock clock,
                   Duration interval) {
        this(probe, presence, activity, clock, interval, UnaryOperator.identity());
    }

    /** @param enricher ergänzt das Fenster, z.B. um die Domain aus der Browser-Erweiterung */
    public Sampler(PlatformProbe probe, PresenceTracker presence, ActivityRecorder activity, Clock clock,
                   Duration interval, UnaryOperator<ForegroundWindow> enricher) {
        this.enricher = java.util.Objects.requireNonNull(enricher);
        this.probe = Objects.requireNonNull(probe);
        this.presence = Objects.requireNonNull(presence);
        this.activity = Objects.requireNonNull(activity);
        this.clock = Objects.requireNonNull(clock);
        this.interval = Objects.requireNonNull(interval);
    }

    /** Eine einzelne Abfrage. Oeffentlich, damit Tests sie ohne Timer auslösen können. */
    public synchronized void tick() {
        Instant now = clock.instant();
        presence.onSample(now, probe.timeSinceLastInput());
        if (presence.isIdle()) {
            activity.closeAt(presence.idleSince());
        } else {
            activity.onSample(now, probe.foregroundWindow().map(enricher));
        }
    }

    public synchronized void start() {
        if (executor != null) {
            return;
        }
        executor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "sampler");
            t.setDaemon(true);
            return t;
        });
        executor.scheduleAtFixedRate(() -> {
            try {
                tick();
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Abfrage fehlgeschlagen", e);
            }
        }, 0, interval.toMillis(), TimeUnit.MILLISECONDS);
    }

    /** Stoppt die Abfragen und schließt alle offenen Intervalle. */
    public synchronized void stop() {
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
        Instant now = clock.instant();
        activity.closeAt(now);
        presence.closeAt(now);
    }
}
