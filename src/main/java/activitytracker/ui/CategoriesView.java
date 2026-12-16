package activitytracker.ui;

import activitytracker.category.Category;
import activitytracker.category.CategoryService;
import activitytracker.category.CategoryStats;
import activitytracker.category.Rule;
import activitytracker.category.RuleField;
import activitytracker.store.ActivityRepository;
import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ColorPicker;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Window;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Kategorien und Regeln verwalten. Rechts die größten noch nicht zugeordneten Apps und Domains der
 * letzten sieben Tage, die sich mit einem Klick einer Kategorie zuweisen lassen.
 */
final class CategoriesView {

    private static final Duration UNASSIGNED_WINDOW = Duration.ofDays(7);

    private record RuleRow(Rule rule, Category category) {
    }

    private final CategoryService service;
    private final ActivityRepository activities;
    private final Clock clock;
    private final Supplier<Window> owner;

    private final BorderPane root = new BorderPane();
    private final VBox categoryList = new VBox(6);
    private final TableView<RuleRow> rules = new TableView<>();
    private final VBox unassigned = new VBox(6);
    private final ComboBox<Category> newRuleCategory = new ComboBox<>();

    CategoriesView(CategoryService service, ActivityRepository activities, Clock clock, Supplier<Window> owner) {
        this.service = service;
        this.activities = activities;
        this.clock = clock;
        this.owner = owner;
        build();
    }

    Parent root() {
        return root;
    }

    private void build() {
        // links: Kategorien
        TextField name = new TextField();
        name.setPromptText("Neue Kategorie");
        ColorPicker color = new ColorPicker(Color.web("#00897B"));
        color.setPrefWidth(48);
        Button add = new Button("+");
        add.setOnAction(e -> {
            try {
                service.createCategory(name.getText(), toHex(color.getValue()));
                name.clear();
            } catch (RuntimeException ex) {
                Bookings.showError(owner.get(), ex.getMessage());
            }
            refresh();
        });
        name.setOnAction(add.getOnAction());
        HBox addRow = new HBox(6, name, color, add);
        HBox.setHgrow(name, Priority.ALWAYS);
        Label countHint = new Label("Zahl rechts = Anzahl Regeln");
        countHint.setStyle("-fx-text-fill: #90A4AE; -fx-font-size: 10px;");
        VBox left = new VBox(10, heading("Kategorien"), categoryList, addRow, countHint);
        left.setPadding(new Insets(16));
        left.setPrefWidth(250);
        root.setLeft(left);

        // Mitte: Regeln
        buildRulesTable();
        newRuleCategory.setCellFactory(l -> new CategoryCell());
        newRuleCategory.setButtonCell(new CategoryCell());
        ComboBox<RuleField> field = new ComboBox<>();
        field.getItems().setAll(RuleField.values());
        field.setValue(RuleField.DOMAIN);
        field.setCellFactory(l -> new FieldCell());
        field.setButtonCell(new FieldCell());
        TextField pattern = new TextField();
        pattern.setPromptText("z.B. reddit.com");
        Spinner<Integer> priority = new Spinner<>(-10, 10, 0);
        priority.setPrefWidth(70);
        priority.setEditable(true);
        Button addRule = new Button("Regel hinzufügen");
        addRule.setOnAction(e -> {
            if (newRuleCategory.getValue() == null) {
                Bookings.showError(owner.get(), "Bitte zuerst eine Kategorie wählen.");
                return;
            }
            try {
                service.addRule(newRuleCategory.getValue().id(), field.getValue(), pattern.getText(), priority.getValue());
                pattern.clear();
            } catch (RuntimeException ex) {
                Bookings.showError(owner.get(), ex.getMessage());
            }
            refresh();
        });
        pattern.setOnAction(addRule.getOnAction());
        newRuleCategory.setPrefWidth(160);
        field.setPrefWidth(170);
        HBox formTop = new HBox(6, newRuleCategory, field, pattern);
        formTop.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(pattern, Priority.ALWAYS);
        Region formGap = new Region();
        HBox.setHgrow(formGap, Priority.ALWAYS);
        HBox formBottom = new HBox(6, new Label("Priorität"), priority, formGap, addRule);
        formBottom.setAlignment(Pos.CENTER_LEFT);
        VBox ruleForm = new VBox(6, formTop, formBottom);
        Button deleteRule = new Button("Regel löschen");
        deleteRule.disableProperty().bind(rules.getSelectionModel().selectedItemProperty().isNull());
        deleteRule.setOnAction(e -> {
            RuleRow r = rules.getSelectionModel().getSelectedItem();
            if (r != null) {
                service.deleteRule(r.rule().id());
                refresh();
            }
        });
        Label help = new Label("Domain passt auch auf Unterdomains (reddit.com trifft old.reddit.com). App ist der Name aus der EXE, "
                + "z.B. WINWORD. Passen mehrere Regeln, gewinnt die höhere Priorität, sonst Fenstertitel vor Domain vor App. "
                + "Regeln gelten rückwirkend für alle Tage.");
        help.setWrapText(true);
        help.setStyle("-fx-text-fill: #78909C; -fx-font-size: 11px;");
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox ruleBar = new HBox(8, heading("Regeln"), spacer, deleteRule);
        ruleBar.setAlignment(Pos.CENTER_LEFT);
        VBox center = new VBox(8, ruleBar, rules, ruleForm, help);
        VBox.setVgrow(rules, Priority.ALWAYS);
        center.setPadding(new Insets(16, 8, 16, 8));
        root.setCenter(center);

        // rechts: nicht zugeordnet
        Label unassignedHelp = new Label("Größte Posten der letzten 7 Tage ohne Kategorie.");
        unassignedHelp.setWrapText(true);
        unassignedHelp.setStyle("-fx-text-fill: #78909C; -fx-font-size: 11px;");
        VBox right = new VBox(8, heading("Nicht zugeordnet"), unassignedHelp, unassigned);
        right.setPadding(new Insets(16));
        right.setPrefWidth(280);
        ScrollPane scroll = new ScrollPane(right);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background-color: transparent; -fx-background-insets: 0; -fx-padding: 0;");
        right.setStyle("-fx-background-color: -fx-background;");
        root.setRight(scroll);
    }

