package activitytracker.ui;

import activitytracker.timer.TimeBlock;
import activitytracker.timer.Timer;
import activitytracker.timer.TimerService;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Hauptfenster: Timer mit Start/Pause und Tagessumme, Gesamtzeit, Nachbuchen und die Blöcke von heute.
 * Der 24-h-Ring folgt in Meilenstein 4.
 */
final class MainWindow {

    private record BlockRow(TimeBlock block, Timer timer) {
    }

    private final TimerService service;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final Supplier<Window> owner;
    private final Supplier<java.util.Optional<activitytracker.capture.browser.TabReport>> lastTab;
    private final Label browserLabel = new Label();

    private final BorderPane root = new BorderPane();
    private final Label dayLabel = new Label();
    private final Label totalLabel = new Label();
    private final VBox timerList = new VBox(6);
    private final HBox idleBanner = new HBox(10);
    private final TableView<BlockRow> table = new TableView<>();

    private List<Timer> shownTimers = List.of();

    MainWindow(TimerService service, Clock clock, Supplier<ZoneId> zone, Supplier<Window> owner,
               Supplier<java.util.Optional<activitytracker.capture.browser.TabReport>> lastTab) {
        this.lastTab = lastTab;
        this.service = service;
        this.clock = clock;
        this.zone = zone;
        this.owner = owner;
        build();
        refresh();
    }

    Parent root() {
        return root;
    }

    private void build() {
        dayLabel.setStyle("-fx-font-size: 13px; -fx-text-fill: #666;");
        totalLabel.setStyle("-fx-font-size: 22px; -fx-font-weight: bold;");
        browserLabel.setStyle("-fx-font-size: 12px; -fx-text-fill: #666;");
        VBox header = new VBox(2, dayLabel, totalLabel, browserLabel);

        idleBanner.setAlignment(Pos.CENTER_LEFT);
        idleBanner.setPadding(new Insets(8, 12, 8, 12));
        idleBanner.setStyle("-fx-background-color: #FFF8E1; -fx-background-radius: 6; -fx-border-color: #FFB300; -fx-border-radius: 6;");
        hideIdleBanner();

        Button addTimer = new Button("+ Timer");
        addTimer.setOnAction(e -> createTimer());
        Button book = new Button("Zeit nachbuchen");
        book.setDefaultButton(false);
        book.setOnAction(e -> openBooking(null));
        HBox actions = new HBox(8, addTimer, book);

        VBox top = new VBox(12, header, idleBanner, timerList, actions);
        top.setPadding(new Insets(16, 16, 8, 16));
        root.setTop(top);

        buildTable();
        Label tableTitle = new Label("Blöcke heute");
        tableTitle.setStyle("-fx-font-weight: bold;");
        Button edit = new Button("Bearbeiten");
        edit.setOnAction(e -> selected().ifPresent(r -> openBooking(r.block())));
        Button delete = new Button("Löschen");
        delete.setOnAction(e -> selected().ifPresent(r -> {
            service.delete(r.block().id());
            refresh();
        }));
        edit.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        delete.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox tableBar = new HBox(8, tableTitle, spacer, edit, delete);
        tableBar.setAlignment(Pos.CENTER_LEFT);
        VBox center = new VBox(6, tableBar, table);
        VBox.setVgrow(table, Priority.ALWAYS);
        center.setPadding(new Insets(8, 16, 16, 16));
        root.setCenter(center);
    }

    private java.util.Optional<BlockRow> selected() {
        return java.util.Optional.ofNullable(table.getSelectionModel().getSelectedItem());
    }

