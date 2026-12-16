package activitytracker.timer;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Wertet die Eingaben beim Nachbuchen aus. Von Start, Ende und Dauer reichen zwei:
 * "12:00" und "1 h 20 min" ergibt 12:00 bis 13:20. Fehlt der Start, wird er aus Ende minus Dauer berechnet.
 */
public final class ManualEntry {

    private static final Pattern HOURS_MINUTES = Pattern.compile(
            "^(?:(\\d+)\\s*(?:h|std\\.?|stunden?))?\\s*(?:(\\d+)\\s*(?:m|min|mins|minuten?))?$");
    private static final Pattern CLOCK_LIKE = Pattern.compile("^(\\d{1,2})[:.](\\d{2})$");

    private ManualEntry() {
    }

    public record Range(ZonedDateTime start, ZonedDateTime end) {

        public Duration duration() {
            return Duration.between(start, end);
        }
    }

    /**
     * @param date     Tag, an dem der Block beginnt
     * @param startText z.B. "12:00", darf leer sein
     * @param endText   z.B. "13:20", darf leer sein; liegt es vor dem Start, endet der Block am Folgetag
     * @param durationText z.B. "1 h 20 min", "1:20", "80", darf leer sein
     */
    public static Range resolve(LocalDate date, String startText, String endText, String durationText, ZoneId zone) {
        LocalTime start = blank(startText) ? null : parseTime(startText);
        LocalTime end = blank(endText) ? null : parseTime(endText);
        Duration duration = blank(durationText) ? null : parseDuration(durationText);

        int given = (start != null ? 1 : 0) + (end != null ? 1 : 0) + (duration != null ? 1 : 0);
        if (given < 2) {
            throw new IllegalArgumentException("Bitte zwei von drei Angaben machen: Start, Ende, Dauer.");
        }
        if (duration != null && (duration.isZero() || duration.isNegative())) {
            throw new IllegalArgumentException("Die Dauer muss größer als null sein.");
        }

        ZonedDateTime s;
        ZonedDateTime e;
        if (start != null && end != null) {
            s = date.atTime(start).atZone(zone);
            e = date.atTime(end).atZone(zone);
            if (!e.isAfter(s)) {
                e = e.plusDays(1); // z.B. 23:30 bis 00:15
            }
            if (duration != null && !Duration.between(s, e).equals(duration)) {
                throw new IllegalArgumentException("Start, Ende und Dauer passen nicht zusammen. Bitte nur zwei Angaben machen.");
            }
        } else if (start != null) {
            s = date.atTime(start).atZone(zone);
            e = s.plus(duration);
        } else {
            e = date.atTime(end).atZone(zone);
            s = e.minus(duration);
        }
        return new Range(s, e);
    }

    /** "12:00", "12.00", "9:05", "1120" (11:20), "930" (9:30), "9" (9:00). */
    public static LocalTime parseTime(String text) {
        String t = text.strip();
        int h;
        int min;
        Matcher m = CLOCK_LIKE.matcher(t);
        if (m.matches()) {
            h = Integer.parseInt(m.group(1));
            min = Integer.parseInt(m.group(2));
        } else if (t.matches("\\d{3,4}")) {
            h = Integer.parseInt(t.substring(0, t.length() - 2));
            min = Integer.parseInt(t.substring(t.length() - 2));
        } else if (t.matches("\\d{1,2}")) {
            h = Integer.parseInt(t);
            min = 0;
        } else {
            throw new IllegalArgumentException("Uhrzeit nicht erkannt: \"" + text + "\" (Beispiele: 12:00 oder 1200)");
        }
        if (h > 23 || min > 59) {
            throw new IllegalArgumentException("Uhrzeit ungültig: \"" + text + "\"");
        }
        return LocalTime.of(h, min);
    }

    /** "1 h 20 min", "1h20m", "80 min", "80" (Minuten), "1:20" (Stunden:Minuten), "2 Std". */
    public static Duration parseDuration(String text) {
        String t = text.strip().toLowerCase(Locale.ROOT);
        if (t.matches("\\d+")) {
            return Duration.ofMinutes(Long.parseLong(t));
        }
        Matcher clock = CLOCK_LIKE.matcher(t);
        if (clock.matches()) {
            return Duration.ofHours(Long.parseLong(clock.group(1))).plusMinutes(Long.parseLong(clock.group(2)));
        }
        Matcher m = HOURS_MINUTES.matcher(t);
        if (m.matches() && (m.group(1) != null || m.group(2) != null)) {
            long h = m.group(1) != null ? Long.parseLong(m.group(1)) : 0;
            long min = m.group(2) != null ? Long.parseLong(m.group(2)) : 0;
            return Duration.ofHours(h).plusMinutes(min);
        }
        throw new IllegalArgumentException("Dauer nicht erkannt: \"" + text + "\" (Beispiele: 1 h 20 min, 80, 1:20)");
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
