package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.Rtdb;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Toast;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.bikash.digitalhss.desktop.util.ExportFiles;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Record View — Class 11/12 result ledger. Native port of the Android
 * {@code NewLedgerResultActivity} and the website's {@code toolRecordView11}
 * tool (the {@code rv*} family of helpers in js/teacher.js).
 *
 * <p>Pick class + department (+ optional subjects), read students and
 * subjectSettings from the CLASS1112 Firebase RTDB, and build a per-subject
 * ledger table with theory/practical marks, letter grades, grand total, FGPA,
 * rank and pass/fail status. The {@code rv*} computation is ported faithfully
 * into the private helper methods below.</p>
 */
public class RecordViewPage implements Page {

    // NEB minimum pass: 35% in each evaluated component.
    private static final double NEB_MIN_PASS_PERCENT = 0.35;
    private static final String ALL = "All";

    /** When non-null the class selector is hidden and this value is used. */
    private final String forcedClass;

    private static final String[] DEPTS =
            {"Education + Management", "Education", "Management", "Technical"};

    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<String> deptBox = new ComboBox<>();
    private final ComboBox<String> opt1Box = new ComboBox<>();
    private final ComboBox<String> opt2Box = new ComboBox<>();
    private final Label opt1Label = Ui.muted("Optional");
    private final Label opt2Label = Ui.muted("Optional II");
    private final HBox opt1Wrap = Ui.hbox(6, opt1Label, opt1Box);
    private final HBox opt2Wrap = Ui.hbox(6, opt2Label, opt2Box);
    private final CheckBox practicalSwitch = new CheckBox("Show Practical (TH/PR)");
    private final Button pdfButton = Ui.primary("Download PDF");
    private final Button excelButton = Ui.outlined("Export Excel");

    private final VBox area = new VBox(12);

    // Cached snapshot of the last successful load, reused when the TH/PR toggle flips.
    private RvCache cache;
    private List<String> exportHeaders = List.of();
    private List<List<String>> exportRows = List.of();
    private String exportTitle = "";
    private boolean updatingOptionals = false;

    public RecordViewPage() { this.forcedClass = null; }
    /** Open already filtered to a specific class (hides the class selector). */
    public RecordViewPage(String forcedClass) { this.forcedClass = forcedClass; }

    @Override public String title() {
        return forcedClass != null ? "Class " + forcedClass + " Results" : "Record View";
    }
    @Override public String icon() { return "record-view"; }

    @Override
    public Node build() {
        classBox.setItems(FXCollections.observableArrayList("11", "12"));
        classBox.setValue(forcedClass != null ? forcedClass : "11");
        classBox.setPrefWidth(110);
        if (forcedClass != null) {
            classBox.setVisible(false);
            classBox.setManaged(false);
        }

        deptBox.setItems(FXCollections.observableArrayList(DEPTS));
        deptBox.setValue(DEPTS[0]);
        deptBox.setPrefWidth(220);

        opt1Box.setPrefWidth(160);
        opt2Box.setPrefWidth(160);

        classBox.setOnAction(e -> load());
        deptBox.setOnAction(e -> refreshOptionals());
        opt1Box.setOnAction(e -> { if (!updatingOptionals) load(); });
        opt2Box.setOnAction(e -> { if (!updatingOptionals) load(); });
        practicalSwitch.setOnAction(e -> { if (cache != null) render(); });
        pdfButton.setDisable(true);
        excelButton.setDisable(true);
        pdfButton.setOnAction(e -> exportPdf());
        excelButton.setOnAction(e -> exportExcel());

        HBox row1 = Ui.hbox(16,
                Ui.muted("Class"), classBox,
                Ui.muted("Department"), deptBox);
        HBox row2 = Ui.hbox(16, opt1Wrap, opt2Wrap);
        row2.setAlignment(Pos.CENTER_LEFT);
        HBox row3 = Ui.hbox(10, practicalSwitch, pdfButton, excelButton);

        VBox selector = Ui.card(row1, row2, row3);

        area.getChildren().setAll(Ui.muted("Choose class & department to view the ledger."));

        VBox root = new VBox(16, Ui.h2(title()), selector, area);
        refreshOptionals();
        return root;
    }

    // ───────────────────────── Optional selectors ─────────────────────────

    private void refreshOptionals() {
        updatingOptionals = true;
        String d = deptBox.getValue();
        if ("Education".equals(d)) {
            opt1Label.setText("Optional");
            opt1Box.setItems(FXCollections.observableArrayList(ALL, "M.Eng", "M.Nep", "M.Math"));
            opt1Box.setValue(ALL);
            setVisible(opt1Wrap, true);
            setVisible(opt2Wrap, false);
        } else if ("Management".equals(d)) {
            opt1Label.setText("Optional I");
            opt1Box.setItems(FXCollections.observableArrayList(ALL, "C.Social", "C.Math"));
            opt1Box.setValue(ALL);
            setVisible(opt1Wrap, true);
            opt2Label.setText("Optional II");
            opt2Box.setItems(FXCollections.observableArrayList(ALL, "B.Std", "Comp.Sci"));
            opt2Box.setValue(ALL);
            setVisible(opt2Wrap, true);
        } else if ("Education + Management".equals(d)) {
            opt1Label.setText("Optional I");
            opt1Box.setItems(FXCollections.observableArrayList(ALL));
            opt1Box.setValue(ALL);
            setVisible(opt1Wrap, true);
            opt2Label.setText("Optional II");
            opt2Box.setItems(FXCollections.observableArrayList(ALL));
            opt2Box.setValue(ALL);
            setVisible(opt2Wrap, true);
        } else { // Technical
            setVisible(opt1Wrap, false);
            setVisible(opt2Wrap, false);
        }
        updatingOptionals = false;
        load();
    }

