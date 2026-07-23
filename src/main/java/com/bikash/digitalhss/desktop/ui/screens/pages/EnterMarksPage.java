package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.backend.TeacherMarksAccess;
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

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Teacher: enter theory/practical marks for a class+subject and save them via
 * the {@code upsert_marks_controlled} RPC (the same controlled, access-checked
 * path the Android EnterMarksActivity and the website use).
 *
 * <p>Class/subject pickers are filtered by {@link TeacherMarksAccess} so teachers
 * only see assigned subjects (same as Android + web portal).</p>
 *
 * <p>Save only sends rows that actually changed (dirty-tracking), matching the
 * web {@code data-ot}/{@code data-op} snapshot behaviour.</p>
 */
public class EnterMarksPage implements Page {
    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<String> subjectBox = new ComboBox<>();
    private final VBox grid = new VBox(8);
    private final Label msg = new Label();
    private final Label count = new Label();

    private double theoryFull = 0, practicalFull = 0;
    private final List<Roww> rows = new ArrayList<>();
    private final TeacherMarksAccess access = new TeacherMarksAccess();

    @Override public String title() { return "Enter Marks"; }
    @Override public String icon() { return "marks"; }

    @Override
    public Node build() {
        classBox.setPromptText("Select class");
        classBox.setPrefWidth(180);
        subjectBox.setPromptText("Select class first");
        subjectBox.setPrefWidth(220);
        subjectBox.setDisable(true);

        classBox.valueProperty().addListener((o, a, cls) -> onClassChanged(cls));
        subjectBox.valueProperty().addListener((o, a, sub) -> {
            if (sub != null && classBox.getValue() != null) loadGrid(classBox.getValue(), sub);
        });

        Button save = Ui.soft("Save marks");
        save.setOnAction(e -> save());

        HBox controls = new HBox(12, new Label("Class"), classBox,
                new Label("Subject"), subjectBox, Ui.grow(), count, save);
        controls.setAlignment(Pos.CENTER_LEFT);
        controls.getStyleClass().add("em-controls");
        controls.setPadding(new javafx.geometry.Insets(12));

        VBox root = new VBox(16,
                Ui.pageHeader(icon(), "#00897B", "Enter Marks",
                        "Subject mark entry — access-filtered like Android & web"),
                msg, controls, grid);
        root.getStyleClass().add("em-root");
        loadClasses();
        return root;
    }

    private void loadClasses() {
        classBox.setPromptText("Loading…");
        classBox.setDisable(true);
        Bg.run(() -> {
            access.loadForCurrentTeacher();
            JsonArray arr = Supabase.from("classes").select("name,sort_order").order("sort_order", true).list();
            List<String> names = new ArrayList<>();
            for (JsonElement e : arr) names.add(e.getAsJsonObject().get("name").getAsString());
            return access.filterClasses(names);
        }, names -> {
            classBox.setDisable(false);
            if (!access.hasAnyGrant()) {
                classBox.setItems(FXCollections.observableArrayList());
                classBox.setPromptText("No access");
                err("No mark-entry access assigned. Ask an admin to grant subjects in Teacher Access.");
                grid.getChildren().setAll(Ui.muted("No subjects assigned to your account."));
                return;
            }
            if (names.isEmpty()) {
                classBox.setItems(FXCollections.observableArrayList());
                classBox.setPromptText("No classes");
                err(access.isAdmin()
                        ? "No classes found. Add rows to the classes table."
                        : "No allowed classes for your assigned access.");
                return;
            }
            classBox.setItems(FXCollections.observableArrayList(names));
            classBox.setPromptText("Select class");
            ok("Loaded " + names.size() + " class(es)" + (access.isAdmin() ? " (admin)" : " (your access)."));
        }, e -> {
            classBox.setDisable(false);
            classBox.setPromptText("Could not load");
            err("Could not load classes: " + e.getMessage());
        });
    }

