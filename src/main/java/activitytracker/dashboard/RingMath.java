package activitytracker.dashboard;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Umrechnung zwischen Uhrzeit und Position auf dem 24-h-Ring. Mitternacht ist oben, 6 Uhr rechts,
 * 12 Uhr unten, 18 Uhr links (wie im Screenshot).
 */
public final class RingMath {

    public static final int MINUTES_PER_DAY = 24 * 60;

    private RingMath() {
    }

    /** Minute des Tages (0 bis 1440) für einen Zeitpunkt; vor dem Tag 0, nach dem Tag 1440. */
    public static double minuteOfDay(Instant t, LocalDate day, ZoneId zone) {
        ZonedDateTime start = day.atStartOfDay(zone);
        ZonedDateTime end = day.plusDays(1).atStartOfDay(zone);
        if (!t.isAfter(start.toInstant())) {
            return 0;
        }
        if (!t.isBefore(end.toInstant())) {
            return MINUTES_PER_DAY;
        }
        LocalTime local = t.atZone(zone).toLocalTime();
        return local.toSecondOfDay() / 60.0;
    }

    /** Zeitpunkt zu einer Minute des Tages. */
    public static Instant instantAt(double minute, LocalDate day, ZoneId zone) {
        if (minute >= MINUTES_PER_DAY) {
            return day.plusDays(1).atStartOfDay(zone).toInstant();
        }
        long seconds = Math.round(Math.max(0, minute) * 60);
        return day.atStartOfDay(zone).plusSeconds(seconds).toInstant();
    }

    /** JavaFX-Winkel (0° = 3 Uhr, gegen den Uhrzeigersinn) für eine Minute des Tages. */
    public static double fxAngle(double minute) {
        return 90 - minute / MINUTES_PER_DAY * 360;
    }

    /** Länge eines Bogens in JavaFX-Grad (negativ = im Uhrzeigersinn). */
    public static double fxLength(double fromMinute, double toMinute) {
        return -(toMinute - fromMinute) / MINUTES_PER_DAY * 360;
    }

    /** Minute des Tages für einen Punkt relativ zum Ringmittelpunkt (dx nach rechts, dy nach unten). */
    public static double minuteAtPoint(double dx, double dy) {
        double clockwiseFromTop = Math.atan2(dx, -dy);
        if (clockwiseFromTop < 0) {
            clockwiseFromTop += 2 * Math.PI;
        }
        return clockwiseFromTop / (2 * Math.PI) * MINUTES_PER_DAY;
    }

    /** Rundet auf das nächste Vielfache von {@code step} Minuten. */
    public static double snap(double minute, int step) {
        return Math.min(MINUTES_PER_DAY, Math.round(minute / step) * (double) step);
    }

    /** Ein Zeitraum in Minuten des Tages. */
    public record Span(double from, double to) {
    }

    /**
     * Verteilt sich überlappende Zeiträume auf Spuren, damit parallele Timer nebeneinander statt
     * übereinander gezeichnet werden. Rückgabe: Spurnummer je Eingabe, gleiche Reihenfolge.
     */
    public static int[] assignLanes(List<Span> spans) {
        int[] lanes = new int[spans.size()];
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < spans.size(); i++) {
            order.add(i);
        }
        order.sort(Comparator.comparingDouble((Integer i) -> spans.get(i).from()).thenComparingDouble(i -> spans.get(i).to()));
        List<Double> laneEnds = new ArrayList<>();
        for (int i : order) {
            Span s = spans.get(i);
            int lane = -1;
            for (int l = 0; l < laneEnds.size(); l++) {
                if (laneEnds.get(l) <= s.from()) {
                    lane = l;
                    break;
                }
            }
            if (lane < 0) {
                laneEnds.add(s.to());
                lane = laneEnds.size() - 1;
            } else {
                laneEnds.set(lane, s.to());
            }
            lanes[i] = lane;
        }
        return lanes;
    }
}
