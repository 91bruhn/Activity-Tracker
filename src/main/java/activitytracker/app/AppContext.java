package activitytracker.app;

import activitytracker.capture.ActivityRecorder;
import activitytracker.capture.NoOpProbe;
import activitytracker.capture.PlatformProbe;
import activitytracker.capture.PresenceTracker;
import activitytracker.capture.Sampler;
import activitytracker.capture.windows.WindowsProbe;
import activitytracker.store.ActivityRepository;
import activitytracker.store.Database;
import activitytracker.store.PresenceRepository;
import activitytracker.store.TimeBlockRepository;
import activitytracker.store.TimerRepository;
import activitytracker.timer.TimerService;

import java.time.Clock;
import java.time.ZoneId;

/** Verdrahtet Datenbank, Erfassung und Timer. Einmal pro Programmlauf. */
public final class AppContext implements AutoCloseable {

    private final Database db;
    private final Clock clock;
    private final ActivityRepository activities;
    private final PresenceRepository presences;
    private final TimerService timers;
    private final Sampler sampler;
    private boolean started;
    private boolean stopped;

    public AppContext(Settings settings, Clock clock) {
        this.db = Database.open(settings.databaseFile());
        this.clock = clock;
        this.activities = new ActivityRepository(db, ZoneId::systemDefault);
        this.presences = new PresenceRepository(db, ZoneId::systemDefault);
        this.timers = new TimerService(new TimerRepository(db), new TimeBlockRepository(db, ZoneId::systemDefault), clock);

        PresenceTracker presence = new PresenceTracker(presences, settings.idleThreshold(), settings.maxGap(),
                settings.checkpointEvery());
        presence.addListener(timers);
        ActivityRecorder recorder = new ActivityRecorder(activities, settings.maxGap(), settings.checkpointEvery());
        this.sampler = new Sampler(probeForThisSystem(), presence, recorder, clock, settings.pollInterval());
    }

    private static PlatformProbe probeForThisSystem() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.startsWith("windows")) {
            return new WindowsProbe();
        }
        java.util.logging.Logger.getLogger(AppContext.class.getName())
                .warning("Erfassung von Apps und Leerlauf gibt es bisher nur für Windows; Timer funktionieren trotzdem.");
        return new NoOpProbe();
    }

    /** Startet die Erfassung. Nur im App-Modus, nicht für --report. */
    public void startTracking() {
        // Timer, die beim letzten Mal nicht sauber beendet wurden, enden dort, wo die Erfassung zuletzt lief.
        timers.closeLeftoverBlocks(presences.latestEnd().orElse(clock.instant()));
        timers.seedDefaultsIfEmpty();
        started = true;
        sampler.start();
    }

    /** Stoppt die Erfassung und pausiert laufende Timer. Mehrfacher Aufruf ist harmlos. */
    public synchronized void stopTracking() {
        if (!started || stopped) {
            return;
        }
        stopped = true;
        sampler.stop();
        timers.timers().forEach(t -> timers.pause(t.id()));
    }

    public Clock clock() {
        return clock;
    }

    public TimerService timers() {
        return timers;
    }

    public ActivityRepository activities() {
        return activities;
    }

    public PresenceRepository presences() {
        return presences;
    }

    @Override
    public void close() {
        stopTracking();
        db.close();
    }
}
