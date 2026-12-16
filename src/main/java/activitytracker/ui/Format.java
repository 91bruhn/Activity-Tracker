package activitytracker.ui;

import activitytracker.timer.BlockSource;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Einheitliche deutsche Darstellung von Zeiten. */
final class Format {

    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN);

    private Format() {
    }

    /** "1 h 05 min", "12 min", "0 min". */
    static String duration(Duration d) {
        long minutes = d.toMinutes();
        return minutes >= 60 ? String.format("%d h %02d min", minutes / 60, minutes % 60) : minutes + " min";
    }

    /** Mit Sekunden, für laufende Timer: "1:05:09". */
    static String clock(Duration d) {
        long s = d.toSeconds();
        return String.format("%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }

    static String source(BlockSource s) {
        return switch (s) {
            case LIVE -> "live";
            case MANUAL -> "nachgebucht";
            case EDITED -> "bearbeitet";
        };
    }
}
