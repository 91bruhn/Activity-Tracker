package activitytracker.capture;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class SamplerTest {

    private static final Instant T0 = Instant.parse("2026-12-16T11:00:00Z");

    /** Uhr und Eingabezeit, die der Test von Hand weiterstellt. */
    private static final class ManualWorld extends Clock implements PlatformProbe {
        Instant now = T0;
        Instant lastInput = T0;
        ForegroundWindow window = new ForegroundWindow("Obsidian", "C:\\Obsidian.exe", "Notizen");

        @Override
        public Optional<ForegroundWindow> foregroundWindow() {
            return Optional.of(window);
        }

        @Override
        public Duration timeSinceLastInput() {
            return Duration.between(lastInput, now);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void activityStopsAtLastInputWhenIdle() {
        ManualWorld world = new ManualWorld();
        FakeStore<ForegroundWindow> activities = new FakeStore<>();
        FakeStore<PresenceState> presences = new FakeStore<>();
        Duration gap = Duration.ofSeconds(15);
        Sampler sampler = new Sampler(world,
                new PresenceTracker(presences, Duration.ofMinutes(3), gap, Duration.ofSeconds(10)),
                new ActivityRecorder(activities, gap, Duration.ofSeconds(10)),
                world, Duration.ofSeconds(1));

        for (int s = 0; s <= 300; s++) {
            world.now = T0.plusSeconds(s);
            if (s <= 120) {
                world.lastInput = world.now; // aktiv bis Sekunde 120
            }
            sampler.tick();
        }
        sampler.stop();

        assertEquals(1, activities.rows.size());
        assertEquals(T0.plusSeconds(120), activities.rows.get(0).end());
        assertEquals(2, presences.rows.size());
        assertEquals(PresenceState.IDLE, presences.rows.get(1).value());
        assertEquals(T0.plusSeconds(300), presences.rows.get(1).end());
    }
}
