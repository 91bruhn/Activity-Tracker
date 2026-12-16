package activitytracker.category;

import activitytracker.capture.ForegroundWindow;
import activitytracker.store.ActivityRepository;
import activitytracker.store.CategoryRepository;
import activitytracker.store.Database;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CategoryServiceTest {

    @TempDir
    Path dir;

    @Test
    void seedsDefaultsOnlyOnce() {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            CategoryService s = new CategoryService(new CategoryRepository(db));
            s.seedDefaultsIfEmpty();
            int cats = s.categories().size();
            int rules = s.rules().size();
            assertTrue(cats >= 4);
            s.seedDefaultsIfEmpty();
            assertEquals(cats, s.categories().size());
            assertEquals(rules, s.rules().size());
            long distraction = s.categories().stream().filter(c -> c.name().equals("Ablenkung")).findFirst().orElseThrow().id();
            assertEquals(distraction, s.categorizer().categorize("chrome", "reddit.com", "").getAsLong());
        }
    }

    @Test
    void normalizesDomainPatternsAndNotifies() {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            CategoryService s = new CategoryService(new CategoryRepository(db));
            AtomicInteger changes = new AtomicInteger();
            s.addListener(changes::incrementAndGet);
            Category c = s.createCategory("Uni", "#123456");
            Rule r = s.addRule(c.id(), RuleField.DOMAIN, " https://www.Moodle.Uni-Bonn.de/course/view.php?id=1 ", 0);
            assertEquals("moodle.uni-bonn.de", r.pattern());
            assertEquals(c.id(), s.categorizer().categorize("chrome", "moodle.uni-bonn.de", "").getAsLong());
            assertThrows(IllegalArgumentException.class, () -> s.addRule(c.id(), RuleField.DOMAIN, "  ", 0));
            assertThrows(IllegalArgumentException.class, () -> s.createCategory(" ", "#000000"));

            s.deleteCategory(c.id());
            assertEquals(List.of(), s.rules());
            assertTrue(s.categorizer().categorize("chrome", "moodle.uni-bonn.de", "").isEmpty());
            assertEquals(3, changes.get());
        }
    }

    @Test
    void listsLargestUnassignedFirst() {
        try (Database db = Database.open(dir.resolve("t.db"))) {
            CategoryService s = new CategoryService(new CategoryRepository(db));
            s.seedDefaultsIfEmpty();
            ActivityRepository a = new ActivityRepository(db, ZoneId::systemDefault);
            Instant t = Instant.parse("2026-12-16T10:00:00Z");
            a.updateEnd(a.open(new ForegroundWindow("chrome", "", "x").withTab("reddit.com", ""), t), t.plusSeconds(600));
            a.updateEnd(a.open(new ForegroundWindow("chrome", "", "x").withTab("github.com", ""), t.plusSeconds(600)), t.plusSeconds(900));
            a.updateEnd(a.open(new ForegroundWindow("Code", "", "x"), t.plusSeconds(900)), t.plusSeconds(2100));
            a.updateEnd(a.open(new ForegroundWindow("chrome", "", "y").withTab("github.com", ""), t.plusSeconds(2100)), t.plusSeconds(2400));

            List<CategoryStats.Unassigned> open = CategoryStats.topUnassigned(a, s.categorizer(), t, t.plusSeconds(3600), 10);
            assertEquals(List.of("Code", "github.com"), open.stream().map(CategoryStats.Unassigned::key).toList());
            assertEquals(Duration.ofMinutes(10), open.get(1).total());
        }
    }
}
