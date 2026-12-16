package activitytracker.capture.browser;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TabReportTest {

    @ParameterizedTest
    @CsvSource(value = {
            "https://www.reddit.com/r/java/comments/1 | reddit.com",
            "https://scholar.google.de/scholar?q=x | scholar.google.de",
            "http://localhost:8080/app | localhost",
            "HTTPS://WWW.Example.COM | example.com",
            "chrome://newtab/ | chrome://newtab",
            "about:blank | about:blank",
            "file:///C:/Users/x/doc.pdf | file",
            "'' | ''",
            "kein url | ''"
    }, delimiter = '|')
    void extractsDomain(String url, String domain) {
        assertEquals(domain, TabReport.domainOf(url));
    }
}