    private static void setVisible(Node n, boolean visible) {
        n.setVisible(visible);
        n.setManaged(visible);
    }

    private Sel currentSel() {
        Sel sel = new Sel();
        sel.cls = classBox.getValue() == null ? "11" : classBox.getValue();
        sel.dept = deptBox.getValue() == null ? DEPTS[0] : deptBox.getValue();
        if ("Technical".equals(sel.dept)) {
            sel.optI = "No Optional Subject";
            sel.optII = "No Optional II";
        } else {
            sel.optI = opt1Wrap.isVisible() ? opt1Box.getValue() : ALL;
            sel.optII = opt2Wrap.isVisible() ? opt2Box.getValue() : "No Optional II";
            if (sel.optI == null) sel.optI = ALL;
            if (sel.optII == null) sel.optII = "No Optional II";
        }
        return sel;
    }

    // ───────────────────────── Load ledger ─────────────────────────

    private void load() {
        final Sel sel = currentSel();
        clearExport();
        area.getChildren().setAll(new ProgressIndicator());

        Bg.run(() -> buildCache(sel),
                c -> { cache = c; render(); },
                err -> area.getChildren().setAll(
                        Ui.muted("Could not build ledger: " + err.getMessage())));
    }

    private RvCache buildCache(Sel sel) {
        List<String> depts = "Education + Management".equals(sel.dept)
                ? List.of("Education", "Management")
                : List.of(sel.dept);

        // Build columns from subjectSettings.
        LinkedHashMap<String, RvColumn> colMap = new LinkedHashMap<>();
        for (String d : depts) {
            JsonElement settingsTree = Rtdb.get(Config.CLASS1112_DB_URL,
                    "subjectSettings/" + sel.cls + "/" + d);
            JsonObject settings = (settingsTree != null && settingsTree.isJsonObject())
                    ? settingsTree.getAsJsonObject() : new JsonObject();

            for (String name : subjectOrder(d, sel.cls)) {
                if (!"Education + Management".equals(sel.dept)) {
                    if (d.equals("Education") && !sel.optI.equals(ALL)
                            && isEduOpt(name) && !same(name, sel.optI)) continue;
                    if (d.equals("Management")
                            && !showMgmt(name, sel.optI, sel.optII)) continue;
                }
                String key = fbKey(name);
                JsonObject o = (settings.has(key) && settings.get(key).isJsonObject())
                        ? settings.getAsJsonObject(key) : new JsonObject();
                RvSubject subj = subjectFrom(key, name, d, o);
                String title = "Education + Management".equals(sel.dept)
                        ? mergedGroup(name, sel.cls) : name;
                RvColumn col = colMap.computeIfAbsent(title, RvColumn::new);
                boolean exists = false;
                for (RvSubject x : col.subjects) {
                    if (x.key.equals(subj.key) && x.dept.equals(subj.dept)) { exists = true; break; }
                }
                if (!exists) col.subjects.add(subj);
            }
        }
        List<RvColumn> cols = new ArrayList<>(colMap.values());
        cols.sort((a, b) -> {
            int ia = priority(a.title, sel.cls), ib = priority(b.title, sel.cls);
            return ia != ib ? Integer.compare(ia, ib) : a.title.compareToIgnoreCase(b.title);
        });

        // Load + filter students.
        List<RvStudent> all = allStudents();
        List<RvStudent> students = new ArrayList<>();
        for (RvStudent s : all) {
            boolean classOk = sel.cls.equals(s.classLevel);
            boolean deptOk = "Education + Management".equals(sel.dept)
                    ? ("Education".equals(s.department) || "Management".equals(s.department))
                    : sel.dept.equals(s.department);
            String oI = firstNonEmpty(s.optionalI, s.optionalSubject, "No Optional Subject");
            String oII = isEmpty(s.optionalII) ? "No Optional II" : s.optionalII;
            if ("Education".equals(s.department) && !isEduOpt(oI)) {
                oI = detectEduOptional(s.marks);
            }
            if (classOk && deptOk
                    && studentOptionalOk(s.department, oI, oII, sel.dept, sel.optI, sel.optII)) {
                students.add(s);
            }
        }
        students.sort((a, b) -> {
            try { return Integer.compare(Integer.parseInt(a.roll), Integer.parseInt(b.roll)); }
            catch (Exception e) { return safe(a.roll).compareTo(safe(b.roll)); }
        });

        RvCache c = new RvCache();
        c.sel = sel;
        c.cols = cols;
        c.students = students;
        return c;
    }

