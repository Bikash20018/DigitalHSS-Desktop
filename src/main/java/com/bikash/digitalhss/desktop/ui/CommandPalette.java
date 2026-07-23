package com.bikash.digitalhss.desktop.ui;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Ctrl+K command palette: type-ahead navigation across every tool in the app.
 * Overlays the router container, so it works from any page without routing.
 */
public final class CommandPalette {

    /** One launchable entry (Dashboard or a sidebar tool). */
    private record Entry(String title, String subtitle, String section, String icon,
                         String accent, Runnable open) {}

    private final StackPane overlay = new StackPane();
    private final VBox listBox = new VBox(2);
    private final TextField field = new TextField();
    private final List<Entry> all = new ArrayList<>();
    private List<Entry> filtered = List.of();
    private int active;

    public static void open(List<Menu.Section> sections, Consumer<Menu.Item> opener, Runnable openDashboard) {
        new CommandPalette(sections, opener, openDashboard).show();
    }

    private CommandPalette(List<Menu.Section> sections, Consumer<Menu.Item> opener, Runnable openDashboard) {
        all.add(new Entry("Dashboard", "Overview and quick actions", "Home", "dashboard",
                "#1565C0", () -> { close(); openDashboard.run(); }));
        for (Menu.Section sec : sections) {
            for (Menu.Item it : sec.items) {
                all.add(new Entry(it.title, it.subtitle, sec.title, it.icon, it.accent,
                        () -> { close(); opener.accept(it); }));
            }
        }
    }

    private void show() {
        StackPane host = Router.get().getContainer();

        field.setPromptText("Search tools…  (e.g. marks, students, reports)");
        field.getStyleClass().add("palette-field");
        field.textProperty().addListener((o, a, b) -> refilter());

        ScrollPane sc = new ScrollPane(listBox);
        sc.setFitToWidth(true);
        sc.setPrefViewportHeight(330);
        sc.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        listBox.setPadding(new Insets(8));

        Label hintNav = new Label("↑↓ navigate");
        Label hintOpen = new Label("↵ open");
        Label hintClose = new Label("esc close");
        for (Label l : new Label[]{hintNav, hintOpen, hintClose}) l.getStyleClass().add("palette-item-sec");
        HBox footer = new HBox(16, hintNav, hintOpen, hintClose);
        footer.getStyleClass().add("palette-footer");

        VBox box = new VBox(field, sc, footer);
        box.getStyleClass().add("palette");
        box.setMaxWidth(620);
        box.setMaxHeight(Region.USE_PREF_SIZE); // hug content; the list scrolls inside

        StackPane.setAlignment(box, Pos.TOP_CENTER);
        StackPane.setMargin(box, new Insets(90, 0, 0, 0));

        Region dim = new Region();
        dim.getStyleClass().add("palette-dim");
        dim.setOnMouseClicked(e -> close());

        overlay.getChildren().setAll(dim, box);
        host.getChildren().add(overlay);

        overlay.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ESCAPE) { close(); e.consume(); }
        });
        field.setOnKeyPressed(e -> {
            switch (e.getCode()) {
                case DOWN -> { move(1); e.consume(); }
                case UP -> { move(-1); e.consume(); }
                case ENTER -> { if (!filtered.isEmpty()) filtered.get(active).open().run(); e.consume(); }
                case ESCAPE -> { close(); e.consume(); }
                default -> {}
            }
        });

        refilter();
        Anim.fadeIn(box, 150);
        field.requestFocus();
    }

    private void close() {
        Router.get().getContainer().getChildren().remove(overlay);
    }

    private void refilter() {
        String q = field.getText() == null ? "" : field.getText().trim().toLowerCase();
        filtered = all.stream()
                .filter(en -> q.isEmpty()
                        || en.title().toLowerCase().contains(q)
                        || en.subtitle().toLowerCase().contains(q)
                        || en.section().toLowerCase().contains(q))
                .toList();
        active = 0;
        render();
    }

    private void move(int delta) {
        if (filtered.isEmpty()) return;
        active = Math.floorMod(active + delta, filtered.size());
        render();
    }

    private void render() {
        listBox.getChildren().clear();
        if (filtered.isEmpty()) {
            Label none = new Label("No matching tool");
            none.getStyleClass().add("palette-item-sec");
            none.setPadding(new Insets(18));
            listBox.getChildren().add(none);
            return;
        }
        for (int i = 0; i < filtered.size(); i++) {
            listBox.getChildren().add(row(filtered.get(i), i));
        }
    }

    private Node row(Entry en, int index) {
        StackPane badge = new StackPane(Icons.node(en.icon(), 17, Color.web(en.accent())));
        badge.setMinSize(34, 34);
        badge.setMaxSize(34, 34);
        badge.setStyle("-fx-background-color:" + en.accent() + "22;-fx-background-radius:9;");

        Label title = new Label(en.title());
        title.getStyleClass().add("palette-item-title");
        Label sec = new Label(en.section() + "  ·  " + en.subtitle());
        sec.getStyleClass().add("palette-item-sec");
        VBox text = new VBox(1, title, sec);

        HBox row = new HBox(12, badge, text);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("palette-item");
        if (index == active) row.getStyleClass().add("palette-item-active");
        row.setOnMouseEntered(e -> { active = index; render(); });
        row.setOnMouseClicked(e -> en.open().run());
        return row;
    }
}