    private void onClassChanged(String cls) {
        grid.getChildren().clear();
        rows.clear();
        subjectBox.getItems().clear();
        if (cls == null) {
            subjectBox.setDisable(true);
            subjectBox.setPromptText("Select class first");
            return;
        }
        subjectBox.setDisable(true);
        subjectBox.setPromptText("Loading…");
        Bg.run(() -> {
            if (!access.isLoaded()) access.loadForCurrentTeacher();
            JsonArray arr = Supabase.from("class_subjects").select("subject_name").eq("class_name", cls).list();
            List<String> subs = new ArrayList<>();
            for (JsonElement e : arr) subs.add(e.getAsJsonObject().get("subject_name").getAsString());
            subs.sort(String::compareTo);
            return access.filterSubjects(cls, subs);
        }, subs -> {
            subjectBox.setItems(FXCollections.observableArrayList(subs));
            if (subs.isEmpty()) {
                subjectBox.setDisable(true);
                subjectBox.setPromptText("No subjects assigned to you");
                grid.getChildren().setAll(Ui.muted(
                        "Your access does not include any subject in Class " + cls + "."));
            } else {
                subjectBox.setDisable(false);
                subjectBox.setPromptText("Select a subject");
            }
        }, e -> {
            subjectBox.setDisable(true);
            subjectBox.setPromptText("Could not load");
            err("Could not load subjects.");
        });
    }

    private void loadGrid(String className, String subject) {
        if (!access.canAccessSubject(className, subject)) {
            grid.getChildren().setAll(Ui.muted("Access denied for this class/subject."));
            err("You do not have mark-entry access for " + subject + " in Class " + className + ".");
            return;
        }
        grid.getChildren().setAll(new ProgressIndicator());
        rows.clear();
        Bg.run(() -> {
            // Subject full marks.
            JsonArray subjArr = Supabase.from("subjects")
                    .select("name,theory_full,practical_full").eq("name", subject).limit(1).list();
            double tf = 0, pf = 0;
            if (!subjArr.isEmpty()) {
                JsonObject s = subjArr.get(0).getAsJsonObject();
                tf = num(s, "theory_full");
                pf = num(s, "practical_full");
            }
            // Students + existing marks.
            JsonArray studs = Supabase.from("students").select("id,name,roll_number")
                    .eq("class_name", className).order("roll_number", true).list();
            List<Long> ids = new ArrayList<>();
            for (JsonElement e : studs) ids.add(e.getAsJsonObject().get("id").getAsLong());
            JsonArray marks = Supabase.from("marks").select("student_id,theory_marks,practical_marks")
                    .eq("subject_name", subject).in("student_id", ids.isEmpty() ? List.of(-1) : ids).list();
            Map<Long, JsonObject> byStu = new LinkedHashMap<>();
            for (JsonElement e : marks) {
                JsonObject m = e.getAsJsonObject();
                byStu.put(m.get("student_id").getAsLong(), m);
            }
            GridData gd = new GridData();
            gd.theoryFull = tf; gd.practicalFull = pf; gd.students = studs; gd.marksByStudent = byStu;
            return gd;
        }, this::renderGrid, e -> grid.getChildren().setAll(Ui.muted("Could not load: " + e.getMessage())));
    }

    private void renderGrid(GridData gd) {
        theoryFull = gd.theoryFull;
        practicalFull = gd.practicalFull;
        grid.getChildren().clear();
        rows.clear();
        count.setText(gd.students.size() + " students");
        if (gd.students.isEmpty()) { grid.getChildren().add(Ui.muted("No students in this class.")); return; }

        for (JsonElement e : gd.students) {
            JsonObject s = e.getAsJsonObject();
            long id = s.get("id").getAsLong();
            JsonObject m = gd.marksByStudent.get(id);

            Roww r = new Roww();
            r.studentId = id;

            Label nm = new Label(s.get("name").getAsString());
            nm.setStyle("-fx-font-weight:600;");
            nm.setPrefWidth(220);
            Label rl = Ui.muted("Roll " + s.get("roll_number").getAsString());
            rl.setPrefWidth(70);

            String t0 = m != null ? str(m, "theory_marks") : "";
            String p0 = m != null ? str(m, "practical_marks") : "";
            r.origTheory = numOrNull(t0);
            r.origPractical = practicalFull > 0 ? numOrNull(p0) : null;

            r.theory = new TextField(t0);
            r.theory.setPromptText("Theory /" + (int) theoryFull);
            r.theory.setPrefWidth(120);

            r.practical = new TextField(p0);
            if (practicalFull > 0) {
                r.practical.setPromptText("Prac /" + (int) practicalFull);
            } else {
                r.practical.setPromptText("N/A");
                r.practical.setDisable(true);
            }
            r.practical.setPrefWidth(120);

            HBox row = new HBox(12, nm, rl, new Label("▣"), r.theory, new Label("◆"), r.practical);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("list-item");
            rows.add(r);
            grid.getChildren().add(row);
        }
    }

