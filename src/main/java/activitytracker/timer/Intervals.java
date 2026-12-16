package activitytracker.timer;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Hilfsfunktionen für Zeitintervalle. */
public final class Intervals {

    private Intervals() {
    }

    public record Span(Instant start, Instant end) {
    }

    /**
     * Gesamtdauer der Vereinigung: überlappende Zeit zählt nur einmal.
     * Laufen Fokus und lockere Arbeit beide von 10 bis 11 Uhr, ergibt das eine Stunde, nicht zwei.
     */
    public static Duration unionDuration(List<Span> spans) {
        List<Span> sorted = new ArrayList<>(spans.stream().filter(s -> s.end().isAfter(s.start())).toList());
        sorted.sort(Comparator.comparing(Span::start));
        Duration total = Duration.ZERO;
        Instant curStart = null;
        Instant curEnd = null;
        for (Span s : sorted) {
            if (curEnd == null || s.start().isAfter(curEnd)) {
                if (curEnd != null) {
                    total = total.plus(Duration.between(curStart, curEnd));
                }
                curStart = s.start();
                curEnd = s.end();
            } else if (s.end().isAfter(curEnd)) {
                curEnd = s.end();
            }
        }
        if (curEnd != null) {
            total = total.plus(Duration.between(curStart, curEnd));
        }
        return total;
    }
}
