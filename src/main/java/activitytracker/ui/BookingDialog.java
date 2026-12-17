package activitytracker.ui;

import activitytracker.timer.ManualEntry;
import activitytracker.timer.TimeBlock;
import activitytracker.timer.Timer;
import javafx.event.ActionEvent;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.stage.Window;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

/**
 * Dialog zum Nachbuchen oder Bearbeiten eines Blocks. Von Start, Ende und Dauer reichen zwei Angaben.
 */
final class BookingDialog extends Dialog<BookingDialog.Booking> {

    /** {@code delete} ist gesetzt, wenn der Block gelöscht statt gespeichert werden soll. */
    record Booking(long timerId, Instant start, Instant end, String note, boolean delete) {
    }

    private static final ButtonType DELETE = new ButtonType("Löschen", javafx.scene.control.ButtonBar.ButtonData.LEFT);

    private final ComboBox<Timer> timer = new ComboBox<>();
    private final DatePicker date = new DatePicker();
    private final TextField start = new TextField();
    private final TextField end = new TextField();
    private final TextField duration = new TextField();
    private final TextField note = new TextField();
    private final Label error = new Label();

    /**
     * @param preset  Vorbelegung, darf {@code null} sein
     * @param editing {@code true} beim Bearbeiten eines vorhandenen Blocks, {@code false} beim Nachbuchen
     */
    BookingDialog(Window owner, List<Timer> timers, LocalDate day, ZoneId zone, TimeBlock preset, boolean editing) {
        initOwner(owner);
        setTitle(!editing ? "Zeit nachbuchen" : "Block bearbeiten");
        setHeaderText(!editing
                ? "Zwei von drei Angaben reichen: Start, Ende oder Dauer."
                : "Start, Ende oder Dauer ändern. Zwei Angaben reichen.");

        timer.getItems().setAll(timers);
        timer.setCellFactory(l -> new TimerCell());
        timer.setButtonCell(new TimerCell());
        date.setValue(day);
        start.setPromptText("z.B. 12:00 oder 1200");
        end.setPromptText("z.B. 13:20 oder 1320");
        duration.setPromptText("z.B. 1 h 20 min, 80 oder 1:20");
        note.setPromptText("optional, z.B. Mittagspause");
        error.setTextFill(Color.web("#C62828"));
        error.setWrapText(true);

        if (!timers.isEmpty()) {
            timer.setValue(timers.get(0));
        }
        if (preset != null) {
            timers.stream().filter(t -> t.id() == preset.timerId()).findFirst().ifPresent(timer::setValue);
            ZonedDateTime s = preset.start().atZone(zone);
            date.setValue(s.toLocalDate());
            start.setText(Format.TIME.format(s));
            if (preset.end() != null) {
                end.setText(Format.TIME.format(preset.end().atZone(zone)));
            }
            note.setText(preset.note() == null ? "" : preset.note());
        }

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(8);
        grid.setPadding(new Insets(16));
        int row = 0;
        grid.addRow(row++, new Label("Timer"), timer);
        grid.addRow(row++, new Label("Tag"), date);
        grid.addRow(row++, new Label("Start"), start);
        grid.addRow(row++, new Label("Ende"), end);
        grid.addRow(row++, new Label("Dauer"), duration);
        grid.addRow(row++, new Label("Notiz"), note);
        grid.add(error, 0, row, 2, 1);
        getDialogPane().setContent(grid);
        getDialogPane().getButtonTypes().setAll(ButtonType.OK, ButtonType.CANCEL);
        if (editing) {
            getDialogPane().getButtonTypes().add(DELETE);
            Button delete = (Button) getDialogPane().lookupButton(DELETE);
            delete.setStyle("-fx-text-fill: #C62828;");
            // Nachfragen; bei "Nein" bleibt der Dialog offen
            delete.addEventFilter(ActionEvent.ACTION, e -> {
                javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION,
                        "Diesen Block wirklich löschen?", ButtonType.YES, ButtonType.NO);
                confirm.initOwner(getDialogPane().getScene().getWindow());
                confirm.setHeaderText(null);
                confirm.setTitle("Block löschen");
                ((Button) confirm.getDialogPane().lookupButton(ButtonType.YES)).setText("Löschen");
                ((Button) confirm.getDialogPane().lookupButton(ButtonType.NO)).setText("Abbrechen");
                if (confirm.showAndWait().orElse(ButtonType.NO) != ButtonType.YES) {
                    e.consume();
                }
            });
        }

        // Eingaben prüfen, bevor der Dialog schließt; bei Fehlern bleibt er offen.
        Button ok = (Button) getDialogPane().lookupButton(ButtonType.OK);
        ok.setText(!editing ? "Buchen" : "Speichern");
        ((Button) getDialogPane().lookupButton(ButtonType.CANCEL)).setText("Abbrechen");
        ok.addEventFilter(ActionEvent.ACTION, e -> {
            try {
                parse(zone);
                error.setText("");
            } catch (IllegalArgumentException ex) {
                error.setText(ex.getMessage());
                e.consume();
            }
        });
        setResultConverter(button -> {
            if (button == DELETE && preset != null) {
                return new Booking(preset.timerId(), preset.start(), preset.end(), null, true);
            }
            return button == ButtonType.OK ? parse(zone) : null;
        });
    }

    private Booking parse(ZoneId zone) {
        if (timer.getValue() == null) {
            throw new IllegalArgumentException("Bitte einen Timer wählen.");
        }
        if (date.getValue() == null) {
            throw new IllegalArgumentException("Bitte einen Tag wählen.");
        }
        ManualEntry.Range r = ManualEntry.resolve(date.getValue(), start.getText(), end.getText(), duration.getText(), zone);
        if (r.duration().compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException("Ein Block darf höchstens 24 Stunden lang sein.");
        }
        return new Booking(timer.getValue().id(), r.start().toInstant(), r.end().toInstant(), note.getText(), false);
    }

    private static final class TimerCell extends ListCell<Timer> {
        @Override
        protected void updateItem(Timer item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.name());
            setGraphic(empty || item == null ? null : dot(item.color()));
        }
    }

    static Node dot(String color) {
        return new Circle(6, Color.web(color));
    }
}
