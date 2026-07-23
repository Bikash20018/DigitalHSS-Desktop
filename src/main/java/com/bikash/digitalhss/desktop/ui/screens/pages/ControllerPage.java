package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.Rtdb;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Teacher: Controller — Class 11 &amp; 12 result publish settings plus the
 * marksheet header used when generating +2 marksheets.
 *
 * <p>Ported from the website {@code toolController}/{@code saveController}
 * (teacher.js) which is the source of truth for data access. All settings live
 * in the marksheet RTDB ({@link Config#MARKSHEET_DB_URL}):
 * <ul>
 *   <li>root: {@code resultControl11and12} (publish flag), {@code theoryOnly11and12},
 *       {@code terminalof11and12}, {@code 11and12Mesg}</li>
 *   <li>{@code marksheetSettings11and12/*}: the {@code CT_FIELDS} header values</li>
 * </ul>
 *
 * <p>Read = {@code controlDb.ref().once('value')} -&gt; {@code Rtdb.get(DB, "")}.
 * Save = {@code controlDb.ref().update({...})} -&gt; {@code Rtdb.patch(DB, "", ...)}
 * and {@code controlDb.ref("marksheetSettings11and12").update(ms)} -&gt;
 * {@code Rtdb.patch(DB, "marksheetSettings11and12", ms)}.
 */
public class ControllerPage implements Page {

    private static final String DB = Config.MARKSHEET_DB_URL;

    /** key, label, default — exactly the CT_FIELDS list from teacher.js. */
    private static final String[][] CT_FIELDS = {
            {"schoolName", "School name", "HARAIYA SECONDARY SCHOOL"},
            {"schoolAddress", "School address", "Kanchan-3, Haraiya"},
            {"level", "Level", "+2"},
            {"academicYear", "Academic year", "2083 B.S."},
            {"marksheetTitle", "Marksheet title", "ACADEMIC MARKSHEET"},
            {"examText", "Exam text", "IN THE ANNUAL EXAMINATION CONDUCTED IN"},
            {"obtainedText", "Obtained text", "THE OBTAINED MARKS ARE GIVEN BELOW."},
            {"examYearBS", "Exam year (BS)", "2083"},
            {"examYearAD", "Exam year (AD)", "2026"},
            {"issueDate", "Issue date", "2083/02/20 B.S."},
            {"preparedByLabel", "Prepared-by label", "PREPARED BY"},
            {"checkedByLabel", "Checked-by label", "CHECKED BY"},
            {"headTeacherLabel", "Head-teacher label", "HEAD TEACHER"},
            {"note1", "Note 1", ""},
            {"note2", "Note 2", ""},
            {"note3", "Note 3", ""},
    };

    private final VBox root = new VBox(16);

    // Publish card controls.
    private final CheckBox publish = new CheckBox("Results published to students");
    private final CheckBox theoryOnly = new CheckBox("Theory only (no practical) for 11 & 12");
    private final TextField terminal = new TextField();
    private final TextField message = new TextField();

    // Marksheet header field inputs, keyed by CT_FIELDS key.
    private final Map<String, TextField> headerFields = new LinkedHashMap<>();

    private final Label msg = new Label();

    @Override public String title() { return "Controller"; }
    @Override public String icon() { return "controller"; }

    @Override
    public Node build() {
        root.getChildren().setAll(Ui.h2(title()), loadingNode());
        load();
        return root;
    }

    // ------------------------------------------------------------------ load

    private void load() {
        Bg.run(() -> Rtdb.get(DB, ""), this::populate,
                err -> root.getChildren().setAll(
                        Ui.h2(title()),
                        Ui.muted("Could not load: " + safe(err))));
    }

    private void populate(JsonElement rootEl) {
        JsonObject ctl = (rootEl != null && rootEl.isJsonObject())
                ? rootEl.getAsJsonObject() : new JsonObject();
        JsonObject ms = obj(ctl, "marksheetSettings11and12");

        publish.setSelected(flexBool(ctl, "resultControl11and12"));
        theoryOnly.setSelected(flexBool(ctl, "theoryOnly11and12"));
        terminal.setText(str(ctl, "terminalof11and12", ""));
        message.setText(str(ctl, "11and12Mesg", ""));

        // Publish / control card.
        publish.setStyle("-fx-font-weight:600;");
        terminal.setPromptText("e.g. Annual Examination");
        message.setPromptText("Message shown to students");
        VBox publishCard = Ui.card(
                Ui.h2("Class 11 & 12 results"),
                publish,
                theoryOnly,
                labeled("Terminal / exam", terminal),
                labeled("Message to students", message));

        // Marksheet header card — one field per CT_FIELDS entry, two-column grid.
        GridPane grid = new GridPane();
        grid.setHgap(14);
        grid.setVgap(12);
        int r = 0, c = 0;
        for (String[] f : CT_FIELDS) {
            String key = f[0], label = f[1], def = f[2];
            TextField tf = new TextField(str(ms, key, def));
            tf.setPromptText(def);
            headerFields.put(key, tf);
            VBox cell = labeled(label, tf);
            GridPane.setHgrow(cell, Priority.ALWAYS);
            grid.add(cell, c, r);
            if (++c == 2) { c = 0; r++; }
        }
        // Two equal-width columns.
        javafx.scene.layout.ColumnConstraints cc = new javafx.scene.layout.ColumnConstraints();
        cc.setPercentWidth(50);
        javafx.scene.layout.ColumnConstraints cc2 = new javafx.scene.layout.ColumnConstraints();
        cc2.setPercentWidth(50);
        grid.getColumnConstraints().setAll(cc, cc2);
        VBox headerCard = Ui.card(Ui.h2("Marksheet header"), grid);

        // Actions.
        javafx.scene.control.Button save = Ui.primary("Save Settings");
        javafx.scene.control.Button reload = Ui.outlined("Reload");
        save.setOnAction(e -> save(save, reload));
        reload.setOnAction(e -> {
            msg.setText("");
            root.getChildren().setAll(Ui.h2(title()), loadingNode());
            load();
        });
        HBox actions = new HBox(10, save, reload, Ui.grow(), msg);
        actions.setAlignment(Pos.CENTER_LEFT);

        root.getChildren().setAll(Ui.h2(title()), publishCard, headerCard, actions);
    }

    // ------------------------------------------------------------------ save

    private void save(javafx.scene.control.Button save, javafx.scene.control.Button reload) {
        save.setDisable(true);
        reload.setDisable(true);
        save.setText("Saving…");
        msg.setText("");

        // root update — mirrors controlDb.ref().update({...}) in saveController().
        Map<String, Object> rootPatch = new LinkedHashMap<>();
        rootPatch.put("resultControl11and12", publish.isSelected());
        rootPatch.put("theoryOnly11and12", theoryOnly.isSelected());
        rootPatch.put("terminalof11and12", terminal.getText().trim());
        rootPatch.put("11and12Mesg", message.getText().trim());

        // marksheetSettings11and12 update — mirrors CT_FIELDS.forEach(...).
        Map<String, Object> ms = new LinkedHashMap<>();
        for (String[] f : CT_FIELDS) {
            TextField tf = headerFields.get(f[0]);
            ms.put(f[0], tf == null ? "" : tf.getText().trim());
        }

        Bg.run(() -> {
            Rtdb.patch(DB, "", rootPatch);
            Rtdb.patch(DB, "marksheetSettings11and12", ms);
        }, () -> {
            save.setDisable(false);
            reload.setDisable(false);
            save.setText("Save Settings");
            ok("Settings saved.");
        }, err -> {
            save.setDisable(false);
            reload.setDisable(false);
            save.setText("Save Settings");
            err("Save failed: " + safe(err));
        });
    }

    // --------------------------------------------------------------- helpers

    private Node loadingNode() {
        ProgressIndicator pi = new ProgressIndicator();
        pi.setPrefSize(36, 36);
        HBox box = new HBox(10, pi, Ui.muted("Loading…"));
        box.setAlignment(Pos.CENTER_LEFT);
        box.setPadding(new Insets(8, 0, 0, 0));
        return box;
    }

    private VBox labeled(String label, Node field) {
        Label l = new Label(label);
        l.setStyle("-fx-font-weight:600;");
        VBox v = new VBox(5, l, field);
        if (field instanceof TextField tf) Ui.hgrow(tf);
        return v;
    }

    private void ok(String t) {
        msg.setText(t);
        msg.setStyle("-fx-text-fill:#2E7D32;-fx-font-weight:600;");
    }

    private void err(String t) {
        msg.setText(t);
        msg.setStyle("-fx-text-fill:#C62828;-fx-font-weight:600;");
    }

    private static String safe(Throwable t) {
        return t == null ? "Unknown error" : (t.getMessage() == null ? t.toString() : t.getMessage());
    }

    private static JsonObject obj(JsonObject o, String k) {
        return (o != null && o.has(k) && o.get(k).isJsonObject()) ? o.getAsJsonObject(k) : new JsonObject();
    }

    private static String str(JsonObject o, String k, String def) {
        if (o == null || !o.has(k) || o.get(k).isJsonNull()) return def;
        try { return o.get(k).getAsString(); } catch (Exception e) { return def; }
    }

    /**
     * Firebase-flexible boolean read (see NewResultControl.getFlexibleBoolean):
     * accepts Boolean true/false, numbers 1/0, and the strings
     * "true"/"false"/"published"/"unpublished"/"1"/"0".
     */
    private static boolean flexBool(JsonObject o, String k) {
        if (o == null || !o.has(k) || o.get(k).isJsonNull()) return false;
        JsonElement el = o.get(k);
        try {
            if (el.isJsonPrimitive()) {
                var p = el.getAsJsonPrimitive();
                if (p.isBoolean()) return p.getAsBoolean();
                if (p.isNumber()) return p.getAsInt() == 1;
            }
        } catch (Exception ignored) { /* fall through to string parse */ }
        String s = "";
        try { s = el.getAsString().trim().toLowerCase(); } catch (Exception ignored) { /* keep "" */ }
        return s.equals("true") || s.equals("published") || s.equals("publish") || s.equals("1");
    }
}