    // ───────────────────────── Render ─────────────────────────

    private void render() {
        RvCache c = cache;
        if (c == null) return;
        Sel sel = c.sel;
        boolean practical = practicalSwitch.isSelected();

        if (c.students.isEmpty()) {
            clearExport();
            area.getChildren().setAll(Ui.card(
                    Ui.h2("Class " + sel.cls + " · " + sel.dept),
                    Ui.muted("No students in this group.")));
            return;
        }

        // Compute one Result per student.
        List<RvResult> results = new ArrayList<>();
        for (RvStudent s : c.students) {
            String oI = firstNonEmpty(s.optionalI, s.optionalSubject, "No Optional Subject");
            String oII = isEmpty(s.optionalII) ? "No Optional II" : s.optionalII;
            if ("Education".equals(s.department) && !isEduOpt(oI)) {
                oI = detectEduOptional(s.marks);
            }
            RvResult r = new RvResult();
            r.roll = s.roll;
            r.name = isEmpty(s.name) ? "No Name" : s.name;
            int total = 0;
            double wGp = 0, cr = 0;
            boolean pass = true;
            for (RvColumn col : c.cols) {
                RvSubject subj = findStudentSubject(col, s.department, oI, oII);
                if (subj == null) { r.cells.put(col.title, null); continue; }
                RvMark md = studentMark(s.marks, subj, practical);
                RvCell cell = new RvCell();
                cell.md = md;
                cell.subj = subj;
                r.cells.put(col.title, cell);
                total += md.total;
                if (!md.passed) pass = false;
                if (practical) {
                    cr += subj.thCr + subj.prCr;
                    wGp += "Technical".equals(s.department)
                            ? gp(subj.totalFull > 0 ? md.total * 100.0 / subj.totalFull : 0) * (subj.thCr + subj.prCr)
                            : md.thGP * subj.thCr + md.prGP * subj.prCr;
                }
            }
            r.total = total;
            r.pass = pass;
            r.fgpa = (!practical || !pass || cr == 0) ? 0.0 : wGp / cr;
            results.add(r);
        }

        // Rank among passed, by FGPA then grand total.
        List<RvResult> passed = new ArrayList<>();
        for (RvResult r : results) if (r.pass) passed.add(r);
        passed.sort((a, b) -> {
            int cmp = Double.compare(b.fgpa, a.fgpa);
            return cmp != 0 ? cmp : Integer.compare(b.total, a.total);
        });
        for (RvResult r : results) r.rank = -1;
        int rank = 1;
        for (RvResult r : passed) r.rank = rank++;

        // Build table rows (flat string maps keyed by generated column id).
        TableView<Map<String, String>> table = new TableView<>();
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        addCol(table, "Roll · Name", "name", 200, false);
        for (int ci = 0; ci < c.cols.size(); ci++) {
            RvColumn col = c.cols.get(ci);
            addCol(table, col.title + "\nSubject", "c" + ci + "_subj", 110, false);
            addCol(table, col.title + "\nTH", "c" + ci + "_th", 64, true);
            if (practical) {
                addCol(table, col.title + "\nPR", "c" + ci + "_pr", 64, true);
                addCol(table, col.title + "\nTot", "c" + ci + "_tot", 64, true);
            }
            addCol(table, col.title + "\nStatus", "c" + ci + "_st", 70, true);
        }
        addCol(table, "Grand\nTotal", "grand", 80, true);
        addCol(table, practical ? "FGPA" : "FGPA\n(N/A)", "fgpa", 80, true);
        addCol(table, "Rank", "rank", 60, true);
        addCol(table, "Status", "status", 70, true);

        List<Map<String, String>> rows = new ArrayList<>();
        List<String> headers = new ArrayList<>();
        List<List<String>> export = new ArrayList<>();
        headers.add("Roll");
        headers.add("Student Name");
        for (RvColumn col : c.cols) {
            headers.add(col.title + " Subject");
            headers.add(col.title + " TH");
            if (practical) {
                headers.add(col.title + " PR");
                headers.add(col.title + " Total");
            }
            headers.add(col.title + " Status");
        }
        headers.add("Grand Total");
        headers.add(practical ? "FGPA" : "FGPA (N/A)");
        headers.add("Rank");
        headers.add("Status");

        for (RvResult r : results) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("name", safe(r.roll) + " · " + safe(r.name));
            List<String> ex = new ArrayList<>();
            ex.add(safe(r.roll));
            ex.add(safe(r.name));
            for (int ci = 0; ci < c.cols.size(); ci++) {
                RvColumn col = c.cols.get(ci);
                RvCell cell = r.cells.get(col.title);
                if (cell == null) {
                    m.put("c" + ci + "_subj", "-");
                    m.put("c" + ci + "_th", "-");
                    if (practical) { m.put("c" + ci + "_pr", "-"); m.put("c" + ci + "_tot", "-"); }
                    m.put("c" + ci + "_st", "-");
                    ex.add("-");
                    ex.add("-");
                    if (practical) {
                        ex.add("-");
                        ex.add("-");
                    }
                    ex.add("-");
                    continue;
                }
                RvMark md = cell.md;
                m.put("c" + ci + "_subj", cell.subj.name);
                m.put("c" + ci + "_th", practical ? withGrade(md.th, md.thLG) : String.valueOf(md.th));
                if (practical) {
                    m.put("c" + ci + "_pr", withGrade(md.pr, md.prLG));
                    m.put("c" + ci + "_tot", withGrade(md.total, md.totalLG));
                }
                m.put("c" + ci + "_st", md.passed ? "PASS" : "FAIL");
                ex.add(cell.subj.name);
                ex.add(practical ? withGrade(md.th, md.thLG) : String.valueOf(md.th));
                if (practical) {
                    ex.add(withGrade(md.pr, md.prLG));
                    ex.add(withGrade(md.total, md.totalLG));
                }
                ex.add(md.passed ? "PASS" : "FAIL");
            }
            m.put("grand", String.valueOf(r.total));
            m.put("fgpa", (practical && r.pass) ? gpaText(r.fgpa) : "N/A");
            m.put("rank", r.rank <= 0 ? "–" : String.valueOf(r.rank));
            m.put("status", r.pass ? "PASS" : "FAIL");
            rows.add(m);
            ex.add(String.valueOf(r.total));
            ex.add((practical && r.pass) ? gpaText(r.fgpa) : "N/A");
            ex.add(r.rank <= 0 ? "-" : String.valueOf(r.rank));
            ex.add(r.pass ? "PASS" : "FAIL");
            export.add(ex);
        }
        exportHeaders = headers;
        exportRows = export;
        exportTitle = "Class " + sel.cls + " Result Ledger - " + sel.dept;
        updateExportButtons();
        table.setItems(FXCollections.observableArrayList(rows));
        table.setPrefHeight(Math.min(560, 90 + rows.size() * 40));

