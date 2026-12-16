package activitytracker.capture.browser;

import java.net.URI;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;

/**
 * Was die Browser-Erweiterung über den aktiven Tab meldet.
 *
 * @param browser    "chrome", "firefox" oder "msedge", passend zum App-Namen der EXE
 * @param url        URL des aktiven Tabs
 * @param title      Titel des Tabs
 * @param receivedAt wann die Meldung ankam
 */
public record TabReport(String browser, String url, String title, Instant receivedAt) {

    public TabReport {
        browser = Objects.requireNonNullElse(browser, "").toLowerCase(Locale.ROOT);
        url = Objects.requireNonNullElse(url, "");
        title = Objects.requireNonNullElse(title, "");
        Objects.requireNonNull(receivedAt);
    }

    /** "https://www.reddit.com/r/java" wird zu "reddit.com"; Browser-Seiten wie "chrome://newtab" zu "chrome://newtab". */
    public String domain() {
        return domainOf(url);
    }

    static String domainOf(String url) {
        if (url.isBlank()) {
            return "";
        }
        try {
            URI uri = URI.create(url.strip());
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost();
            if (scheme.equals("http") || scheme.equals("https")) {
                if (host == null) {
                    return "";
                }
                host = host.toLowerCase(Locale.ROOT);
                return host.startsWith("www.") ? host.substring(4) : host;
            }
            if (scheme.equals("file")) {
                return "file";
            }
            // chrome://newtab, about:blank, moz-extension://… : Schema plus Host, damit man sie erkennt
            return host != null ? scheme + "://" + host : scheme + ":" + Objects.requireNonNullElse(uri.getSchemeSpecificPart(), "");
        } catch (IllegalArgumentException e) {
            return "";
        }
    }
}
