package activitytracker.dashboard;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

class RingMathTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
    private static final double EPS = 1e-9;

    @Test
    void minuteOfDayUsesLocalTimeAndClips() {
        assertEquals(12 * 60 + 30, RingMath.minuteOfDay(Instant.parse("2026-12-16T11:30:00Z"), DAY, BERLIN), EPS);
        assertEquals(0, RingMath.minuteOfDay(Instant.parse("2026-12-15T20:00:00Z"), DAY, BERLIN), EPS);
        assertEquals(1440, RingMath.minuteOfDay(Instant.parse("2026-12-16T23:30:00Z"), DAY, BERLIN), EPS);
    }

    @Test
    void instantAtIsInverse() {
        Instant t = Instant.parse("2026-12-16T08:05:00Z");
        assertEquals(t, RingMath.instantAt(RingMath.minuteOfDay(t, DAY, BERLIN), DAY, BERLIN));
        assertEquals(Instant.parse("2026-12-16T23:00:00Z"), RingMath.instantAt(1440, DAY, BERLIN));
    }

    @Test
    void anglesStartAtTopAndRunClockwise() {
        assertEquals(90, RingMath.fxAngle(0), EPS);      // Mitternacht oben
        assertEquals(0, RingMath.fxAngle(360), EPS);     // 6 Uhr rechts
        assertEquals(-90, RingMath.fxAngle(720), EPS);   // 12 Uhr unten
        assertEquals(-15, RingMath.fxLength(0, 60), EPS);
    }

    @Test
    void pointToMinute() {
        assertEquals(0, RingMath.minuteAtPoint(0, -10), EPS);
        assertEquals(360, RingMath.minuteAtPoint(10, 0), EPS);
        assertEquals(720, RingMath.minuteAtPoint(0, 10), EPS);
        assertEquals(1080, RingMath.minuteAtPoint(-10, 0), EPS);
    }

    @Test
    void snapsToStep() {
        assertEquals(725, RingMath.snap(723, 5), EPS);
        assertEquals(1440, RingMath.snap(1439, 5), EPS);
    }

    @Test
    void overlappingSpansGetSeparateLanes() {
        List<RingMath.Span> spans = List.of(
                new RingMath.Span(600, 700),   // Fokus 10:00 bis 11:40
                new RingMath.Span(650, 720),   // Lockere Arbeit parallel
                new RingMath.Span(700, 760),   // beginnt, wenn Fokus endet: Spur 0 ist wieder frei
                new RingMath.Span(800, 900));
        assertArrayEquals(new int[]{0, 1, 0, 0}, RingMath.assignLanes(spans));
    }
}
