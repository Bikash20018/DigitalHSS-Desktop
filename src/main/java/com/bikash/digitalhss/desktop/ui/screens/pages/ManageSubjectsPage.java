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
import java.util.Optional;

/**
 * Teacher: manage the subject catalogue. Add/rename/delete go through the
 * SECURITY DEFINER RPCs (add_subject / rename_subject / delete_subject) because
 * marks.subject_name has no FK and direct table writes are RLS-locked.
 * Rename dialog matches Android ManageSubjects flow (name only, marks preserved).
 */
public class ManageSubjectsPage implements Page {
    private final TextField name = new TextField();
    private final TextField theory = new TextField("75");
    private final TextField prac = new TextField("25");
    private final TextField credit = new TextField("4");
    private final Label msg = new Label();
    private final TableView<JsonObject> table = new TableView<>();

    @Override public String title() { return "Manage Subjects"; }
    @Override public String icon() { return "subjects"; }

    @Override
    public Node build() {
        name.setPromptText("Subject name");
        theory.setPrefWidth(90); prac.setPrefWidth(90); credit.setPrefWidth(90);
        Button add = Ui.primary("Add subject");
        add.setOnAction(e -> addSubject());

        HBox form = new HBox(10,
                colField("Name", name), colField("Theory full", theory),
                colField("Practical full", prac), colField("Credit hours", credit), addAligned(add));
        form.setAlignment(Pos.BOTTOM_LEFT);
        Ui.hgrow(name);
        VBox addCard = Ui.card(Ui.h2("Add subject"), msg, form);

        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(col("Subject", o -> str(o, "name")));
        table.getColumns().add(col("Theory", o -> num(o, "theory_full")));
        table.getColumns().add(col("Practical", o -> num(o, "practical_full")));
        table.getColumns().add(col("Credit", o -> num(o, "credit_hours")));
        table.getColumns().add(actionsCol());
        table.setPrefHeight(460);

        VBox root = new VBox(16, Ui.h2("Subjects"), addCard, table);
        load();
        return root;
    }

    private void load() {
        Bg.run(() -> Supabase.from("subjects")
                        .select("name,theory_full,practical_full,credit_hours").order("name", true).list(),
                this::fill, err -> msg.setText("Failed to load subjects."));
    }

    private void fill(JsonArray arr) {
        var items = FXCollections.<JsonObject>observableArrayList();
        for (JsonElement e : arr) items.add(e.getAsJsonObject());
        table.setItems(items);
    }

    private void addSubject() {
        String n = name.getText().trim();
        if (n.isEmpty()) { err("Enter a subject name."); return; }
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("p_name", n);
        args.put("p_theory_full", parseD(theory.getText(), 0));
        args.put("p_practical_full", parseD(prac.getText(), 0));
        args.put("p_credit_hours", parseD(credit.getText(), 0));
        Bg.run(() -> Supabase.rpc("add_subject", args),
                r -> { ok("Subject added."); name.clear(); load(); },
                e -> err(e.getMessage()));
    }

    private void rename(String oldName) {
        Optional<String> res = Ui.promptText(
                "Rename Subject",
                "Only the name changes. Theory/practical marks already entered for this subject stay the same.",
                oldName,
                "Rename");
        if (res.isEmpty()) return;
        String newName = res.get().trim();
        if (newName.isEmpty() || newName.equals(oldName)) return;
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("p_old_name", oldName);
        args.put("p_new_name", newName);
        Bg.run(() -> Supabase.rpc("rename_subject", args),
                r -> load(), e -> Ui.error("Rename failed", e.getMessage()));
    }

    private void delete(String n) {
        if (!Ui.confirm("Delete subject", "Delete subject \"" + n + "\"? Linked class assignments will be removed.", true)) return;
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("p_name", n);
        Bg.run(() -> Supabase.rpc("delete_subject", args),
                r -> load(), e -> Ui.error("Delete failed", e.getMessage()));
    }

    private TableColumn<JsonObject, Void> actionsCol() {
        TableColumn<JsonObject, Void> c = new TableColumn<>("Actions");
        c.setCellFactory(tc -> new TableCell<>() {
            private final Button ren = Ui.ghost("Rename");
            private final Button del = Ui.ghost("Delete");
            private final HBox box = new HBox(6, ren, del);
            {
                del.setStyle("-fx-text-fill:#c62828;");
                ren.setOnAction(e -> rename(str(getTableView().getItems().get(getIndex()), "name")));
                del.setOnAction(e -> delete(str(getTableView().getItems().get(getIndex()), "name")));
            }
            @Override protected void updateItem(Void v, boolean empty) {
                super.updateItem(v, empty);
                setGraphic(empty ? null : box);
            }
        });
        return c;
    }

    private VBox colField(String label, TextField f) {
        Label l = new Label(label); l.setStyle("-fx-font-weight:600;");
        return new VBox(5, l, f);
    }
    private VBox addAligned(Button b) { VBox v = new VBox(b); v.setAlignment(Pos.BOTTOM_LEFT); return v; }

    private TableColumn<JsonObject, String> col(String title, java.util.function.Function<JsonObject, String> get) {
        TableColumn<JsonObject, String> c = new TableColumn<>(title);
        c.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(get.apply(d.getValue())));
        return c;
    }
    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
    private static String num(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? String.valueOf(o.get(k).getAsInt()) : "0";
    }
    private static double parseD(String s, double def) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return def; }
    }
    private void ok(String t) { msg.setText(t); msg.getStyleClass().setAll("msg-ok"); }
    private void err(String t) { msg.setText(t == null ? "Failed." : t); msg.getStyleClass().setAll("msg-error"); }
}
