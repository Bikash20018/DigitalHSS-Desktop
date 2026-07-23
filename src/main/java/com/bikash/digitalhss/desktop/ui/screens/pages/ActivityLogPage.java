package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Teacher mark-change audit log.
 *
 * <p>Reads the live flat table {@code mark_change_logs} and groups rows into
 * save sessions client-side (same timestamp + teacher + class + subject).</p>
 */
public class ActivityLogPage implements Page {
    private final TableView<JsonObject> sessions = new TableView<>();
    private final TableView<JsonObject> details = new TableView<>();

    @Override public String title() { return "Activity Log"; }
    @Override public String icon() { return "log"; }

    @Override
    public Node build() {
        sessions.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        sessions.getColumns().add(col("When", o -> when(str(o, "when"))));
        sessions.getColumns().add(col("Teacher", o -> dash(str(o, "teacher_name"))));
        sessions.getColumns().add(col("Class", o -> dash(str(o, "class_name"))));
        sessions.getColumns().add(col("Subject", o -> dash(str(o, "subject_name"))));
        sessions.getColumns().add(col("Students", o -> num(o, "students")));
        sessions.getColumns().add(col("Theory", o -> num(o, "theory")));
        sessions.getColumns().add(col("Practical", o -> num(o, "practical")));
        sessions.setPrefHeight(240);
        sessions.setPlaceholder(new ProgressIndicator());

        details.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        details.getColumns().add(col("When", o -> when(str(o, "created_at"))));
        details.getColumns().add(col("Teacher", o -> dash(str(o, "teacher_name"))));
        details.getColumns().add(col("Class", o -> dash(str(o, "class_name"))));
        details.getColumns().add(col("Subject", o -> dash(str(o, "subject_name"))));
        details.getColumns().add(col("Student", o -> dash(str(o, "student_name"))));
        details.getColumns().add(col("Theory", o -> change(o, "theory_old", "theory_new")));
        details.getColumns().add(col("Practical", o -> change(o, "practical_old", "practical_new")));
        details.setPrefHeight(320);
        details.setPlaceholder(new ProgressIndicator());

        VBox root = new VBox(16,
                Ui.h2("Save sessions"),
                Ui.muted("Grouped from mark_change_logs. Unchanged no-op rows are hidden."),
                sessions,
                Ui.h2("Student changes"),
                details);
        load();
        return root;
    }

    private void load() {
        Bg.run(() -> Supabase.from("mark_change_logs")
                        .select("created_at,teacher_name,teacher_email,class_name,subject_name,student_name,theory_old,theory_new,practical_old,practical_new")
                        .order("created_at", false).limit(200).list(),
                arr -> {
                    List<JsonObject> sessionRows = new ArrayList<>();
                    List<JsonObject> detailRows = new ArrayList<>();
                    Map<String, JsonObject> map = new LinkedHashMap<>();

                    for (JsonElement e : arr) {
                        JsonObject l = e.getAsJsonObject();
                        boolean tChanged = isChanged(l, "theory_old", "theory_new");
                        boolean pChanged = isChanged(l, "practical_old", "practical_new");
                        if (!tChanged && !pChanged) continue;

                        String key = str(l, "created_at") + "|"
                                + str(l, "teacher_email").toLowerCase(Locale.ROOT) + "|"
                                + str(l, "class_name") + "|"
                                + str(l, "subject_name");

                        JsonObject s = map.get(key);
                        if (s == null) {
                            s = new JsonObject();
                            s.addProperty("when", str(l, "created_at"));
                            s.addProperty("teacher_name", str(l, "teacher_name"));
                            s.addProperty("class_name", str(l, "class_name"));
                            s.addProperty("subject_name", str(l, "subject_name"));
                            s.addProperty("students", 0);
                            s.addProperty("theory", 0);
                            s.addProperty("practical", 0);
                            map.put(key, s);
                            sessionRows.add(s);
                        }
                        s.addProperty("students", s.get("students").getAsInt() + 1);
                        if (tChanged) s.addProperty("theory", s.get("theory").getAsInt() + 1);
                        if (pChanged) s.addProperty("practical", s.get("practical").getAsInt() + 1);
                        detailRows.add(l);
                    }

                    sessions.setItems(FXCollections.observableArrayList(sessionRows));
                    sessions.setPlaceholder(new Label(
                            sessionRows.isEmpty() ? "No save sessions yet." : ""));
                    details.setItems(FXCollections.observableArrayList(
                            detailRows.size() > 100 ? detailRows.subList(0, 100) : detailRows));
                    details.setPlaceholder(new Label(
                            detailRows.isEmpty() ? "No student-level changes." : ""));
                },
                err -> {
                    sessions.setPlaceholder(new Label("Could not load activity log."));
                    details.setPlaceholder(new Label("Could not load activity log."));
                });
    }

    private static boolean isChanged(JsonObject o, String oldK, String newK) {
        boolean noOld = !o.has(oldK) || o.get(oldK).isJsonNull();
        boolean noNew = !o.has(newK) || o.get(newK).isJsonNull();
        if (noOld && noNew) return false;
        if (noOld || noNew) return true;
        return !Objects.equals(o.get(oldK).toString(), o.get(newK).toString());
    }

    private static String num(JsonObject o, String k) {
        if (!o.has(k) || o.get(k).isJsonNull()) return "0";
        try { return String.valueOf(o.get(k).getAsInt()); } catch (Exception e) { return dash(str(o, k)); }
    }

    private static String change(JsonObject o, String oldK, String newK) {
        if (!isChanged(o, oldK, newK)) return "–";
        boolean noOld = !o.has(oldK) || o.get(oldK).isJsonNull();
        boolean noNew = !o.has(newK) || o.get(newK).isJsonNull();
        return (noOld ? "–" : o.get(oldK).getAsString()) + " → " + (noNew ? "–" : o.get(newK).getAsString());
    }

    private static String when(String iso) {
        if (iso == null || iso.isBlank()) return "–";
        return iso.replace('T', ' ').replaceAll("\\..*$", "");
    }

    private static String dash(String s) { return s == null || s.isBlank() ? "–" : s; }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private TableColumn<JsonObject, String> col(String title, java.util.function.Function<JsonObject, String> get) {
        TableColumn<JsonObject, String> c = new TableColumn<>(title);
        c.setCellValueFactory(d -> new javafx.beans.property.SimpleStringProperty(get.apply(d.getValue())));
        return c;
    }
}
