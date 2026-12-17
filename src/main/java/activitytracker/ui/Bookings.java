package activitytracker.ui;

import activitytracker.timer.BlockSource;
import activitytracker.timer.TimeBlock;
import activitytracker.timer.TimerService;
import javafx.scene.control.Alert;
import javafx.stage.Window;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/** Nachbuchen und Bearbeiten über den Dialog, gemeinsam für Timer-Ansicht und Dashboard. */
final class Bookings {

    private Bookings() {
    }

    /** Neuer Block; {@code start}/{@code end} dürfen {@code null} sein, dann ist der Dialog leer. */
    static void openNew(Window owner, TimerService service, LocalDate day, ZoneId zone, Instant start, Instant end) {
        TimeBlock prefill = start == null ? null
                : new TimeBlock(-1, service.timers().isEmpty() ? -1 : service.timers().get(0).id(), start, end, BlockSource.MANUAL, null);
        new BookingDialog(owner, service.timers(), day, zone, prefill, false).showAndWait().ifPresent(b -> {
            try {
                service.book(b.timerId(), b.start(), b.end(), b.note());
            } catch (RuntimeException ex) {
                showError(owner, ex.getMessage());
            }
        });
    }

    static void openEdit(Window owner, TimerService service, ZoneId zone, TimeBlock block) {
        if (block.isRunning()) {
            showError(owner, "Dieser Block läuft noch. Bitte den Timer erst pausieren, dann bearbeiten.");
            return;
        }
        LocalDate day = block.start().atZone(zone).toLocalDate();
        new BookingDialog(owner, service.timers(), day, zone, block, true).showAndWait().ifPresent(b -> {
            try {
                if (b.delete()) {
                    service.delete(block.id());
                    return;
                }
                service.edit(new TimeBlock(block.id(), b.timerId(), b.start(), b.end(), block.source(), b.note()));
            } catch (RuntimeException ex) {
                showError(owner, ex.getMessage());
            }
        });
    }

    static void showError(Window owner, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR, message);
        alert.initOwner(owner);
        alert.setHeaderText(null);
        alert.showAndWait();
    }
}
