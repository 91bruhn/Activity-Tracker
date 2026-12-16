package activitytracker.capture.browser;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Kleiner HTTP-Empfänger nur auf 127.0.0.1, an den die Browser-Erweiterung den aktiven Tab schickt.
 *
 * <p>{@code POST /api/v1/tab} mit Formulardaten {@code browser}, {@code url}, {@code title}. Angenommen werden
 * nur Anfragen von Browser-Erweiterungen (Origin {@code chrome-extension://} oder {@code moz-extension://}),
 * damit eine normale Webseite keine Domains vortäuschen kann.
 */
public final class TabServer {

    private static final Logger LOG = Logger.getLogger(TabServer.class.getName());
    static final String PATH = "/api/v1/tab";
    private static final int MAX_BODY_BYTES = 16 * 1024;

    private final BrowserTabs tabs;
    private final Clock clock;
    private final int port;
    private HttpServer server;

    public TabServer(BrowserTabs tabs, Clock clock, int port) {
        this.tabs = tabs;
        this.clock = clock;
        this.port = port;
    }

    /** Startet den Empfänger. Ist der Port belegt, wird das protokolliert und die App läuft ohne Domains weiter. */
    public synchronized boolean start() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), port), 0);
            server.createContext(PATH, this::handle);
            server.setExecutor(Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "tab-server");
                t.setDaemon(true);
                return t;
            }));
            server.start();
            return true;
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Empfänger für die Browser-Erweiterung konnte Port " + port + " nicht öffnen", e);
            server = null;
            return false;
        }
    }

    public synchronized void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    /** Tatsächlicher Port, wichtig für Tests mit Port 0. */
    public synchronized int boundPort() {
        return server == null ? -1 : server.getAddress().getPort();
    }

    private void handle(HttpExchange ex) throws IOException {
        try (ex) {
            if (!isExtensionOrigin(ex.getRequestHeaders().getFirst("Origin"))) {
                ex.sendResponseHeaders(403, -1);
                return;
            }
            if (!"POST".equals(ex.getRequestMethod())) {
                ex.sendResponseHeaders(405, -1);
                return;
            }
            byte[] body;
            try (InputStream in = ex.getRequestBody()) {
                body = in.readNBytes(MAX_BODY_BYTES + 1);
            }
            if (body.length > MAX_BODY_BYTES) {
                ex.sendResponseHeaders(413, -1);
                return;
            }
            Map<String, String> form = parseForm(new String(body, StandardCharsets.UTF_8));
            String browser = form.getOrDefault("browser", "");
            if (browser.isBlank()) {
                ex.sendResponseHeaders(400, -1);
                return;
            }
            tabs.report(new TabReport(browser, form.get("url"), form.get("title"), clock.instant()));
            ex.sendResponseHeaders(204, -1);
        }
    }

    static boolean isExtensionOrigin(String origin) {
        return origin != null && (origin.startsWith("chrome-extension://") || origin.startsWith("moz-extension://"));
    }

    static Map<String, String> parseForm(String body) {
        Map<String, String> result = new HashMap<>();
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = eq < 0 ? pair : pair.substring(0, eq);
            String value = eq < 0 ? "" : pair.substring(eq + 1);
            try {
                result.put(URLDecoder.decode(key, StandardCharsets.UTF_8), URLDecoder.decode(value, StandardCharsets.UTF_8));
            } catch (IllegalArgumentException ignored) {
                // kaputt kodierte Felder überspringen
            }
        }
        return result;
    }
}
