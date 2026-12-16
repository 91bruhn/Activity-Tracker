package activitytracker.category;

import java.util.Comparator;
import java.util.List;
import java.util.OptionalLong;

/** Wendet Regeln an. Unveränderlich; bei neuen Regeln wird ein neuer Categorizer gebaut. */
public final class Categorizer {

    private final List<Rule> rules;

    public Categorizer(List<Rule> rules) {
        this.rules = rules.stream()
                .sorted(Comparator.comparingInt(Rule::priority).reversed()
                        .thenComparing(Comparator.comparingInt(Rule::specificity).reversed())
                        .thenComparing(r -> -r.pattern().length())
                        .thenComparingLong(Rule::id))
                .toList();
    }

    /** Kategorie der Aktivität, leer wenn keine Regel passt. */
    public OptionalLong categorize(String app, String domain, String title) {
        for (Rule r : rules) {
            if (r.matches(app, domain, title)) {
                return OptionalLong.of(r.categoryId());
            }
        }
        return OptionalLong.empty();
    }
}
