package activitytracker.category;

import activitytracker.store.CategoryRepository;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/** Kategorien und Regeln verwalten. Regeln wirken rückwirkend, weil sie erst bei der Auswertung angewendet werden. */
public final class CategoryService {

    /** Vorschläge für den ersten Start; alles lässt sich ändern oder löschen. */
    record Seed(String name, String color, List<String> domains, List<String> apps) {
    }

    static final List<Seed> DEFAULTS = List.of(
            new Seed("Recherche", "#1E88E5",
                    List.of("scholar.google.com", "scholar.google.de", "arxiv.org", "wikipedia.org", "researchgate.net",
                            "semanticscholar.org", "jstor.org", "springer.com", "sciencedirect.com", "stackoverflow.com"),
                    List.of("Acrobat", "AcroRd32", "SumatraPDF", "Zotero")),
            new Seed("Schreiben", "#43A047", List.of("docs.google.com", "overleaf.com"), List.of("WINWORD", "Obsidian")),
            new Seed("Kommunikation", "#8E24AA",
                    List.of("mail.google.com", "outlook.office.com", "web.whatsapp.com", "teams.microsoft.com"),
                    List.of("OUTLOOK", "Teams", "ms-teams", "Slack", "Discord", "Thunderbird")),
            new Seed("Ablenkung", "#E53935",
                    List.of("reddit.com", "youtube.com", "pr0gramm.com", "netflix.com", "instagram.com", "x.com",
                            "twitter.com", "facebook.com", "tiktok.com", "twitch.tv", "9gag.com"),
                    List.of("vlc", "Spotify", "steam")));

    /** Benachrichtigung für die Oberfläche, nachdem sich Kategorien oder Regeln geändert haben. */
    public interface Listener {
        void changed();
    }

    private final CategoryRepository repo;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private volatile Categorizer categorizer;

    public CategoryService(CategoryRepository repo) {
        this.repo = Objects.requireNonNull(repo);
        this.categorizer = new Categorizer(repo.rules());
    }

    public void addListener(Listener l) {
        listeners.add(Objects.requireNonNull(l));
    }

    public synchronized void seedDefaultsIfEmpty() {
        if (!repo.isEmpty()) {
            return;
        }
        for (Seed s : DEFAULTS) {
            Category c = repo.createCategory(s.name(), s.color());
            s.domains().forEach(d -> repo.createRule(c.id(), RuleField.DOMAIN, d, 0));
            s.apps().forEach(a -> repo.createRule(c.id(), RuleField.APP, a, 0));
        }
        changed();
    }

    public List<Category> categories() {
        return repo.categories();
    }

    public List<Rule> rules() {
        return repo.rules();
    }

    public Categorizer categorizer() {
        return categorizer;
    }

    public synchronized Category createCategory(String name, String color) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Die Kategorie braucht einen Namen.");
        }
        Category c = repo.createCategory(name.strip(), color);
        changed();
        return c;
    }

    public synchronized void deleteCategory(long id) {
        repo.deleteCategory(id);
        changed();
    }

    public synchronized Rule addRule(long categoryId, RuleField field, String pattern, int priority) {
        Rule r = repo.createRule(categoryId, field, normalize(field, pattern), priority);
        changed();
        return r;
    }

    public synchronized void deleteRule(long ruleId) {
        repo.deleteRule(ruleId);
        changed();
    }

    /** Domains ohne Schema und Pfad speichern: "https://www.reddit.com/r/x" wird zu "reddit.com". */
    static String normalize(RuleField field, String pattern) {
        String p = Objects.requireNonNullElse(pattern, "").strip();
        if (field != RuleField.DOMAIN) {
            return p;
        }
        p = p.replaceFirst("^[a-zA-Z]+://", "");
        int slash = p.indexOf('/');
        if (slash >= 0) {
            p = p.substring(0, slash);
        }
        p = p.toLowerCase(java.util.Locale.ROOT);
        return p.startsWith("www.") ? p.substring(4) : p;
    }

    private void changed() {
        categorizer = new Categorizer(repo.rules());
        listeners.forEach(Listener::changed);
    }
}
