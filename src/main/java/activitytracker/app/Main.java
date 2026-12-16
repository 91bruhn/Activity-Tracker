package activitytracker.app;

import activitytracker.capture.PresenceState;
import activitytracker.store.ActivityRepository;
import activitytracker.store.PresenceRepository;
import activitytracker.ui.TrackerApp;
import javafx.application.Application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Startpunkt.
 *
 * <ul>
 *   <li>ohne Argumente: Fenster, Tray-Symbol und Erfassung</li>
 *   <li>{@code --report}: Zeiten von heute pro App auf der Konsole</li>
 * </ul>
 *
 * <p>Diese Klasse erbt bewusst nicht von {@link Application}, damit die App auch vom Klassenpfad startet.
 */
public final class Main {

    private Main() {
    }

    public static void main(String[] args) {
        Settings settings = Settings.load();
        boolean report = args.length > 0 && args[0].equals("--report");
        if (!report && !SingleInstance.acquire(settings.databaseFile())) {
            // Kein Fehler: die laufende Instanz holt ihr Fenster nach vorn.
            if (SingleInstance.requestShow(settings.databaseFile())) {
                System.out.println("Activity-Tracker läuft bereits, das Fenster wird nach vorn geholt.");
            } else {
                System.out.println("Activity-Tracker läuft bereits. Das Fenster öffnest du über das Tray-Symbol.");
            }
            return;
        }
        try (AppContext ctx = new AppContext(settings, Clock.systemUTC())) {
            if (report) {
                printReport(ctx.activities(), ctx.presences());
                return;
            }
            SingleInstance.watchShowRequests(settings.databaseFile(), Duration.ofMillis(700), TrackerApp::requestShow);
            // Beim Abmelden oder Herunterfahren von Windows läuft JavaFX' stop() nicht immer.
            Runtime.getRuntime().addShutdownHook(new Thread(ctx::stopTracking, "shutdown"));
            ctx.startTracking();
            TrackerApp.setContext(ctx);
            Application.launch(TrackerApp.class, args);
        }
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
        List<ActivityRepository.AppTotal> domains = activities.totalsByDomain(from, to);
        if (!domains.isEmpty()) {
            System.out.println();
            System.out.println("Domains im Browser");
            for (ActivityRepository.AppTotal t : domains) {
                System.out.printf("  %-30s %s%n", t.app(), format(t.total()));
            }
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
