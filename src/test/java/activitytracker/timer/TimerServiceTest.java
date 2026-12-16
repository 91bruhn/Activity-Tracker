package activitytracker.timer;

import activitytracker.store.Database;
import activitytracker.store.TimeBlockRepository;
import activitytracker.store.TimerRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TimerServiceTest {

    private static final Instant T0 = Instant.parse("2026-12-16T09:00:00Z");
    private static final Instant DAY_END = T0.plus(Duration.ofHours(12));

    @TempDir
    Path dir;

    private Database db;
    private MutableClock clock;
    private TimerService service;
    private long focus;
    private long light;
    private final List<TimerService.IdleReturn> idleReturns = new ArrayList<>();

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("t.db"));
        clock = new MutableClock(T0);
        service = new TimerService(new TimerRepository(db), new TimeBlockRepository(db, () -> ZoneId.of("Europe/Berlin")), clock);
        service.seedDefaultsIfEmpty();
        focus = service.timers().get(0).id();
        light = service.timers().get(1).id();
        service.addListener(new TimerService.Listener() {
            @Override
            public void resumedAfterIdle(TimerService.IdleReturn r) {
                idleReturns.add(r);
            }
        });
    }

    @AfterEach
    void tearDown() {
        db.close();
    }

    private Duration totalOf(long timerId) {
        return service.summary(T0, DAY_END).perTimer().stream()
                .filter(t -> t.timer().id() == timerId).findFirst().orElseThrow().total();
    }

    @Test
    void seedsDefaultsOnlyOnce() {
        service.seedDefaultsIfEmpty();
        assertEquals(List.of("Fokus", "Lockere Arbeit", "Ablenkung", "Pause"),
                service.timers().stream().map(Timer::name).toList());
    }

    @Test
    void timersRunInParallelAndOverallCountsOverlapOnce() {
        service.start(focus);
        clock.advance(Duration.ofMinutes(30));
        service.start(light);
        clock.advance(Duration.ofMinutes(30));
        service.pause(focus);
        clock.advance(Duration.ofMinutes(15));
        service.pause(light);

        TimerService.Summary s = service.summary(T0, DAY_END);
        assertEquals(Duration.ofMinutes(60), totalOf(focus));
        assertEquals(Duration.ofMinutes(45), totalOf(light));
        assertEquals(Duration.ofMinutes(75), s.overall());
    }

    @Test
    void runningTimerCountsUpToNow() {
        service.start(focus);
        clock.advance(Duration.ofMinutes(10));
        assertTrue(service.isRunning(focus));
        assertEquals(Duration.ofMinutes(10), totalOf(focus));
    }

    @Test
    void startTwiceDoesNotOpenSecondBlock() {
        service.start(focus);
        service.start(focus);
        clock.advance(Duration.ofMinutes(5));
        assertEquals(1, service.blocks(T0, DAY_END).size());
    }

    @Test
    void idlePausesAtLastInputAndResumesWithHint() {
        service.start(focus);
        clock.advance(Duration.ofMinutes(20));
        Instant lastInput = clock.now;
        clock.advance(Duration.ofMinutes(3));
        service.idleStarted(lastInput);
        assertFalse(service.isRunning(focus));

        clock.advance(Duration.ofMinutes(9));
        service.activeAgain(clock.now, Duration.ofMinutes(12));

        assertTrue(service.isRunning(focus));
        assertEquals(1, idleReturns.size());
        assertEquals(Duration.ofMinutes(12), idleReturns.get(0).idleDuration());
        assertEquals("Fokus", idleReturns.get(0).resumed().get(0).name());

        clock.advance(Duration.ofMinutes(10));
        assertEquals(Duration.ofMinutes(30), totalOf(focus)); // 20 vor + 10 nach dem Leerlauf
    }

    @Test
    void manuallyPausedTimerIsNotResumedAfterIdle() {
        service.start(focus);
        clock.advance(Duration.ofMinutes(5));
        service.idleStarted(clock.now);
        service.pause(focus);
        service.activeAgain(clock.now.plus(Duration.ofMinutes(5)), Duration.ofMinutes(5));
        assertFalse(service.isRunning(focus));
        assertTrue(idleReturns.isEmpty());
    }

    @Test
    void idleWithoutRunningTimersGivesNoHint() {
        service.idleStarted(clock.now);
        service.activeAgain(clock.now.plus(Duration.ofMinutes(5)), Duration.ofMinutes(5));
        assertTrue(idleReturns.isEmpty());
    }

    @Test
    void bookingManualBlockAndAssigningIdleTime() {
        long pause = service.timers().get(3).id();
        service.book(pause, T0.plus(Duration.ofHours(3)), T0.plus(Duration.ofMinutes(260)), "Mittagspause");
        TimeBlock b = service.blocks(T0, DAY_END).get(0);
        assertEquals(BlockSource.MANUAL, b.source());
        assertEquals("Mittagspause", b.note());
        assertEquals(Duration.ofMinutes(80), totalOf(pause));
    }

    @Test
    void bookingRejectsEmptyRange() {
        assertThrows(IllegalArgumentException.class, () -> service.book(focus, T0, T0, null));
    }

    @Test
    void editingLiveBlockMarksItEdited() {
        service.start(focus);
        clock.advance(Duration.ofMinutes(30));
        service.pause(focus);
        TimeBlock b = service.blocks(T0, DAY_END).get(0);
        service.edit(new TimeBlock(b.id(), b.timerId(), b.start(), b.end().minus(Duration.ofMinutes(10)), b.source(), "korrigiert"));
        TimeBlock edited = service.blocks(T0, DAY_END).get(0);
        assertEquals(BlockSource.EDITED, edited.source());
        assertEquals(Duration.ofMinutes(20), totalOf(focus));
    }

    @Test
    void leftoverRunningBlocksAreClosedOnStartup() {
        service.start(focus);
        service.closeLeftoverBlocks(T0.plus(Duration.ofMinutes(42)));
        clock.advance(Duration.ofHours(8));
        assertFalse(service.isRunning(focus));
        assertEquals(Duration.ofMinutes(42), totalOf(focus));
    }

    @Test
    void summaryClipsToRange() {
        service.book(focus, T0.minus(Duration.ofHours(1)), T0.plus(Duration.ofMinutes(30)), null);
        assertEquals(Duration.ofMinutes(30), totalOf(focus));
    }
}
