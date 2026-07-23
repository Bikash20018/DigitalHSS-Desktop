package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/** Teacher: manage classes (list / add / delete). Mirrors the website toolClasses(). */
public class ClassesPage implements Page {
    private final TextField name = new TextField();
    private final TextField sort = new TextField("0");
    private final Label msg = new Label();
    private final TableView<JsonObject> table = new TableView<>();

    @Override public String title() { return "Classes"; }
    @Override public String icon() { return "classes"; }

    @Override
    public Node build() {
        name.setPromptText("New class name");
        sort.setPrefWidth(110);
        Button add = Ui.primary("Add class");
        add.setOnAction(e -> addClass());
        name.setOnAction(e -> addClass());

        HBox form = new HBox(10, field("Class name", name), field("Sort order", sort), aligned(add));
        form.setAlignment(Pos.BOTTOM_LEFT);
        Ui.hgrow(name);
        VBox addCard = Ui.card(Ui.h2("New class"), msg, form);

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(col("Class", o -> str(o, "name")));
        table.getColumns().add(col("Sort order", o -> str(o, "sort_order")));
        table.getColumns().add(deleteCol());
        table.setPrefHeight(440);

        VBox root = new VBox(16, Ui.h2("Classes"), addCard, table);
        load();
        return root;
    }

    private void load() {
        Bg.run(() -> Supabase.from("classes").select("name,sort_order")
                        .order("sort_order", true).list(),
                arr -> {
                    var items = FXCollections.<JsonObject>observableArrayList();
                    for (JsonElement e : arr) items.add(e.getAsJsonObject());
                    table.setItems(items);
                },
                err -> err("Failed to load classes."));
    }

    private void addClass() {
        String n = name.getText().trim();
        if (n.isEmpty()) { err("Enter a class name."); return; }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", n);
        int order; try { order = Integer.parseInt(sort.getText().trim()); } catch (Exception e) { order = 0; }
        row.put("sort_order", order);
        Bg.run(() -> { Supabase.insert("classes", row); return null; },
                v -> { ok("Class added."); name.clear(); load(); },
                e -> err(e.getMessage()));
    }

    private void delete(String n) {
        if (!Ui.confirm("Delete class", "Delete class \"" + n + "\"?")) return;
        Bg.run(() -> { Supabase.delete("classes", "name=eq." + enc(n)); return null; },
                v -> load(), e -> Ui.error("Delete failed", e.getMessage()));
    }

    private TableColumn<JsonObject, Void> deleteCol() {
        TableColumn<JsonObject, Void> c = new TableColumn<>("Actions");
        c.setCellFactory(tc -> new TableCell<>() {
            private final Button del = Ui.ghost("Delete");
            { del.setStyle("-fx-text-fill:#c62828;");
              del.setOnAction(e -> delete(str(getTableView().getItems().get(getIndex()), "name"))); }
            @Override protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty ? null : del);
            }
        });
        return c;
    }

    private VBox field(String label, TextField f) {
        Label l = new Label(label); l.setStyle("-fx-font-weight:600;");
        return new VBox(5, l, f);
    }
    private VBox aligned(Button b) { VBox v = new VBox(b); v.setAlignment(Pos.BOTTOM_LEFT); return v; }
    private TableColumn<JsonObject, String> col(String title, java.util.function.Function<JsonObject, String> get) {
        TableColumn<JsonObject, String> c = new TableColumn<>(title);
        c.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(get.apply(d.getValue())));
        return c;
    }
    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
    private static String enc(String s) {
        return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
    }
    private void ok(String t) { msg.setText(t); msg.getStyleClass().setAll("msg-ok"); }
    private void err(String t) { msg.setText(t == null ? "Failed." : t); msg.getStyleClass().setAll("msg-error"); }
}
