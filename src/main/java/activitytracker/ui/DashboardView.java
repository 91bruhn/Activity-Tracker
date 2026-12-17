package activitytracker.ui;

import activitytracker.category.CategoryService;
import activitytracker.dashboard.DayData;
import activitytracker.store.ActivityRepository;
import activitytracker.store.PresenceRepository;
import activitytracker.timer.TimerService;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.function.Supplier;

/** Tagesansicht: 24-h-Ring mit Navigation und Seitenleiste (Timer, Apps, Domains). */
final class DashboardView {

    private static final int TOP_N = 8;

    private final TimerService timers;
    private final CategoryService categories;
    private final ActivityRepository activities;
    private final PresenceRepository presences;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final Supplier<Window> owner;

    private final BorderPane root = new BorderPane();
    private final DayRing ring = new DayRing();
    private final DatePicker datePicker = new DatePicker();
    private final VBox side = new VBox(14);
    private LocalDate day;
    /** Folgt die Ansicht dem heutigen Tag? Dann springt sie nach Mitternacht von selbst weiter. */
    private boolean followToday = true;

    DashboardView(TimerService timers, CategoryService categories, ActivityRepository activities, PresenceRepository presences,
                  Clock clock, Supplier<ZoneId> zone, Supplier<Window> owner) {
        this.timers = timers;
        this.categories = categories;
        this.activities = activities;
        this.presences = presences;
        this.clock = clock;
        this.zone = zone;
        this.owner = owner;
        this.day = today();
        build();
    }

    Parent root() {
        return root;
    }

    private LocalDate today() {
        return LocalDate.now(clock.withZone(zone.get()));
    }

