package activitytracker.timer;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class IntervalsTest {

    private static final Instant T0 = Instant.parse("2026-12-16T10:00:00Z");

    private static Intervals.Span span(int fromMin, int toMin) {
        return new Intervals.Span(T0.plusSeconds(fromMin * 60L), T0.plusSeconds(toMin * 60L));
    }

    @Test
    void overlapCountsOnce() {
        assertEquals(Duration.ofMinutes(90), Intervals.unionDuration(List.of(span(0, 60), span(30, 90))));
    }

    @Test
    void containedAndDisjoint() {
        assertEquals(Duration.ofMinutes(80),
                Intervals.unionDuration(List.of(span(100, 120), span(0, 60), span(10, 20))));
    }

    @Test
    void touchingAndEmpty() {
        assertEquals(Duration.ofMinutes(60), Intervals.unionDuration(List.of(span(0, 30), span(30, 60), span(40, 40))));
        assertEquals(Duration.ZERO, Intervals.unionDuration(List.of()));
    }
}
