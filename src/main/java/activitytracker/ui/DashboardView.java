package activitytracker.ui;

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

    DashboardView(TimerService timers, ActivityRepository activities, PresenceRepository presences, Clock clock,
                  Supplier<ZoneId> zone, Supplier<Window> owner) {
        this.timers = timers;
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
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox bar = new HBox(8, prev, datePicker, next, todayButton, spacer, book);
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
        Label hint = new Label("Ziehen auf dem äußeren Ring legt einen Block an, Klick auf einen Block bearbeitet ihn.");
        hint.setStyle("-fx-text-fill: #78909C; -fx-font-size: 11px;");
        VBox center = new VBox(4, ring, hint);
        VBox.setVgrow(ring, Priority.ALWAYS);
        center.setAlignment(Pos.CENTER);
        center.setPadding(new Insets(4, 8, 12, 16));
        root.setCenter(center);

        side.setPadding(new Insets(12, 16, 12, 8));
        side.setPrefWidth(250);
        ScrollPane scroll = new ScrollPane(side);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-padding: 0;");
        side.setStyle("-fx-background-color: -fx-background;");
        root.setRight(scroll);
    }

    private void showDay(LocalDate d) {
        day = d;
        datePicker.setValue(d);
        refresh();
    }

    void refresh() {
        DayData data = DayData.load(day, zone.get(), clock.instant(), timers, activities, presences);
        ring.show(data, clock.instant());

        side.getChildren().clear();
        side.getChildren().add(section("Timer"));
        for (TimerService.TimerTotal t : data.summary().perTimer()) {
            side.getChildren().add(row(t.timer().color(), t.timer().name(), Format.duration(t.total())));
        }
        Node total = row(null, "Gesamt", Format.duration(data.summary().overall()));
        javafx.scene.control.Tooltip.install(total, new javafx.scene.control.Tooltip("Zeit, in der mindestens ein Timer lief; parallele Timer zählen einmal."));
        side.getChildren().add(total);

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
        HBox box = color == null ? new HBox(8, n, spacer, v) : new HBox(8, BookingDialog.dot(color), n, spacer, v);
        box.setAlignment(Pos.CENTER_LEFT);
        if (color == null) {
            n.setStyle("-fx-text-fill: #607D8B;");
            v.setStyle("-fx-font-weight: bold;");
        }
        return box;
    }
}
