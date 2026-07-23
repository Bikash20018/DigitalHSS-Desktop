package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Grading;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Teacher "Student Details" — full student profile + marksheet viewer for the
 * Supabase (class 8–10) result system.
 *
 * Mirrors the website's teacher.js {@code toolStudentDetails()} / {@code showGradeSheet()}
 * and the Android {@code viewDetailsOfStudent} activity: pick a class, then pick a
 * student (or type a roll number) and the credit-weighted marksheet is shown using
 * the exact same computation as {@link Grading} (which is ported 1:1 from
 * CompeteResultView.java / result.js). Profile header shows name, class and roll;
 * the table shows per-subject theory/practical (with full marks), subject GPA and
 * grade; a summary badge shows the overall GPA, grade and pass/NG result.
 */
public class StudentDetailsPage implements Page {

    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<StudentItem> studentBox = new ComboBox<>();
    private final TextField rollField = new TextField();
    private final VBox output = new VBox(12);

    /** Cached per class so switching back is instant; rebuilt on class change. */
    private List<StudentItem> currentStudents = new ArrayList<>();

    @Override public String title() { return "Student Details"; }
    @Override public String icon() { return "student-details"; }

    @Override
    public Node build() {
        classBox.setPromptText("Select class");
        classBox.setPrefWidth(160);
        classBox.valueProperty().addListener((o, a, b) -> onClassChanged(b));

        studentBox.setPromptText("Select student");
        studentBox.setPrefWidth(260);
        studentBox.setDisable(true);
        studentBox.valueProperty().addListener((o, a, b) -> { if (b != null) lookupById(b); });

        rollField.setPromptText("Roll #");
        rollField.setPrefWidth(110);
        Button find = Ui.primary("View");
        find.setOnAction(e -> lookupByRoll());
        rollField.setOnAction(e -> lookupByRoll());

        HBox controls = new HBox(10,
                new Label("Class"), classBox,
                new Label("Student"), studentBox,
                new Label("or Roll"), rollField, find);
        controls.setAlignment(Pos.CENTER_LEFT);

        output.getChildren().setAll(Ui.muted("Pick a student, or enter a class and roll number."));

        VBox root = new VBox(16,
                Ui.h2("Student Details"),
                Ui.muted("View a student's full profile and credit-weighted marksheet (classes 8–10)."),
                controls,
                output);

        loadClasses();
        return root;
    }

    // --------------------------------------------------------------------- data

    private void loadClasses() {
        Bg.run(() -> Supabase.from("classes").select("name,sort_order").order("sort_order", true).list(),
                arr -> {
                    List<String> names = new ArrayList<>();
                    for (JsonElement e : arr) {
                        JsonObject c = e.getAsJsonObject();
                        if (c.has("name") && !c.get("name").isJsonNull()) names.add(c.get("name").getAsString());
                    }
                    classBox.setItems(FXCollections.observableArrayList(names));
                },
                err -> output.getChildren().setAll(Ui.muted("Could not load classes: " + msg(err))));
    }

    private void onClassChanged(String className) {
        studentBox.getSelectionModel().clearSelection();
        studentBox.setItems(FXCollections.observableArrayList());
        studentBox.setDisable(true);
        rollField.clear();
        currentStudents = new ArrayList<>();
        output.getChildren().setAll(Ui.muted("Pick a student, or enter a roll number."));
        if (className == null) return;

        Bg.run(() -> Supabase.from("students").select("id,name,class_name,roll_number")
                        .eq("class_name", className).order("roll_number", true).list(),
                arr -> {
                    List<StudentItem> items = new ArrayList<>();
                    for (JsonElement e : arr) {
                        JsonObject s = e.getAsJsonObject();
                        long id = s.get("id").getAsLong();
                        String name = str(s, "name");
                        String roll = str(s, "roll_number");
                        if (name.isEmpty()) continue;
                        items.add(new StudentItem(id, name, roll, className));
                    }
                    currentStudents = items;
                    studentBox.setItems(FXCollections.observableArrayList(items));
                    studentBox.setDisable(items.isEmpty());
                    if (items.isEmpty())
                        output.getChildren().setAll(Ui.muted("No students in class " + className + "."));
                },
                err -> output.getChildren().setAll(Ui.muted("Could not load students: " + msg(err))));
    }

    /** Find the student by typed roll within the selected class, then show details. */
    private void lookupByRoll() {
        String className = classBox.getValue();
        String roll = rollField.getText().trim();
        if (className == null) { output.getChildren().setAll(Ui.muted("Select a class first.")); return; }
        if (roll.isEmpty()) { output.getChildren().setAll(Ui.muted("Enter a roll number.")); return; }

        // Prefer the already-loaded class list (matches the dropdown selection too).
        StudentItem match = null;
        for (StudentItem s : currentStudents) {
            if (roll.equals(s.roll)) { match = s; break; }
        }
        if (match != null) {
            studentBox.getSelectionModel().select(match);
            return; // listener triggers lookupById
        }
        // Fall back to a direct query (in case the list wasn't loaded).
        output.getChildren().setAll(new ProgressIndicator());
        Bg.run(() -> {
            JsonArray studs = Supabase.from("students").select("id,name,class_name,roll_number")
                    .eq("class_name", className).eq("roll_number", roll).limit(1).list();
            if (studs.isEmpty()) return null;
            JsonObject s = studs.get(0).getAsJsonObject();
            return new StudentItem(s.get("id").getAsLong(), str(s, "name"), str(s, "roll_number"), className);
        }, item -> {
            if (item == null) output.getChildren().setAll(
                    Ui.muted("No student found in class " + className + " with roll " + roll + "."));
            else lookupById(item);
        }, err -> output.getChildren().setAll(Ui.muted("Lookup failed: " + msg(err))));
    }

