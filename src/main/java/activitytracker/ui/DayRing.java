package activitytracker.ui;

import activitytracker.dashboard.DayData;
import activitytracker.dashboard.Palette;
import activitytracker.dashboard.RingMath;
import activitytracker.timer.TimeBlock;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

import java.time.Instant;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Der 24-h-Ring. Außen die Timer-Blöcke (parallele Timer auf eigenen Spuren), innen die erfassten
 * Apps und Domains, Leerlauf grau. Ziehen auf dem äußeren Ring legt einen Block an, Klick bearbeitet ihn.
 */
final class DayRing extends Pane {

    private static final int SNAP_MINUTES = 5;
    private static final Color TRACK = Color.web("#ECEFF1");
    private static final Color TEXT = Color.web("#37474F");
    private static final Color QUIET = Color.web("#90A4AE");

    private DayData data;
    private boolean byCategory = true;
    private Instant now;
    private BiConsumer<Instant, Instant> onCreateRange = (a, b) -> { };
    private Consumer<TimeBlock> onBlockClicked = b -> { };

    // Geometrie der letzten Zeichnung, für die Maus
    private double cx;
    private double cy;
    private double outerR;
    private double outerW;
    private Double dragStart;
    private Arc preview;

    DayRing() {
        setMinSize(320, 320);
        setPrefSize(520, 520);
        widthProperty().addListener((o, a, b) -> redraw());
        heightProperty().addListener((o, a, b) -> redraw());
        addEventHandler(MouseEvent.MOUSE_PRESSED, this::onPressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::onDragged);
        addEventHandler(MouseEvent.MOUSE_RELEASED, this::onReleased);
        addEventHandler(MouseEvent.MOUSE_MOVED, e -> setCursor(inOuterBand(e) ? Cursor.CROSSHAIR : Cursor.DEFAULT));
    }

    void setOnCreateRange(BiConsumer<Instant, Instant> handler) {
        this.onCreateRange = handler;
    }

    void setOnBlockClicked(Consumer<TimeBlock> handler) {
        this.onBlockClicked = handler;
    }

    /** Innerer Ring nach Kategorie ({@code true}) oder nach App und Domain einfärben. */
    void setColorByCategory(boolean value) {
        byCategory = value;
        redraw();
    }

    void show(DayData dayData, Instant currentTime) {
        this.data = dayData;
        this.now = currentTime;
        redraw();
    }