    private void build() {
        Button prev = new Button("◀");
        prev.setOnAction(e -> showDay(day.minusDays(1)));
        Button next = new Button("▶");
        next.setOnAction(e -> showDay(day.plusDays(1)));
        Button todayButton = new Button("Heute");
        todayButton.setOnAction(e -> showDay(today()));
        datePicker.setValue(day);
        datePicker.setOnAction(e -> {
            if (datePicker.getValue() != null && !datePicker.getValue().equals(day)) {
                showDay(datePicker.getValue());
            }
        });
        Button book = new Button("Zeit nachbuchen");
        book.setOnAction(e -> {
            Bookings.openNew(owner.get(), timers, day, zone.get(), null, null);
            refresh();
        });
        javafx.scene.control.ChoiceBox<String> colorMode = new javafx.scene.control.ChoiceBox<>();
        colorMode.getItems().setAll("Innen: Kategorien", "Innen: Apps und Domains");
        colorMode.setValue("Innen: Kategorien");
        colorMode.setOnAction(e -> ring.setColorByCategory(colorMode.getSelectionModel().getSelectedIndex() == 0));
        Button reload = new Button("⟳");
        reload.setTooltip(new javafx.scene.control.Tooltip("Aktualisieren"));
        reload.setOnAction(e -> refresh());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, prev, datePicker, next, todayButton, reload, spacer, colorMode, book);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(12, 16, 4, 16));
        root.setTop(bar);

        ring.setOnCreateRange((start, end) -> {
            Bookings.openNew(owner.get(), timers, day, zone.get(), start, end);
            refresh();
        });
        ring.setOnBlockClicked(block -> {
            Bookings.openEdit(owner.get(), timers, zone.get(), block);
            refresh();
        });
        Label hint = new Label("Ziehen auf dem äußeren Ring legt einen Block an, Klick auf einen Block bearbeitet ihn. "
                + "Mausrad zoomt, rechte Maustaste verschiebt.");
        hint.setStyle("-fx-text-fill: #78909C; -fx-font-size: 11px;");
        hint.setWrapText(true);

        Button zoomOut = new Button("−");
        zoomOut.setTooltip(new javafx.scene.control.Tooltip("Herauszoomen"));
        zoomOut.setOnAction(e -> ring.zoomOut());
        Button zoomIn = new Button("+");
        zoomIn.setTooltip(new javafx.scene.control.Tooltip("Hineinzoomen"));
        zoomIn.setOnAction(e -> ring.zoomIn());
        Button zoomReset = new Button("Ganzer Tag");
        zoomReset.setOnAction(e -> ring.resetZoom());
        Label zoomLabel = new Label("100 %");
        zoomLabel.setMinWidth(46);
        zoomLabel.setStyle("-fx-text-fill: #78909C;");
        Runnable updateZoom = () -> {
            zoomLabel.setText(Math.round(ring.zoom() * 100) + " %");
            zoomOut.setDisable(ring.zoom() <= 1);
            zoomReset.setDisable(ring.zoom() <= 1);
            zoomIn.setDisable(ring.zoom() >= DayRing.MAX_ZOOM);
        };
        ring.setOnZoomChanged(updateZoom);
        updateZoom.run();
        HBox zoomBar = new HBox(6, zoomOut, zoomLabel, zoomIn, zoomReset);
        zoomBar.setAlignment(Pos.CENTER);

        VBox center = new VBox(4, ring, zoomBar, hint);
        VBox.setVgrow(ring, Priority.ALWAYS);
        center.setAlignment(Pos.CENTER);
        center.setPadding(new Insets(4, 8, 12, 16));
        root.setCenter(center);

        side.setPadding(new Insets(12, 16, 12, 8));
        side.setPrefWidth(270);
        ScrollPane scroll = new ScrollPane(side);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-padding: 0;");
        side.setStyle("-fx-background-color: -fx-background;");
        root.setRight(scroll);
    }

    private void showDay(LocalDate d) {
        day = d;
        followToday = d.equals(today());
        datePicker.setValue(d);
        refresh();
    }

    void refresh() {
        // Läuft die App über Mitternacht, bliebe sonst der gestrige Tag stehen
        LocalDate current = today();
        if (followToday && !day.equals(current)) {
            day = current;
            datePicker.setValue(current);
        }
        DayData data = DayData.load(day, zone.get(), clock.instant(), timers, activities, presences,
                categories.categories(), categories.categorizer());
        ring.show(data, clock.instant());

        side.getChildren().clear();
        side.getChildren().add(section("Timer"));
        for (TimerService.TimerTotal t : data.summary().perTimer()) {
            side.getChildren().add(row(t.timer().color(), t.timer().name(), Format.duration(t.total())));
            List<DayData.CategoryTotal> breakdown = data.perTimerCategories().get(t.timer().id());
            if (breakdown != null && !breakdown.isEmpty()) {
                side.getChildren().add(stackedBar(breakdown));
            }
        }
        Node total = row(null, "Gesamt", Format.duration(data.summary().overall()));
        javafx.scene.control.Tooltip.install(total, new javafx.scene.control.Tooltip("Zeit, in der mindestens ein Timer lief; parallele Timer zählen einmal."));
        side.getChildren().add(total);

        side.getChildren().add(section("Kategorien"));
        if (data.categoryTotals().isEmpty()) {
            Label empty = new Label("Noch keine erfasste Aktivität.");
            empty.setStyle("-fx-text-fill: #90A4AE;");
            side.getChildren().add(empty);
        }
        for (DayData.CategoryTotal c : data.categoryTotals()) {
            side.getChildren().add(row(c.color(), c.name(), Format.duration(c.duration())));
        }

        side.getChildren().add(section("Apps"));
        addTotals(data, data.topApps(), "Noch keine Apps erfasst.");
        side.getChildren().add(section("Domains"));
        addTotals(data, data.topDomains(), "Noch keine Domains. Läuft die Browser-Erweiterung?");
    }

    private void addTotals(DayData data, List<DayData.Total> totals, String emptyText) {
        if (totals.isEmpty()) {
            Label empty = new Label(emptyText);
            empty.setWrapText(true);
            empty.setStyle("-fx-text-fill: #90A4AE;");
            side.getChildren().add(empty);
            return;
        }
        totals.stream().limit(TOP_N).forEach(t -> side.getChildren().add(row(data.colorOf(t.name()), t.name(), Format.duration(t.duration()))));
    }

    /** Balken unter einem Timer: wie sich seine Zeit auf Kategorien verteilt. Details im Tooltip. */
    private static Node stackedBar(List<DayData.CategoryTotal> parts) {
        double total = parts.stream().mapToDouble(p -> p.duration().toSeconds()).sum();
        HBox bar = new HBox();
        bar.setMinHeight(8);
        bar.setMaxHeight(8);
        bar.setPrefWidth(200);
        StringBuilder tip = new StringBuilder();
        for (DayData.CategoryTotal p : parts) {
            double share = total == 0 ? 0 : p.duration().toSeconds() / total;
            Region r = new Region();
            r.setStyle("-fx-background-color: " + p.color() + ";");
            r.prefWidthProperty().bind(bar.widthProperty().multiply(share));
            r.setMinWidth(0);
            bar.getChildren().add(r);
            tip.append(String.format("%s: %s (%d %%)%n", p.name(), Format.duration(p.duration()), Math.round(share * 100)));
        }
        javafx.scene.control.Tooltip t = new javafx.scene.control.Tooltip(tip.toString().strip());
        t.setShowDelay(javafx.util.Duration.millis(150));
        javafx.scene.control.Tooltip.install(bar, t);
        VBox wrap = new VBox(bar);
        wrap.setPadding(new Insets(0, 0, 4, 20));
        return wrap;
    }

    private static Label section(String title) {
        Label l = new Label(title);
        l.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-padding: 6 0 0 0;");
        return l;
    }

    private static Node row(String color, String name, String value) {
        Label n = new Label(name);
        n.setMaxWidth(150);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        Label v = new Label(value);
        v.setMinWidth(Region.USE_PREF_SIZE);
        HBox box = color == null ? new HBox(8, n, spacer, v) : new HBox(8, BookingDialog.dot(color), n, spacer, v);
        box.setAlignment(Pos.CENTER_LEFT);
        if (color == null) {
            n.setStyle("-fx-text-fill: #607D8B;");
            v.setStyle("-fx-font-weight: bold;");
        }
        return box;
    }
}
