package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.Rtdb;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Teacher: Student Entry for Class 11 / 12 (native port of
 * {@code NewStudentDetailsActivity} + the website's {@code toolStudentEntry11}).
 *
 * <p>Students are stored in the Class 11/12 RTDB ({@link Config#CLASS1112_DB_URL})
 * under {@code students/{cls}_{roll}/details}. The academic group is chosen with a
 * class + department selector plus department-specific optional-subject dropdowns:
 * <ul>
 *   <li>Education — one optional (M.Eng / M.Nep / M.Math), no optional II</li>
 *   <li>Management — optional I (C.Social / C.Math) and optional II (B.Std / Comp.Sci)</li>
 *   <li>Technical — no optionals</li>
 * </ul>
 * Adding a student writes the {@code details} map; the saved-students list below
 * shows everyone matching the selected group. Data-access logic mirrors
 * teacher.js (deptSelection / studentMatches11 / allStudents11 / saveStudent11 /
 * rollSort) — the source of truth for the web/desktop parity.
 */
public class StudentEntryPage implements Page {

    // Class 11/12 academic structure (from NewStudentDetailsActivity / teacher.js DEPTS + OPTIONALS).
    private static final String[] DEPTS = {"Education", "Management", "Technical"};
    private static final String[] EDU_OPT1 = {"M.Eng", "M.Nep", "M.Math"};
    private static final String[] MGMT_OPT1 = {"C.Social", "C.Math"};
    private static final String[] MGMT_OPT2 = {"B.Std", "Comp.Sci"};

    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<String> deptBox = new ComboBox<>();
    private final ComboBox<String> opt1Box = new ComboBox<>();
    private final ComboBox<String> opt2Box = new ComboBox<>();
    private final Label opt1Label = Ui.muted("OPTIONAL");
    private final Label opt2Label = Ui.muted("OPTIONAL II");
    private final HBox opt1Wrap = new HBox(6);
    private final HBox opt2Wrap = new HBox(6);

    private final TextField nameField = new TextField();
    private final TextField rollField = new TextField();
    private final Button saveBtn = Ui.primary("Save Student");

    private final Label groupTitle = Ui.h2("Saved students");
    private final Label msg = new Label();
    private final VBox listBox = new VBox(8);

    private boolean saving = false;

    @Override public String title() { return "Student Entry"; }
    @Override public String icon() { return "student-entry"; }

    @Override
    public Node build() {
        // ---- Group selector (deptSelectorHtml) ----
        classBox.setItems(FXCollections.observableArrayList("11", "12"));
        classBox.getSelectionModel().selectFirst();
        classBox.setPrefWidth(120);

        deptBox.setItems(FXCollections.observableArrayList(DEPTS));
        deptBox.getSelectionModel().selectFirst();
        deptBox.setPrefWidth(180);

        opt1Box.setPrefWidth(160);
        opt2Box.setPrefWidth(160);
        opt1Wrap.setAlignment(Pos.CENTER_LEFT);
        opt2Wrap.setAlignment(Pos.CENTER_LEFT);
        opt1Wrap.getChildren().addAll(opt1Label, opt1Box);
        opt2Wrap.getChildren().addAll(opt2Label, opt2Box);

        classBox.valueProperty().addListener((o, a, b) -> renderList());
        deptBox.valueProperty().addListener((o, a, b) -> refreshOptionals());
        opt1Box.valueProperty().addListener((o, a, b) -> renderList());
        opt2Box.valueProperty().addListener((o, a, b) -> renderList());

        HBox classDeptRow = new HBox(16,
                labeled("CLASS", classBox), labeled("DEPARTMENT", deptBox));
        classDeptRow.setAlignment(Pos.CENTER_LEFT);
        HBox optRow = new HBox(16, opt1Wrap, opt2Wrap);
        optRow.setAlignment(Pos.CENTER_LEFT);
        VBox selCard = Ui.card(classDeptRow, optRow);

        // ---- New student form ----
        nameField.setPromptText("Student name");
        rollField.setPromptText("Roll / symbol number");
        rollField.setPrefWidth(180);
        Ui.hgrow(nameField);
        msg.setWrapText(true);

        saveBtn.setOnAction(e -> saveStudent());
        // Allow Enter in the roll field to save (mirrors IME_ACTION_DONE on Android).
        rollField.setOnAction(e -> saveStudent());

        HBox inputRow = new HBox(10, rollField, saveBtn);
        inputRow.setAlignment(Pos.CENTER_LEFT);
        VBox addCard = Ui.card(Ui.h2("New Student"), msg, nameField, inputRow);

        // ---- Saved students list ----
        VBox root = new VBox(16, Ui.h2("Student Entry"), selCard, addCard, groupTitle, listBox);

        refreshOptionals();   // also triggers the first list render
        return root;
    }

    /** wireDeptSelector#refreshOptionals — populate optional dropdowns per department. */
    private void refreshOptionals() {
        String dept = deptBox.getValue();
        if (dept == null) dept = DEPTS[0];

        switch (dept) {
            case "Education" -> {
                opt1Label.setText("OPTIONAL");
                opt1Box.setItems(FXCollections.observableArrayList(EDU_OPT1));
                opt1Box.getSelectionModel().selectFirst();
                showOpt1(true);
                showOpt2(false);
            }
            case "Management" -> {
                opt1Label.setText("OPTIONAL I");
                opt1Box.setItems(FXCollections.observableArrayList(MGMT_OPT1));
                opt1Box.getSelectionModel().selectFirst();
                showOpt1(true);
                opt2Box.setItems(FXCollections.observableArrayList(MGMT_OPT2));
                opt2Box.getSelectionModel().selectFirst();
                showOpt2(true);
            }
            default -> { // Technical — no optionals
                opt1Box.getItems().clear();
                opt2Box.getItems().clear();
                showOpt1(false);
                showOpt2(false);
            }
        }
        renderList();
    }

    private void showOpt1(boolean v) { opt1Wrap.setVisible(v); opt1Wrap.setManaged(v); }
    private void showOpt2(boolean v) { opt2Wrap.setVisible(v); opt2Wrap.setManaged(v); }

    private VBox labeled(String label, Node control) {
        VBox v = new VBox(6, Ui.muted(label), control);
        v.setAlignment(Pos.TOP_LEFT);
        return v;
    }

    // ----------------------------------------------------------------------
    // Selection model (deptSelection from teacher.js)
    // ----------------------------------------------------------------------
    private record Selection(String cls, String dept, String opt1, String opt2) {}

    private Selection currentSelection() {
        String cls = classBox.getValue() == null ? "11" : classBox.getValue();
        String dept = deptBox.getValue() == null ? DEPTS[0] : deptBox.getValue();
        String opt1, opt2;
        switch (dept) {
            case "Education" -> {
                opt1 = opt1Box.getValue() == null ? "" : opt1Box.getValue();
                opt2 = "No Optional II";
            }
            case "Management" -> {
                opt1 = opt1Box.getValue() == null ? "" : opt1Box.getValue();
                opt2 = opt2Box.getValue() == null ? "" : opt2Box.getValue();
            }
            default -> { // Technical
                opt1 = "No Optional Subject";
                opt2 = "No Optional II";
            }
        }
        return new Selection(cls, dept, opt1, opt2);
    }

    // ----------------------------------------------------------------------
    // Filtering helpers (norm11 / same11 / studentMatches11 from teacher.js)
    // ----------------------------------------------------------------------
    private static String norm11(String s) {
        if (s == null) return "";
        return s.toLowerCase().replaceAll("[.\\s_\\-+]", "");
    }
    private static boolean same11(String a, String b) { return norm11(a).equals(norm11(b)); }

    private record StudentRow(String roll, String name) {}

    private boolean studentMatches(Selection sel,
                                   String classLevel, String dept,
                                   String optionalI, String optionalII) {
        if (!sel.cls().equals(classLevel) || !sel.dept().equals(dept)) return false;
        if ("Technical".equals(sel.dept())) return true;
        String oi = optionalI != null ? optionalI : "";
        if ("Education".equals(sel.dept())) {
            return "All Students".equals(sel.opt1()) || same11(oi, sel.opt1());
        }
        String oii = optionalII != null ? optionalII : "";
        return ("All Students".equals(sel.opt1()) || same11(oi, sel.opt1()))
                && ("All Students".equals(sel.opt2()) || same11(oii, sel.opt2()));
    }

    /** rollSort from teacher.js — numeric when possible, else lexicographic. */
    private static final Comparator<StudentRow> ROLL_SORT = (a, b) -> {
        try {
            return Integer.compare(Integer.parseInt(a.roll().trim()), Integer.parseInt(b.roll().trim()));
        } catch (NumberFormatException e) {
            return String.valueOf(a.roll()).compareTo(String.valueOf(b.roll()));
        }
    };

    private static String str(JsonObject o, String k) {
        return o != null && o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    // ----------------------------------------------------------------------
    // List (renderSeList + allStudents11)
    // ----------------------------------------------------------------------
    private void renderList() {
        Selection sel = currentSelection();
        updateGroupTitle(sel);
        listBox.getChildren().setAll(new ProgressIndicator());

        Bg.run(() -> Rtdb.get(Config.CLASS1112_DB_URL, "students"),
                tree -> showStudents(sel, tree),
                err -> listBox.getChildren().setAll(
                        Ui.muted("Could not load: " + err.getMessage())));
    }

    private void showStudents(Selection sel, JsonElement tree) {
        List<StudentRow> rows = new ArrayList<>();
        if (tree != null && tree.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : tree.getAsJsonObject().entrySet()) {
                JsonElement val = e.getValue();
                if (val == null || !val.isJsonObject()) continue;
                JsonObject node = val.getAsJsonObject();
                JsonElement detailsEl = node.get("details");
                if (detailsEl == null || !detailsEl.isJsonObject()) continue;
                JsonObject d = detailsEl.getAsJsonObject();

                String classLevel = str(d, "classLevel");
                String dept = str(d, "department");
                String roll = str(d, "roll");
                if (classLevel.isEmpty() || dept.isEmpty() || roll.isEmpty()) continue;

                // optionalI falls back to legacy optionalSubject; optionalII defaults to "No Optional II".
                String optI = str(d, "optionalI");
                if (optI.isEmpty()) optI = str(d, "optionalSubject");
                String optII = str(d, "optionalII");
                if (optII.isEmpty()) optII = "No Optional II";

                if (studentMatches(sel, classLevel, dept, optI, optII)) {
                    String name = str(d, "name");
                    rows.add(new StudentRow(roll, name.isEmpty() ? "No Name" : name));
                }
            }
        }
        rows.sort(ROLL_SORT);

        listBox.getChildren().clear();
        if (rows.isEmpty()) {
            listBox.getChildren().add(Ui.muted("No students for this group yet."));
            return;
        }
        for (StudentRow r : rows) {
            Label badge = new Label(r.roll());
            badge.getStyleClass().add("roll-badge");
            badge.setStyle("-fx-background-color:" + Config.PRIMARY + ";-fx-text-fill:white;"
                    + "-fx-font-weight:bold;-fx-padding:8 12;-fx-background-radius:100;"
                    + "-fx-min-width:40;-fx-alignment:center;");
            Label nm = new Label(r.name());
            nm.setStyle("-fx-font-weight:600;-fx-font-size:15px;");
            Label sub = Ui.muted("Roll Number: " + r.roll());
            VBox text = new VBox(2, nm, sub);
            HBox row = new HBox(12, badge, text);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("list-item");
            listBox.getChildren().add(row);
        }
    }

    private void updateGroupTitle(Selection sel) {
        String optionalText = "";
        if ("Education".equals(sel.dept())) {
            optionalText = " - " + sel.opt1();
        } else if ("Management".equals(sel.dept())) {
            optionalText = " - " + sel.opt1() + " / " + sel.opt2();
        }
        groupTitle.setText("Class " + sel.cls() + " - " + sel.dept() + optionalText);
    }

    // ----------------------------------------------------------------------
    // Save (saveStudent11 / saveStudentData)
    // ----------------------------------------------------------------------
    private void saveStudent() {
        if (saving) return;
        Selection sel = currentSelection();
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        String roll = rollField.getText() == null ? "" : rollField.getText().trim();

        if (name.isEmpty()) { err("Enter student name."); return; }
        if (roll.isEmpty()) { err("Enter roll number."); return; }

        // details map mirrors saveStudent11 (incl. legacy optionalSubject = optionalI).
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("name", name);
        details.put("roll", roll);
        details.put("classLevel", sel.cls());
        details.put("department", sel.dept());
        details.put("optionalI", sel.opt1());
        details.put("optionalII", sel.opt2());
        details.put("optionalSubject", sel.opt1());

        String path = "students/" + sel.cls() + "_" + roll + "/details";

        setSaving(true);
        Bg.run(() -> { Rtdb.put(Config.CLASS1112_DB_URL, path, details); return null; },
                v -> {
                    setSaving(false);
                    ok("Student saved.");
                    nameField.clear();
                    rollField.clear();
                    nameField.requestFocus();
                    renderList();
                },
                e -> {
                    setSaving(false);
                    err("Save failed: " + e.getMessage());
                });
    }

    private void setSaving(boolean s) {
        saving = s;
        nameField.setDisable(s);
        rollField.setDisable(s);
        classBox.setDisable(s);
        deptBox.setDisable(s);
        opt1Box.setDisable(s);
        opt2Box.setDisable(s);
        saveBtn.setDisable(s);
        saveBtn.setText(s ? "Saving..." : "Save Student");
    }

    private void ok(String t) { msg.setText(t); msg.getStyleClass().setAll("msg-ok"); }
    private void err(String t) { msg.setText(t); msg.getStyleClass().setAll("msg-error"); }
}