    private void redraw() {
        getChildren().clear();
        double w = getWidth();
        double h = getHeight();
        if (w <= 0 || h <= 0 || data == null) {
            return;
        }
        cx = w / 2;
        cy = h / 2;
        double r = Math.min(w, h) / 2 - 28; // Platz für die Stundenbeschriftung
        outerR = r;
        outerW = r * 0.22;
        double gap = r * 0.03;
        double innerW = r * 0.13;
        double innerR = outerR - outerW - gap;

        // Hintergrundspuren
        getChildren().add(ring(outerR - outerW / 2, outerW, TRACK));
        getChildren().add(ring(innerR - innerW / 2, innerW, TRACK));

        // Leerlauf und Aktivitäten (innen)
        for (RingMath.Span s : data.idleArcs()) {
            Arc a = arc(innerR - innerW / 2, innerW, s.from(), s.to(), Color.web(Palette.IDLE));
            Tooltip.install(a, tip("Leerlauf " + range(s.from(), s.to())));
            getChildren().add(a);
        }
        for (DayData.ActivityArc act : data.activityArcs()) {
            String color = byCategory ? act.categoryColor() : data.colorOf(act.key());
            Arc a = arc(innerR - innerW / 2, innerW, act.from(), act.to(), Color.web(color));
            String what = act.domain().isEmpty() ? act.app() : act.app() + " · " + act.domain();
            Tooltip.install(a, tip(what + "\n" + act.categoryName() + "\n" + range(act.from(), act.to())));
            getChildren().add(a);
        }

        // Timer-Blöcke (außen), parallele Timer auf Spuren
        int lanes = data.laneCount();
        double laneW = outerW / lanes;
        for (DayData.TimerArc t : data.timerArcs()) {
            int lane = Math.min(t.lane(), lanes - 1);
            double radius = outerR - laneW * lane - laneW / 2;
            Color color = t.timer() == null ? QUIET : Color.web(t.timer().color());
            Arc a = arc(radius, laneW - 1, t.from(), t.to(), color);
            if (t.block().isRunning()) {
                a.setOpacity(0.75);
            }
            String name = t.timer() == null ? "(archiviert)" : t.timer().name();
            String note = t.block().note() == null ? "" : "\n" + t.block().note();
            Tooltip.install(a, tip(name + "\n" + range(t.from(), t.to()) + (t.block().isRunning() ? " (läuft)" : "") + note));
            a.setCursor(Cursor.HAND);
            a.setOnMouseClicked(e -> {
                if (e.isStillSincePress()) {
                    onBlockClicked.accept(t.block());
                }
                e.consume();
            });
            a.setOnMousePressed(MouseEvent::consume);
            getChildren().add(a);
            if (lanes == 1 && t.to() - t.from() >= 50 && t.timer() != null) {
                getChildren().add(arcLabel(name, radius, (t.from() + t.to()) / 2));
            }
        }

        drawTicks(r);
        drawNowMarker(innerR - innerW, outerR);
        drawCenter(innerR - innerW - 8);
    }

    private void drawTicks(double r) {
        for (int hour = 0; hour < 24; hour++) {
            double angle = Math.toRadians(hour * 15);
            double len = hour % 6 == 0 ? 8 : 4;
            double x1 = cx + Math.sin(angle) * (r + 2);
            double y1 = cy - Math.cos(angle) * (r + 2);
            double x2 = cx + Math.sin(angle) * (r + 2 + len);
            double y2 = cy - Math.cos(angle) * (r + 2 + len);
            Line tick = new Line(x1, y1, x2, y2);
            tick.setStroke(QUIET);
            getChildren().add(tick);
            if (hour % 6 == 0) {
                Text label = new Text(hour + " Uhr");
                label.setFont(Font.font(11));
                label.setFill(QUIET);
                double lx = cx + Math.sin(angle) * (r + 20);
                double ly = cy - Math.cos(angle) * (r + 20);
                double tw = label.getLayoutBounds().getWidth();
                label.setX(lx - tw / 2);
                label.setY(ly + 4);
                getChildren().add(label);
            }
        }
    }

    private void drawNowMarker(double fromR, double toR) {
        if (now == null || !now.atZone(data.zone()).toLocalDate().equals(data.day())) {
            return;
        }
        double minute = RingMath.minuteOfDay(now, data.day(), data.zone());
        double angle = minute / RingMath.MINUTES_PER_DAY * 2 * Math.PI;
        Line line = new Line(cx + Math.sin(angle) * fromR, cy - Math.cos(angle) * fromR,
                cx + Math.sin(angle) * (toR + 4), cy - Math.cos(angle) * (toR + 4));
        line.setStroke(Color.web("#E53935"));
        line.setStrokeWidth(2);
        line.setMouseTransparent(true);
        getChildren().add(line);
    }

    private void drawCenter(double space) {
        Text total = new Text(Format.duration(data.summary().overall()));
        total.setFont(Font.font("System", FontWeight.BOLD, Math.max(16, space * 0.22)));
        total.setFill(TEXT);
        Text sub = new Text("Timer gesamt\naktiv am PC " + Format.duration(data.active()));
        sub.setFont(Font.font(Math.max(10, space * 0.09)));
        sub.setFill(QUIET);
        sub.setTextAlignment(TextAlignment.CENTER);
        double tw = total.getLayoutBounds().getWidth();
        total.setX(cx - tw / 2);
        total.setY(cy + total.getLayoutBounds().getHeight() * 0.15);
        double sw = sub.getLayoutBounds().getWidth();
        sub.setX(cx - sw / 2);
        sub.setY(cy + total.getLayoutBounds().getHeight() * 0.55);
        total.setMouseTransparent(true);
        sub.setMouseTransparent(true);
        getChildren().addAll(total, sub);
    }

