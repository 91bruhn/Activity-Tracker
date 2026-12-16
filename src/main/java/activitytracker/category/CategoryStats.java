package activitytracker.category;

import activitytracker.store.ActivityRepository;
import activitytracker.store.ActivityRepository.ActivitySpan;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Auswertungen rund um Kategorien. */
public final class CategoryStats {

    private CategoryStats() {
    }

    /** Eine App oder Domain, die noch keiner Kategorie zugeordnet ist. {@code domain} ist leer bei Apps. */
    public record Unassigned(String app, String domain, Duration total) {

        public String key() {
            return domain.isEmpty() ? app : domain;
        }
    }

    /** Die größten nicht zugeordneten Apps und Domains im Zeitraum, damit man sie schnell zuweisen kann. */
    public static List<Unassigned> topUnassigned(ActivityRepository activities, Categorizer categorizer,
                                                 Instant from, Instant to, int limit) {
        Map<String, Unassigned> byKey = new HashMap<>();
        for (ActivitySpan a : activities.between(from, to)) {
            if (a.app().isEmpty() || categorizer.categorize(a.app(), a.domain(), a.title()).isPresent()) {
                continue;
            }
            Instant s = a.start().isBefore(from) ? from : a.start();
            Instant e = a.end().isAfter(to) ? to : a.end();
            if (!e.isAfter(s)) {
                continue;
            }
            Duration d = Duration.between(s, e);
            byKey.merge(a.key(), new Unassigned(a.app(), a.domain(), d),
                    (x, y) -> new Unassigned(x.app(), x.domain(), x.total().plus(y.total())));
        }
        return byKey.values().stream()
                .sorted(Comparator.comparing(Unassigned::total).reversed().thenComparing(Unassigned::key))
                .limit(limit)
                .toList();
    }
}
