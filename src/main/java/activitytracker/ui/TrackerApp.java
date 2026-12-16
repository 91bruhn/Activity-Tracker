package activitytracker.ui;

import activitytracker.app.AppContext;
import activitytracker.timer.TimerService;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.time.ZoneId;
import java.util.stream.Collectors;

/**
 * JavaFX-Anwendung: eigenes Fenster mit eigenem Taskleisten-Symbol, dazu ein Tray-Symbol.
 * Schließen des Fensters versteckt es nur; die Erfassung läuft weiter, bis "Beenden" im Tray gewählt wird.
 */
public final class TrackerApp extends Application {

    private static AppContext context;

    private Stage stage;
    private TrayIntegration tray;

    /** Muss vor {@link Application#launch} gesetzt werden. */
    public static void setContext(AppContext ctx) {
        context = ctx;
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        TimerService service = context.timers();
        MainWindow window = new MainWindow(service, context.clock(), ZoneId::systemDefault, () -> stage,
                context.browserTabs()::lastReport);

        stage.setTitle("Activity-Tracker");
        stage.getIcons().setAll(Icons.windowIcons());
        stage.setScene(new Scene(window.root(), 760, 640));
        stage.setMinWidth(560);
        stage.setMinHeight(420);

        if (TrayIntegration.isSupported()) {
            Platform.setImplicitExit(false);
            tray = new TrayIntegration(service, () -> Platform.runLater(this::showWindow), () -> Platform.runLater(this::exit));
            tray.install();
            stage.setOnCloseRequest(e -> {
                e.consume();
                stage.hide();
                tray.notify("Activity-Tracker läuft weiter", "Die Erfassung läuft im Hintergrund. Beenden über das Tray-Symbol.");
            });
        }

        service.addListener(new TimerService.Listener() {
            @Override
            public void changed() {
                Platform.runLater(window::refresh);
                if (tray != null) {
                    tray.refresh();
                }
            }

            @Override
            public void resumedAfterIdle(TimerService.IdleReturn r) {
                Platform.runLater(() -> {
                    window.showIdleReturn(r);
                    if (tray != null && !stage.isShowing()) {
                        tray.notify("Willkommen zurück",
                                r.resumed().stream().map(t -> t.name()).collect(Collectors.joining(", ")) + " läuft weiter.");
                    }
                });
            }
        });

        // Laufende Timer jede Sekunde neu anzeigen.
        javafx.animation.Timeline ticker = new javafx.animation.Timeline(new KeyFrame(Duration.seconds(1), e -> {
            if (stage.isShowing()) {
                window.refresh();
            }
        }));
        ticker.setCycleCount(Animation.INDEFINITE);
        ticker.play();

        stage.show();
    }

    private void showWindow() {
        if (!stage.isShowing()) {
            stage.show();
        }
        stage.setIconified(false);
        stage.toFront();
    }

    private void exit() {
        if (tray != null) {
            tray.remove();
        }
        Platform.exit();
    }

    @Override
    public void stop() {
        context.stopTracking();
    }
}
