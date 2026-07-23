package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.ReportCalc;
import com.bikash.digitalhss.desktop.backend.ReportCalc.StudentRep;
import com.bikash.digitalhss.desktop.backend.ReportCalc.SubjectFull;
import com.bikash.digitalhss.desktop.backend.ReportCalc.SubjectMark;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Toast;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.bikash.digitalhss.desktop.util.ExportFiles;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.io.File;
import java.util.*;
import java.util.function.Function;
import java.util.Comparator;

/**
 * Teacher: whole-class result ledger ("View Report"), matching the Android
 * ViewReportsActivity — per-subject TH/PR/Total/Status, Grand Total, Percentage,
 * GPA, Rank and Overall Status, with failed marks highlighted, plus a class
 * average row. Computation is ported in {@link ReportCalc}.
 */
public class ReportsPage implements Page {
    private final ComboBox<String> classBox = new ComboBox<>();
    private final VBox area = new VBox(12);
    private final VBox root = new VBox(14);
    private final Button pdfButton = Ui.soft("Export PDF");
    private final Button excelButton = Ui.outlined("Export Excel");
    private Ledger currentLedger;
    private String currentClassName;
    private TableView<StudentRep> activeTable;

    @Override public String title() { return "View Reports"; }
    @Override public String icon() { return "reports"; }

    @Override
    public Node build() {
        classBox.setPromptText("Select class");
        classBox.setPrefWidth(220);
        classBox.valueProperty().addListener((o, a, c) -> { if (c != null) loadLedger(c); });
        pdfButton.setDisable(true);
        excelButton.setDisable(true);
        pdfButton.setOnAction(e -> exportPdf());
        excelButton.setOnAction(e -> exportExcel());

        HBox controls = new HBox(12,
                Ui.styled(new Label("Class"), "field-label"), classBox,
                Ui.grow(), pdfButton, excelButton);
        controls.setAlignment(Pos.CENTER_LEFT);
        controls.getStyleClass().add("em-controls");
        controls.setPadding(new Insets(12, 14, 12, 14));

        area.getChildren().setAll(Ui.emptyState("reports", "Select a class",
                "Pick a class to open the full result ledger."));
        area.setMaxWidth(Double.MAX_VALUE);
        VBox.setVgrow(area, Priority.ALWAYS);

        root.getChildren().setAll(
                Ui.pageHeader(icon(), "#2E7D32", "View Reports",
                        "Class result ledger — scroll horizontally for all subjects"),
                controls,
                area);
        root.setPadding(new Insets(0, 2, 8, 2));
        root.setMaxWidth(Double.MAX_VALUE);
        root.setMaxHeight(Double.MAX_VALUE);
        VBox.setVgrow(root, Priority.ALWAYS);

        // Fill the shell viewport (outer ScrollPane) so the table can use full height.
        root.sceneProperty().addListener((o, oldS, scene) -> {
            if (scene == null) return;
            root.minHeightProperty().unbind();
            root.prefHeightProperty().unbind();
            root.minHeightProperty().bind(scene.heightProperty().subtract(120));
            root.prefHeightProperty().bind(scene.heightProperty().subtract(120));
            rebindTableHeight();
        });
        if (root.getScene() != null) {
            root.minHeightProperty().bind(root.getScene().heightProperty().subtract(120));
            root.prefHeightProperty().bind(root.getScene().heightProperty().subtract(120));
        }

        loadClasses();
        return root;
    }

    private void loadClasses() {
        Bg.run(() -> Supabase.from("classes").select("name,sort_order").order("sort_order", true).list(),
                arr -> {
                    List<String> names = new ArrayList<>();
                    for (JsonElement e : arr) names.add(e.getAsJsonObject().get("name").getAsString());
                    classBox.setItems(FXCollections.observableArrayList(names));
                },
                err -> area.getChildren().setAll(Ui.muted("Could not load classes.")));
    }

