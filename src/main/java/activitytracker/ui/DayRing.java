package activitytracker.ui;

import activitytracker.dashboard.DayData;
import activitytracker.dashboard.Palette;
import activitytracker.dashboard.RingMath;
import activitytracker.timer.TimeBlock;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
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
 * Mausrad zoomt zur Mausposition, Ziehen mit rechter oder mittlerer Maustaste verschiebt den Ausschnitt.
 */
final class DayRing extends Pane {

    private static final int SNAP_MINUTES = 5;
    static final double MAX_ZOOM = 16;
    private static final double ZOOM_STEP = 1.25;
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

    // Zoom: Faktor auf den Radius, Verschiebung des Mittelpunkts in Pixeln
    private double zoom = 1;
    private double panX;
    private double panY;
    private double panMouseX;
    private double panMouseY;
    private boolean panning;
    private Runnable onZoomChanged = () -> { };

    DayRing() {
        setMinSize(320, 320);
        setPrefSize(520, 520);
        widthProperty().addListener((o, a, b) -> redraw());
        heightProperty().addListener((o, a, b) -> redraw());
        addEventHandler(MouseEvent.MOUSE_PRESSED, this::onPressed);
        addEventHandler(MouseEvent.MOUSE_DRAGGED, this::onDragged);
        addEventHandler(MouseEvent.MOUSE_RELEASED, this::onReleased);
        addEventHandler(MouseEvent.MOUSE_MOVED, e -> setCursor(inOuterBand(e) ? Cursor.CROSSHAIR : Cursor.DEFAULT));
        addEventHandler(ScrollEvent.SCROLL, this::onScroll);
        // Als Filter, weil die Blöcke Mausdrücke selbst verbrauchen
        addEventFilter(MouseEvent.MOUSE_PRESSED, this::onPanPressed);
        addEventFilter(MouseEvent.MOUSE_DRAGGED, this::onPanDragged);
        addEventFilter(MouseEvent.MOUSE_RELEASED, this::onPanReleased);
        Rectangle clip = new Rectangle();
        clip.widthProperty().bind(widthProperty());
        clip.heightProperty().bind(heightProperty());
        setClip(clip);
    }

    /** Wird nach jeder Änderung des Zooms aufgerufen, z.B. um Knöpfe zu aktivieren. */
    void setOnZoomChanged(Runnable handler) {
        this.onZoomChanged = handler;
    }

    double zoom() {
        return zoom;
    }

    void zoomIn() {
        zoomAt(getWidth() / 2, getHeight() / 2, zoom * ZOOM_STEP);
    }

    void zoomOut() {
        if (zoom / ZOOM_STEP <= 1.01) {
            resetZoom();
        } else {
            zoomAt(getWidth() / 2, getHeight() / 2, zoom / ZOOM_STEP);
        }
    }

    void resetZoom() {
        zoom = 1;
        panX = 0;
        panY = 0;
        redraw();
        onZoomChanged.run();
    }

    /**
     * Zoomt zu der Stelle des Rings, die in Richtung (x, y) liegt: Der Punkt auf dem Außenrand bleibt
     * im Fenster stehen, der Ring wächst um ihn herum. So zoomt man nie ins leere Innere.
     */
    private void zoomAt(double x, double y, double target) {
        double z = Math.max(1, Math.min(MAX_ZOOM, target));
        if (z == zoom || data == null) {
            return;
        }
        double dx = x - cx;
        double dy = y - cy;
        double d = Math.hypot(dx, dy);
        if (d < 1) {
            double angle = focusMinute() / RingMath.MINUTES_PER_DAY * 2 * Math.PI;
            dx = Math.sin(angle);
            dy = -Math.cos(angle);
            d = 1;
        }
        double ux = dx / d;
        double uy = dy / d;
        // Die Bänder an dieser Stelle rücken bei jedem Schritt ein Stück zur Fenstermitte
        double baseX = getWidth() / 2;
        double baseY = getHeight() / 2;
        double oldX = cx + ux * bandMiddle(zoom);
        double oldY = cy + uy * bandMiddle(zoom);
        double pull = z > zoom ? 0.3 : 0;
        double targetX = oldX + (baseX - oldX) * pull;
        double targetY = oldY + (baseY - oldY) * pull;
        zoom = z;
        panX = targetX - ux * bandMiddle(z) - baseX;
        panY = targetY - uy * bandMiddle(z) - baseY;
        clampPan();
        redraw();
        onZoomChanged.run();
    }

