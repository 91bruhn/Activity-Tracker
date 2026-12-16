package activitytracker.capture.browser;

import activitytracker.capture.ForegroundWindow;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BrowserTabsTest {

    private static final Instant T0 = Instant.parse("2026-12-16T10:00:00Z");
    private static final ForegroundWindow CHROME =
            new ForegroundWindow("chrome", "C:\\chrome.exe", "Java : reddit - Google Chrome");

    private BrowserTabs tabsAt(Instant now, boolean storeUrls) {
        return new BrowserTabs(Clock.fixed(now, ZoneOffset.UTC), Duration.ofSeconds(75), storeUrls);
    }

    @Test
    void addsDomainForMatchingBrowser() {
        BrowserTabs tabs = tabsAt(T0.plusSeconds(10), false);
        tabs.report(new TabReport("chrome", "https://www.reddit.com/r/java", "Java : reddit", T0));
        ForegroundWindow w = tabs.apply(CHROME);
        assertEquals("reddit.com", w.domain());
        assertEquals("", w.url());
    }

    @Test
    void storesUrlOnlyWhenEnabled() {
        BrowserTabs tabs = tabsAt(T0, true);
        tabs.report(new TabReport("chrome", "https://www.reddit.com/r/java", "Java : reddit", T0));
        assertEquals("https://www.reddit.com/r/java", tabs.apply(CHROME).url());
    }

    @Test
    void ignoresStaleReports() {
        BrowserTabs tabs = tabsAt(T0.plusSeconds(120), false);
        tabs.report(new TabReport("chrome", "https://reddit.com", "Java : reddit", T0));
        assertEquals("", tabs.apply(CHROME).domain());
    }

    @Test
    void ignoresOtherAppsAndOtherBrowsers() {
        BrowserTabs tabs = tabsAt(T0, false);
        tabs.report(new TabReport("firefox", "https://reddit.com", "", T0));
        assertEquals("", tabs.apply(CHROME).domain());
        assertEquals("", tabs.apply(new ForegroundWindow("WINWORD", "", "Bericht")).domain());
    }

    @Test
    void ignoresReportWhenOtherWindowIsInFront() {
        BrowserTabs tabs = tabsAt(T0, false);
        tabs.report(new TabReport("chrome", "https://reddit.com", "Ganz anderer Tab", T0));
        assertEquals("", tabs.apply(CHROME).domain());
    }

    @Test
    void firefoxAndEdgeAreMatchedByExeName() {
        BrowserTabs tabs = tabsAt(T0, false);
        tabs.report(new TabReport("firefox", "https://arxiv.org/abs/1", "", T0));
        tabs.report(new TabReport("msedge", "https://bing.com", "", T0));
        assertEquals("arxiv.org", tabs.apply(new ForegroundWindow("firefox", "", "x — Mozilla Firefox")).domain());
        assertEquals("bing.com", tabs.apply(new ForegroundWindow("msedge", "", "y")).domain());
    }
}
