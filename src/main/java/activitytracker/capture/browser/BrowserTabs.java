package activitytracker.capture.browser;

import activitytracker.capture.ForegroundWindow;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.UnaryOperator;

/**
 * Merkt sich den zuletzt gemeldeten Tab pro Browser und ergänzt damit das Vordergrundfenster:
 * Ist Chrome vorne und hat die Erweiterung vor kurzem "reddit.com" gemeldet, wird das Fenster mit dieser Domain gespeichert.
 */
public final class BrowserTabs implements UnaryOperator<ForegroundWindow> {

    private final Clock clock;
    private final Duration maxAge;
    private final boolean storeUrls;
    private final Map<String, TabReport> latest = new ConcurrentHashMap<>();

    /**
     * @param maxAge    ältere Meldungen gelten als veraltet (die Erweiterung meldet sich mindestens alle 30 s)
     * @param storeUrls volle URLs speichern; sonst nur die Domain
     */
    public BrowserTabs(Clock clock, Duration maxAge, boolean storeUrls) {
        this.clock = clock;
        this.maxAge = maxAge;
        this.storeUrls = storeUrls;
    }

    public void report(TabReport report) {
        latest.put(report.browser(), report);
    }

    /** Letzte Meldung irgendeines Browsers, für die Statusanzeige. */
    public Optional<TabReport> lastReport() {
        return latest.values().stream().max(java.util.Comparator.comparing(TabReport::receivedAt));
    }

    @Override
    public ForegroundWindow apply(ForegroundWindow window) {
        TabReport r = latest.get(browserKey(window.app()));
        if (r == null || Duration.between(r.receivedAt(), clock.instant()).compareTo(maxAge) > 0) {
            return window;
        }
        // Mehrere Browserfenster: der Fenstertitel enthält den Tab-Titel ("<Tab> - Google Chrome").
        // Passt er nicht, ist ein anderes Fenster vorne als das, dessen Tab gemeldet wurde.
        if (!r.title().isBlank() && !window.title().isBlank() && !window.title().startsWith(r.title())) {
            return window;
        }
        return window.withTab(r.domain(), storeUrls ? r.url() : "");
    }

    /** EXE-Name auf den Namen abbilden, den die Erweiterung meldet. */
    static String browserKey(String app) {
        return switch (app.toLowerCase(java.util.Locale.ROOT)) {
            case "chrome" -> "chrome";
            case "firefox" -> "firefox";
            case "msedge" -> "msedge";
            default -> "";
        };
    }

    public Instant now() {
        return clock.instant();
    }
}
