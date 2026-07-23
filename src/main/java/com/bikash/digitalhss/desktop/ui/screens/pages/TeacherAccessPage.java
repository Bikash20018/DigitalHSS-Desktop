package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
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
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Admin-only: manage the sensitive {@code teacher_subject_access} table that
 * controls who may enter marks and who is an admin. That table is RLS-locked
 * (no anon policies), so all reads and writes go through {@code SECURITY DEFINER}
 * RPCs rather than direct REST. The current signed-in admin's email is passed as
 * {@code p_admin_email} (lower-cased) to every call.
 *
 * <p>Ported from the Android {@code AssignTeacherSubjectsActivity} and the web
 * teacher portal's access tooling. A {@code class_name}/{@code subject_name} of
 * {@code "*"} means "all classes" / "all subjects"; toggling Admin forces that
 * wildcard scope with mark-entry enabled.
 *
 * RPCs (authoritative signatures):
 * <ul>
 *   <li>{@code admin_get_teacher_subject_access(p_admin_email)} — all rows</li>
 *   <li>{@code admin_set_teacher_subject_access(p_admin_email, p_teacher_email,
 *       p_class_name, p_subject_name, p_can_enter_marks, p_is_admin, p_active,
 *       p_note)} — grant / upsert one row</li>
 *   <li>{@code admin_deactivate_teacher_subject_access(p_admin_email,
 *       p_teacher_email, p_class_name, p_subject_name)} — revoke</li>
 * </ul>
 */
public class TeacherAccessPage implements Page {

    private static final String ALL_CLASSES = "All Classes";
    private static final String ALL_SUBJECTS = "All Subjects";
    private static final String WILDCARD = "*";

    private final TextField teacherEmail = new TextField();
    private final ComboBox<String> classBox = new ComboBox<>();
    private final ComboBox<String> subjectBox = new ComboBox<>();
    private final CheckBox canEnterMarks = new CheckBox("Can enter marks");
    private final CheckBox isAdmin = new CheckBox("Admin (full access)");
    private final CheckBox active = new CheckBox("Active");
    private final TextField note = new TextField();
    private final Button grantBtn = Ui.primary("Grant access");
    private final Label formMsg = new Label();

    private final TableView<AccessRow> table = new TableView<>();

    @Override public String title() { return "Teacher Access"; }
    @Override public String icon() { return "teacher"; }

    @Override
    public Node build() {
        VBox root = new VBox(16, Ui.h2("Teacher Access"),
                Ui.muted("Admin only. Grant a teacher access to a class and subject, "
                        + "or revoke an existing grant. \"*\" means all classes / all subjects."));

        if (Session.get().email == null || Session.get().email.isBlank()) {
            root.getChildren().add(Ui.muted("You must be signed in to manage teacher access."));
            return root;
        }

        root.getChildren().addAll(buildForm(), buildTableCard());

        loadClasses();
        loadSubjects();
        loadAccess();
        return root;
    }

    // ------------------------------------------------------------------ form

    private Node buildForm() {
        teacherEmail.setPromptText("teacher@example.com");
        teacherEmail.setPrefWidth(280);

        classBox.setPromptText("Select class");
        classBox.setPrefWidth(180);
        classBox.setItems(FXCollections.observableArrayList(ALL_CLASSES));
        classBox.setValue(ALL_CLASSES);

        subjectBox.setPromptText("Select subject");
        subjectBox.setPrefWidth(220);
        subjectBox.setItems(FXCollections.observableArrayList(ALL_SUBJECTS));
        subjectBox.setValue(ALL_SUBJECTS);

        canEnterMarks.setSelected(true);
        active.setSelected(true);

        note.setPromptText("Note (optional)");
        HBox.setHgrow(note, Priority.ALWAYS);

        // Admin forces wildcard scope + mark entry, and locks the selectors.
        isAdmin.selectedProperty().addListener((o, was, admin) -> applyAdminScope(admin));

        grantBtn.setOnAction(e -> grant());

        HBox emailRow = labeled("Teacher email", teacherEmail);
        HBox scopeRow = new HBox(12,
                labeled("Class", classBox),
                labeled("Subject", subjectBox));
        scopeRow.setAlignment(Pos.CENTER_LEFT);

        HBox flagsRow = new HBox(18, canEnterMarks, isAdmin, active);
        flagsRow.setAlignment(Pos.CENTER_LEFT);

        HBox actionRow = new HBox(12, grantBtn, formMsg);
        actionRow.setAlignment(Pos.CENTER_LEFT);

        return Ui.card(Ui.h2("Grant access"), emailRow, scopeRow,
                labeled("Note", note), flagsRow, actionRow);
    }

    private void applyAdminScope(boolean admin) {
        classBox.setDisable(admin);
        subjectBox.setDisable(admin);
        if (admin) {
            classBox.setValue(ALL_CLASSES);
            subjectBox.setValue(ALL_SUBJECTS);
            canEnterMarks.setSelected(true);
        }
    }

