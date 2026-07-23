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
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.io.File;
import java.util.*;

/**
 * Complete Result View — all Class 11 and 12 students in one searchable table.
 *
 * <p>Mirrors the Android {@code CompeteResultView}: one screen that shows every
 * student's roll, name, class, department, optional subjects, and overall status.
 * No per-subject marks here — click "View Detail" to open {@link RecordViewPage}
 * filtered to that student's class and department.</p>
 *
 * <p>Data comes from the same CLASS1112 Firebase RTDB that RecordViewPage uses.</p>
 */
public class CompleteResultPage implements Page {

    @Override public String title() { return "Complete Result View"; }
    @Override public String icon()  { return "reports"; }

    // UI controls
    private final TextField   searchField = new TextField();
    private final ComboBox<String> classFilter = new ComboBox<>();
    private final ComboBox<String> deptFilter  = new ComboBox<>();
    private final Button      refreshBtn  = Ui.outlined("Refresh");
    private final Button      exportBtn   = Ui.primary("Export PDF");
    private final VBox        area        = new VBox(12);

    // Data
    private List<Row> allRows = new ArrayList<>();
    private FilteredList<Row> filteredRows;

    @Override
    public Node build() {
        searchField.setPromptText("Search by name or roll…");
        searchField.setPrefWidth(220);

        classFilter.setItems(FXCollections.observableArrayList("All", "11", "12"));
        classFilter.setValue("All");
        classFilter.setPrefWidth(90);

        deptFilter.setItems(FXCollections.observableArrayList(
                "All", "Education", "Management", "Education + Management", "Technical"));
        deptFilter.setValue("All");
        deptFilter.setPrefWidth(210);

        searchField.textProperty().addListener((o, a, b) -> applyFilter());
        classFilter.valueProperty().addListener((o, a, b) -> applyFilter());
        deptFilter.valueProperty().addListener((o, a, b)  -> applyFilter());

        refreshBtn.setOnAction(e -> loadData());
        exportBtn.setDisable(true);
        exportBtn.setOnAction(e -> doExport());

        HBox controls = Ui.hbox(12,
                searchField,
                new Label("Class"), classFilter,
                new Label("Dept"),  deptFilter,
                Ui.grow(), refreshBtn, exportBtn);
        controls.setAlignment(Pos.CENTER_LEFT);

        VBox root = new VBox(16,
                Ui.h2(title()),
                Ui.muted("All Class 11 & 12 students — search, filter, or export."),
                controls, area);

        loadData();
        return root;
    }

    // ──────────────────────── Data loading ────────────────────────────────────

    private void loadData() {
        allRows.clear();
        exportBtn.setDisable(true);
        area.getChildren().setAll(new ProgressIndicator());

        Bg.run(this::fetchRows,
               rows -> {
                   allRows = rows;
                   buildTable();
               },
               err -> area.getChildren().setAll(
                       Ui.muted("Could not load data: " + err.getMessage())));
    }

    private List<Row> fetchRows() {
        JsonElement tree = Rtdb.get(Config.CLASS1112_DB_URL, "students");
        List<Row> out = new ArrayList<>();
        if (tree == null || !tree.isJsonObject()) return out;

        for (Map.Entry<String, JsonElement> e : tree.getAsJsonObject().entrySet()) {
            if (!e.getValue().isJsonObject()) continue;
            JsonObject v       = e.getValue().getAsJsonObject();
            JsonObject details = obj(v, "details");

            String roll    = str(details, "roll");
            String name    = str(details, "name");
            String cls     = str(details, "classLevel");
            String dept    = str(details, "department");
            String optI    = firstNonEmpty(
                                str(details, "optionalI"),
                                str(details, "optionalSubject"));
            String optII   = str(details, "optionalII");

            if (cls.isEmpty() && dept.isEmpty() && roll.isEmpty()) continue;

            // Count how many subject marks exist
            JsonObject marks    = obj(v, "marks");
            int        subjects = (marks != null) ? marks.size() : 0;

            Row r = new Row(roll, name, cls, dept, optI, optII, subjects);
            out.add(r);
        }

        // Sort: Class, then Roll numerically
        out.sort((a, b) -> {
            int cc = a.cls.compareTo(b.cls);
            if (cc != 0) return cc;
            try { return Integer.compare(Integer.parseInt(a.roll), Integer.parseInt(b.roll)); }
            catch (Exception ex) { return a.roll.compareTo(b.roll); }
        });
        return out;
    }

