package activitytracker.capture;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PresenceTrackerTest {

    private static final Instant T0 = Instant.parse("2026-12-16T11:00:00Z");
    private static final Duration THRESHOLD = Duration.ofMinutes(3);

    private final FakeStore<PresenceState> store = new FakeStore<>();
    private final PresenceTracker tracker = new PresenceTracker(store, THRESHOLD, Duration.ofSeconds(15), Duration.ofSeconds(10));
    private final List<String> events = new ArrayList<>();

    PresenceTrackerTest() {
        tracker.addListener(new PresenceListener() {
            @Override
            public void idleStarted(Instant lastInput) {
                events.add("idle@" + lastInput);
            }

            @Override
            public void activeAgain(Instant at, Duration idleFor) {
                events.add("active@" + at + " after " + idleFor);
            }
        });
    }

    /** Simuliert sekuendliche Abfragen; letzte Eingabe zum Zeitpunkt {@code lastInputSecond}. */
    private void runUntil(int fromSecond, int toSecond, int lastInputSecond) {
        for (int s = fromSecond; s <= toSecond; s++) {
            tracker.onSample(T0.plusSeconds(s), Duration.ofSeconds(s - Math.min(s, lastInputSecond)));
        }
    }

    @Test
    void idleStartsRetroactivelyAtLastInput() {
        runUntil(0, 60, 60);          // aktiv bis 11:01
        runUntil(61, 60 + 180, 60);   // keine Eingabe mehr, nach 3 min erkannt

        assertTrue(tracker.isIdle());
        assertEquals(T0.plusSeconds(60), tracker.idleSince());
        assertEquals(PresenceState.ACTIVE, store.rows.get(0).value());
        assertEquals(T0.plusSeconds(60), store.rows.get(0).end());
        assertEquals(PresenceState.IDLE, store.rows.get(1).value());
        assertEquals(T0.plusSeconds(60), store.rows.get(1).start());
        assertEquals(List.of("idle@" + T0.plusSeconds(60)), events);
    }

    @Test
    void shortPauseBelowThresholdStaysActive() {
        runUntil(0, 10, 10);
        runUntil(11, 10 + 179, 10);
        assertFalse(tracker.isIdle());
        assertEquals(1, store.rows.size());
    }

    @Test
    void returningFromIdleReportsIdleDuration() {
        runUntil(0, 60, 60);
        runUntil(61, 600, 60);   // Leerlauf ab Sekunde 60
        runUntil(601, 610, 601); // Eingabe bei Sekunde 601

        assertFalse(tracker.isIdle());
        assertEquals(3, store.rows.size());
        assertEquals(T0.plusSeconds(601), store.rows.get(1).end());
        assertEquals(T0.plusSeconds(601), store.rows.get(2).start());
        assertEquals("active@" + T0.plusSeconds(601) + " after PT9M1S", events.get(1));
    }

    @Test
    void startingWhileIdleOpensIdleIntervalAtLastInput() {
        tracker.onSample(T0, Duration.ofMinutes(10));
        assertTrue(tracker.isIdle());
        assertEquals(T0.minus(Duration.ofMinutes(10)), store.rows.get(0).start());
    }

    @Test
    void standbyGapClosesIntervalAtLastSample() {
        runUntil(0, 30, 30);
        tracker.onSample(T0.plusSeconds(3600), Duration.ZERO); // eine Stunde Standby, danach sofort Eingabe

        assertEquals(2, store.rows.size());
        assertEquals(T0.plusSeconds(30), store.rows.get(0).end());
        assertEquals(T0.plusSeconds(3600), store.rows.get(1).start());
    }
}