    private HBox labeled(String label, Node field) {
        Label l = new Label(label);
        l.setMinWidth(110);
        HBox h = new HBox(10, l, field);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setPadding(new Insets(2, 0, 2, 0));
        return h;
    }

    // ----------------------------------------------------------------- table

    private Node buildTableCard() {
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(col("Teacher", r -> r.teacherEmail));
        table.getColumns().add(col("Class", r -> WILDCARD.equals(r.className) ? ALL_CLASSES : r.className));
        table.getColumns().add(col("Subject", r -> WILDCARD.equals(r.subjectName) ? ALL_SUBJECTS : r.subjectName));
        table.getColumns().add(col("Marks", r -> r.canEnterMarks ? "Yes" : "No"));
        table.getColumns().add(col("Admin", r -> r.isAdmin ? "Yes" : "No"));
        table.getColumns().add(col("Active", r -> r.active ? "Active" : "Inactive"));
        table.getColumns().add(col("Note", r -> r.note));
        table.getColumns().add(revokeColumn());
        table.setPrefHeight(420);
        table.setPlaceholder(new ProgressIndicator());

        return Ui.card(Ui.h2("Existing access"), table);
    }

    private TableColumn<AccessRow, String> col(String title, Function<AccessRow, String> get) {
        TableColumn<AccessRow, String> c = new TableColumn<>(title);
        c.setCellValueFactory(d -> new SimpleStringProperty(orDash(get.apply(d.getValue()))));
        return c;
    }

    private TableColumn<AccessRow, Void> revokeColumn() {
        TableColumn<AccessRow, Void> c = new TableColumn<>("");
        c.setSortable(false);
        c.setMinWidth(110);
        c.setCellFactory(tc -> new TableCell<>() {
            private final Button btn = Ui.ghost("Revoke");
            {
                btn.setStyle("-fx-text-fill:#c62828;");
                btn.setOnAction(e -> {
                    AccessRow row = getTableView().getItems().get(getIndex());
                    revoke(row);
                });
            }
            @Override protected void updateItem(Void item, boolean empty) {
                super.updateItem(item, empty);
                setGraphic(empty ? null : btn);
            }
        });
        return c;
    }

    // -------------------------------------------------------------- backend

    private String adminEmail() {
        String e = Session.get().email;
        return e == null ? "" : e.trim().toLowerCase(Locale.US);
    }

    private void loadClasses() {
        Bg.run(() -> Supabase.from("classes").select("name,sort_order").order("sort_order", true).list(),
                arr -> {
                    List<String> items = new ArrayList<>();
                    items.add(ALL_CLASSES);
                    items.addAll(names(arr, "name"));
                    classBox.setItems(FXCollections.observableArrayList(items));
                    classBox.setValue(ALL_CLASSES);
                },
                err -> { /* selectors keep their wildcard default */ });
    }

    private void loadSubjects() {
        Bg.run(() -> Supabase.from("subjects").select("name").order("name", true).list(),
                arr -> {
                    List<String> items = new ArrayList<>();
                    items.add(ALL_SUBJECTS);
                    items.addAll(names(arr, "name"));
                    subjectBox.setItems(FXCollections.observableArrayList(items));
                    subjectBox.setValue(ALL_SUBJECTS);
                },
                err -> { /* selectors keep their wildcard default */ });
    }

    private void loadAccess() {
        table.setPlaceholder(new ProgressIndicator());
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("p_admin_email", adminEmail());
        Bg.run(() -> Supabase.rpc("admin_get_teacher_subject_access", args),
                el -> {
                    List<AccessRow> rows = parseRows(el);
                    table.setItems(FXCollections.observableArrayList(rows));
                    table.setPlaceholder(new Label(rows.isEmpty()
                            ? "No teacher access granted yet."
                            : "No matching access."));
                },
                err -> table.setPlaceholder(new Label("Could not load access. "
                        + "You may not have admin rights.")));
    }

    private void grant() {
        String email = teacherEmail.getText() == null ? "" : teacherEmail.getText().trim().toLowerCase(Locale.US);
        if (!isValidEmail(email)) { fail("Enter a valid teacher email."); return; }

        boolean admin = isAdmin.isSelected();
        String className = admin ? WILDCARD : valueOrWildcard(classBox.getValue(), ALL_CLASSES);
        String subjectName = admin ? WILDCARD : valueOrWildcard(subjectBox.getValue(), ALL_SUBJECTS);
        boolean marks = admin || canEnterMarks.isSelected();
        boolean isActive = active.isSelected();
        String noteText = note.getText() == null ? "" : note.getText().trim();

        Map<String, Object> args = new LinkedHashMap<>();
        args.put("p_admin_email", adminEmail());
        args.put("p_teacher_email", email);
        args.put("p_class_name", className);
        args.put("p_subject_name", subjectName);
        args.put("p_can_enter_marks", marks);
        args.put("p_is_admin", admin);
        args.put("p_active", isActive);
        args.put("p_note", noteText.isEmpty() ? null : noteText);

        grantBtn.setDisable(true);
        progress("Saving…");
        Bg.run(() -> Supabase.rpc("admin_set_teacher_subject_access", args),
                el -> {
                    grantBtn.setDisable(false);
                    ok("Access saved for " + email + ".");
                    note.clear();
                    loadAccess();
                },
                err -> {
                    grantBtn.setDisable(false);
                    fail(message(err));
                });
    }