    private void loadLedger(String cls) {
        currentLedger = null;
        currentClassName = cls;
        updateExportButtons();
        area.getChildren().setAll(new ProgressIndicator());
        Bg.run(() -> {
            JsonArray studs = Supabase.from("students").select("id,name,roll_number")
                    .eq("class_name", cls).order("roll_number", true).list();
            List<Long> ids = new ArrayList<>();
            for (JsonElement e : studs) ids.add(e.getAsJsonObject().get("id").getAsLong());

            Map<String, SubjectFull> fulls = ReportCalc.parseSubjects(Supabase.from("subjects")
                    .select("name,theory_full,practical_full,credit_hours,theory_credit,practical_credit").list());

            // Subject columns: class_subjects (assigned), fall back to subjects seen in marks.
            JsonArray assigned = Supabase.from("class_subjects").select("subject_name")
                    .eq("class_name", cls).order("subject_name", true).list();
            List<String> subjects = new ArrayList<>();
            for (JsonElement e : assigned) subjects.add(e.getAsJsonObject().get("subject_name").getAsString());

            JsonArray marksArr = ids.isEmpty() ? new JsonArray()
                    : Supabase.from("marks").select("student_id,subject_name,theory_marks,practical_marks")
                    .in("student_id", ids).eq("class_name", cls).list();
            Map<Long, Map<String, SubjectMark>> byStudent = new HashMap<>();
            for (JsonElement e : marksArr) {
                JsonObject m = e.getAsJsonObject();
                long sid = m.get("student_id").getAsLong();
                String subj = m.get("subject_name").getAsString();
                SubjectMark sm = new SubjectMark();
                sm.theory = lng(m, "theory_marks");
                sm.practical = lng(m, "practical_marks");
                sm.hasRecord = true;
                byStudent.computeIfAbsent(sid, k -> new HashMap<>()).put(subj, sm);
            }
            if (subjects.isEmpty()) {
                LinkedHashSet<String> seen = new LinkedHashSet<>();
                for (Map<String, SubjectMark> mm : byStudent.values()) seen.addAll(mm.keySet());
                subjects.addAll(seen);
            }
            // Sort by school curriculum priority regardless of how they were loaded
            subjects.sort(Comparator.comparingInt(ReportsPage::subjectPriority)
                    .thenComparing(String::compareToIgnoreCase));

            List<StudentRep> reps = new ArrayList<>();
            for (JsonElement e : studs) {
                JsonObject st = e.getAsJsonObject();
                StudentRep r = new StudentRep();
                r.roll = optStr(st, "roll_number");
                r.name = optStr(st, "name");
                r.marks = byStudent.getOrDefault(st.get("id").getAsLong(), new HashMap<>());
                ReportCalc.compute(r, subjects, fulls);
                reps.add(r);
            }
            ReportCalc.assignRanks(reps);

            Ledger l = new Ledger();
            l.subjects = subjects; l.fulls = fulls; l.rows = reps;
            return l;
        }, this::render, err -> area.getChildren().setAll(Ui.muted("Could not load ledger: " + err.getMessage())));
    }

