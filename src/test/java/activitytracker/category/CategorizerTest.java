package activitytracker.category;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CategorizerTest {

    private static Rule rule(long id, long cat, RuleField f, String p, int prio) {
        return new Rule(id, cat, f, p, prio);
    }

    @Test
    void domainMatchesSubdomainsButNotLookalikes() {
        Rule r = rule(1, 1, RuleField.DOMAIN, "reddit.com", 0);
        assertEquals(true, r.matches("chrome", "reddit.com", ""));
        assertEquals(true, r.matches("chrome", "old.reddit.com", ""));
        assertEquals(true, r.matches("chrome", "www.reddit.com", ""));
        assertEquals(false, r.matches("chrome", "notreddit.com", ""));
        assertEquals(false, r.matches("chrome", "", ""));
    }

    @Test
    void appIgnoresCaseAndTitleIsContains() {
        assertEquals(true, rule(1, 1, RuleField.APP, "winword", 0).matches("WINWORD", "", "x"));
        assertEquals(true, rule(1, 1, RuleField.TITLE, "masterarbeit", 0).matches("chrome", "", "Masterarbeit - Google Docs"));
        assertEquals(false, rule(1, 1, RuleField.TITLE, "masterarbeit", 0).matches("chrome", "", "Bachelor"));
    }

    @Test
    void moreSpecificRuleWinsUnlessPriorityIsHigher() {
        Rule chromeIsWork = rule(1, 10, RuleField.APP, "chrome", 0);
        Rule redditIsFun = rule(2, 20, RuleField.DOMAIN, "reddit.com", 0);
        Rule thesisTitle = rule(3, 30, RuleField.TITLE, "r/MachineLearning", 0);
        Categorizer c = new Categorizer(List.of(chromeIsWork, redditIsFun, thesisTitle));
        assertEquals(OptionalLong.of(10), c.categorize("chrome", "github.com", "repo"));
        assertEquals(OptionalLong.of(20), c.categorize("chrome", "reddit.com", "r/funny"));
        assertEquals(OptionalLong.of(30), c.categorize("chrome", "reddit.com", "r/MachineLearning - Reddit"));
        assertEquals(OptionalLong.empty(), c.categorize("explorer", "", ""));

        Categorizer prio = new Categorizer(List.of(rule(1, 10, RuleField.APP, "chrome", 5), redditIsFun));
        assertEquals(OptionalLong.of(10), prio.categorize("chrome", "reddit.com", ""));
    }

    @Test
    void longerDomainWinsAtSameLevel() {
        Categorizer c = new Categorizer(List.of(rule(1, 1, RuleField.DOMAIN, "google.com", 0),
                rule(2, 2, RuleField.DOMAIN, "scholar.google.com", 0)));
        assertEquals(OptionalLong.of(2), c.categorize("chrome", "scholar.google.com", ""));
        assertEquals(OptionalLong.of(1), c.categorize("chrome", "mail.google.com", ""));
    }
}