    /** Load marks + subjects for the given student and render the full marksheet. */
    private void lookupById(StudentItem stu) {
        output.getChildren().setAll(new ProgressIndicator());
        Bg.run(() -> {
            JsonArray marksArr = Supabase.from("marks")
                    .select("subject_name,theory_marks,practical_marks,class_name")
                    .eq("student_id", stu.id).order("subject_name", true).list();

            JsonArray subjArr = Supabase.from("subjects")
                    .select("name,theory_full,practical_full,credit_hours,theory_credit,practical_credit").list();
            Map<String, JsonObject> subjects = new HashMap<>();
            for (JsonElement e : subjArr) {
                JsonObject s = e.getAsJsonObject();
                if (s.has("name") && !s.get("name").isJsonNull())
                    subjects.put(s.get("name").getAsString(), s);
            }

            List<JsonObject> marks = new ArrayList<>();
            for (JsonElement e : marksArr) marks.add(e.getAsJsonObject());

            Detail d = new Detail();
            d.student = stu;
            d.hasMarks = !marks.isEmpty();
            d.result = Grading.computeResult(marks, subjects);
            return d;
        }, this::render,
           err -> output.getChildren().setAll(Ui.muted("Could not load marksheet: " + msg(err))));
    }

    // ------------------------------------------------------------------- render

    private void render(Detail d) {
        StudentItem stu = d.student;

        // ---- profile header ----
        Label name = Ui.h2(stu.name);
        Label meta = Ui.muted("Class " + stu.className + "  •  Roll " + (stu.roll.isEmpty() ? "—" : stu.roll));
        VBox idBlock = new VBox(2, name, meta);

        String summaryText;
        String summaryColor;
        if (!d.hasMarks) {
            summaryText = "No marks entered";
            summaryColor = "#6b7280";
        } else if (d.result.passedAll) {
            summaryText = String.format("GPA %.2f  •  %s", d.result.overallGpa, d.result.overallGrade);
            summaryColor = "#2e7d32";
        } else {
            summaryText = "Not Graded (NG)";
            summaryColor = "#c62828";
        }
        Label summary = Ui.styled(new Label(summaryText), "h2");
        summary.setStyle("-fx-text-fill:" + summaryColor + ";");

        HBox header = new HBox(16, idBlock, Ui.grow(), summary);
        header.setAlignment(Pos.CENTER_LEFT);

        if (!d.hasMarks) {
            output.getChildren().setAll(Ui.card(header,
                    Ui.muted("This student has no marks recorded yet.")));
            return;
        }

        // ---- marksheet table ----
        TableView<Grading.Row> table = new TableView<>(FXCollections.observableArrayList(d.result.rows));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(col("Subject", r -> r.subject == null ? "" : r.subject));
        table.getColumns().add(col("Theory", r -> fmt(r.theory) + " / " + (int) r.theoryFull));
        table.getColumns().add(col("Practical", r ->
                r.practicalFull > 0 ? fmt(r.practical) + " / " + (int) r.practicalFull : "—"));
        table.getColumns().add(col("Total", r -> (int) r.obtained + " / " + (int) r.fullMark));
        table.getColumns().add(col("GPA", r -> String.format("%.2f", r.gpa)));
        table.getColumns().add(col("Grade", r -> r.grade == null ? "" : r.grade));
        table.setPrefHeight(Math.min(460, 64 + d.result.rows.size() * 38));
        Ui.vgrow(table);

        Label countNote = Ui.muted(d.result.rows.size() + " subject(s)  •  overall result: "
                + (d.result.passedAll ? "Pass" : "NG"));

        output.getChildren().setAll(Ui.card(header, table, countNote));
    }

    private TableColumn<Grading.Row, String> col(String title, Function<Grading.Row, String> get) {
        TableColumn<Grading.Row, String> c = new TableColumn<>(title);
        c.setCellValueFactory(d -> new SimpleStringProperty(get.apply(d.getValue())));
        return c;
    }

    // -------------------------------------------------------------------- utils

    private static String fmt(Double v) { return v == null ? "—" : String.valueOf((int) (double) v); }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static String msg(Throwable t) {
        return t == null || t.getMessage() == null ? "unknown error" : t.getMessage();
    }

    /** A selectable student in the dropdown; renders as "roll. name". */
    private static final class StudentItem {
        final long id;
        final String name;
        final String roll;
        final String className;
        StudentItem(long id, String name, String roll, String className) {
            this.id = id; this.name = name; this.roll = roll; this.className = className;
        }
        @Override public String toString() {
            return (roll == null || roll.isEmpty() ? "" : roll + ". ") + name;
        }
    }

    private static final class Detail {
        StudentItem student;
        boolean hasMarks;
        Grading.Result result;
    }
}