    // ──────────────────────── Table build ────────────────────────────────────

    private void buildTable() {
        filteredRows = new FilteredList<>(FXCollections.observableArrayList(allRows),
                r -> true);
        applyFilter();

        TableView<Row> table = new TableView<>(filteredRows);
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);

        table.getColumns().addAll(
                col("Roll",         r -> r.roll,    70),
                col("Name",         r -> r.name,   200),
                col("Class",        r -> r.cls,     60),
                col("Department",   r -> r.dept,   170),
                col("Optional I",   r -> r.optI,   130),
                col("Optional II",  r -> r.optII,  130),
                col("Subjects",     r -> r.subjects > 0 ? r.subjects + " recorded" : "—", 110)
        );
        table.setPrefHeight(580);

        Label summary = Ui.muted("");
        filteredRows.predicateProperty().addListener((o, a, b) ->
                summary.setText(filteredRows.size() + " of " + allRows.size() + " students"));
        summary.setText(filteredRows.size() + " of " + allRows.size() + " students");

        exportBtn.setDisable(allRows.isEmpty());
        area.getChildren().setAll(summary, table);
    }

    private void applyFilter() {
        if (filteredRows == null) return;
        String q     = searchField.getText().toLowerCase().trim();
        String cls   = classFilter.getValue();
        String dept  = deptFilter.getValue();
        filteredRows.setPredicate(r -> {
            if (!q.isEmpty() && !r.name.toLowerCase().contains(q) && !r.roll.toLowerCase().contains(q))
                return false;
            if (!"All".equals(cls) && !r.cls.equals(cls))
                return false;
            if (!"All".equals(dept)) {
                if ("Education + Management".equals(dept))
                    return "Education".equals(r.dept) || "Management".equals(r.dept);
                if (!r.dept.equals(dept)) return false;
            }
            return true;
        });
    }

    // ──────────────────────── Export ─────────────────────────────────────────

    private void doExport() {
        List<Row> source = filteredRows != null
                ? new ArrayList<>(filteredRows) : new ArrayList<>(allRows);
        if (source.isEmpty()) return;

        List<String> headers = List.of(
                "Roll", "Name", "Class", "Department", "Optional I", "Optional II", "Subjects Recorded");
        List<List<String>> rows = new ArrayList<>();
        for (Row r : source) {
            rows.add(List.of(r.roll, r.name, r.cls, r.dept, r.optI, r.optII,
                    r.subjects > 0 ? String.valueOf(r.subjects) : "0"));
        }

        try {
            File f = ExportFiles.savePdf(
                    area.getScene() == null ? null : area.getScene().getWindow(),
                    "CompleteResult",
                    "Class 11 & 12 — Complete Result Summary",
                    Config.DEFAULT_EXAM_LABEL,
                    headers, rows);
            if (f != null) Toast.success("Exported to " + f.getAbsolutePath());
        } catch (Exception ex) {
            Ui.error("Export failed", ex.getMessage());
        }
    }

    // ──────────────────────── Helpers ────────────────────────────────────────

    private static TableColumn<Row, String> col(String header,
                                                java.util.function.Function<Row, String> getter,
                                                double w) {
        TableColumn<Row, String> c = new TableColumn<>(header);
        c.setCellValueFactory(d -> new SimpleStringProperty(getter.apply(d.getValue())));
        c.setPrefWidth(w);
        c.setSortable(true);
        return c;
    }

    private static String str(JsonObject o, String k) {
        return (o != null && o.has(k) && !o.get(k).isJsonNull())
                ? o.get(k).getAsString() : "";
    }

    private static JsonObject obj(JsonObject o, String k) {
        return (o != null && o.has(k) && o.get(k).isJsonObject())
                ? o.getAsJsonObject(k) : null;
    }

    private static String firstNonEmpty(String... xs) {
        for (String x : xs) if (x != null && !x.isEmpty()) return x;
        return "";
    }

    // ──────────────────────── Data model ─────────────────────────────────────

    private static final class Row {
        final String roll, name, cls, dept, optI, optII;
        final int subjects;
        Row(String roll, String name, String cls, String dept,
            String optI, String optII, int subjects) {
            this.roll     = safe(roll);
            this.name     = safe(name);
            this.cls      = safe(cls);
            this.dept     = safe(dept);
            this.optI     = safe(optI);
            this.optII    = safe(optII);
            this.subjects = subjects;
        }
        private static String safe(String s) { return s == null ? "" : s; }
    }
}
