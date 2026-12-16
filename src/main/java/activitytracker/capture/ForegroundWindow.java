package activitytracker.capture;

import java.util.Objects;

/**
 * Das Fenster, das gerade im Vordergrund ist.
 *
 * @param app     kurzer App-Name, abgeleitet aus der EXE (z.B. "chrome", "WINWORD", "Obsidian")
 * @param exePath voller Pfad der EXE, falls lesbar, sonst leer
 * @param title   Fenstertitel
 * @param domain  bei Browsern die Domain des aktiven Tabs (z.B. "reddit.com"), sonst leer
 * @param url     volle URL, nur wenn das Speichern von URLs eingeschaltet ist, sonst leer
 */
public record ForegroundWindow(String app, String exePath, String title, String domain, String url) {

    public ForegroundWindow {
        app = Objects.requireNonNullElse(app, "");
        exePath = Objects.requireNonNullElse(exePath, "");
        title = Objects.requireNonNullElse(title, "");
        domain = Objects.requireNonNullElse(domain, "");
        url = Objects.requireNonNullElse(url, "");
    }

    public ForegroundWindow(String app, String exePath, String title) {
        this(app, exePath, title, "", "");
    }

    public ForegroundWindow withTab(String tabDomain, String tabUrl) {
        return new ForegroundWindow(app, exePath, title, tabDomain, tabUrl);
    }

    /** Leitet den App-Namen aus einem EXE-Pfad ab: "C:\\...\\chrome.exe" wird zu "chrome". */
    public static String appNameFromExe(String exePath) {
        if (exePath == null || exePath.isBlank()) {
            return "";
        }
        String name = exePath.substring(Math.max(exePath.lastIndexOf('\\'), exePath.lastIndexOf('/')) + 1);
        return name.toLowerCase().endsWith(".exe") ? name.substring(0, name.length() - 4) : name;
    }
}