    /** Wohin die Knöpfe zoomen, solange der Ring noch mittig steht: zur aktuellen Uhrzeit, sonst Mittag. */
    private double focusMinute() {
        if (now != null && now.atZone(data.zone()).toLocalDate().equals(data.day())) {
            return RingMath.minuteOfDay(now, data.day(), data.zone());
        }
        return RingMath.MINUTES_PER_DAY / 2.0;
    }

    /** Der Ring darf nicht ganz aus dem Bild geschoben werden; ohne Zoom bleibt er mittig. */
    private void clampPan() {
        if (zoom <= 1) {
            panX = 0;
            panY = 0;
            return;
        }
        double r = baseRadius() * zoom;
        double limitX = Math.max(0, r - getWidth() / 2 + 40);
        double limitY = Math.max(0, r - getHeight() / 2 + 40);
        panX = Math.max(-limitX, Math.min(limitX, panX));
        panY = Math.max(-limitY, Math.min(limitY, panY));
    }

    /** Radius zwischen äußerem und innerem Band bei Zoom {@code z}, passend zu {@link #redraw()}. */
    private double bandMiddle(double z) {
        return baseRadius() * (z - Math.min(z, 1.6) * 0.19);
    }

    private double baseRadius() {
        return Math.min(getWidth(), getHeight()) / 2 - 28; // Platz für die Stundenbeschriftung
    }

    private void onScroll(ScrollEvent e) {
        if (data == null || e.getDeltaY() == 0) {
            return;
        }
        double factor = Math.pow(ZOOM_STEP, e.getDeltaY() / 40.0);
        zoomAt(e.getX(), e.getY(), zoom * factor);
        e.consume();
    }

    private void onPanPressed(MouseEvent e) {
        if (e.getButton() == MouseButton.SECONDARY || e.getButton() == MouseButton.MIDDLE) {
            panning = true;
            panMouseX = e.getX();
            panMouseY = e.getY();
            setCursor(Cursor.MOVE);
            e.consume();
        }
    }

    private void onPanDragged(MouseEvent e) {
        if (!panning) {
            return;
        }
        panX += e.getX() - panMouseX;
        panY += e.getY() - panMouseY;
        panMouseX = e.getX();
        panMouseY = e.getY();
        clampPan();
        redraw();
        e.consume();
    }

    private void onPanReleased(MouseEvent e) {
        if (panning && !e.isSecondaryButtonDown() && !e.isMiddleButtonDown()) {
            panning = false;
            setCursor(Cursor.DEFAULT);
            e.consume();
        }
    }

