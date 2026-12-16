package activitytracker.ui;

import activitytracker.capture.ActivityRecorder.Focus;
import activitytracker.capture.browser.TabReport;
import activitytracker.category.Category;
import activitytracker.category.CategoryService;
import activitytracker.dashboard.DayData;
import activitytracker.store.ActivityRepository;
import activitytracker.store.ActivityRepository.ActivitySpan;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Rechte Spalte im Reiter Timer: welches Programm (bei Browsern welche Seite) gerade erfasst wird,
 * seit wann ohne Unterbrechung und wie lange heute insgesamt, darunter die größten Posten des Tages.
 */
final class NowPanel {

    static final int TOP = 8;
    /** Die Tagessummen kommen aus der Datenbank; sie werden nur alle paar Sekunden neu gelesen. */
    private static final Duration TOTALS_EVERY = Duration.ofSeconds(5);

    private final ActivityRepository activities;
    private final CategoryService categories;
    private final Clock clock;
    private final Supplier<ZoneId> zone;
    private final Supplier<Optional<Focus>> focus;
    private final Supplier<Optional<TabReport>> lastTab;

    private final VBox root = new VBox(8);
    private final Label currentName = new Label();
    private final Label currentDetail = new Label();
    private final Label currentSince = new Label();
    private final Label currentToday = new Label();
    private final Region currentDot = new Region();
    private final VBox topList = new VBox(5);
    private final Label browserStatus = new Label();

    private Map<String, Duration> totals = Map.of();
    private Instant totalsReadAt = Instant.MIN;
    private LocalDate totalsDay;

    NowPanel(ActivityRepository activities, CategoryService categories, Clock clock, Supplier<ZoneId> zone,
             Supplier<Optional<Focus>> focus, Supplier<Optional<TabReport>> lastTab) {
        this.activities = activities;
        this.categories = categories;
        this.clock = clock;
        this.zone = zone;
        this.focus = focus;
        this.lastTab = lastTab;
        build();
    }

    Node root() {
        return root;
    }

    private void build() {
        Label heading = new Label("Gerade");
        heading.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");
        currentName.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        currentName.setMaxWidth(260);
        currentDetail.setStyle("-fx-text-fill: #78909C; -fx-font-size: 11px;");
        currentSince.setStyle("-fx-font-size: 18px; -fx-font-family: monospace;");
        currentToday.setStyle("-fx-text-fill: #607D8B;");
        currentDot.setMinSize(12, 12);
        currentDot.setMaxSize(12, 12);
        HBox nameRow = new HBox(8, currentDot, currentName);
        nameRow.setAlignment(Pos.CENTER_LEFT);
        Label sinceCaption = new Label("ohne Unterbrechung");
        sinceCaption.setStyle("-fx-text-fill: #90A4AE; -fx-font-size: 11px;");
        HBox sinceRow = new HBox(8, currentSince, sinceCaption);
        sinceRow.setAlignment(Pos.BASELINE_LEFT);
        VBox current = new VBox(3, nameRow, currentDetail, sinceRow, currentToday);
        current.setPadding(new Insets(10, 12, 10, 12));
        current.setStyle("-fx-background-color: white; -fx-background-radius: 6; -fx-border-color: #CFD8DC; -fx-border-radius: 6;");

        Label topHeading = new Label("Heute am meisten");
        topHeading.setStyle("-fx-font-weight: bold; -fx-font-size: 13px; -fx-padding: 6 0 0 0;");
        browserStatus.setStyle("-fx-text-fill: #90A4AE; -fx-font-size: 11px;");
        browserStatus.setWrapText(true);
        root.getChildren().setAll(heading, current, topHeading, topList, browserStatus);
        root.setPrefWidth(300);
        root.setMinWidth(260);
    }