    private void render(Ledger l) {
        currentLedger = l;
        updateExportButtons();
        area.getChildren().clear();
        if (l.rows.isEmpty()) {
            area.getChildren().add(Ui.emptyState("students", "No students in this class",
                    "Add students first, then open the report again."));
            activeTable = null;
            return;
        }

        TableView<StudentRep> table = new TableView<>(FXCollections.observableArrayList(l.rows));
        table.getStyleClass().add("report-table");
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.setMaxWidth(Double.MAX_VALUE);
        table.setMaxHeight(Double.MAX_VALUE);
        table.setMinHeight(280);
        // Freeze identity columns while scrolling subject marks horizontally.
        table.setTableMenuButtonVisible(false);
        HBox.setHgrow(table, Priority.ALWAYS);
        VBox.setVgrow(table, Priority.ALWAYS);

        TableColumn<StudentRep, String> rollCol = plain("Roll", r -> r.roll, 70);
        TableColumn<StudentRep, String> nameCol = plain("Name", r -> r.name, 170);
        nameCol.setMinWidth(140);
        table.getColumns().add(rollCol);
        table.getColumns().add(nameCol);

        for (String subj : l.subjects) {
            SubjectFull f = l.fulls.get(subj);
            TableColumn<StudentRep, ?> parent = new TableColumn<>(subj);
            parent.getColumns().add(mark("TH", subj, f, Comp.TH));
            parent.getColumns().add(mark("PR", subj, f, Comp.PR));
            parent.getColumns().add(mark("Total", subj, f, Comp.TOTAL));
            parent.getColumns().add(status("Status", subj, f));
            table.getColumns().add(parent);
        }

        table.getColumns().add(plain("Grand Total", r -> String.valueOf(r.grandTotal), 100));
        table.getColumns().add(plain("Percentage", r -> String.format("%.2f", r.percentage), 100));
        table.getColumns().add(plain("GPA", r -> r.overallPassed ? String.format("%.2f", r.gpa) : "-", 80));
        table.getColumns().add(plain("Rank", r -> r.rank > 0 ? String.valueOf(r.rank) : "-", 70));
        table.getColumns().add(statusOverall());

        long passed = l.rows.stream().filter(r -> r.overallPassed).count();
        long absent = l.rows.stream().filter(r -> r.absent).count();
        Label summary = Ui.pill(
                l.rows.size() + " students  ·  " + passed + " passed  ·  "
                        + (l.rows.size() - passed) + " failed/NG  ·  " + absent + " absent",
                "info");
        Label hint = Ui.styled(new Label("Tip: scroll sideways to see every subject column"), "muted");
        HBox summaryRow = new HBox(12, summary, Ui.grow(), hint);
        summaryRow.setAlignment(Pos.CENTER_LEFT);

        activeTable = table;
        area.getChildren().setAll(summaryRow, table);
        VBox.setVgrow(table, Priority.ALWAYS);
        rebindTableHeight();
    }

    /**
     * Stretch the ledger table to use almost the full window height so it is
     * not stuck at a small fixed prefHeight inside the shell ScrollPane.
     */
    private void rebindTableHeight() {
        if (activeTable == null) return;
        TableView<StudentRep> table = activeTable;
        Runnable apply = () -> {
            if (table.getScene() == null) return;
            // top bar + page header + controls + summary + paddings ≈ 300px
            table.prefHeightProperty().unbind();
            table.minHeightProperty().unbind();
            table.prefHeightProperty().bind(table.getScene().heightProperty().subtract(300));
            table.minHeightProperty().bind(table.getScene().heightProperty().subtract(320));
        };
        if (table.getScene() != null) {
            apply.run();
        } else {
            table.sceneProperty().addListener((o, a, b) -> {
                if (b != null) apply.run();
            });
        }
    }

    private void updateExportButtons() {
        boolean enabled = currentLedger != null && currentLedger.rows != null && !currentLedger.rows.isEmpty();
        pdfButton.setDisable(!enabled);
        excelButton.setDisable(!enabled);
    }

    private void exportPdf() {
        if (currentLedger == null) return;
        try {
            // Android / web layout: school header, BS date, 2-row TH/PR/Tot/Sts,
            // class average, stats, signatures with class coordinator.
            File f = com.bikash.digitalhss.desktop.util.LedgerPdfExport.save(
                    window(),
                    currentClassName,
                    Config.DEFAULT_EXAM_LABEL,
                    currentLedger.subjects,
                    currentLedger.rows,
                    currentLedger.fulls);
            if (f != null) Toast.success("PDF exported to " + f.getAbsolutePath());
        } catch (Exception ex) {
            Ui.error("PDF export failed", ex.getMessage());
        }
    }

    private void exportExcel() {
        if (currentLedger == null) return;
        try {
            File f = ExportFiles.saveCsv(window(), "Excel_" + safeName(currentClassName),
                    exportHeaders(currentLedger), exportRows(currentLedger));
            if (f != null) Toast.success("Excel exported to " + f.getAbsolutePath());
        } catch (Exception ex) {
            Ui.error("Excel export failed", ex.getMessage());
        }
    }

