package activitytracker.app;

import activitytracker.capture.ActivityRecorder;
import activitytracker.capture.NoOpProbe;
import activitytracker.capture.PlatformProbe;
import activitytracker.capture.PresenceTracker;
import activitytracker.capture.Sampler;
import activitytracker.capture.browser.BrowserTabs;
import activitytracker.capture.browser.TabServer;
import activitytracker.category.CategoryService;
import activitytracker.store.CategoryRepository;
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
    private final CategoryService categories;
    private final Sampler sampler;
    private final ActivityRecorder recorder;
    private final BrowserTabs browserTabs;
    private final TabServer tabServer;
    private boolean started;
    private boolean stopped;

    public AppContext(Settings settings, Clock clock) {
        this.db = Database.open(settings.databaseFile());
        this.clock = clock;
        this.activities = new ActivityRepository(db, ZoneId::systemDefault);
        this.presences = new PresenceRepository(db, ZoneId::systemDefault);
        this.categories = new CategoryService(new CategoryRepository(db));
        this.timers = new TimerService(new TimerRepository(db), new TimeBlockRepository(db, ZoneId::systemDefault), clock);

        PresenceTracker presence = new PresenceTracker(presences, settings.idleThreshold(), settings.maxGap(),
                settings.checkpointEvery());
        presence.addListener(timers);
        this.recorder = new ActivityRecorder(activities, settings.maxGap(), settings.checkpointEvery());
        // Die Erweiterung meldet sich mindestens alle 30 s; nach 75 s ohne Meldung gilt die Domain als unbekannt.
        this.browserTabs = new BrowserTabs(clock, java.time.Duration.ofSeconds(75), settings.storeUrls());
        this.tabServer = new TabServer(browserTabs, clock, settings.extensionPort());
        this.sampler = new Sampler(probeForThisSystem(), presence, recorder, clock, settings.pollInterval(), browserTabs);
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
        categories.seedDefaultsIfEmpty();
        started = true;
        tabServer.start();
        sampler.start();
    }

    /** Stoppt die Erfassung und pausiert laufende Timer. Mehrfacher Aufruf ist harmlos. */
    public synchronized void stopTracking() {
        if (!started || stopped) {
            return;
        }
        stopped = true;
        tabServer.stop();
        sampler.stop();
        timers.timers().forEach(t -> timers.pause(t.id()));
    }

    /** Woran gerade gearbeitet wird, für die Anzeige „Gerade“. */
    public java.util.Optional<ActivityRecorder.Focus> currentFocus() {
        return recorder.currentFocus();
    }

    public BrowserTabs browserTabs() {
        return browserTabs;
    }

    public Clock clock() {
        return clock;
    }

    public CategoryService categories() {
        return categories;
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