    /** Jede Sekunde aufrufen. */
    void refresh() {
        ZoneId z = zone.get();
        Instant now = clock.instant();
        LocalDate today = LocalDate.now(clock.withZone(z));
        if (!today.equals(totalsDay) || Duration.between(totalsReadAt, now).compareTo(TOTALS_EVERY) >= 0) {
            totals = todayTotals(activities.between(today.atStartOfDay(z).toInstant(), today.plusDays(1).atStartOfDay(z).toInstant()),
                    today.atStartOfDay(z).toInstant(), now);
            totalsReadAt = now;
            totalsDay = today;
            rebuildTop();
        }

        Optional<Focus> f = focus.get();
        if (f.isEmpty()) {
            currentName.setText("Nichts erfasst");
            currentDetail.setText("Leerlauf oder kein Fenster erkannt");
            currentSince.setText("–");
            currentToday.setText("");
            currentDot.setStyle("-fx-background-color: " + DayData.UNASSIGNED_COLOR + "; -fx-background-radius: 6;");
        } else {
            Focus c = f.get();
            Duration since = Duration.between(c.since(), now);
            Optional<Category> cat = categoryOf(c.app(), c.domain());
            currentName.setText(c.key().isEmpty() ? "(unbekannt)" : c.key());
            String where = c.domain().isEmpty() ? "Programm" : "Seite in " + c.app();
            currentDetail.setText(where + " · " + cat.map(Category::name).orElse(DayData.NOT_ASSIGNED));
            currentSince.setText(Format.clock(since));
            // Die Datenbank hinkt bis zu einem Speicherintervall hinterher; heute ist aber mindestens "seit".
            Duration today2 = totals.getOrDefault(c.key(), Duration.ZERO);
            currentToday.setText("heute " + Format.duration(today2.compareTo(since) < 0 ? since : today2));
            currentDot.setStyle("-fx-background-color: " + cat.map(Category::color).orElse(DayData.UNASSIGNED_COLOR)
                    + "; -fx-background-radius: 6;");
        }

        browserStatus.setText(lastTab.get().map(r -> {
            long ago = Duration.between(r.receivedAt(), now).toMinutes();
            return ago < 2 ? "Browser-Erweiterung verbunden (" + r.browser() + ")"
                    : "Browser-Erweiterung: letzte Meldung vor " + ago + " min";
        }).orElse("Browser-Erweiterung: noch keine Meldung, Seiten werden nicht erkannt"));
    }

    private void rebuildTop() {
        topList.getChildren().clear();
        List<Map.Entry<String, Duration>> top = top(totals, TOP);
        if (top.isEmpty()) {
            Label none = new Label("Heute noch nichts erfasst.");
            none.setStyle("-fx-text-fill: #90A4AE;");
            topList.getChildren().add(none);
            return;
        }
        Duration max = top.get(0).getValue();
        for (Map.Entry<String, Duration> e : top) {
            topList.getChildren().add(topRow(e.getKey(), e.getValue(), max));
        }
    }

    private Node topRow(String key, Duration d, Duration max) {
        String color = categoryOfKey(key).map(Category::color).orElse(DayData.UNASSIGNED_COLOR);
        Label n = new Label(key.isEmpty() ? "(unbekannt)" : key);
        n.setMaxWidth(170);
        Label v = new Label(Format.duration(d));
        v.setMinWidth(Region.USE_PREF_SIZE);
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox line = new HBox(8, BookingDialog.dot(color), n, spacer, v);
        line.setAlignment(Pos.CENTER_LEFT);
        Region bar = new Region();
        double share = max.isZero() ? 0 : (double) d.toSeconds() / max.toSeconds();
        bar.setPrefHeight(3);
        bar.setMaxHeight(3);
        bar.setStyle("-fx-background-color: " + color + "; -fx-background-radius: 2;");
        bar.prefWidthProperty().bind(topList.widthProperty().multiply(share));
        bar.maxWidthProperty().bind(bar.prefWidthProperty());
        return new VBox(2, line, bar);
    }

    // Für die Liste kennen wir nur den Schlüssel: Domain bei Browsern, sonst App.
    private Optional<Category> categoryOfKey(String key) {
        return key.contains(".") ? categoryOf("", key).or(() -> categoryOf(key, "")) : categoryOf(key, "");
    }

    private Optional<Category> categoryOf(String app, String domain) {
        var id = categories.categorizer().categorize(app, domain, "");
        if (id.isEmpty()) {
            return Optional.empty();
        }
        return categories.categories().stream().filter(c -> c.id() == id.getAsLong()).findFirst();
    }

    /** Summen pro Schlüssel (Domain bei Browsern, sonst App) für den Tag, auf {@code [from, now]} beschnitten. */
    static Map<String, Duration> todayTotals(List<ActivitySpan> spans, Instant from, Instant now) {
        Map<String, Duration> m = new HashMap<>();
        for (ActivitySpan a : spans) {
            Instant s = a.start().isBefore(from) ? from : a.start();
            Instant e = a.end().isAfter(now) ? now : a.end();
            if (e.isAfter(s) && !a.app().isEmpty()) {
                m.merge(a.key(), Duration.between(s, e), Duration::plus);
            }
        }
        return m;
    }

    static List<Map.Entry<String, Duration>> top(Map<String, Duration> totals, int limit) {
        return totals.entrySet().stream()
                .sorted(Map.Entry.<String, Duration>comparingByValue(Comparator.reverseOrder()).thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .toList();
    }
}