    private javafx.stage.Window window() {
        return area.getScene() == null ? null : area.getScene().getWindow();
    }

    private List<String> exportHeaders(Ledger l) {
        List<String> h = new ArrayList<>();
        h.add("Roll No");
        h.add("Name");
        for (String subj : l.subjects) {
            h.add(subj + " TH");
            h.add(subj + " PR");
            h.add(subj + " Total");
            h.add(subj + " Status");
        }
        h.add("Grand Total");
        h.add("Percentage");
        h.add("GPA");
        h.add("Rank");
        h.add("Remarks");
        return h;
    }

    private List<List<String>> exportRows(Ledger l) {
        List<List<String>> out = new ArrayList<>();
        for (StudentRep r : l.rows) {
            List<String> row = new ArrayList<>();
            row.add(r.roll);
            row.add(r.name);
            for (String subj : l.subjects) {
                SubjectFull f = l.fulls.get(subj);
                SubjectMark m = r.marks.get(subj);
                if (m == null) {
                    row.add("-");
                    row.add("-");
                    row.add("-");
                    row.add("-");
                    continue;
                }
                row.add(ReportCalc.markWithGrade(m.theory, f != null ? f.theoryFull : 0));
                row.add(f != null && f.practicalFull > 0
                        ? ReportCalc.markWithGrade(m.practical, f.practicalFull) : "-");
                row.add(ReportCalc.markWithGrade(m.theory + m.practical,
                        f != null ? f.theoryFull + f.practicalFull : 0));
                row.add(ReportCalc.isAbsent(f, m) ? "ABS"
                        : (ReportCalc.isSubjectPassed(f, m.theory, m.practical)
                        ? "P " + String.format(Locale.US, "%.2f", ReportCalc.subjectGpa(f, m.theory, m.practical))
                        : "F"));
            }
            row.add(String.valueOf(r.grandTotal));
            row.add(String.format(Locale.US, "%.2f", r.percentage));
            row.add(r.overallPassed ? String.format(Locale.US, "%.2f", r.gpa) : "-");
            row.add(r.rank > 0 ? String.valueOf(r.rank) : "-");
            row.add(r.absent ? "Abs" : (r.overallPassed ? "P" : "F"));
            out.add(row);
        }
        return out;
    }

    private enum Comp { TH, PR, TOTAL }

    private TableColumn<StudentRep, String> plain(String title, Function<StudentRep, String> get, double w) {
        TableColumn<StudentRep, String> c = new TableColumn<>(title);
        c.setCellValueFactory(d -> new SimpleStringProperty(get.apply(d.getValue())));
        c.setPrefWidth(w);
        return c;
    }

