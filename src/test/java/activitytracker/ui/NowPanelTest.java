package activitytracker.ui;

import activitytracker.store.ActivityRepository.ActivitySpan;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class NowPanelTest {

    private static final Instant MIDNIGHT = Instant.parse("2026-12-15T23:00:00Z");

    private static ActivitySpan span(int fromMin, int toMin, String app, String domain) {
        return new ActivitySpan(MIDNIGHT.plusSeconds(fromMin * 60L), MIDNIGHT.plusSeconds(toMin * 60L), app, domain, "");
    }

    @Test
    void browsersCountPerDomainOtherProgramsPerApp() {
        List<ActivitySpan> spans = List.of(
                span(-10, 20, "WINWORD", ""),          // beginnt vor Mitternacht
                span(20, 50, "chrome", "reddit.com"),
                span(50, 60, "chrome", "reddit.com"),
                span(60, 65, "chrome", "github.com"),
                span(65, 200, "Obsidian", ""));        // läuft noch, nur bis jetzt zählen
        Map<String, Duration> totals = NowPanel.todayTotals(spans, MIDNIGHT, MIDNIGHT.plusSeconds(100 * 60));
        assertEquals(Duration.ofMinutes(20), totals.get("WINWORD"));
        assertEquals(Duration.ofMinutes(40), totals.get("reddit.com"));
        assertEquals(Duration.ofMinutes(35), totals.get("Obsidian"));
        assertEquals(List.of("reddit.com", "Obsidian"),
                NowPanel.top(totals, 2).stream().map(Map.Entry::getKey).toList());
    }
}
