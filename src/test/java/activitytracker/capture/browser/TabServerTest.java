package activitytracker.capture.browser;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TabServerTest {

    private static final Instant T0 = Instant.parse("2026-12-16T10:00:00Z");

    private final Clock clock = Clock.fixed(T0, ZoneOffset.UTC);
    private final BrowserTabs tabs = new BrowserTabs(clock, Duration.ofSeconds(75), false);
    private final TabServer server = new TabServer(tabs, clock, 0);
    private final HttpClient client = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build();

    @BeforeEach
    void start() {
        assertTrue(server.start());
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private int post(String origin, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.boundPort() + TabServer.PATH))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (origin != null) {
            b.header("Origin", origin);
        }
        return client.send(b.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void acceptsReportFromExtension() throws Exception {
        int status = post("chrome-extension://abcdef", "browser=chrome&url=https%3A%2F%2Fwww.reddit.com%2Fr%2Fjava&title=Java%20%3A%20reddit");
        assertEquals(204, status);
        TabReport r = tabs.lastReport().orElseThrow();
        assertEquals("chrome", r.browser());
        assertEquals("reddit.com", r.domain());
        assertEquals("Java : reddit", r.title());
    }

    @Test
    void acceptsFirefoxOrigin() throws Exception {
        assertEquals(204, post("moz-extension://1234", "browser=firefox&url=https%3A%2F%2Farxiv.org"));
    }

    @Test
    void rejectsWebPagesAndMissingOrigin() throws Exception {
        assertEquals(403, post("https://evil.example", "browser=chrome&url=https%3A%2F%2Fx.com"));
        assertEquals(403, post(null, "browser=chrome&url=https%3A%2F%2Fx.com"));
        assertTrue(tabs.lastReport().isEmpty());
    }

    @Test
    void rejectsMissingBrowser() throws Exception {
        assertEquals(400, post("chrome-extension://abc", "url=https%3A%2F%2Fx.com"));
    }

    @Test
    void parsesForm() {
        assertEquals(Map.of("a", "1 2", "b", "", "c", "ä"), TabServer.parseForm("a=1+2&b=&c=%C3%A4&&"));
    }
}
