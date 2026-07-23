package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Teacher: assign subjects to a class (the class_subjects join table that drives
 * which subjects appear in Enter Marks). Mirrors the website toolAssign().
 */
public class AssignSubjectsPage implements Page {
    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<String> subjectBox = new ComboBox<>();
    private final FlowPane chips = new FlowPane(8, 8);
    private final Label msg = new Label();

    @Override public String title() { return "Assign Subjects"; }
    @Override public String icon() { return "assign"; }

    @Override
    public Node build() {
        classBox.setPromptText("Select class");
        classBox.setPrefWidth(180);
        subjectBox.setPromptText("Select subject");
        subjectBox.setPrefWidth(220);
        subjectBox.setDisable(true);

        classBox.valueProperty().addListener((o, a, c) -> {
            subjectBox.setDisable(c == null);
            if (c != null) loadAssigned(c); else chips.getChildren().clear();
        });

        Button add = Ui.primary("Add to class");
        add.setOnAction(e -> addToClass());

        HBox controls = new HBox(10, new Label("Class"), classBox, new Label("Subject"), subjectBox, add);
        controls.setAlignment(Pos.CENTER_LEFT);

        VBox assignedCard = Ui.card(Ui.h2("Assigned subjects"), chips);
        VBox root = new VBox(16, Ui.h2("Assign subjects to a class"), msg, controls, assignedCard);

        loadClasses();
        loadAllSubjects();
        return root;
    }

    private void loadClasses() {
        Bg.run(() -> Supabase.from("classes").select("name,sort_order").order("sort_order", true).list(),
                arr -> classBox.setItems(FXCollections.observableArrayList(names(arr, "name"))),
                err -> err("Could not load classes."));
    }

    private void loadAllSubjects() {
        Bg.run(() -> Supabase.from("subjects").select("name").order("name", true).list(),
                arr -> subjectBox.setItems(FXCollections.observableArrayList(names(arr, "name"))),
                err -> err("Could not load subjects."));
    }

    private void loadAssigned(String cls) {
        chips.getChildren().setAll(new ProgressIndicator());
        Bg.run(() -> Supabase.from("class_subjects").select("subject_name")
                        .eq("class_name", cls).order("subject_name", true).list(),
                arr -> showChips(cls, names(arr, "subject_name")),
                err -> chips.getChildren().setAll(Ui.muted("Could not load.")));
    }

    private void showChips(String cls, List<String> subs) {
        chips.getChildren().clear();
        if (subs.isEmpty()) { chips.getChildren().add(Ui.muted("No subjects assigned to this class yet.")); return; }
        for (String s : subs) {
            Label name = new Label(s);
            Button x = Ui.ghost("✕");
            x.setStyle("-fx-text-fill:#c62828;-fx-padding:0 4 0 4;");
            x.setOnAction(e -> remove(cls, s));
            HBox chip = new HBox(6, name, x);
            chip.setAlignment(Pos.CENTER_LEFT);
            chip.getStyleClass().add("chip");
            chip.setStyle("-fx-padding:6 6 6 14;");
            chips.getChildren().add(chip);
        }
    }

    private void addToClass() {
        String cls = classBox.getValue(), sub = subjectBox.getValue();
        if (cls == null || sub == null) { err("Select a class and subject."); return; }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("class_name", cls);
        row.put("subject_name", sub);
        Bg.run(() -> { Supabase.insert("class_subjects", row); return null; },
                v -> { ok(sub + " assigned."); loadAssigned(cls); },
                e -> err(e.getMessage()));
    }

    private void remove(String cls, String sub) {
        if (!Ui.confirm("Remove subject", "Remove " + sub + " from " + cls + "?")) return;
        Bg.run(() -> { Supabase.delete("class_subjects",
                        "class_name=eq." + enc(cls), "subject_name=eq." + enc(sub)); return null; },
                v -> loadAssigned(cls), e -> Ui.error("Remove failed", e.getMessage()));
    }

    private static String enc(String s) {
        return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
    }
    private static List<String> names(JsonArray arr, String key) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : arr) out.add(e.getAsJsonObject().get(key).getAsString());
        return out;
    }
    private void ok(String t) { msg.setText(t); msg.getStyleClass().setAll("msg-ok"); }
    private void err(String t) { msg.setText(t == null ? "Failed." : t); msg.getStyleClass().setAll("msg-error"); }
}
