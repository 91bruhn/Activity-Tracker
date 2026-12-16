package activitytracker.timer;

import activitytracker.capture.PresenceListener;
import activitytracker.store.TimeBlockRepository;
import activitytracker.store.TimerRepository;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Timer starten, pausieren, nachbuchen und auswerten. Mehrere Timer duerfen gleichzeitig laufen.
 *
 * <p>Als {@link PresenceListener} beendet der Dienst laufende Timer bei Leerlauf zum Zeitpunkt der
 * letzten Eingabe und setzt sie bei Rückkehr automatisch fort.
 */
public final class TimerService implements PresenceListener {

    /** Benachrichtigungen für die Oberfläche. Werden im Thread des Aufrufers ausgelöst. */
    public interface Listener {
        default void changed() {
        }

        /** Timer wurden nach Leerlauf fortgesetzt; die Oberfläche zeigt einen Hinweis. */
        default void resumedAfterIdle(IdleReturn idleReturn) {
        }
    }

    /** Leerlauf von {@code idleStart} bis {@code back}; {@code resumed} sind die fortgesetzten Timer. */
    public record IdleReturn(Instant idleStart, Instant back, List<Timer> resumed) {

        public Duration idleDuration() {
            return Duration.between(idleStart, back);
        }
    }

    public record TimerTotal(Timer timer, Duration total, boolean running) {
    }

    /** Summen pro Timer und gesamt; in {@code overall} zählt überlappende Zeit nur einmal. */
    public record Summary(List<TimerTotal> perTimer, Duration overall) {
    }

    /** Vorschläge für den ersten Start, aus Bens Beispielen. */
    static final List<Timer> DEFAULT_TIMERS = List.of(
            new Timer(0, "Fokus", "#4CAF50", false),
            new Timer(0, "Lockere Arbeit", "#42A5F5", false),
            new Timer(0, "Ablenkung", "#EF5350", false),
            new Timer(0, "Pause", "#FFB300", false));

    private final TimerRepository timers;
    private final TimeBlockRepository blocks;
    private final Clock clock;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Set<Long> pausedByIdle = new LinkedHashSet<>();

    public TimerService(TimerRepository timers, TimeBlockRepository blocks, Clock clock) {
        this.timers = Objects.requireNonNull(timers);
        this.blocks = Objects.requireNonNull(blocks);
        this.clock = Objects.requireNonNull(clock);
    }

    public void addListener(Listener listener) {
        listeners.add(Objects.requireNonNull(listener));
    }

    /** Legt beim allerersten Start die Standard-Timer an. */
    public synchronized void seedDefaultsIfEmpty() {
        if (timers.isEmpty()) {
            DEFAULT_TIMERS.forEach(t -> timers.create(t.name(), t.color()));
        }
    }

    /**
     * Timer, die beim letzten Beenden noch liefen (z.B. nach Absturz oder Ausschalten), werden
     * zum Zeitpunkt {@code lastKnownAlive} geschlossen, damit die Nacht nicht als Fokuszeit zählt.
     */
    public synchronized void closeLeftoverBlocks(Instant lastKnownAlive) {
        for (TimeBlock b : blocks.running()) {
            Instant end = lastKnownAlive.isBefore(b.start()) ? b.start() : lastKnownAlive;
            blocks.update(new TimeBlock(b.id(), b.timerId(), b.start(), end, b.source(), b.note()));
        }
    }

    public List<Timer> timers() {
        return timers.active();
    }

