package activitytracker.dashboard;

import activitytracker.capture.PresenceState;
import activitytracker.store.ActivityRepository;
import activitytracker.store.ActivityRepository.ActivitySpan;
import activitytracker.store.PresenceRepository;
import activitytracker.timer.TimeBlock;
import activitytracker.timer.Timer;
import activitytracker.timer.TimerService;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Alles, was das Dashboard für einen Tag braucht, schon auf Minuten des Tages umgerechnet.
 *
 * @param timerArcs   Timer-Blöcke (äußerer Ring), mit Spur für parallele Timer
 * @param activityArcs erfasste Apps bzw. Domains (innerer Ring)
 * @param idleArcs    Leerlauf (innerer Ring, grau)
 * @param laneCount   Anzahl Spuren im äußeren Ring (mindestens 1)
 */
public record DayData(LocalDate day, ZoneId zone, TimerService.Summary summary, List<TimerArc> timerArcs,
                      List<ActivityArc> activityArcs, List<RingMath.Span> idleArcs, int laneCount,
                      Duration active, List<Total> topApps, List<Total> topDomains, Map<String, String> colors) {

    /**
     * Farbe für eine App oder Domain. Die Einträge mit der meisten Zeit am Tag bekommen verschiedene
     * Farben, damit sich im Ring nichts verwechseln lässt.
     */
    public String colorOf(String key) {
        return colors.getOrDefault(key, Palette.forKey(key));
    }

    public record TimerArc(TimeBlock block, Timer timer, double from, double to, int lane) {
    }

    /** {@code key} ist die Domain, falls bekannt, sonst der App-Name. */
    public record ActivityArc(String app, String domain, double from, double to) {

        public String key() {
            return domain.isEmpty() ? app : domain;
        }
    }

    public record Total(String name, Duration duration) {
    }

    /** Lädt die Daten eines Tages. {@code now} begrenzt laufende Blöcke. */
    public static DayData load(LocalDate day, ZoneId zone, Instant now, TimerService timers,
                               ActivityRepository activities, PresenceRepository presences) {
        Instant from = day.atStartOfDay(zone).toInstant();
        Instant to = day.plusDays(1).atStartOfDay(zone).toInstant();

        Map<Long, Timer> byId = new LinkedHashMap<>();
        timers.timers().forEach(t -> byId.put(t.id(), t));
        List<TimeBlock> blocks = timers.blocks(from, to);
        List<RingMath.Span> spans = new ArrayList<>();
        for (TimeBlock b : blocks) {
            spans.add(new RingMath.Span(RingMath.minuteOfDay(b.start(), day, zone), RingMath.minuteOfDay(b.endOr(now), day, zone)));
        }
        int[] lanes = RingMath.assignLanes(spans);
        List<TimerArc> timerArcs = new ArrayList<>();
        int laneCount = 1;
        for (int i = 0; i < blocks.size(); i++) {
            TimeBlock b = blocks.get(i);
            RingMath.Span s = spans.get(i);
            if (s.to() > s.from()) {
                timerArcs.add(new TimerArc(b, byId.get(b.timerId()), s.from(), s.to(), lanes[i]));
                laneCount = Math.max(laneCount, lanes[i] + 1);
            }
        }

        List<ActivityArc> activityArcs = new ArrayList<>();
        for (ActivitySpan a : activities.between(from, to)) {
            double f = RingMath.minuteOfDay(a.start(), day, zone);
            double t = RingMath.minuteOfDay(a.end(), day, zone);
            if (t > f) {
                activityArcs.add(new ActivityArc(a.app(), a.domain(), f, t));
            }
        }
        List<RingMath.Span> idle = new ArrayList<>();
        for (Instant[] p : presences.between(PresenceState.IDLE, from, to)) {
            double f = RingMath.minuteOfDay(p[0], day, zone);
            double t = RingMath.minuteOfDay(p[1], day, zone);
            if (t > f) {
                idle.add(new RingMath.Span(f, t));
            }
        }

        List<Total> topApps = activities.totalsByApp(from, to).stream()
                .map(t -> new Total(t.app().isEmpty() ? "(unbekannt)" : t.app(), t.total())).toList();
        List<Total> topDomains = activities.totalsByDomain(from, to).stream()
                .map(t -> new Total(t.app(), t.total())).toList();

        // Farben nach Zeitanteil vergeben: zuerst was im Ring steht (Domain, sonst App), dann übrige Apps.
        Map<String, Double> minutesByKey = new java.util.HashMap<>();
        for (ActivityArc a : activityArcs) {
            minutesByKey.merge(a.key(), a.to() - a.from(), Double::sum);
        }
        Map<String, String> colors = new LinkedHashMap<>();
        minutesByKey.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> colors.put(e.getKey(), Palette.nth(colors.size())));
        topApps.forEach(t -> colors.computeIfAbsent(t.name(), k -> Palette.nth(colors.size())));

        return new DayData(day, zone, timers.summary(from, to), timerArcs, activityArcs, idle,
                Math.min(laneCount, 4), presences.total(PresenceState.ACTIVE, from, to), topApps, topDomains,
                Map.copyOf(colors));
    }
}
