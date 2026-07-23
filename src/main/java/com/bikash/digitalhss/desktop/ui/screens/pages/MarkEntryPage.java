package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.Rtdb;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Toast;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.converter.DefaultStringConverter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Mark Entry (Class 11/12 ledger).
 *
 * Native JavaFX port of the Android {@code NewMarksEntryActivity} and the
 * website {@code toolMarkEntry11 / loadMe11 / renderMarkRows11 / saveMarks11}
 * flow (teacher.js). The website REST logic is the source of truth for data
 * access; the Android activity supplied labels and edge cases.
 *
 * Backend: Firebase RTDB at {@link Config#CLASS1112_DB_URL}
 *   - read  subjectSettings/{cls}/{dept}   (subject config)
 *   - read  students                        (details + existing marks)
 *   - write students  via Rtdb.patch with paths students/{key}/marks/{subjectKey}[/TH|/PR|/TOTAL]
 */
public class MarkEntryPage implements Page {

    // ----- academic structure (from website DEPTS / OPTIONALS) -----------------
    private static final String[] CLASSES = {"11", "12"};
    private static final String[] DEPTS = {"Education", "Management", "Technical"};
    private static final String ALL_STUDENTS = "All Students";

    // ----- selectors -----------------------------------------------------------
    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<String> deptBox = new ComboBox<>();
    private final ComboBox<String> opt1Box = new ComboBox<>();
    private final ComboBox<String> opt2Box = new ComboBox<>();
    private final Label opt1Lbl = Ui.muted("OPTIONAL");
    private final Label opt2Lbl = Ui.muted("OPTIONAL II");
    private final VBox opt1Wrap = new VBox(4, opt1Lbl, opt1Box);
    private final VBox opt2Wrap = new VBox(4, opt2Lbl, opt2Box);

    private final ComboBox<Subject> subjectBox = new ComboBox<>();
    private final CheckBox practicalCheck = new CheckBox("Practical");

    // ----- info / state --------------------------------------------------------
    private final Label info = Ui.muted("Pick a subject to enter marks.");
    private final VBox tableHost = new VBox();
    private final ProgressIndicator spinner = new ProgressIndicator();
    private final Button saveBtn = Ui.primary("Save Marks");

    private final TableView<MarkRow> table = new TableView<>();
    private final ObservableList<MarkRow> rows = FXCollections.observableArrayList();

    // loaded data for the current group selection
    private final List<Subject> subjects = new ArrayList<>();
    private final List<StudentRec> students = new ArrayList<>();

    private boolean suppressReload = false; // avoid cascade reloads while wiring selectors

    @Override
    public String title() {
        return "Mark Entry";
    }

    @Override
    public String icon() {
        return "mark-entry";
    }

    @Override
    public Node build() {
        VBox root = Ui.vbox(16, Ui.h2(title()));

        // --- selector card -----------------------------------------------------
        classBox.getItems().setAll(CLASSES);
        classBox.getSelectionModel().selectFirst();
        deptBox.getItems().setAll(DEPTS);
        deptBox.getSelectionModel().selectFirst();

        VBox classWrap = new VBox(4, Ui.muted("CLASS"), classBox);
        VBox deptWrap = new VBox(4, Ui.muted("DEPARTMENT"), deptBox);
        Ui.hgrow(classBox);
        Ui.hgrow(deptBox);
        Ui.hgrow(opt1Box);
        Ui.hgrow(opt2Box);
        classBox.setMaxWidth(Double.MAX_VALUE);
        deptBox.setMaxWidth(Double.MAX_VALUE);
        opt1Box.setMaxWidth(Double.MAX_VALUE);
        opt2Box.setMaxWidth(Double.MAX_VALUE);

        HBox topRow = Ui.hbox(12, classWrap, deptWrap);
        HBox.setHgrow(classWrap, Priority.ALWAYS);
        HBox.setHgrow(deptWrap, Priority.ALWAYS);

        HBox optRow = Ui.hbox(12, opt1Wrap, opt2Wrap);
        HBox.setHgrow(opt1Wrap, Priority.ALWAYS);
        HBox.setHgrow(opt2Wrap, Priority.ALWAYS);

        VBox selCard = Ui.card(topRow, optRow);

        // --- subject + practical card -----------------------------------------
        subjectBox.setMaxWidth(Double.MAX_VALUE);
        subjectBox.setPromptText("Select group first");
        VBox subjWrap = new VBox(4, Ui.muted("SUBJECT"), subjectBox);
        HBox.setHgrow(subjWrap, Priority.ALWAYS);

        HBox subjRow = Ui.hbox(12, subjWrap, practicalCheck);
        subjRow.setAlignment(Pos.BOTTOM_LEFT);
        VBox subjCard = Ui.card(subjRow, info);

        // --- table -------------------------------------------------------------
        buildTable();
        spinner.setVisible(false);
        spinner.setMaxSize(42, 42);
        Region spacer = Ui.grow();
        HBox saveBar = Ui.hbox(12, spinner, spacer, saveBtn);
        saveBar.setAlignment(Pos.CENTER_LEFT);
        saveBtn.setDisable(true);

        tableHost.getChildren().setAll(Ui.muted("Pick a subject to enter marks."));
        VBox tableCard = Ui.card(tableHost, saveBar);
        VBox.setVgrow(tableCard, Priority.ALWAYS);

        root.getChildren().addAll(selCard, subjCard, tableCard);
        VBox.setVgrow(root, Priority.ALWAYS);

        // --- wiring ------------------------------------------------------------
        classBox.valueProperty().addListener((o, a, b) -> { if (!suppressReload) loadGroup(); });
        deptBox.valueProperty().addListener((o, a, b) -> refreshOptionals());
        opt1Box.valueProperty().addListener((o, a, b) -> { if (!suppressReload) loadGroup(); });
        opt2Box.valueProperty().addListener((o, a, b) -> { if (!suppressReload) loadGroup(); });

        subjectBox.valueProperty().addListener((o, a, b) -> renderRows());
        practicalCheck.selectedProperty().addListener((o, a, b) -> renderRows());
        saveBtn.setOnAction(e -> save());

        refreshOptionals(); // sets up optional selectors AND triggers first loadGroup()

        return root;
    }

    private void buildTable() {
        table.setItems(rows);
        table.setEditable(true);
        table.setPlaceholder(Ui.muted("No students."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<MarkRow, String> rollCol = new TableColumn<>("Roll");
        rollCol.setCellValueFactory(c -> c.getValue().roll);
        rollCol.setEditable(false);
        rollCol.setMaxWidth(90);
        rollCol.setMinWidth(60);

        TableColumn<MarkRow, String> nameCol = new TableColumn<>("Name");
        nameCol.setCellValueFactory(c -> c.getValue().name);
        nameCol.setEditable(false);

        TableColumn<MarkRow, String> thCol = new TableColumn<>("Theory");
        thCol.setCellValueFactory(c -> c.getValue().theory);
        thCol.setCellFactory(TextFieldTableCell.forTableColumn(new DefaultStringConverter()));
        thCol.setOnEditCommit(ev -> ev.getRowValue().theory.set(clampDigits(ev.getNewValue(), currentTheoryFull())));
        thCol.setMaxWidth(120);

        TableColumn<MarkRow, String> prCol = new TableColumn<>("Practical");
        prCol.setCellValueFactory(c -> c.getValue().practical);
        prCol.setCellFactory(TextFieldTableCell.forTableColumn(new DefaultStringConverter()));
        prCol.setOnEditCommit(ev -> ev.getRowValue().practical.set(clampDigits(ev.getNewValue(), currentPracticalFull())));
        prCol.setMaxWidth(120);
        prCol.visibleProperty().bind(practicalCheck.selectedProperty());

        table.getColumns().setAll(java.util.List.of(rollCol, nameCol, thCol, prCol));
    }

    // ---------------------------------------------------------------------------
    // Optional selector handling (mirror wireDeptSelector / OPTIONALS)
    // ---------------------------------------------------------------------------
    private void refreshOptionals() {
        suppressReload = true;
        String dept = deptBox.getValue();
        List<String> one = new ArrayList<>();
        List<String> two = new ArrayList<>();
        boolean showOne = false, showTwo = false;

        if ("Education".equals(dept)) {
            showOne = true;
            opt1Lbl.setText("OPTIONAL");
            one.add(ALL_STUDENTS);
            one.add("M.Eng");
            one.add("M.Nep");
            one.add("M.Math");
        } else if ("Management".equals(dept)) {
            showOne = true;
            showTwo = true;
            opt1Lbl.setText("OPTIONAL I");
            one.add(ALL_STUDENTS);
            one.add("C.Social");
            one.add("C.Math");
            two.add(ALL_STUDENTS);
            two.add("B.Std");
            two.add("Comp.Sci");
        }
        // Technical: no optionals

        opt1Wrap.setVisible(showOne);
        opt1Wrap.setManaged(showOne);
        opt2Wrap.setVisible(showTwo);
        opt2Wrap.setManaged(showTwo);

        opt1Box.getItems().setAll(one);
        opt2Box.getItems().setAll(two);
        if (showOne) opt1Box.getSelectionModel().selectFirst();
        if (showTwo) opt2Box.getSelectionModel().selectFirst();

        suppressReload = false;
        loadGroup();
    }

    private Selection currentSelection() {
        String dept = deptBox.getValue();
        String cls = classBox.getValue();
        String o1, o2;
        if ("Education".equals(dept)) {
            o1 = opt1Box.getValue() != null ? opt1Box.getValue() : ALL_STUDENTS;
            o2 = "No Optional II";
        } else if ("Management".equals(dept)) {
            o1 = opt1Box.getValue() != null ? opt1Box.getValue() : ALL_STUDENTS;
            o2 = opt2Box.getValue() != null ? opt2Box.getValue() : ALL_STUDENTS;
        } else {
            o1 = "No Optional Subject";
            o2 = "No Optional II";
        }
        return new Selection(cls, dept, o1, o2);
    }

    // ---------------------------------------------------------------------------
    // Load subjects + students for the current group (mirror loadMe11)
    // ---------------------------------------------------------------------------
    private void loadGroup() {
        final Selection sel = currentSelection();
        if (sel.cls == null || sel.dept == null) return;

        subjects.clear();
        students.clear();
        subjectBox.getItems().clear();
        subjectBox.setValue(null);
        rows.clear();
        saveBtn.setDisable(true);
        info.setText("Loading subjects and students...");
        tableHost.getChildren().setAll(loadingBox());

        Bg.run(() -> {
            // subjectSettings/{cls}/{dept}
            JsonElement ssEl = Rtdb.get(Config.CLASS1112_DB_URL,
                    "subjectSettings/" + sel.cls + "/" + sel.dept);
            List<Subject> loadedSubjects = new ArrayList<>();
            if (ssEl != null && ssEl.isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : ssEl.getAsJsonObject().entrySet()) {
                    JsonObject o = e.getValue() != null && e.getValue().isJsonObject()
                            ? e.getValue().getAsJsonObject() : new JsonObject();
                    loadedSubjects.add(readSubjectSetting(e.getKey(), o));
                }
            }
            loadedSubjects.sort((a, b) -> a.name.compareToIgnoreCase(b.name));

            // students node (whole tree, then filter — mirror allStudents11)
            JsonElement stuEl = Rtdb.get(Config.CLASS1112_DB_URL, "students");
            List<StudentRec> loadedStudents = new ArrayList<>();
            if (stuEl != null && stuEl.isJsonObject()) {
                for (Map.Entry<String, JsonElement> e : stuEl.getAsJsonObject().entrySet()) {
                    if (e.getValue() == null || !e.getValue().isJsonObject()) continue;
                    JsonObject node = e.getValue().getAsJsonObject();
                    StudentRec rec = StudentRec.from(e.getKey(), node);
                    if (studentMatches11(rec, sel)) loadedStudents.add(rec);
                }
            }
            loadedStudents.sort(MarkEntryPage::rollSort);

            return new GroupData(loadedSubjects, loadedStudents);
        }, data -> {
            subjects.clear();
            subjects.addAll(data.subjects);
            students.clear();
            students.addAll(data.students);

            subjectBox.getItems().setAll(subjects);
            if (subjects.isEmpty()) {
                info.setText("No subjects configured for Class " + sel.cls + " " + sel.dept + ".");
                tableHost.getChildren().setAll(Ui.muted("No subjects configured."));
            } else if (students.isEmpty()) {
                info.setText("No students in this group.");
                tableHost.getChildren().setAll(Ui.muted("No students in this group."));
            } else {
                info.setText("Select a subject above. " + students.size() + " students in this group.");
                tableHost.getChildren().setAll(Ui.muted("Select a subject above. "
                        + students.size() + " students in this group."));
            }
            saveBtn.setDisable(true);
        }, err -> {
            info.setText("Could not load: " + err.getMessage());
            tableHost.getChildren().setAll(Ui.muted("Could not load: " + err.getMessage()));
        });
    }

    // ---------------------------------------------------------------------------
    // Render editable rows for the selected subject (mirror renderMarkRows11)
    // ---------------------------------------------------------------------------
    private void renderRows() {
        Subject subj = subjectBox.getValue();
        rows.clear();
        if (subj == null) {
            saveBtn.setDisable(true);
            info.setText("Select a subject.");
            tableHost.getChildren().setAll(Ui.muted("Select a subject."));
            return;
        }

        boolean practical = practicalCheck.isSelected() && subj.prFull > 0;
        if (practicalCheck.isSelected() && subj.prFull <= 0) {
            // subject has no practical component — keep checkbox visually but no PR column data
            practical = false;
        }

        for (StudentRec s : students) {
            String th = "";
            String pr = "";
            JsonElement v = s.marks != null && s.marks.has(subj.key) ? s.marks.get(subj.key) : null;
            if (v != null && !v.isJsonNull()) {
                if (v.isJsonObject()) {
                    JsonObject mo = v.getAsJsonObject();
                    th = jsonNum(mo, "TH");
                    pr = jsonNum(mo, "PR");
                } else {
                    th = v.getAsString();
                }
            }
            rows.add(new MarkRow(s.key, s.roll, s.name, th, pr));
        }

        info.setText("Subject: " + subj.name + " · TH full " + subj.thFull
                + (practical ? " · PR full " + subj.prFull : "")
                + " · " + students.size() + " students");

        tableHost.getChildren().setAll(table);
        VBox.setVgrow(table, Priority.ALWAYS);
        table.refresh();
        saveBtn.setDisable(rows.isEmpty());
    }

    // ---------------------------------------------------------------------------
    // Save (mirror saveMarks11 EXACTLY)
    // ---------------------------------------------------------------------------
    private void save() {
        final Subject subj = subjectBox.getValue();
        if (subj == null) {
            Ui.error("Mark Entry", "Select a subject first.");
            return;
        }
        if (rows.isEmpty()) {
            Ui.error("Mark Entry", "No students loaded.");
            return;
        }
        final boolean practical = practicalCheck.isSelected() && subj.prFull > 0;

        // Build the same update map structure as saveMarks11:
        //   key/marks/{subjectKey}              = th            (no practical)
        //   key/marks/{subjectKey}/TH, /PR, /TOTAL              (practical)
        final Map<String, Object> updates = new LinkedHashMap<>();
        for (MarkRow r : rows) {
            int th = clampInt(r.theory.get(), subj.thFull);
            if (practical) {
                int pr = clampInt(r.practical.get(), subj.prFull);
                updates.put(r.key + "/marks/" + subj.key + "/TH", th);
                updates.put(r.key + "/marks/" + subj.key + "/PR", pr);
                updates.put(r.key + "/marks/" + subj.key + "/TOTAL", th + pr);
            } else {
                updates.put(r.key + "/marks/" + subj.key, th);
            }
        }

        setBusy(true);
        info.setText("Saving marks...");
        Bg.run(() -> {
            Rtdb.patch(Config.CLASS1112_DB_URL, "students", updates);
            return null;
        }, ok -> {
            setBusy(false);
            info.setText("Marks saved for " + subj.name + ".");
            Toast.success("Marks saved for " + subj.name + ".");
            // refresh local cache so the grid reflects the saved values on subject re-render
            applySavedToCache(subj, practical);
        }, err -> {
            setBusy(false);
            info.setText("Save failed. Please try again.");
            Ui.error("Mark Entry", "Save failed: " + err.getMessage());
        });
    }

    private void applySavedToCache(Subject subj, boolean practical) {
        // Keep in-memory student.marks consistent with what we just wrote so that
        // toggling subjects/practical re-shows the saved values without a reload.
        java.util.Map<String, MarkRow> byKey = new java.util.HashMap<>();
        for (MarkRow r : rows) byKey.put(r.key, r);
        for (StudentRec s : students) {
            MarkRow r = byKey.get(s.key);
            if (r == null) continue;
            if (s.marks == null) s.marks = new JsonObject();
            int th = clampInt(r.theory.get(), subj.thFull);
            if (practical) {
                int pr = clampInt(r.practical.get(), subj.prFull);
                JsonObject mo = new JsonObject();
                mo.addProperty("TH", th);
                mo.addProperty("PR", pr);
                mo.addProperty("TOTAL", th + pr);
                s.marks.add(subj.key, mo);
            } else {
                s.marks.addProperty(subj.key, th);
            }
        }
    }

    private void setBusy(boolean busy) {
        spinner.setVisible(busy);
        saveBtn.setDisable(busy || rows.isEmpty());
        saveBtn.setText(busy ? "Saving..." : "Save Marks");
        classBox.setDisable(busy);
        deptBox.setDisable(busy);
        opt1Box.setDisable(busy);
        opt2Box.setDisable(busy);
        subjectBox.setDisable(busy);
    }

    // ---------------------------------------------------------------------------
    // Filtering (mirror studentMatches11)
    // ---------------------------------------------------------------------------
    private static boolean studentMatches11(StudentRec stu, Selection sel) {
        if (!equalsSafe(stu.classLevel, sel.cls) || !equalsSafe(stu.department, sel.dept)) return false;
        if ("Technical".equals(sel.dept)) return true;
        String oi = !isBlank(stu.optionalI) ? stu.optionalI
                : (!isBlank(stu.optionalSubject) ? stu.optionalSubject : "");
        if ("Education".equals(sel.dept)) {
            return ALL_STUDENTS.equals(sel.opt1) || same11(oi, sel.opt1);
        }
        String oii = stu.optionalII != null ? stu.optionalII : "";
        boolean firstOk = ALL_STUDENTS.equals(sel.opt1) || same11(oi, sel.opt1);
        boolean secondOk = ALL_STUDENTS.equals(sel.opt2) || same11(oii, sel.opt2);
        return firstOk && secondOk;
    }

    // ---------------------------------------------------------------------------
    // Subject settings parsing (mirror readSubjectSetting / settingInt)
    // ---------------------------------------------------------------------------
    private static Subject readSubjectSetting(String key, JsonObject o) {
        int total = settingInt(o, new String[]{"totalFullMark", "totalFull", "fullMarks", "FM"}, 100);
        int thFull = settingInt(o, new String[]{"theoryFullMark", "THFullMark", "thFullMark", "theoryFull", "TH"},
                Math.min(75, total));
        int prFull = settingInt(o, new String[]{"practicalFullMark", "PRFullMark", "prFullMark", "practicalFull", "PR"}, -1);
        if (prFull < 0) prFull = Math.max(0, total - thFull);
        int thPass = settingInt(o, new String[]{"theoryPassMark", "THPassMark", "thPassMark"},
                (int) Math.ceil(thFull * 0.36));
        int prPass = settingInt(o, new String[]{"practicalPassMark", "PRPassMark", "prPassMark"},
                (int) Math.ceil(prFull * 0.36));

        String name = optString(o, "subjectName");
        if (isBlank(name)) name = keyToName(key);
        return new Subject(key, name, thFull, prFull, thPass, prPass);
    }

    private static int settingInt(JsonObject o, String[] keys, int def) {
        if (o == null) return def;
        for (String k : keys) {
            if (o.has(k) && !o.get(k).isJsonNull()) {
                String s = o.get(k).getAsString();
                if (s != null && !s.trim().isEmpty()) {
                    try {
                        double n = Double.parseDouble(s.trim().replace(",", ""));
                        return (int) Math.round(n);
                    } catch (NumberFormatException ignored) {
                        // not a number, keep scanning
                    }
                }
            }
        }
        return def;
    }

    private static String keyToName(String k) {
        if (k == null) return "";
        switch (k) {
            case "C_Eng": return "C.Eng";
            case "C_English": return "C.English";
            case "C_Nepali": return "C.Nepali";
            case "C_Social": return "C.Social";
            case "C_Math": return "C.Math";
            case "C_Maths": return "C.Maths";
            case "E_Dev": return "E.Dev";
            case "Intl_Peda": return "Intl.Peda";
            case "M_Eng": return "M.Eng";
            case "M_Nep": return "M.Nep";
            case "M_Math": return "M.Math";
            case "B_Std": return "B.Std";
            case "Comp_Sci": return "Comp.Sci";
            default: return k.replace("_", ".");
        }
    }

    // ---------------------------------------------------------------------------
    // small helpers
    // ---------------------------------------------------------------------------
    private static String norm11(String s) {
        if (s == null) return "";
        return s.toLowerCase().replaceAll("[.\\s_\\-+]", "");
    }

    private static boolean same11(String a, String b) {
        return norm11(a).equals(norm11(b));
    }

    private static boolean equalsSafe(String a, String b) {
        return a == null ? b == null : a.equals(b);
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private static int rollSort(StudentRec a, StudentRec b) {
        Integer x = parseRoll(a.roll), y = parseRoll(b.roll);
        if (x == null || y == null) {
            return String.valueOf(a.roll).compareTo(String.valueOf(b.roll));
        }
        return Integer.compare(x, y);
    }

    private static Integer parseRoll(String r) {
        if (r == null) return null;
        try {
            return Integer.parseInt(r.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String optString(JsonObject o, String k) {
        return o != null && o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static String jsonNum(JsonObject o, String k) {
        if (o == null || !o.has(k) || o.get(k).isJsonNull()) return "";
        return o.get(k).getAsString();
    }

    private int currentTheoryFull() {
        Subject s = subjectBox.getValue();
        return s != null ? s.thFull : 100;
    }

    private int currentPracticalFull() {
        Subject s = subjectBox.getValue();
        return s != null ? s.prFull : 100;
    }

    /** Parse, clamp to [0, full], and return the canonical string (or "" if blank/invalid). */
    private static String clampDigits(String raw, int full) {
        if (raw == null) return "";
        String t = raw.trim();
        if (t.isEmpty()) return "";
        try {
            int v = (int) Math.round(Double.parseDouble(t.replace(",", "")));
            if (v < 0) v = 0;
            if (v > full) v = full;
            return String.valueOf(v);
        } catch (NumberFormatException e) {
            return "";
        }
    }

    /** Parse, clamp to [0, full], default 0 when blank (matches saveMarks11). */
    private static int clampInt(String raw, int full) {
        if (raw == null || raw.trim().isEmpty()) return 0;
        try {
            int v = (int) Math.round(Double.parseDouble(raw.trim().replace(",", "")));
            if (v < 0) v = 0;
            if (v > full) v = full;
            return v;
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private VBox loadingBox() {
        ProgressIndicator pi = new ProgressIndicator();
        pi.setMaxSize(42, 42);
        VBox box = Ui.vbox(8, pi, Ui.muted("Loading…"));
        box.setAlignment(Pos.CENTER);
        return box;
    }

    // ---------------------------------------------------------------------------
    // data holders
    // ---------------------------------------------------------------------------
    private static final class Selection {
        final String cls, dept, opt1, opt2;
        Selection(String cls, String dept, String opt1, String opt2) {
            this.cls = cls;
            this.dept = dept;
            this.opt1 = opt1;
            this.opt2 = opt2;
        }
    }

    private static final class Subject {
        final String key, name;
        final int thFull, prFull, thPass, prPass;
        Subject(String key, String name, int thFull, int prFull, int thPass, int prPass) {
            this.key = key;
            this.name = name;
            this.thFull = thFull;
            this.prFull = prFull;
            this.thPass = thPass;
            this.prPass = prPass;
        }
        @Override
        public String toString() {
            return name + " (TH " + thFull + (prFull > 0 ? " / PR " + prFull : "") + ")";
        }
    }

    private static final class StudentRec {
        final String key;
        String roll, name, classLevel, department, optionalI, optionalII, optionalSubject;
        JsonObject marks;

        StudentRec(String key) {
            this.key = key;
        }

        static StudentRec from(String key, JsonObject node) {
            StudentRec r = new StudentRec(key);
            JsonObject details = node.has("details") && node.get("details").isJsonObject()
                    ? node.getAsJsonObject("details") : new JsonObject();
            r.roll = optString(details, "roll");
            r.name = optString(details, "name");
            if (isBlank(r.name)) r.name = "No Name";
            r.classLevel = optString(details, "classLevel");
            r.department = optString(details, "department");
            r.optionalI = optString(details, "optionalI");
            r.optionalII = optString(details, "optionalII");
            r.optionalSubject = optString(details, "optionalSubject");
            r.marks = node.has("marks") && node.get("marks").isJsonObject()
                    ? node.getAsJsonObject("marks") : new JsonObject();
            return r;
        }
    }

    private static final class GroupData {
        final List<Subject> subjects;
        final List<StudentRec> students;
        GroupData(List<Subject> subjects, List<StudentRec> students) {
            this.subjects = subjects;
            this.students = students;
        }
    }

    public static final class MarkRow {
        final String key;
        final StringProperty roll;
        final StringProperty name;
        final StringProperty theory;
        final StringProperty practical;

        MarkRow(String key, String roll, String name, String theory, String practical) {
            this.key = key;
            this.roll = new SimpleStringProperty(roll);
            this.name = new SimpleStringProperty(name);
            this.theory = new SimpleStringProperty(theory == null ? "" : theory);
            this.practical = new SimpleStringProperty(practical == null ? "" : practical);
        }

        public StringProperty rollProperty() { return roll; }
        public StringProperty nameProperty() { return name; }
        public StringProperty theoryProperty() { return theory; }
        public StringProperty practicalProperty() { return practical; }
    }

    // Keep the FX-thread import referenced so the file compiles cleanly even if
    // a future edit needs an explicit Platform.runLater (Bg already marshals).
    @SuppressWarnings("unused")
    private static void onFx(Runnable r) {
        if (Platform.isFxApplicationThread()) r.run();
        else Platform.runLater(r);
    }
}
