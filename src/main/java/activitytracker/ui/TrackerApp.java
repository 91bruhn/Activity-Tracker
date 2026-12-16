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
    private static volatile Runnable showHandler;

    private Stage stage;
    private TrayIntegration tray;

    /** Holt das Fenster nach vorn, z.B. wenn die App ein zweites Mal gestartet wird. Vor dem Start ohne Wirkung. */
    public static void requestShow() {
        Runnable h = showHandler;
        if (h != null) {
            Platform.runLater(h);
        }
    }

    /** Muss vor {@link Application#launch} gesetzt werden. */
    public static void setContext(AppContext ctx) {
        context = ctx;
    }

    @Override
    public void start(Stage primaryStage) {
        this.stage = primaryStage;
        TimerService service = context.timers();
        NowPanel now = new NowPanel(context.activities(), context.categories(), context.clock(), ZoneId::systemDefault,
                context::currentFocus, context.browserTabs()::lastReport);
        MainWindow window = new MainWindow(service, context.clock(), ZoneId::systemDefault, () -> stage, now);

        stage.setTitle("Activity-Tracker");
        stage.getIcons().setAll(Icons.windowIcons());
        DashboardView dashboard = new DashboardView(service, context.categories(), context.activities(), context.presences(), context.clock(),
                ZoneId::systemDefault, () -> stage);
        javafx.scene.control.Tab timerTab = new javafx.scene.control.Tab("Timer", window.root());
        javafx.scene.control.Tab dayTab = new javafx.scene.control.Tab("Tagesansicht", dashboard.root());
        CategoriesView categoriesView = new CategoriesView(context.categories(), context.activities(), context.clock(), () -> stage);
        javafx.scene.control.Tab categoryTab = new javafx.scene.control.Tab("Kategorien", categoriesView.root());
        javafx.scene.control.TabPane tabs = new javafx.scene.control.TabPane(timerTab, dayTab, categoryTab);
        context.categories().addListener(() -> Platform.runLater(() -> {
            if (dayTab.isSelected()) {
                dashboard.refresh();
            }
        }));
        tabs.setTabClosingPolicy(javafx.scene.control.TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> {
            if (b == dayTab) {
                dashboard.refresh();
            } else if (b == categoryTab) {
                categoriesView.refresh();
            } else {
                window.refresh();
            }
        });
        stage.setScene(new Scene(tabs, 1040, 720));
        stage.setMinWidth(720);
        stage.setMinHeight(520);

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
                Platform.runLater(() -> {
                    window.refresh();
                    if (dayTab.isSelected()) {
                        dashboard.refresh();
                    }
                });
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
            if (stage.isShowing() && timerTab.isSelected()) {
                window.refresh();
            }
        }));
        // Die Tagesansicht reicht alle 30 s neu zu zeichnen.
        javafx.animation.Timeline dayTicker = new javafx.animation.Timeline(new KeyFrame(Duration.seconds(30), e -> {
            if (stage.isShowing() && dayTab.isSelected()) {
                dashboard.refresh();
            }
        }));
        dayTicker.setCycleCount(Animation.INDEFINITE);
        dayTicker.play();
        ticker.setCycleCount(Animation.INDEFINITE);
        ticker.play();

        stage.show();
        showHandler = this::showWindow;
    }

    private void showWindow() {
        if (!stage.isShowing()) {
            stage.show();
        }
        stage.setIconified(false);
        // Windows lässt Hintergrundprozesse sonst oft nur in der Taskleiste blinken
        stage.setAlwaysOnTop(true);
        stage.toFront();
        stage.requestFocus();
        stage.setAlwaysOnTop(false);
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