    private void revoke(AccessRow row) {
        if (!Ui.confirm("Remove access",
                "Remove " + row.scopeLabel() + " from " + row.teacherEmail + "?")) return;

        Map<String, Object> args = new LinkedHashMap<>();
        args.put("p_admin_email", adminEmail());
        args.put("p_teacher_email", row.teacherEmail);
        args.put("p_class_name", row.className);
        args.put("p_subject_name", row.subjectName);

        Bg.run(() -> Supabase.rpc("admin_deactivate_teacher_subject_access", args),
                el -> { ok("Access removed."); loadAccess(); },
                err -> Ui.error("Remove failed", message(err)));
    }

    // ---------------------------------------------------------------- parsing

    /** The list RPC may return a bare array or an object wrapping a rows array. */
    private static List<AccessRow> parseRows(JsonElement el) {
        List<AccessRow> out = new ArrayList<>();
        JsonArray arr = asArray(el);
        for (JsonElement e : arr) {
            if (e != null && e.isJsonObject()) out.add(AccessRow.from(e.getAsJsonObject()));
        }
        return out;
    }

    private static JsonArray asArray(JsonElement el) {
        if (el == null || el.isJsonNull()) return new JsonArray();
        if (el.isJsonArray()) return el.getAsJsonArray();
        if (el.isJsonObject()) {
            JsonObject o = el.getAsJsonObject();
            for (String key : new String[]{"data", "rows", "result"}) {
                if (o.has(key) && o.get(key).isJsonArray()) return o.getAsJsonArray(key);
            }
        }
        return new JsonArray();
    }

    private static List<String> names(JsonArray arr, String key) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : arr) {
            JsonObject o = e.getAsJsonObject();
            String n = str(o, key).trim();
            if (!n.isEmpty() && !out.contains(n)) out.add(n);
        }
        return out;
    }

    // ----------------------------------------------------------------- helpers

    private static String valueOrWildcard(String value, String allLabel) {
        if (value == null) return WILDCARD;
        String v = value.trim();
        return (v.isEmpty() || v.equals(allLabel)) ? WILDCARD : v;
    }

    private static boolean isValidEmail(String email) {
        return email != null && email.indexOf('@') > 0 && email.indexOf('@') < email.length() - 1;
    }

    private static String message(Throwable t) {
        return t == null || t.getMessage() == null || t.getMessage().isBlank()
                ? "Operation failed." : t.getMessage();
    }

    private static String orDash(String s) { return s == null || s.isBlank() ? "–" : s; }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static boolean bool(JsonObject o, String k) {
        if (!o.has(k) || o.get(k).isJsonNull()) return false;
        JsonElement e = o.get(k);
        try {
            if (e.getAsJsonPrimitive().isBoolean()) return e.getAsBoolean();
            String s = e.getAsString().trim();
            return "true".equalsIgnoreCase(s) || "t".equalsIgnoreCase(s) || "1".equals(s);
        } catch (Exception ex) {
            return false;
        }
    }

    private void progress(String t) { formMsg.setText(t); formMsg.getStyleClass().setAll("muted"); }
    private void ok(String t) { formMsg.setText(t); formMsg.getStyleClass().setAll("msg-ok"); }
    private void fail(String t) { formMsg.setText(t); formMsg.getStyleClass().setAll("msg-error"); }

    // ------------------------------------------------------------------- model

    private static final class AccessRow {
        final String teacherEmail;
        final String className;
        final String subjectName;
        final boolean canEnterMarks;
        final boolean isAdmin;
        final boolean active;
        final String note;

        AccessRow(String teacherEmail, String className, String subjectName,
                  boolean canEnterMarks, boolean isAdmin, boolean active, String note) {
            this.teacherEmail = teacherEmail;
            this.className = className;
            this.subjectName = subjectName;
            this.canEnterMarks = canEnterMarks;
            this.isAdmin = isAdmin;
            this.active = active;
            this.note = note;
        }

        static AccessRow from(JsonObject o) {
            String cls = str(o, "class_name");
            String sub = str(o, "subject_name");
            return new AccessRow(
                    str(o, "teacher_email"),
                    cls.isEmpty() ? WILDCARD : cls,
                    sub.isEmpty() ? WILDCARD : sub,
                    bool(o, "can_enter_marks"),
                    bool(o, "is_admin"),
                    bool(o, "active"),
                    str(o, "note"));
        }

        String scopeLabel() {
            if (isAdmin) return "Admin · Full access";
            String cls = WILDCARD.equals(className) ? ALL_CLASSES : "Class " + className;
            String sub = WILDCARD.equals(subjectName) ? ALL_SUBJECTS : subjectName;
            return cls + " · " + sub;
        }
    }
}