    private Node arcLabel(String text, double radius, double minute) {
        double angle = minute / RingMath.MINUTES_PER_DAY * 2 * Math.PI;
        Text t = new Text(text);
        t.setFont(Font.font("System", FontWeight.BOLD, 11));
        t.setFill(Color.WHITE);
        t.setMouseTransparent(true);
        double x = cx + Math.sin(angle) * radius;
        double y = cy - Math.cos(angle) * radius;
        t.setX(x - t.getLayoutBounds().getWidth() / 2);
        t.setY(y + 4);
        return t;
    }

    private Circle ring(double radius, double width, Color color) {
        Circle c = new Circle(cx, cy, radius);
        c.setFill(null);
        c.setStroke(color);
        c.setStrokeWidth(width);
        c.setMouseTransparent(true);
        return c;
    }

    private Arc arc(double radius, double width, double fromMinute, double toMinute, Color color) {
        Arc a = new Arc(cx, cy, radius, radius, RingMath.fxAngle(fromMinute), RingMath.fxLength(fromMinute, toMinute));
        a.setType(ArcType.OPEN);
        a.setFill(null);
        a.setStroke(color);
        a.setStrokeWidth(width);
        a.setStrokeLineCap(StrokeLineCap.BUTT);
        return a;
    }

    private String range(double from, double to) {
        Instant f = RingMath.instantAt(from, data.day(), data.zone());
        Instant t = RingMath.instantAt(to, data.day(), data.zone());
        String end = to >= RingMath.MINUTES_PER_DAY ? "24:00" : Format.TIME.format(t.atZone(data.zone()));
        return Format.TIME.format(f.atZone(data.zone())) + " bis " + end + " (" + Format.duration(java.time.Duration.between(f, t)) + ")";
    }

    private static Tooltip tip(String text) {
        Tooltip t = new Tooltip(text);
        t.setShowDelay(Duration.millis(150));
        return t;
    }

    // --- Ziehen zum Anlegen ---

    private boolean inOuterBand(MouseEvent e) {
        double d = Math.hypot(e.getX() - cx, e.getY() - cy);
        return data != null && d <= outerR + 4 && d >= outerR - outerW - 4;
    }

    private double minuteAt(MouseEvent e) {
        return RingMath.snap(RingMath.minuteAtPoint(e.getX() - cx, e.getY() - cy), SNAP_MINUTES);
    }

    private void onPressed(MouseEvent e) {
        if (!inOuterBand(e)) {
            return;
        }
        dragStart = minuteAt(e);
    }

    private void onDragged(MouseEvent e) {
        if (dragStart == null) {
            return;
        }
        double m = minuteAt(e);
        double from = Math.min(dragStart, m);
        double to = Math.max(dragStart, m);
        getChildren().remove(preview);
        preview = arc(outerR - outerW / 2, outerW, from, to, Color.web("#7E57C2"));
        preview.setOpacity(0.45);
        preview.setMouseTransparent(true);
        getChildren().add(preview);
    }

    private void onReleased(MouseEvent e) {
        if (dragStart == null) {
            return;
        }
        double m = minuteAt(e);
        double from = Math.min(dragStart, m);
        double to = Math.max(dragStart, m);
        dragStart = null;
        getChildren().remove(preview);
        preview = null;
        if (to - from >= SNAP_MINUTES) {
            onCreateRange.accept(RingMath.instantAt(from, data.day(), data.zone()), RingMath.instantAt(to, data.day(), data.zone()));
        }
    }
}
