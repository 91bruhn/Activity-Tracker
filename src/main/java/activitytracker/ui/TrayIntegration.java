package activitytracker.ui;

import activitytracker.timer.Timer;
import activitytracker.timer.TimerService;

import java.awt.AWTException;
import java.awt.CheckboxMenuItem;
import java.awt.EventQueue;
import java.awt.Menu;
import java.awt.MenuItem;
import java.awt.PopupMenu;
import java.awt.SystemTray;
import java.awt.TrayIcon;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Symbol im Infobereich der Taskleiste: Fenster öffnen, Timer starten und pausieren, beenden.
 * Läuft auf dem AWT-Thread; Aufrufe aus JavaFX gehen über {@link EventQueue#invokeLater}.
 */
final class TrayIntegration {

    private static final Logger LOG = Logger.getLogger(TrayIntegration.class.getName());

    private final TimerService service;
    private final Runnable showWindow;
    private final Runnable exit;
    private TrayIcon icon;

    TrayIntegration(TimerService service, Runnable showWindow, Runnable exit) {
        this.service = service;
        this.showWindow = showWindow;
        this.exit = exit;
    }

    static boolean isSupported() {
        return SystemTray.isSupported();
    }

    void install() {
        EventQueue.invokeLater(() -> {
            icon = new TrayIcon(Icons.ring(32), "Activity-Tracker");
            icon.setImageAutoSize(true);
            icon.addActionListener(e -> showWindow.run()); // Doppelklick
            rebuildMenu();
            try {
                SystemTray.getSystemTray().add(icon);
            } catch (AWTException e) {
                LOG.log(Level.WARNING, "Tray-Symbol nicht verfügbar", e);
            }
        });
    }

    /** Menü neu aufbauen, z.B. nachdem ein Timer gestartet wurde. */
    void refresh() {
        EventQueue.invokeLater(this::rebuildMenu);
    }

    void notify(String title, String text) {
        EventQueue.invokeLater(() -> {
            if (icon != null) {
                icon.displayMessage(title, text, TrayIcon.MessageType.INFO);
            }
        });
    }

    void remove() {
        EventQueue.invokeLater(() -> {
            if (icon != null) {
                SystemTray.getSystemTray().remove(icon);
                icon = null;
            }
        });
    }

    private void rebuildMenu() {
        if (icon == null) {
            return;
        }
        PopupMenu menu = new PopupMenu();
        MenuItem open = new MenuItem("Öffnen");
        open.addActionListener(e -> showWindow.run());
        menu.add(open);
        menu.addSeparator();

        List<Timer> timers = service.timers();
        Menu timerMenu = new Menu("Timer");
        for (Timer t : timers) {
            CheckboxMenuItem item = new CheckboxMenuItem(t.name(), service.isRunning(t.id()));
            item.addItemListener(e -> service.toggle(t.id()));
            timerMenu.add(item);
        }
        menu.add(timerMenu);
        menu.addSeparator();
        MenuItem quit = new MenuItem("Beenden");
        quit.addActionListener(e -> exit.run());
        menu.add(quit);
        icon.setPopupMenu(menu);

        long running = timers.stream().filter(t -> service.isRunning(t.id())).count();
        icon.setToolTip(running == 0 ? "Activity-Tracker: kein Timer läuft" : "Activity-Tracker: " + running + " Timer laufen");
    }
}
