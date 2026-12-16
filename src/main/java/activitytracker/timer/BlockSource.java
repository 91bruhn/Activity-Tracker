package activitytracker.timer;

/** Woher ein Zeitblock stammt. */
public enum BlockSource {
    /** live per Start und Pause erfasst */
    LIVE,
    /** nachträglich gebucht */
    MANUAL,
    /** live erfasst und danach von Hand geändert */
    EDITED;

    public String dbValue() {
        return switch (this) {
            case LIVE -> "live";
            case MANUAL -> "manual";
            case EDITED -> "edited";
        };
    }

    public static BlockSource fromDb(String value) {
        return switch (value) {
            case "live" -> LIVE;
            case "manual" -> MANUAL;
            case "edited" -> EDITED;
            default -> throw new IllegalArgumentException("Unbekannte Quelle: " + value);
        };
    }
}