    private void save() {
        if (classBox.getValue() == null || subjectBox.getValue() == null) { err("Pick a class and subject."); return; }
        if (rows.isEmpty()) { err("Nothing to save."); return; }

        String className = classBox.getValue();
        String subject = subjectBox.getValue();
        if (!access.canAccessSubject(className, subject)) {
            err("Access denied for this class/subject.");
            return;
        }

        List<Map<String, Object>> payload = new ArrayList<>();
        for (Roww r : rows) {
            Object theory = numOrNull(r.theory.getText());
            Object practical = practicalFull > 0 ? numOrNull(r.practical.getText()) : null;
            // Skip unchanged rows — same behaviour as web data-ot/data-op + Android.
            if (Objects.equals(theory, r.origTheory)
                    && (practicalFull <= 0 || Objects.equals(practical, r.origPractical))) {
                continue;
            }
            Map<String, Object> rec = new LinkedHashMap<>();
            rec.put("student_id", r.studentId);
            rec.put("class_name", className);
            rec.put("subject_name", subject);
            rec.put("theory_marks", theory);
            rec.put("practical_marks", practical);
            payload.add(rec);
        }

        if (payload.isEmpty()) {
            ok("No changes to save.");
            return;
        }

        Map<String, Object> args = new LinkedHashMap<>();
        String email = Session.get().email != null
                ? Session.get().email.toLowerCase(Locale.ROOT) : "";
        args.put("p_teacher_email", email);
        args.put("p_marks", payload);
        args.put("p_teacher_name", Session.get().displayName);
        args.put("p_device_name", "Desktop");
        args.put("p_device_id", "desktop");

        msg.setText("Saving…");
        msg.getStyleClass().setAll("muted");
        final int changeCount = payload.size();
        Bg.run(() -> Supabase.rpc("upsert_marks_controlled", args),
                res -> {
                    // Update snapshots so a second save without edits is a no-op.
                    for (Roww r : rows) {
                        r.origTheory = numOrNull(r.theory.getText());
                        r.origPractical = practicalFull > 0 ? numOrNull(r.practical.getText()) : null;
                    }
                    ok("Saved " + changeCount + " change(s).");
                },
                e -> {
                    String m = e.getMessage() == null ? "Save failed." : e.getMessage();
                    if (m.contains("Access denied"))
                        m += " — you may not have mark-entry access for this class/subject.";
                    err(m);
                });
    }

    private static double num(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : 0;
    }
    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
    /**
     * Marks must be sent as integers — the upsert_marks_controlled RPC does
     * (item->>'theory_marks')::int, which throws on a value like "68.0".
     * Returns an Integer (rounded) or null for blank input.
     */
    private static Object numOrNull(String s) {
        if (s == null || s.isBlank()) return null;
        try { return (int) Math.round(Double.parseDouble(s.trim())); } catch (Exception e) { return null; }
    }
    private void ok(String t) { msg.setText(t); msg.getStyleClass().setAll("msg-ok"); }
    private void err(String t) { msg.setText(t); msg.getStyleClass().setAll("msg-error"); }

    private static final class Roww {
        long studentId;
        TextField theory, practical;
        /** Snapshot at load / last successful save — used to skip no-op writes. */
        Object origTheory, origPractical;
    }
    private static final class GridData {
        double theoryFull, practicalFull;
        JsonArray students;
        Map<Long, JsonObject> marksByStudent;
    }
}