    private void buildTable() {
        TableColumn<BlockRow, BlockRow> timerCol = new TableColumn<>("Timer");
        timerCol.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        timerCol.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(BlockRow item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.timer() == null ? "(archiviert)" : item.timer().name());
                setGraphic(empty || item == null || item.timer() == null ? null : BookingDialog.dot(item.timer().color()));
            }
        });
        timerCol.setPrefWidth(150);

        TableColumn<BlockRow, String> startCol = textColumn("Start", r -> Format.TIME.format(r.block().start().atZone(zone.get())), 70);
        TableColumn<BlockRow, String> endCol = textColumn("Ende",
                r -> r.block().isRunning() ? "läuft" : Format.TIME.format(r.block().end().atZone(zone.get())), 70);
        TableColumn<BlockRow, String> durCol = textColumn("Dauer",
                r -> Format.duration(Duration.between(r.block().start(), r.block().endOr(clock.instant()))), 90);
        TableColumn<BlockRow, String> srcCol = textColumn("Quelle", r -> Format.source(r.block().source()), 100);
        TableColumn<BlockRow, String> noteCol = textColumn("Notiz", r -> r.block().note() == null ? "" : r.block().note(), 200);

        table.getColumns().setAll(List.of(timerCol, startCol, endCol, durCol, srcCol, noteCol));
        table.setPlaceholder(new Label("Noch keine Blöcke heute. Starte einen Timer oder buche Zeit nach."));
        table.setRowFactory(t -> {
            var row = new javafx.scene.control.TableRow<BlockRow>();
            row.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !row.isEmpty()) {
                    openBooking(row.getItem().block());
                }
            });
            return row;
        });
    }

    private static TableColumn<BlockRow, String> textColumn(String title, Function<BlockRow, String> value, double width) {
        TableColumn<BlockRow, String> col = new TableColumn<>(title);
        col.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(value.apply(c.getValue())));
        col.setPrefWidth(width);
        return col;
    }

    /** Aktualisiert Summen und Tabelle. Wird jede Sekunde und nach jeder Änderung aufgerufen. */
    void refresh() {
        ZoneId z = zone.get();
        LocalDate today = LocalDate.now(clock.withZone(z));
        Instant from = today.atStartOfDay(z).toInstant();
        Instant to = today.plusDays(1).atStartOfDay(z).toInstant();

        TimerService.Summary summary = service.summary(from, to);
        dayLabel.setText(Format.DAY.format(today));
        totalLabel.setText("Heute gesamt: " + Format.duration(summary.overall()));
        browserLabel.setText(lastTab.get()
                .map(r -> {
                    long ago = Math.max(0, Duration.between(r.receivedAt(), clock.instant()).toSeconds());
                    String when = ago < 120 ? "vor " + ago + " s" : "vor " + (ago / 60) + " min";
                    return "Browser-Erweiterung: " + r.browser() + " meldete " + when
                            + (r.domain().isEmpty() ? "" : " (" + r.domain() + ")");
                })
                .orElse("Browser-Erweiterung: noch keine Meldung"));

        List<Timer> timers = summary.perTimer().stream().map(TimerService.TimerTotal::timer).toList();
        if (!timers.equals(shownTimers)) {
            rebuildTimerRows(summary);
            shownTimers = timers;
        }
        for (int i = 0; i < summary.perTimer().size(); i++) {
            TimerService.TimerTotal t = summary.perTimer().get(i);
            HBox row = (HBox) timerList.getChildren().get(i);
            Label total = (Label) row.getChildren().get(2);
            ToggleButton toggle = (ToggleButton) row.getChildren().get(3);
            total.setText(t.running() ? Format.clock(t.total()) : Format.duration(t.total()));
            toggle.setSelected(t.running());
            toggle.setText(t.running() ? "Pause" : "Start");
        }

        Map<Long, Timer> byId = timers.stream().collect(Collectors.toMap(Timer::id, Function.identity()));
        Long selectedId = selected().map(r -> r.block().id()).orElse(null);
        List<BlockRow> rows = service.blocks(from, to).stream()
                .map(b -> new BlockRow(b, byId.get(b.timerId())))
                .toList();
        table.getItems().setAll(rows);
        if (selectedId != null) {
            rows.stream().filter(r -> r.block().id() == selectedId).findFirst()
                    .ifPresent(r -> table.getSelectionModel().select(r));
        }
    }

    private void rebuildTimerRows(TimerService.Summary summary) {
        timerList.getChildren().clear();
        for (TimerService.TimerTotal t : summary.perTimer()) {
            Label name = new Label(t.timer().name());
            name.setStyle("-fx-font-size: 15px;");
            name.setMinWidth(160);
            Label total = new Label();
            total.setStyle("-fx-font-size: 15px; -fx-font-family: 'Consolas', monospace;");
            total.setMinWidth(110);
            ToggleButton toggle = new ToggleButton("Start");
            toggle.setMinWidth(80);
            long id = t.timer().id();
            toggle.setOnAction(e -> {
                service.toggle(id);
                refresh();
            });
            MenuButton more = new MenuButton("...");
            MenuItem archive = new MenuItem("Archivieren");
            archive.setOnAction(e -> {
                service.archiveTimer(id);
                refresh();
            });
            more.getItems().add(archive);
            HBox row = new HBox(12, BookingDialog.dot(t.timer().color()), name, total, toggle, more);
            row.setAlignment(Pos.CENTER_LEFT);
            timerList.getChildren().add(row);
        }
    }

    /** Hinweis nach Rückkehr aus dem Leerlauf, mit der Möglichkeit, die Zeit einem Timer zuzubuchen. */
    void showIdleReturn(TimerService.IdleReturn r) {
        ZoneId z = zone.get();
        String names = r.resumed().stream().map(Timer::name).collect(Collectors.joining(", "));
        Label text = new Label(String.format("Du warst %s weg (%s bis %s). %s %s weiter.",
                Format.duration(r.idleDuration()),
                Format.TIME.format(r.idleStart().atZone(z)), Format.TIME.format(r.back().atZone(z)),
                names, r.resumed().size() == 1 ? "läuft" : "laufen"));
        text.setWrapText(true);
        HBox.setHgrow(text, Priority.ALWAYS);

        MenuButton assign = new MenuButton("Zeit zubuchen");
        for (Timer t : service.timers()) {
            MenuItem item = new MenuItem(t.name(), BookingDialog.dot(t.color()));
            item.setOnAction(e -> {
                service.book(t.id(), r.idleStart(), r.back(), "Leerlauf zugebucht");
                hideIdleBanner();
                refresh();
            });
            assign.getItems().add(item);
        }
        Button dismiss = new Button("Verwerfen");
        dismiss.setOnAction(e -> hideIdleBanner());
        idleBanner.getChildren().setAll(text, assign, dismiss);
        idleBanner.setVisible(true);
        idleBanner.setManaged(true);
    }

    private void hideIdleBanner() {
        idleBanner.setVisible(false);
        idleBanner.setManaged(false);
    }

    private void createTimer() {
        TextInputDialog nameDialog = new TextInputDialog();
        nameDialog.initOwner(owner.get());
        nameDialog.setTitle("Neuer Timer");
        nameDialog.setHeaderText("Name des Timers, z.B. Recherche");
        ColorPicker color = new ColorPicker(Color.web("#7E57C2"));
        GridPane extra = new GridPane();
        extra.setHgap(10);
        extra.addRow(0, new Label("Farbe"), color);
        nameDialog.getDialogPane().setExpandableContent(null);
        nameDialog.getDialogPane().setContent(new VBox(8, nameDialog.getEditor(), extra));
        nameDialog.showAndWait().ifPresent(name -> {
            try {
                service.createTimer(name, toHex(color.getValue()));
                refresh();
            } catch (RuntimeException ex) {
                showError(ex.getMessage());
            }
        });
    }

    private void openBooking(TimeBlock preset) {
        if (preset != null && preset.isRunning()) {
            showError("Dieser Block läuft noch. Bitte den Timer erst pausieren, dann bearbeiten.");
            return;
        }
        LocalDate day = LocalDate.now(clock.withZone(zone.get()));
        BookingDialog dialog = new BookingDialog(owner.get(), service.timers(), day, zone.get(), preset);
        dialog.showAndWait().ifPresent(b -> {
            try {
                if (preset == null) {
                    service.book(b.timerId(), b.start(), b.end(), b.note());
                } else {
                    service.edit(new TimeBlock(preset.id(), b.timerId(), b.start(), b.end(), preset.source(), b.note()));
                }
                refresh();
            } catch (RuntimeException ex) {
                showError(ex.getMessage());
            }
        });
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.initOwner(owner.get());
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X", (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }
}
