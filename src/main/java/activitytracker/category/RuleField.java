package activitytracker.category;

import java.util.Locale;

/** Worauf eine Regel schaut. */
public enum RuleField {
    /** Domain im Browser; "reddit.com" passt auch auf "old.reddit.com" */
    DOMAIN("Domain"),
    /** App-Name aus der EXE, z.B. "WINWORD"; Groß-/Kleinschreibung egal */
    APP("App"),
    /** Fenstertitel enthält den Text, z.B. "Masterarbeit" */
    TITLE("Fenstertitel enthält");

    private final String label;

    RuleField(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public String dbValue() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static RuleField fromDb(String value) {
        return valueOf(value.toUpperCase(Locale.ROOT));
    }
}