    public synchronized Timer createTimer(String name, String color) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Der Timer braucht einen Namen.");
        }
        Timer t = timers.create(name.strip(), color);
        fireChanged();
        return t;
    }

    public synchronized void archiveTimer(long timerId) {
        pause(timerId);
        timers.active().stream().filter(t -> t.id() == timerId).findFirst()
                .ifPresent(t -> timers.update(new Timer(t.id(), t.name(), t.color(), true)));
        fireChanged();
    }

    public synchronized boolean isRunning(long timerId) {
        return blocks.running().stream().anyMatch(b -> b.timerId() == timerId);
    }

    public synchronized void start(long timerId) {
        pausedByIdle.remove(timerId);
        if (!isRunning(timerId)) {
            blocks.insert(timerId, clock.instant(), null, BlockSource.LIVE, null);
            fireChanged();
        }
    }

    public synchronized void pause(long timerId) {
        pausedByIdle.remove(timerId);
        Instant now = clock.instant();
        boolean changed = false;
        for (TimeBlock b : blocks.running()) {
            if (b.timerId() == timerId) {
                close(b, now);
                changed = true;
            }
        }
        if (changed) {
            fireChanged();
        }
    }

    public synchronized void toggle(long timerId) {
        if (isRunning(timerId)) {
            pause(timerId);
        } else {
            start(timerId);
        }
    }

    /** Bucht einen Block nachträglich, z.B. 12:00 bis 13:20 Mittagspause. */
    public synchronized TimeBlock book(long timerId, Instant start, Instant end, String note) {
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("Das Ende muss nach dem Start liegen.");
        }
        if (end.isAfter(clock.instant().plus(Duration.ofDays(1)))) {
            throw new IllegalArgumentException("Blöcke können höchstens bis morgen im Voraus gebucht werden.");
        }
        TimeBlock b = blocks.insert(timerId, start, end, BlockSource.MANUAL, blankToNull(note));
        fireChanged();
        return b;
    }

    /** Aendert einen Block. Live erfasste Blöcke werden danach als nachbearbeitet markiert. */
    public synchronized void edit(TimeBlock changed) {
        BlockSource source = changed.source() == BlockSource.LIVE ? BlockSource.EDITED : changed.source();
        blocks.update(new TimeBlock(changed.id(), changed.timerId(), changed.start(), changed.end(), source,
                blankToNull(changed.note())));
        fireChanged();
    }

    public synchronized void delete(long blockId) {
        blocks.delete(blockId);
        fireChanged();
    }

    public List<TimeBlock> blocks(Instant from, Instant to) {
        return blocks.overlapping(from, to);
    }

    public synchronized Summary summary(Instant from, Instant to) {
        Instant now = clock.instant();
        List<TimeBlock> inRange = blocks.overlapping(from, to);
        List<TimerTotal> perTimer = new ArrayList<>();
        for (Timer t : timers.active()) {
            Duration total = Duration.ZERO;
            boolean running = false;
            for (TimeBlock b : inRange) {
                if (b.timerId() == t.id()) {
                    total = total.plus(b.overlap(from, to, now));
                    running |= b.isRunning();
                }
            }
            perTimer.add(new TimerTotal(t, total, running));
        }
        List<Intervals.Span> spans = inRange.stream()
                .map(b -> new Intervals.Span(b.start().isAfter(from) ? b.start() : from,
                        b.endOr(now).isBefore(to) ? b.endOr(now) : to))
                .toList();
        return new Summary(perTimer, Intervals.unionDuration(spans));
    }

    @Override
    public synchronized void idleStarted(Instant lastInput) {
        List<TimeBlock> running = blocks.running();
        for (TimeBlock b : running) {
            close(b, lastInput);
            pausedByIdle.add(b.timerId());
        }
        if (!running.isEmpty()) {
            fireChanged();
        }
    }

    @Override
    public synchronized void activeAgain(Instant at, Duration idleFor) {
        if (pausedByIdle.isEmpty()) {
            return;
        }
        List<Timer> resumed = new ArrayList<>();
        for (Timer t : timers.active()) {
            if (pausedByIdle.contains(t.id())) {
                blocks.insert(t.id(), at, null, BlockSource.LIVE, null);
                resumed.add(t);
            }
        }
        pausedByIdle.clear();
        IdleReturn r = new IdleReturn(at.minus(idleFor), at, List.copyOf(resumed));
        fireChanged();
        listeners.forEach(l -> l.resumedAfterIdle(r));
    }

    /** Schliesst einen laufenden Block. Bleibt nichts übrig (Ende nicht nach dem Start), wird er gelöscht. */
    private void close(TimeBlock b, Instant end) {
        if (!end.isAfter(b.start())) {
            blocks.delete(b.id());
        } else {
            blocks.update(new TimeBlock(b.id(), b.timerId(), b.start(), end, b.source(), b.note()));
        }
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }

    private void fireChanged() {
        listeners.forEach(Listener::changed);
    }
}
