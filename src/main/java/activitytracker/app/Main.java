package activitytracker.app;

import activitytracker.capture.ActivityRecorder;
import activitytracker.capture.PlatformProbe;
import activitytracker.capture.PresenceListener;
import activitytracker.capture.PresenceState;
import activitytracker.capture.PresenceTracker;
import activitytracker.capture.Sampler;
import activitytracker.capture.windows.WindowsProbe;
import activitytracker.store.ActivityRepository;
import activitytracker.store.Database;
import activitytracker.store.PresenceRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.CountDownLatch;

/**
 * Startpunkt fuer Meilenstein 1: erfasst im Hintergrund und schreibt in die Datenbank.
 *
 * <ul>
 *   <li>ohne Argumente: Erfassung laeuft, bis das Fenster geschlossen oder Strg+C gedrueckt wird</li>
 *   <li>{@code --report}: zeigt die Zeiten von heute pro App</li>
 * </ul>
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) throws InterruptedException {
        Settings settings = Settings.fromSystemProperties();
        try (Database db = Database.open(settings.databaseFile())) {
            ActivityRepository activities = new ActivityRepository(db, ZoneId::systemDefault);
            PresenceRepository presences = new PresenceRepository(db, ZoneId::systemDefault);

            if (args.length > 0 && args[0].equals("--report")) {
                printReport(activities, presences);
                return;
            }
            track(settings, activities, presences);
        }
    }

    private static void track(Settings settings, ActivityRepository activities, PresenceRepository presences)
            throws InterruptedException {
        PlatformProbe probe = probeForThisSystem();
        PresenceTracker presence = new PresenceTracker(presences, settings.idleThreshold(), settings.maxGap(),
                settings.checkpointEvery());
        presence.addListener(new PresenceListener() {
            @Override
            public void idleStarted(Instant lastInput) {
                System.out.println("Leerlauf seit " + lastInput.atZone(ZoneId.systemDefault()).toLocalTime());
            }

            @Override
            public void activeAgain(Instant at, Duration idleFor) {
                System.out.println("Wieder aktiv nach " + format(idleFor));
            }
        });
        ActivityRecorder recorder = new ActivityRecorder(activities, settings.maxGap(), settings.checkpointEvery());
        Sampler sampler = new Sampler(probe, presence, recorder, Clock.systemUTC(), settings.pollInterval());

        CountDownLatch stopped = new CountDownLatch(1);
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            sampler.stop();
            stopped.countDown();
        }, "shutdown"));

        System.out.println("Erfassung laeuft. Datenbank: " + settings.databaseFile());
        System.out.println("Leerlauf ab " + format(settings.idleThreshold()) + " ohne Eingabe. Beenden mit Strg+C.");
        sampler.start();
        stopped.await();
    }

    private static PlatformProbe probeForThisSystem() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.startsWith("windows")) {
            return new WindowsProbe();
        }
        throw new IllegalStateException("Erfassung gibt es bisher nur fuer Windows, nicht fuer " + os);
    }

    private static void printReport(ActivityRepository activities, PresenceRepository presences) {
        ZoneId zone = ZoneId.systemDefault();
        LocalDate today = LocalDate.now(zone);
        Instant from = today.atStartOfDay(zone).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(zone).toInstant();

        System.out.println("Heute, " + today);
        System.out.println("  aktiv:     " + format(presences.total(PresenceState.ACTIVE, from, to)));
        System.out.println("  Leerlauf:  " + format(presences.total(PresenceState.IDLE, from, to)));
        System.out.println();
        for (ActivityRepository.AppTotal t : activities.totalsByApp(from, to)) {
            System.out.printf("  %-30s %s%n", t.app().isEmpty() ? "(unbekannt)" : t.app(), format(t.total()));
        }
    }

    static String format(Duration d) {
        long minutes = d.toMinutes();
        if (minutes < 1) {
            return d.toSeconds() + " s";
        }
        return minutes >= 60 ? (minutes / 60) + " h " + (minutes % 60) + " min" : minutes + " min";
    }
}
