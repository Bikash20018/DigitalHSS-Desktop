package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.Rtdb;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Toast;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import javafx.beans.property.SimpleStringProperty;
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
import javafx.scene.control.cell.TextFieldTableCell;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.util.converter.DefaultStringConverter;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Teacher: Class 11/12 subject-settings editor — the JavaFX port of the Android
 * {@code NewMarking} activity and the website {@code toolMarking}.
 *
 * <p>Reads/writes Firebase RTDB {@code subjectSettings/{class}/{department}} on
 * {@link Config#CLASS1112_DB_URL} (the same DB the Android {@code FIREBASE_URL}
 * and the website {@code classDb} use). For each subject the editor manages
 * theory/practical full &amp; pass marks, total full mark, and the three credit
 * values (TH_CR, PR_CR, CR). The website {@code readSubjectSetting} /
 * {@code saveSubjectSettings} logic is the source of truth for field-name
 * fallbacks and the deep update-path structure.</p>
 */
public class MarkingPage implements Page {

    // NEB default: 35% in each evaluated component (matches Android DEFAULT_PASS_PERCENT).
    private static final double DEFAULT_PASS_PERCENT = 0.35;

    private static final String[] CLASSES = {"11", "12"};
    private static final String[] DEPTS = {"Education", "Management", "Technical"};

    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<String> deptBox = new ComboBox<>();
    private final CheckBox autoPass = new CheckBox("Auto pass / total (35%)");
    private final Label pathLabel = Ui.muted("");
    private final Label msg = new Label();

    private final TableView<Row> table = new TableView<>();
    private final ObservableList<Row> rows = FXCollections.observableArrayList();

    private Button loadBtn;
    private Button saveBtn;

    @Override public String title() { return "Marking"; }
    @Override public String icon() { return "marking"; }

    @Override
    public Node build() {
        classBox.setItems(FXCollections.observableArrayList(CLASSES));
        classBox.setValue("11");
        classBox.setPrefWidth(120);

        deptBox.setItems(FXCollections.observableArrayList(DEPTS));
        deptBox.setValue("Education");
        deptBox.setPrefWidth(180);

        autoPass.setSelected(true);
        autoPass.selectedProperty().addListener((o, a, on) -> { if (Boolean.TRUE.equals(on)) recalcAll(); });

        loadBtn = Ui.primary("Load subjects");
        loadBtn.setOnAction(e -> loadSettings());

        saveBtn = Ui.outlined("Save All");
        saveBtn.setOnAction(e -> saveSettings());
        saveBtn.setDisable(true);

        HBox controls = new HBox(10,
                new Label("Class"), classBox,
                new Label("Department"), deptBox,
                loadBtn, Ui.grow(), autoPass, saveBtn);
        controls.setAlignment(Pos.CENTER_LEFT);

        buildTable();
        updatePathLabel();

        VBox card = Ui.card(controls, pathLabel, msg, table);
        Ui.vgrow(table);

        VBox root = new VBox(16, Ui.h2("Class 11 / 12 subject settings"), card);
        Ui.vgrow(card);
        return root;
    }

    // ---------------------------------------------------------------- table ---

