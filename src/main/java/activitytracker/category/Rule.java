package activitytracker.category;

import java.util.Locale;
import java.util.Objects;

/**
 * Ordnet Aktivitäten einer Kategorie zu. Passen mehrere Regeln, gewinnt die höhere Priorität,
 * bei Gleichstand die genauere Angabe: Fenstertitel vor Domain vor App.
 */
public record Rule(long id, long categoryId, RuleField field, String pattern, int priority) {

    public Rule {
        Objects.requireNonNull(field);
        pattern = Objects.requireNonNull(pattern).strip();
        if (pattern.isEmpty()) {
            throw new IllegalArgumentException("Die Regel braucht einen Text, z.B. reddit.com.");
        }
    }

    public boolean matches(String app, String domain, String title) {
        String p = pattern.toLowerCase(Locale.ROOT);
        return switch (field) {
            case APP -> app != null && app.toLowerCase(Locale.ROOT).equals(p);
            case DOMAIN -> domainMatches(domain == null ? "" : domain.toLowerCase(Locale.ROOT), stripWww(p));
            case TITLE -> title != null && title.toLowerCase(Locale.ROOT).contains(p);
        };
    }

    /** "reddit.com" passt auf "reddit.com" und "old.reddit.com", aber nicht auf "notreddit.com". */
    static boolean domainMatches(String domain, String pattern) {
        return !domain.isEmpty() && (domain.equals(pattern) || domain.endsWith("." + pattern));
    }

    private static String stripWww(String p) {
        return p.startsWith("www.") ? p.substring(4) : p;
    }

    /** Rang für Gleichstand bei der Priorität: je genauer, desto höher. */
    int specificity() {
        return switch (field) {
            case TITLE -> 3;
            case DOMAIN -> 2;
            case APP -> 1;
        };
    }
}