    private void buildRulesTable() {
        TableColumn<RuleRow, RuleRow> cat = new TableColumn<>("Kategorie");
        cat.setCellValueFactory(c -> new ReadOnlyObjectWrapper<>(c.getValue()));
        cat.setCellFactory(c -> new TableCell<>() {
            @Override
            protected void updateItem(RuleRow item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null || item.category() == null ? null : item.category().name());
                setGraphic(empty || item == null || item.category() == null ? null : BookingDialog.dot(item.category().color()));
            }
        });
        cat.setPrefWidth(140);
        TableColumn<RuleRow, String> kind = column("Art", r -> r.rule().field().label(), 110);
        TableColumn<RuleRow, String> pat = column("Muster", r -> r.rule().pattern(), 150);
        TableColumn<RuleRow, String> prio = column("Prio", r -> Integer.toString(r.rule().priority()), 45);
        rules.getColumns().setAll(List.of(cat, kind, pat, prio));
        rules.setPlaceholder(new Label("Noch keine Regeln."));
        rules.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    private static TableColumn<RuleRow, String> column(String title, Function<RuleRow, String> value, double width) {
        TableColumn<RuleRow, String> c = new TableColumn<>(title);
        c.setCellValueFactory(r -> new ReadOnlyObjectWrapper<>(value.apply(r.getValue())));
        c.setPrefWidth(width);
        return c;
    }