    private TableColumn<StudentRep, String> mark(String title, String subj, SubjectFull f, Comp comp) {
        TableColumn<StudentRep, String> c = new TableColumn<>(title);
        c.setPrefWidth(72);
        c.setCellValueFactory(d -> {
            SubjectMark m = d.getValue().marks.get(subj);
            long th = m != null ? m.theory : 0, pr = m != null ? m.practical : 0;
            if (m == null) return new SimpleStringProperty("-");
            return switch (comp) {
                case TH -> new SimpleStringProperty(ReportCalc.markWithGrade(th, f != null ? f.theoryFull : 0));
                case PR -> new SimpleStringProperty(f != null && f.practicalFull > 0
                        ? ReportCalc.markWithGrade(pr, f.practicalFull) : "-");
                case TOTAL -> new SimpleStringProperty(ReportCalc.markWithGrade(th + pr,
                        f != null ? f.theoryFull + f.practicalFull : 0));
            };
        });
        // Highlight failed components in red.
        c.setCellFactory(tc -> new TableCell<>() {
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty ? null : v);
                StudentRep r = empty || getIndex() >= getTableView().getItems().size()
                        ? null : getTableView().getItems().get(getIndex());
                boolean failed = false;
                if (r != null && f != null) {
                    SubjectMark m = r.marks.get(subj);
                    if (m != null) {
                        if (comp == Comp.TH) failed = f.theoryFull > 0 && m.theory < f.theoryPass;
                        else if (comp == Comp.PR) failed = f.practicalFull > 0 && m.practical < f.practicalPass;
                        else failed = !ReportCalc.isSubjectPassed(f, m.theory, m.practical);
                    }
                }
                setStyle(failed ? "-fx-text-fill:#c62828;-fx-font-weight:700;" : "");
            }
        });
        return c;
    }

    private TableColumn<StudentRep, String> status(String title, String subj, SubjectFull f) {
        TableColumn<StudentRep, String> c = new TableColumn<>(title);
        c.setPrefWidth(78);
        c.setCellValueFactory(d -> {
            SubjectMark m = d.getValue().marks.get(subj);
            if (m == null) return new SimpleStringProperty("-");
            if (ReportCalc.isAbsent(f, m)) return new SimpleStringProperty("ABS");
            if (!ReportCalc.isSubjectPassed(f, m.theory, m.practical)) return new SimpleStringProperty("F");
            return new SimpleStringProperty("P " + String.format("%.2f", ReportCalc.subjectGpa(f, m.theory, m.practical)));
        });
        return c;
    }

    private TableColumn<StudentRep, String> statusOverall() {
        TableColumn<StudentRep, String> c = new TableColumn<>("Status");
        c.setPrefWidth(70);
        c.setCellValueFactory(d -> {
            StudentRep r = d.getValue();
            return new SimpleStringProperty(r.absent ? "Abs" : (r.overallPassed ? "P" : "F"));
        });
        c.setCellFactory(tc -> new TableCell<>() {
            @Override protected void updateItem(String v, boolean empty) {
                super.updateItem(v, empty);
                setText(empty ? null : v);
                setStyle(!empty && "F".equals(v) ? "-fx-text-fill:#c62828;-fx-font-weight:700;"
                        : (!empty && "P".equals(v) ? "-fx-text-fill:#2e7d32;-fx-font-weight:700;" : ""));
            }
        });
        return c;
    }

    /**
     * Canonical NEB school curriculum order for subject columns.
     * Compulsory subjects first (English → Nepali → Math → Science → Social → HPE),
     * then optional / vocational subjects in typical ledger sequence.
     */
    private static int subjectPriority(String s) {
        if (s == null) return 999;
        String n = s.toLowerCase()
                .replace(" ", "").replace("_", "").replace("-", "")
                .replace(".", "").replace("/", "");
        if (n.contains("english"))                      return 1;
        if (n.contains("nepali"))                       return 2;
        if (n.contains("math") || n.contains("maths")) return 3;
        if (n.contains("science"))                      return 4;
        if (n.contains("social"))                       return 5;
        if (n.contains("health") || n.contains("hpe") || n.contains("hpenv")) return 6;
        if (n.contains("computer") || n.contains("compsci")) return 7;
        if (n.contains("account"))                      return 8;
        if (n.contains("economics"))                    return 9;
        if (n.contains("business") || n.contains("bstd")) return 10;
        if (n.contains("physics"))                      return 11;
        if (n.contains("chemistry"))                    return 12;
        if (n.contains("biology"))                      return 13;
        if (n.contains("cdl") || n.contains("childdev")) return 14;
        if (n.contains("edev") || n.contains("educdev")) return 15;
        if (n.contains("pedagogy") || n.contains("peda")) return 16;
        return 50;
    }

    private static long lng(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsLong() : 0;
    }
    private static String optStr(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
    private static String safeName(String s) {
        return (s == null || s.isBlank() ? "Class" : s).replaceAll("[^A-Za-z0-9_-]+", "_");
    }

    private static final class Ledger {
        List<String> subjects;
        Map<String, SubjectFull> fulls;
        List<StudentRep> rows;
    }
}