        int passCount = passed.size();
        Label heading = Ui.h2("Class " + sel.cls + " · " + sel.dept);
        Label summary = Ui.muted(c.students.size() + " students · " + passCount + " passed · "
                + (c.students.size() - passCount) + " failed · " + c.cols.size() + " columns · "
                + (practical ? "TH/PR mode" : "TH only"));

        VBox card = Ui.card(heading, summary, table);
        Ui.vgrow(table);
        area.getChildren().setAll(card);
    }

    private void clearExport() {
        exportHeaders = List.of();
        exportRows = List.of();
        exportTitle = "";
        updateExportButtons();
    }

    private void updateExportButtons() {
        boolean enabled = !exportRows.isEmpty();
        pdfButton.setDisable(!enabled);
        excelButton.setDisable(!enabled);
    }

    private void exportPdf() {
        if (exportRows.isEmpty()) return;
        try {
            File f = ExportFiles.savePdf(window(), "Ledger_A3_" + safeName(classBox.getValue()) + "_"
                            + safeName(deptBox.getValue()), exportTitle, Config.DEFAULT_EXAM_LABEL,
                    exportHeaders, exportRows);
            if (f != null) Toast.success("PDF exported to " + f.getAbsolutePath());
        } catch (Exception ex) {
            Ui.error("PDF export failed", ex.getMessage());
        }
    }

    private void exportExcel() {
        if (exportRows.isEmpty()) return;
        try {
            File f = ExportFiles.saveCsv(window(), "Excel_RecordView_" + safeName(classBox.getValue()) + "_"
                    + safeName(deptBox.getValue()), exportHeaders, exportRows);
            if (f != null) Toast.success("Excel exported to " + f.getAbsolutePath());
        } catch (Exception ex) {
            Ui.error("Excel export failed", ex.getMessage());
        }
    }

    private javafx.stage.Window window() {
        return area.getScene() == null ? null : area.getScene().getWindow();
    }

    private void addCol(TableView<Map<String, String>> table, String header,
                        String key, double width, boolean colorStatus) {
        TableColumn<Map<String, String>, String> col = new TableColumn<>(header);
        col.setPrefWidth(width);
        col.setSortable(false);
        col.setCellValueFactory(d ->
                new SimpleStringProperty(d.getValue().getOrDefault(key, "")));
        col.setCellFactory(c -> new TableCell<Map<String, String>, String>() {
            @Override protected void updateItem(String item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                    setStyle("");
                    return;
                }
                setText(item);
                if (colorStatus) {
                    if ("FAIL".equals(item) || "NG".equals(item)) {
                        setStyle("-fx-background-color:#F6B8C4; -fx-alignment:CENTER;");
                    } else if ("PASS".equals(item)) {
                        setStyle("-fx-background-color:#C6F6D5; -fx-alignment:CENTER; -fx-font-weight:bold;");
                    } else {
                        setStyle("-fx-alignment:CENTER;");
                    }
                } else {
                    setStyle("");
                }
            }
        });
        table.getColumns().add(col);
    }

    private static String withGrade(int mark, String lg) {
        return (lg == null || lg.isBlank()) ? String.valueOf(mark) : mark + " (" + lg + ")";
    }

    // ───────────────────────── Student loading (RTDB) ─────────────────────────

    private List<RvStudent> allStudents() {
        JsonElement tree = Rtdb.get(Config.CLASS1112_DB_URL, "students");
        List<RvStudent> out = new ArrayList<>();
        if (tree == null || !tree.isJsonObject()) return out;
        for (Map.Entry<String, JsonElement> e : tree.getAsJsonObject().entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject v = e.getValue().getAsJsonObject();
            JsonObject details = (v.has("details") && v.get("details").isJsonObject())
                    ? v.getAsJsonObject("details") : new JsonObject();
            RvStudent s = new RvStudent();
            s.roll = str(details, "roll");
            s.name = str(details, "name");
            s.classLevel = str(details, "classLevel");
            s.department = str(details, "department");
            s.optionalI = str(details, "optionalI");
            s.optionalSubject = str(details, "optionalSubject");
            s.optionalII = str(details, "optionalII");
            s.marks = (v.has("marks") && v.get("marks").isJsonObject())
                    ? v.getAsJsonObject("marks") : new JsonObject();
            if (isEmpty(s.classLevel) || isEmpty(s.department) || isEmpty(s.roll)) continue;
            out.add(s);
        }
        return out;
    }

    // ───────────────────────── Subject definitions (rvOrder) ─────────────────────────

    private List<String> subjectOrder(String dept, String cls) {
        if ("Education".equals(dept)) {
            return "11".equals(cls)
                    ? List.of("C.Eng", "C.Nepali", "C.Social", "CDL", "E.Dev", "M.Eng", "M.Nep", "M.Math")
                    : List.of("C.Eng", "C.Nepali", "C.Social", "E.Dev", "Intl.Peda", "M.Eng", "M.Nep", "M.Math");
        }
        if ("Management".equals(dept)) {
            return List.of("C.Eng", "C.Nepali", "C.Social", "C.Math", "Account", "Economics", "B.Std", "Comp.Sci");
        }
        if ("Technical".equals(dept)) {
            return "11".equals(cls)
                    ? List.of("C.English", "C.Nepali", "C.Maths", "Physics", "Chemistry", "COA", "JAVA", "OS", "WMAD")
                    : List.of("C.English", "C.Nepali", "C.Maths", "Physics", "Chemistry", "CN", "CT", "SEP", "VP");
        }
        return List.of();
    }

    private String mergedGroup(String name, String cls) {
        String s = norm(name);
        if (s.equals("ceng") || s.equals("cenglish")) return "C.Eng";
        if (s.equals("cnepali") || s.equals("cnep")) return "C.Nepali";
        if (s.equals("csocial") || s.equals("cmath") || s.equals("cmaths")) return "C.Social/C.Math";
        if ("11".equals(cls)) {
            if (s.equals("account") || s.equals("cdl")) return "Account/CDL";
            if (s.equals("economics") || s.equals("edev")) return "Economics/E.Dev";
            if (s.equals("meng") || s.equals("mnep") || s.equals("mmath")
                    || s.equals("bstd") || s.equals("compsci")) return "M.Eng/M.Nep/M.Math/B.Std/Comp.Sci";
        }
        if ("12".equals(cls)) {
            if (s.equals("account") || s.equals("edev") || s.equals("educationanddevelopment")) return "Account/E.Dev";
            if (s.equals("economics") || s.equals("intlpeda") || s.equals("instructionalpedagogy")) return "Economics/Intl.Peda";
            if (s.equals("meng") || s.equals("mnep") || s.equals("mmath")
                    || s.equals("bstd") || s.equals("compsci")) return "M.Eng/M.Nep/M.Math/B.Std/Comp.Sci";
        }
        return name;
    }

    private int priority(String title, String cls) {
        String s = norm(title);
        if (s.equals("ceng") || s.equals("cenglish")) return 1;
        if (s.equals("cnepali") || s.equals("cnep")) return 2;
        if (s.equals("csocialcmath") || s.equals("csocialcmaths")
                || s.equals("csocial") || s.equals("cmath") || s.equals("cmaths")) return 3;
        if ("11".equals(cls)) {
            if (s.equals("accountcdl") || s.equals("account") || s.equals("cdl")) return 4;
            if (s.equals("economicsedev") || s.equals("economics") || s.equals("edev")) return 5;
            if (s.contains("meng") || s.contains("mnep") || s.contains("mmath")
                    || s.contains("bstd") || s.contains("compsci")) return 6;
        }
        if ("12".equals(cls)) {
            if (s.equals("accountedev") || s.equals("accounteducationanddevelopment")
                    || s.equals("account") || s.equals("edev")) return 4;
            if (s.equals("economicsintlpeda") || s.equals("economicsinstructionalpedagogy")
                    || s.equals("economics") || s.equals("intlpeda")) return 5;
            if (s.contains("meng") || s.contains("mnep") || s.contains("mmath")
                    || s.contains("bstd") || s.contains("compsci")) return 6;
        }
        if (s.equals("physics")) return 4;
        if (s.equals("chemistry")) return 5;
        if (s.equals("coa") || s.equals("cn")) return 6;
        if (s.equals("java") || s.equals("ct")) return 7;
        if (s.equals("os") || s.equals("sep")) return 8;
        if (s.equals("wmad") || s.equals("vp")) return 9;
        return 999;
    }

    private double totalCredit(String name) {
        String s = norm(name);
        if (s.equals("ceng") || s.equals("cenglish") || s.equals("english")
                || s.equals("meng") || s.equals("menglish")) return 4.0;
        if (s.equals("cnepali") || s.equals("cnep") || s.equals("nepali")
                || s.equals("mnep") || s.equals("mnepali")) return 3.0;
        return 5.0;
    }

    private RvSubject subjectFrom(String key, String name, String dept, JsonObject o) {
        String cs = norm(name);
        boolean isComp = cs.equals("compsci") || cs.equals("computerscience");

        Double thFull = firstNum(o, "theoryFullMark");
        if (thFull == null) thFull = firstNum(o, "fullMark");
        if (thFull == null) thFull = isComp ? 50.0 : 75.0;

        Double prFull = firstNum(o, "practicalFullMark");
        if (prFull == null) prFull = isComp ? 50.0 : 25.0;

        Double totalFull = firstNum(o, "totalFullMark");
        if (totalFull == null) totalFull = thFull + prFull;

        Double totCr = firstNum(o, "CR", "creditHour", "creditMark", "totalCreditMark", "totalCreditHour");
        if (totCr == null) totCr = totalCredit(name);

        Double thCr = firstNum(o, "TH_CR", "theoryCreditMark", "theoryCreditHour", "theoryCredit");
        if (thCr == null) thCr = isComp ? 2.5 : totCr * 0.75;

        Double prCr = firstNum(o, "PR_CR", "practicalCreditMark", "practicalCreditHour",
                "internalCreditHour", "internalCreditMark", "practicalCredit");
        if (prCr == null) prCr = isComp ? 2.5 : totCr * 0.25;
        if ("Technical".equals(dept)) {
            totCr = com.bikash.digitalhss.desktop.backend.Grading.technicalCredit(name,
                    com.bikash.digitalhss.desktop.backend.Grading.technicalCredit(key, totCr));
            thCr = thFull + prFull > 0 ? totCr * thFull / (thFull + prFull) : totCr;
            prCr = totCr - thCr;
        }

        int nebTh = (int) Math.ceil(thFull * NEB_MIN_PASS_PERCENT);
        Double thPassRaw = firstNum(o, "theoryPassMark");
        if (thPassRaw == null) thPassRaw = firstNum(o, "passMark");
        int thPass = Math.max(thPassRaw == null ? nebTh : (int) Math.round(thPassRaw), nebTh);

        int nebPr = prFull <= 0 ? 0 : (int) Math.ceil(prFull * NEB_MIN_PASS_PERCENT);
        Double prPassRaw = firstNum(o, "practicalPassMark");
        int prPass = prFull <= 0 ? 0
                : Math.max(prPassRaw == null ? nebPr : (int) Math.round(prPassRaw), nebPr);

        RvSubject s = new RvSubject();
        s.key = key;
        s.name = name;
        s.dept = dept;
        s.thFull = (int) Math.round(thFull);
        s.prFull = (int) Math.round(prFull);
        s.totalFull = (int) Math.round(totalFull);
        s.thPass = thPass;
        s.prPass = prPass;
        s.thCr = thCr;
        s.prCr = prCr;
        return s;
    }

    // ───────────────────────── Mark lookup & grading ─────────────────────────

    private JsonElement findMark(JsonObject marks, String key, String name) {
        if (marks == null) return null;
        List<String> cand = new ArrayList<>();
        cand.add(key);
        cand.add(fbKey(name));
        String n = norm(name);
        if (n.equals("bstd") || n.equals("businessstudies")) {
            cand.add("B_Std"); cand.add("BStd"); cand.add("Business_Studies"); cand.add("BusinessStudies");
        } else if (n.equals("compsci") || n.equals("computerscience")) {
            cand.add("Comp_Sci"); cand.add("CompSci"); cand.add("Computer_Science");
            cand.add("ComputerScience"); cand.add("Computer");
        } else if (n.equals("meng") || n.equals("menglish")) {
            cand.add("M_Eng"); cand.add("MEng"); cand.add("M_English"); cand.add("Major_English");
        } else if (n.equals("mnep") || n.equals("mnepali")) {
            cand.add("M_Nep"); cand.add("MNep"); cand.add("M_Nepali"); cand.add("Major_Nepali");
        } else if (n.equals("mmath") || n.equals("math") || n.equals("maths")) {
            cand.add("M_Math"); cand.add("MMath"); cand.add("Math"); cand.add("M_Maths");
        }

        List<String> exp = new ArrayList<>();
        for (String k : cand) {
            if (isEmpty(k)) continue;
            exp.add(k);
            exp.add(k + "50");
            exp.add(k + "75");
            exp.add(k + "100");
            exp.add(removeEndingFullMark(k));
        }
        for (String k : exp) {
            if (k != null && !isInvalidPath(k) && marks.has(k) && !marks.get(k).isJsonNull()) {
                return marks.get(k);
            }
        }
        for (Map.Entry<String, JsonElement> e : marks.entrySet()) {
            String st = removeEndingFullMark(e.getKey());
            if (norm(st).equals(norm(name)) || norm(st).equals(norm(key))) {
                return e.getValue();
            }
        }
        return null;
    }

    private RvMark studentMark(JsonObject marks, RvSubject subj, boolean practical) {
        int usedFull = practical ? subj.totalFull : subj.thFull;
        JsonElement m = findMark(marks, subj.key, subj.name);

        RvMark r = new RvMark();
        if (m == null) {
            r.th = 0; r.pr = 0; r.total = 0;
            r.thLG = "NG"; r.prLG = practical ? "NG" : ""; r.totalLG = "NG";
            r.thGP = 0; r.prGP = 0; r.passed = false;
            return r;
        }

        int th = 0, pr = 0;
        if (m.isJsonObject()) {
            JsonObject mo = m.getAsJsonObject();
            th = numInt(mo, "TH");
            pr = numInt(mo, "PR");
        } else {
            th = parseInt(m);
        }

        int total;
        boolean passed;
        if (practical) {
            total = th + pr;
            passed = th >= subj.thPass && pr >= subj.prPass;
        } else {
            total = th;
            passed = th >= subj.thPass;
        }

        double thPct = subj.thFull != 0 ? th * 100.0 / subj.thFull : 0;
        double prPct = subj.prFull != 0 ? pr * 100.0 / subj.prFull : 0;
        double totPct = usedFull != 0 ? total * 100.0 / usedFull : 0;

        r.th = th;
        r.pr = pr;
        r.total = total;
        r.thLG = letter(thPct, th >= subj.thPass);
        r.prLG = practical ? letter(prPct, pr >= subj.prPass) : "";
        r.totalLG = letter(totPct, passed);
        r.thGP = th >= subj.thPass ? gp(thPct) : 0;
        r.prGP = (!practical || subj.prFull <= 0) ? 0 : (pr >= subj.prPass ? gp(prPct) : 0);
        r.passed = passed;
        return r;
    }

    private String letter(double pct, boolean passed) {
        if (!passed) return "NG";
        if (pct >= 90) return "A+";
        if (pct >= 80) return "A";
        if (pct >= 70) return "B+";
        if (pct >= 60) return "B";
        if (pct >= 50) return "C+";
        if (pct >= 40) return "C";
        if (pct >= 35) return "D";
        return "NG";
    }

    private double gp(double pct) {
        if (pct >= 90) return 4.0;
        if (pct >= 80) return 3.6;
        if (pct >= 70) return 3.2;
        if (pct >= 60) return 2.8;
        if (pct >= 50) return 2.4;
        if (pct >= 40) return 2.0;
        if (pct >= 35) return 1.6;
        return 0.0;
    }

    @SuppressWarnings("unused")
    private String gpaLetter(double gpa, boolean passed) {
        if (!passed || gpa < 1.6) return "NG";
        if (gpa >= 3.6) return "A+";
        if (gpa >= 3.2) return "A";
        if (gpa >= 2.8) return "B+";
        if (gpa >= 2.4) return "B";
        if (gpa >= 2.0) return "C+";
        if (gpa >= 1.6) return "C";
        return "D";
    }

    // ───────────────────────── Optional logic ─────────────────────────

    private boolean isEduOpt(String s) {
        String v = norm(s);
        return v.equals("meng") || v.equals("mnep") || v.equals("mmath") || v.equals("math");
    }

    private boolean isMgmtOpt(String s) {
        String v = norm(s);
        return v.equals("csocial") || v.equals("cmath") || v.equals("cmaths")
                || v.equals("bstd") || v.equals("businessstudies")
                || v.equals("compsci") || v.equals("computerscience");
    }

    private boolean showMgmt(String name, String optI, String optII) {
        String s = norm(name);
        if (s.equals("csocial")) return optI.equals(ALL) || same(optI, "C.Social");
        if (s.equals("cmath") || s.equals("cmaths")) return optI.equals(ALL) || same(optI, "C.Math");
        if (s.equals("bstd") || s.equals("businessstudies")) return optII.equals(ALL) || same(optII, "B.Std");
        if (s.equals("compsci") || s.equals("computerscience")) return optII.equals(ALL) || same(optII, "Comp.Sci");
        return true;
    }

    private RvSubject findStudentSubject(RvColumn col, String dept, String optI, String optII) {
        RvSubject normal = null;
        for (RvSubject s : col.subjects) {
            if (!s.dept.equals(dept)) continue;
            if ("Education".equals(dept)) {
                if (isEduOpt(s.name)) {
                    if (same(s.name, optI)) return s;
                } else if (normal == null) {
                    normal = s;
                }
            } else if ("Management".equals(dept)) {
                if (isMgmtOpt(s.name)) {
                    if (same(s.name, optI) || same(s.name, optII)) return s;
                } else if (normal == null) {
                    normal = s;
                }
            } else {
                if (normal == null) normal = s;
            }
        }
        return normal;
    }

    private String detectEduOptional(JsonObject marks) {
        if (hasAny(marks, "M_Eng", "MEng", "M_English", "Major_English")) return "M.Eng";
        if (hasAny(marks, "M_Nep", "MNep", "M_Nepali", "Major_Nepali")) return "M.Nep";
        if (hasAny(marks, "M_Math", "MMath", "Math", "M_Maths", "M_Math75", "M_Math100")) return "M.Math";
        return "No Optional Subject";
    }

    private boolean studentOptionalOk(String dept, String oI, String oII,
                                      String capDept, String capI, String capII) {
        if ("Technical".equals(dept)) return true;
        if ("Education + Management".equals(capDept)) return true;
        if ("Education".equals(dept)) return capI.equals(ALL) || same(oI, capI);
        if ("Management".equals(dept)) {
            boolean oneOk = capI.equals(ALL) || same(oI, capI);
            boolean twoOk = capII.equals(ALL) || same(oII, capII);
            return oneOk && twoOk;
        }
        return false;
    }

    // ───────────────────────── String / key helpers ─────────────────────────

    private static String norm(String value) {
        if (value == null) return "";
        return value.toLowerCase()
                .replace(".", "").replace("/", "").replace("-", "")
                .replace("_", "").replace(" ", "").replace("&", "")
                .replace("+", "").trim();
    }

    private boolean same(String a, String b) { return norm(a).equals(norm(b)); }

    private static String fbKey(String s) {
        if (s == null) return "";
        return s.replaceAll("[.#$/\\[\\]+ ]", "_");
    }

    private boolean isInvalidPath(String key) {
        return key.contains(".") || key.contains("#") || key.contains("$")
                || key.contains("[") || key.contains("]");
    }

    private String removeEndingFullMark(String value) {
        if (value == null) return "";
        return value.replaceAll("(50|75|100)$", "");
    }

    private static String gpaText(double g) {
        return String.format(java.util.Locale.US, "%.2f", Math.round(g * 100) / 100.0);
    }

    // ───────────────────────── JSON readers ─────────────────────────

    private static String str(JsonObject o, String k) {
        return o != null && o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static Double firstNum(JsonObject o, String... keys) {
        if (o == null) return null;
        for (String k : keys) {
            if (o.has(k) && !o.get(k).isJsonNull()) {
                JsonElement e = o.get(k);
                try {
                    if (e.isJsonPrimitive()) {
                        String raw = e.getAsString().trim();
                        if (raw.isEmpty()) continue;
                        double d = Double.parseDouble(raw);
                        if (!Double.isNaN(d)) return d;
                    }
                } catch (Exception ignored) { /* try next key */ }
            }
        }
        return null;
    }

    private static int numInt(JsonObject o, String k) {
        Double d = firstNum(o, k);
        return d == null ? 0 : (int) Math.round(d);
    }

    private static int parseInt(JsonElement e) {
        try {
            if (e == null || e.isJsonNull()) return 0;
            String raw = e.getAsString().trim();
            if (raw.isEmpty()) return 0;
            return (int) Math.round(Double.parseDouble(raw));
        } catch (Exception ex) {
            return 0;
        }
    }

    private static boolean hasAny(JsonObject o, String... keys) {
        if (o == null) return false;
        for (String k : keys) if (o.has(k) && !o.get(k).isJsonNull()) return true;
        return false;
    }

    private static boolean isEmpty(String s) { return s == null || s.isEmpty(); }
    private static String safe(String s) { return s == null ? "" : s; }
    private static String safeName(String s) {
        return (s == null || s.isBlank() ? "Ledger" : s).replaceAll("[^A-Za-z0-9_-]+", "_");
    }

    private static String firstNonEmpty(String... xs) {
        for (String x : xs) if (!isEmpty(x)) return x;
        return "";
    }

    // ───────────────────────── Data holders ─────────────────────────

    private static final class Sel {
        String cls, dept, optI, optII;
    }

    private static final class RvSubject {
        String key, name, dept;
        int thFull, prFull, totalFull, thPass, prPass;
        double thCr, prCr;
    }

    private static final class RvColumn {
        final String title;
        final List<RvSubject> subjects = new ArrayList<>();
        RvColumn(String title) { this.title = title; }
    }

    private static final class RvStudent {
        String roll, name, classLevel, department, optionalI, optionalSubject, optionalII;
        JsonObject marks;
    }

    private static final class RvMark {
        int th, pr, total;
        String thLG, prLG, totalLG;
        double thGP, prGP;
        boolean passed;
    }

    private static final class RvCell {
        RvMark md;
        RvSubject subj;
    }

    private static final class RvResult {
        String roll, name;
        final Map<String, RvCell> cells = new LinkedHashMap<>();
        int total;
        double fgpa;
        boolean pass;
        int rank = -1;
    }

    private static final class RvCache {
        Sel sel;
        List<RvColumn> cols;
        List<RvStudent> students;
    }
}