    private void buildTable() {
        table.setItems(rows);
        table.setEditable(true);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        table.setPlaceholder(Ui.muted("Choose class & department, then Load."));

        TableColumn<Row, String> sn = new TableColumn<>("S.N.");
        sn.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().displayOrder)));
        sn.setEditable(false);
        sn.setSortable(false);
        sn.setMaxWidth(60);

        TableColumn<Row, String> subject = new TableColumn<>("Subject");
        subject.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().name));
        subject.setEditable(false);
        subject.setSortable(false);

        table.getColumns().add(sn);
        table.getColumns().add(subject);
        table.getColumns().add(intColumn("TH Full", r -> r.thFull, (r, v) -> { r.thFull = v; recalc(r); }));
        table.getColumns().add(intColumn("TH Pass", r -> r.thPass, (r, v) -> r.thPass = v));
        table.getColumns().add(intColumn("PR Full", r -> r.prFull, (r, v) -> { r.prFull = v; recalc(r); }));
        table.getColumns().add(intColumn("PR Pass", r -> r.prPass, (r, v) -> r.prPass = v));
        table.getColumns().add(intColumn("Total Full", r -> r.totalFull, (r, v) -> r.totalFull = v));
        table.getColumns().add(decColumn("TH_CR", r -> r.thCr, (r, v) -> r.thCr = v));
        table.getColumns().add(decColumn("PR_CR", r -> r.prCr, (r, v) -> r.prCr = v));
        table.getColumns().add(decColumn("CR", r -> r.cr, (r, v) -> r.cr = v));
    }

    private interface IntGet { int get(Row r); }
    private interface IntSet { void set(Row r, int v); }
    private interface DblGet { double get(Row r); }
    private interface DblSet { void set(Row r, double v); }

    private TableColumn<Row, String> intColumn(String title, IntGet get, IntSet set) {
        TableColumn<Row, String> col = new TableColumn<>(title);
        col.setSortable(false);
        col.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(get.get(c.getValue()))));
        col.setCellFactory(c -> new TextFieldTableCell<>(new DefaultStringConverter()));
        col.setOnEditCommit(ev -> {
            Row r = ev.getRowValue();
            set.set(r, parseInt(ev.getNewValue(), get.get(r)));
            table.refresh();
        });
        return col;
    }

    private TableColumn<Row, String> decColumn(String title, DblGet get, DblSet set) {
        TableColumn<Row, String> col = new TableColumn<>(title);
        col.setSortable(false);
        col.setCellValueFactory(c -> new SimpleStringProperty(fmt(get.get(c.getValue()))));
        col.setCellFactory(c -> new TextFieldTableCell<>(new DefaultStringConverter()));
        col.setOnEditCommit(ev -> {
            Row r = ev.getRowValue();
            set.set(r, parseDouble(ev.getNewValue(), get.get(r)));
            table.refresh();
        });
        return col;
    }

    private void recalc(Row r) {
        if (autoPass.isSelected()) {
            r.thPass = passMark(r.thFull);
            r.prPass = r.prFull > 0 ? passMark(r.prFull) : 0;
        }
        r.totalFull = r.thFull + Math.max(0, r.prFull);
        table.refresh();
    }

    private void recalcAll() {
        for (Row r : rows) recalc(r);
    }

    // ----------------------------------------------------------------- load ---

    private void loadSettings() {
        final String cls = classBox.getValue();
        final String dept = deptBox.getValue();
        if (cls == null || dept == null) return;

        updatePathLabel();
        rows.clear();
        saveBtn.setDisable(true);
        table.setPlaceholder(new ProgressIndicator());
        setMsg("Loading subject settings…", false);

        Bg.run(() -> Rtdb.get(Config.CLASS1112_DB_URL, "subjectSettings/" + cls + "/" + dept),
                tree -> {
                    List<Row> parsed = parse(tree);
                    rows.setAll(parsed);
                    if (parsed.isEmpty()) {
                        table.setPlaceholder(Ui.muted(
                                "No subjects configured for Class " + cls + " " + dept + "."));
                        setMsg("No subjects found.", false);
                        saveBtn.setDisable(true);
                    } else {
                        setMsg("Loaded " + parsed.size()
                                + " subjects. Edit values and tap Save All.", false);
                        saveBtn.setDisable(false);
                    }
                },
                err -> {
                    table.setPlaceholder(Ui.muted("Could not load subject settings."));
                    setMsg("Load error: " + safe(err), true);
                });
    }

    /** Mirrors teacher.js loadSubjectSettings: iterate node keys, readSubjectSetting each. */
    private List<Row> parse(JsonElement tree) {
        List<Row> out = new ArrayList<>();
        if (tree == null || !tree.isJsonObject()) return out;
        int order = 1;
        for (Map.Entry<String, JsonElement> e : tree.getAsJsonObject().entrySet()) {
            JsonObject node = e.getValue().isJsonObject() ? e.getValue().getAsJsonObject() : new JsonObject();
            out.add(readSubjectSetting(e.getKey(), node, order++));
        }
        return out;
    }

    /** Port of teacher.js readSubjectSetting + settingInt field-name fallbacks. */
    private Row readSubjectSetting(String key, JsonObject o, int order) {
        int total = settingInt(o, 100, "totalFullMark", "totalFull", "fullMarks", "FM");
        int thFull = settingInt(o, Math.min(75, total), "theoryFullMark", "THFullMark", "thFullMark", "theoryFull", "TH");
        int prFull = settingInt(o, -1, "practicalFullMark", "PRFullMark", "prFullMark", "practicalFull", "PR");
        if (prFull < 0) prFull = Math.max(0, total - thFull);
        int thPass = settingInt(o, (int) Math.ceil(thFull * 0.36), "theoryPassMark", "THPassMark", "thPassMark");
        int prPass = settingInt(o, (int) Math.ceil(prFull * 0.36), "practicalPassMark", "PRPassMark", "prPassMark");
        double thCr = num(o, has(o, "TH_CR") ? "TH_CR" : "theoryCreditMark");
        double prCr = num(o, has(o, "PR_CR") ? "PR_CR" : "practicalCreditMark");
        double cr = num(o, has(o, "CR") ? "CR" : "creditMark");

        String name = str(o, "subjectName");
        if (name.isBlank()) name = keyToName(key);

        Row r = new Row();
        r.key = key;
        r.name = name;
        r.displayOrder = order;
        r.thFull = thFull;
        r.prFull = prFull;
        r.thPass = thPass;
        r.prPass = prPass;
        r.totalFull = thFull + prFull;
        r.thCr = thCr;
        r.prCr = prCr;
        r.cr = cr;
        return r;
    }

    // ----------------------------------------------------------------- save ---

    private void saveSettings() {
        if (rows.isEmpty()) { setMsg("No subjects to save.", true); return; }

        final String cls = classBox.getValue();
        final String dept = deptBox.getValue();

        // Validate, mirroring NewMarking.SubjectSettingRow.isValid().
        for (Row r : rows) {
            if (r.thFull < 0 || r.thPass < 0 || r.prFull < 0 || r.prPass < 0
                    || r.totalFull < 0 || r.thCr < 0 || r.prCr < 0 || r.cr <= 0) {
                setMsg("Invalid number in " + r.name, true);
                return;
            }
            if (r.thPass > r.thFull) {
                setMsg(r.name + ": TH pass cannot be greater than TH full", true);
                return;
            }
            if (r.prFull > 0 && r.prPass > r.prFull) {
                setMsg(r.name + ": PR pass cannot be greater than PR full", true);
                return;
            }
        }

        // Build the deep merge map. Keys are relative to subjectSettings/{cls}/{dept},
        // matching Android updateChildren(base + field) and teacher.js saveSubjectSettings.
        final Map<String, Object> updates = new LinkedHashMap<>();
        for (Row r : rows) {
            boolean hasPractical = r.prFull > 0;
            int prFull = hasPractical ? r.prFull : 0;
            int prPass = hasPractical ? r.prPass : 0;
            int total = r.thFull + prFull;
            String base = r.key + "/";

            updates.put(base + "subjectName", r.name);
            updates.put(base + "theoryFullMark", r.thFull);
            updates.put(base + "theoryPassMark", r.thPass);
            updates.put(base + "practicalFullMark", prFull);
            updates.put(base + "practicalPassMark", prPass);
            updates.put(base + "totalFullMark", total);
            updates.put(base + "TH_CR", r.thCr);
            updates.put(base + "PR_CR", hasPractical ? r.prCr : 0.0);
            updates.put(base + "CR", r.cr);
            updates.put(base + "hasPractical", hasPractical);
            updates.put(base + "classLevel", cls);
            updates.put(base + "department", dept);
            updates.put(base + "displayOrder", r.displayOrder);
        }

        saveBtn.setDisable(true);
        setMsg("Saving subject settings…", false);
        Bg.run(() -> { Rtdb.patch(Config.CLASS1112_DB_URL, "subjectSettings/" + cls + "/" + dept, updates); return null; },
                v -> {
                    saveBtn.setDisable(false);
                    setMsg("All subject settings saved.", false);
                    Toast.success("Class " + cls + " • " + dept + " subject settings saved.");
                    loadSettings();
                },
                err -> {
                    saveBtn.setDisable(false);
                    setMsg("Save failed: " + safe(err), true);
                });
    }

    // -------------------------------------------------------------- helpers ---

    private void updatePathLabel() {
        pathLabel.setText("subjectSettings/" + classBox.getValue() + "/" + deptBox.getValue());
    }

    private void setMsg(String text, boolean error) {
        msg.setText(text);
        msg.getStyleClass().setAll(error ? "msg-error" : "msg-ok");
    }

    private static int passMark(int fullMark) {
        if (fullMark <= 0) return 0;
        return (int) Math.ceil(fullMark * DEFAULT_PASS_PERCENT);
    }

    /** Port of teacher.js settingInt: first present, non-empty, numeric field wins. */
    private static int settingInt(JsonObject o, int def, String... keys) {
        if (o == null) return def;
        for (String k : keys) {
            if (o.has(k) && !o.get(k).isJsonNull()) {
                String s = o.get(k).getAsString().trim();
                if (!s.isEmpty()) {
                    try { return (int) Math.round(Double.parseDouble(s)); } catch (NumberFormatException ignored) {}
                }
            }
        }
        return def;
    }

    private static boolean has(JsonObject o, String k) {
        return o != null && o.has(k) && !o.get(k).isJsonNull();
    }

    private static double num(JsonObject o, String k) {
        if (!has(o, k)) return 0;
        try { return o.get(k).getAsDouble(); } catch (RuntimeException e) { return 0; }
    }

    private static String str(JsonObject o, String k) {
        return has(o, k) ? o.get(k).getAsString().trim() : "";
    }

    /** Port of teacher.js keyToName: Firebase-safe keys back to display names. */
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

    private static int parseInt(String s, int def) {
        if (s == null || s.isBlank()) return def;
        try { return (int) Math.round(Double.parseDouble(s.trim())); } catch (NumberFormatException e) { return def; }
    }

    private static double parseDouble(String s, double def) {
        if (s == null || s.isBlank()) return def;
        try { return Double.parseDouble(s.trim()); } catch (NumberFormatException e) { return def; }
    }

    private static String fmt(double v) {
        if (Math.abs(v - Math.round(v)) < 0.0001) return String.valueOf(Math.round(v));
        return String.format(java.util.Locale.US, "%.2f", v);
    }

    private static String safe(Throwable t) {
        return t == null || t.getMessage() == null ? "Unknown error" : t.getMessage();
    }

    /** One editable subject-settings row. */
    private static final class Row {
        String key;
        String name;
        int displayOrder;
        int thFull;
        int thPass;
        int prFull;
        int prPass;
        int totalFull;
        double thCr;
        double prCr;
        double cr;
    }
}