    void refresh() {
        List<Category> categories = service.categories();
        Map<Long, Category> byId = categories.stream().collect(Collectors.toMap(Category::id, Function.identity()));
        List<Rule> allRules = service.rules();

        categoryList.getChildren().clear();
        for (Category c : categories) {
            long count = allRules.stream().filter(r -> r.categoryId() == c.id()).count();
            Label n = new Label(c.name());
            n.setMinWidth(Region.USE_PREF_SIZE);
            Label cnt = new Label(Long.toString(count));
            cnt.setTooltip(new javafx.scene.control.Tooltip(count + (count == 1 ? " Regel" : " Regeln")));
            cnt.setStyle("-fx-text-fill: #90A4AE;");
            Button del = new Button("✕");
            del.setStyle("-fx-font-size: 10px;");
            del.setOnAction(e -> {
                javafx.scene.control.Alert confirm = new javafx.scene.control.Alert(javafx.scene.control.Alert.AlertType.CONFIRMATION,
                        "Kategorie \"" + c.name() + "\" und ihre " + count + " Regeln löschen?",
                        javafx.scene.control.ButtonType.YES, javafx.scene.control.ButtonType.NO);
                confirm.initOwner(owner.get());
                confirm.setHeaderText(null);
                confirm.showAndWait().filter(b -> b == javafx.scene.control.ButtonType.YES).ifPresent(b -> {
                    service.deleteCategory(c.id());
                    refresh();
                });
            });
            Region spacer = new Region();
            HBox.setHgrow(spacer, Priority.ALWAYS);
            HBox row = new HBox(8, BookingDialog.dot(c.color()), n, spacer, cnt, del);
            row.setAlignment(Pos.CENTER_LEFT);
            categoryList.getChildren().add(row);
        }

        Category selected = newRuleCategory.getValue();
        newRuleCategory.getItems().setAll(categories);
        newRuleCategory.setValue(selected != null && byId.containsKey(selected.id()) ? byId.get(selected.id())
                : categories.isEmpty() ? null : categories.get(0));

        rules.getItems().setAll(allRules.stream()
                .map(r -> new RuleRow(r, byId.get(r.categoryId())))
                .sorted(java.util.Comparator.comparing((RuleRow r) -> r.category() == null ? "" : r.category().name())
                        .thenComparing(r -> r.rule().field())
                        .thenComparing(r -> r.rule().pattern()))
                .toList());

        unassigned.getChildren().clear();
        Instant now = clock.instant();
        List<CategoryStats.Unassigned> open = CategoryStats.topUnassigned(activities, service.categorizer(),
                now.minus(UNASSIGNED_WINDOW), now, 15);
        if (open.isEmpty()) {
            Label done = new Label("Alles zugeordnet.");
            done.setStyle("-fx-text-fill: #90A4AE;");
            unassigned.getChildren().add(done);
        }
        for (CategoryStats.Unassigned u : open) {
            unassigned.getChildren().add(unassignedRow(u, categories));
        }
    }

    private Node unassignedRow(CategoryStats.Unassigned u, List<Category> categories) {
        Label n = new Label(u.key());
        n.setMaxWidth(130);
        Label kind = new Label(u.domain().isEmpty() ? "App" : "Domain");
        kind.setStyle("-fx-text-fill: #90A4AE; -fx-font-size: 10px;");
        Label d = new Label(Format.duration(u.total()));
        MenuButton assign = new MenuButton("Zuordnen");
        for (Category c : categories) {
            MenuItem item = new MenuItem(c.name(), BookingDialog.dot(c.color()));
            item.setOnAction(e -> {
                RuleField f = u.domain().isEmpty() ? RuleField.APP : RuleField.DOMAIN;
                service.addRule(c.id(), f, u.key(), 0);
                refresh();
            });
            assign.getItems().add(item);
        }
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        HBox row = new HBox(6, new VBox(0, n, kind), spacer, d, assign);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private static Label heading(String text) {
        Label l = new Label(text);
        l.setStyle("-fx-font-weight: bold; -fx-font-size: 13px;");
        return l;
    }

    private static String toHex(Color c) {
        return String.format("#%02X%02X%02X", (int) Math.round(c.getRed() * 255), (int) Math.round(c.getGreen() * 255),
                (int) Math.round(c.getBlue() * 255));
    }

    private static final class CategoryCell extends ListCell<Category> {
        @Override
        protected void updateItem(Category item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.name());
            setGraphic(empty || item == null ? null : BookingDialog.dot(item.color()));
        }
    }

    private static final class FieldCell extends ListCell<RuleField> {
        @Override
        protected void updateItem(RuleField item, boolean empty) {
            super.updateItem(item, empty);
            setText(empty || item == null ? null : item.label());
        }
    }
}
