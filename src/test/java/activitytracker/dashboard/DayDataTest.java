package activitytracker.dashboard;

import activitytracker.capture.ForegroundWindow;
import activitytracker.category.CategoryService;
import activitytracker.store.CategoryRepository;
import activitytracker.capture.PresenceState;
import activitytracker.store.ActivityRepository;
import activitytracker.store.Database;
import activitytracker.store.PresenceRepository;
import activitytracker.store.TimeBlockRepository;
import activitytracker.store.TimerRepository;
import activitytracker.timer.TimerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DayDataTest {

    private static final ZoneId BERLIN = ZoneId.of("Europe/Berlin");
    private static final LocalDate DAY = LocalDate.of(2026, 12, 16);
    private static final Instant NOON = Instant.parse("2026-12-16T11:00:00Z"); // 12:00 in Berlin

    @TempDir
    Path dir;

    @Test
    void loadsArcsOnLocalClockAndClipsToDay() {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            TimerService timers = new TimerService(new TimerRepository(db), new TimeBlockRepository(db, () -> BERLIN),
                    Clock.fixed(NOON.plus(Duration.ofHours(3)), BERLIN));
            timers.seedDefaultsIfEmpty();
            long focus = timers.timers().get(0).id();
            long light = timers.timers().get(1).id();
            timers.book(focus, NOON, NOON.plus(Duration.ofMinutes(90)), null);
            timers.book(light, NOON.plus(Duration.ofMinutes(60)), NOON.plus(Duration.ofMinutes(120)), null);
            // beginnt am Vortag um 23:00 Berliner Zeit, zählt erst ab Mitternacht
            timers.book(focus, Instant.parse("2026-12-15T22:00:00Z"), Instant.parse("2026-12-15T23:30:00Z"), null);

            ActivityRepository activities = new ActivityRepository(db, () -> BERLIN);
            activities.updateEnd(activities.open(new ForegroundWindow("chrome", "", "x").withTab("reddit.com", ""), NOON),
                    NOON.plus(Duration.ofMinutes(10)));
            PresenceRepository presences = new PresenceRepository(db, () -> BERLIN);
            presences.updateEnd(presences.open(PresenceState.ACTIVE, NOON), NOON.plus(Duration.ofMinutes(50)));
            presences.updateEnd(presences.open(PresenceState.IDLE, NOON.plus(Duration.ofMinutes(50))), NOON.plus(Duration.ofMinutes(65)));

            // 10 min Word direkt nach reddit, Word ist "Schreiben"
            activities.updateEnd(activities.open(new ForegroundWindow("WINWORD", "", "Arbeit.docx"), NOON.plus(Duration.ofMinutes(10))),
                    NOON.plus(Duration.ofMinutes(20)));
            // 5 min unbekannte App
            activities.updateEnd(activities.open(new ForegroundWindow("foo", "", "?"), NOON.plus(Duration.ofMinutes(20))),
                    NOON.plus(Duration.ofMinutes(25)));
            CategoryService categories = new CategoryService(new CategoryRepository(db));
            categories.seedDefaultsIfEmpty();

            DayData d = DayData.load(DAY, BERLIN, NOON.plus(Duration.ofHours(3)), timers, activities, presences,
                    categories.categories(), categories.categorizer());

            assertEquals(3, d.timerArcs().size());
            DayData.TimerArc early = d.timerArcs().get(0);
            assertEquals(0, early.from(), 1e-9);
            assertEquals(30, early.to(), 1e-9);
            assertEquals(2, d.laneCount()); // Fokus und Lockere Arbeit überlappen 30 min
            assertEquals(720, d.timerArcs().get(1).from(), 1e-9);

            assertEquals("reddit.com", d.activityArcs().get(0).key());
            assertEquals(1, d.idleArcs().size());
            assertEquals(Duration.ofMinutes(50), d.active());
            assertEquals("reddit.com", d.topDomains().get(0).name());
            assertEquals(Duration.ofMinutes(30 + 120), d.summary().overall());

            assertEquals("Ablenkung", d.activityArcs().get(0).categoryName());
            assertEquals(java.util.Map.of("Ablenkung", Duration.ofMinutes(10), "Schreiben", Duration.ofMinutes(10),
                            DayData.NOT_ASSIGNED, Duration.ofMinutes(5)),
                    d.categoryTotals().stream().collect(java.util.stream.Collectors.toMap(DayData.CategoryTotal::name,
                            DayData.CategoryTotal::duration)));
            // Fokus 00:00-00:30 und 12:00-13:30: 10 Ablenkung, 10 Schreiben, 5 nicht zugeordnet, Rest ohne PC-Aktivität
            var focusCats = d.perTimerCategories().get(focus).stream().collect(java.util.stream.Collectors.toMap(
                    DayData.CategoryTotal::name, DayData.CategoryTotal::duration));
            assertEquals(Duration.ofMinutes(10), focusCats.get("Ablenkung"));
            assertEquals(Duration.ofMinutes(30 + 65), focusCats.get(DayData.OFF_PC)); // inkl. 00:00-00:30
            // Lockere Arbeit beginnt erst um 13:00, keine PC-Aktivität
            assertEquals(java.util.List.of(new DayData.CategoryTotal(DayData.OFF_PC, DayData.OFF_PC_COLOR, Duration.ofMinutes(60))),
                    d.perTimerCategories().get(light));
        }
    }
}