    /** Beim Zoomen feiner einrasten, damit sich kurze Blöcke genau ziehen lassen. */
    private int snapMinutes() {
        return zoom >= 6 ? 1 : zoom >= 3 ? 2 : SNAP_MINUTES;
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
        clampPan();
        cx = w / 2 + panX;
        cy = h / 2 + panY;
        double r = baseRadius() * zoom;
        outerR = r;
        // Beim Zoomen wächst der Umfang, die Bänder nur wenig: so wird die Zeitachse gestreckt statt alles aufgebläht
        double band = baseRadius() * Math.min(zoom, 1.6);
        outerW = band * 0.22;
        double gap = band * 0.03;
        double innerW = band * 0.13;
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
                if (e.getButton() == MouseButton.PRIMARY && e.isStillSincePress()) {
                    onBlockClicked.accept(t.block());
                }
                e.consume();
            });
            a.setOnMousePressed(MouseEvent::consume);
            getChildren().add(a);
            if (t.timer() != null && laneW >= 13 && arcPixels(radius, t.from(), t.to()) >= labelWidth(name) + 10) {
                getChildren().add(arcLabel(name, radius, (t.from() + t.to()) / 2));
            }
        }

        drawTicks(r);
        drawNowMarker(innerR - innerW, outerR);
        drawCenter(innerR - innerW - 8);
    }

    private static double arcPixels(double radius, double from, double to) {
        return (to - from) / RingMath.MINUTES_PER_DAY * 2 * Math.PI * radius;
    }

    private static double labelWidth(String text) {
        Text t = new Text(text);
        t.setFont(Font.font("System", FontWeight.BOLD, 11));
        return t.getLayoutBounds().getWidth();
    }

    private void drawTicks(double r) {
        // Je weiter hineingezoomt, desto feiner die Skala
        double hourPixels = 2 * Math.PI * r / 24;
        int labelEvery = hourPixels >= 60 ? 1 : hourPixels >= 30 ? 3 : 6;
        int minorStep = hourPixels >= 240 ? 5 : hourPixels >= 80 ? 15 : 60;
        for (int minute = 0; minute < RingMath.MINUTES_PER_DAY; minute += minorStep) {
            if (minute % 60 == 0) {
                continue;
            }
            double angle = minute / (double) RingMath.MINUTES_PER_DAY * 2 * Math.PI;
            double len = minute % 15 == 0 ? 3 : 2;
            Line tick = new Line(cx + Math.sin(angle) * (r + 2), cy - Math.cos(angle) * (r + 2),
                    cx + Math.sin(angle) * (r + 2 + len), cy - Math.cos(angle) * (r + 2 + len));
            tick.setStroke(QUIET);
            tick.setOpacity(0.7);
            tick.setMouseTransparent(true);
            getChildren().add(tick);
            int labelStep = hourPixels >= 700 ? 5 : hourPixels >= 200 ? 15 : 0;
            if (labelStep > 0 && minute % labelStep == 0) {
                addScaleLabel(String.format("%d:%02d", minute / 60, minute % 60), angle, r + 16, 10);
            }
        }
        for (int hour = 0; hour < 24; hour++) {
            double angle = Math.toRadians(hour * 15);
            double len = hour % labelEvery == 0 ? 8 : 4;
            double x1 = cx + Math.sin(angle) * (r + 2);
            double y1 = cy - Math.cos(angle) * (r + 2);
            double x2 = cx + Math.sin(angle) * (r + 2 + len);
            double y2 = cy - Math.cos(angle) * (r + 2 + len);
            Line tick = new Line(x1, y1, x2, y2);
            tick.setStroke(QUIET);
            tick.setMouseTransparent(true);
            getChildren().add(tick);
            if (hour % labelEvery == 0) {
                addScaleLabel(hour + " Uhr", angle, r + 20, 11);
            }
        }
    }

    private void addScaleLabel(String text, double angle, double radius, double size) {
        Text label = new Text(text);
        label.setFont(Font.font(size));
        label.setFill(QUIET);
        double lx = cx + Math.sin(angle) * radius;
        double ly = cy - Math.cos(angle) * radius;
        label.setX(lx - label.getLayoutBounds().getWidth() / 2);
        label.setY(ly + 4);
        label.setMouseTransparent(true);
        getChildren().add(label);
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
        total.setFont(Font.font("System", FontWeight.BOLD, Math.min(40, Math.max(16, space * 0.22))));
        total.setFill(TEXT);
        Text sub = new Text("Timer gesamt\naktiv am PC " + Format.duration(data.active()));
        sub.setFont(Font.font(Math.min(16, Math.max(10, space * 0.09))));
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
        return RingMath.snap(RingMath.minuteAtPoint(e.getX() - cx, e.getY() - cy), snapMinutes());
    }

    private void onPressed(MouseEvent e) {
        if (e.getButton() != MouseButton.PRIMARY || !inOuterBand(e)) {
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
        if (to - from >= snapMinutes()) {
            onCreateRange.accept(RingMath.instantAt(from, data.day(), data.zone()), RingMath.instantAt(to, data.day(), data.zone()));
        }
    }
}
