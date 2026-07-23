package com.bikash.digitalhss.desktop.ui.screens.pages;

import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Anim;
import com.bikash.digitalhss.desktop.ui.Icons;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Toast;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Teacher: manage students per class — add, rename, delete.
 * Behaviour matches Android {@code ManageStudentsActivity}:
 * <ul>
 *   <li>Rename changes <em>only the name</em> (roll + marks stay linked by id)</li>
 *   <li>Delete warns that all marks for the student are removed permanently</li>
 *   <li>Duplicate roll numbers in the same class are blocked before insert</li>
 * </ul>
 * Layout is a desktop take on the Android teal header + panels.
 */
public class ManageStudentsPage implements Page {
    private final ComboBox<String> classBox = new ComboBox<>();
    private final TextField nameField = new TextField();
    private final TextField rollField = new TextField();
    private final TextField searchField = new TextField();
    private final VBox listBox = new VBox(10);
    private final Label countPill = new Label("0 students");
    private final Label msg = new Label();
    private final Label footerHint = Ui.styled(
            new Label("Rename only changes the name — roll number and marks stay the same."),
            "ms-footer");
    private Button addBtn;

    private final List<JsonObject> all = new ArrayList<>();

    @Override public String title() { return "Manage Students"; }
    @Override public String icon() { return "students"; }

    @Override
    public Node build() {
        VBox root = new VBox(16, buildHero(), buildAddPanel(), buildListPanel(), footerHint);
        root.getStyleClass().add("ms-root");
        loadClasses();
        Anim.enter(root);
        return root;
    }

    // ─── Hero (Android-style teal header band) ─────────────────────────────

    private Node buildHero() {
        Label title = Ui.styled(new Label("Manage Students"), "ms-hero-title");
        Label sub = Ui.styled(new Label("Add, review, and maintain class records"), "ms-hero-sub");

        StackPane iconBadge = new StackPane(Icons.node("students", 26, Color.WHITE));
        iconBadge.getStyleClass().add("ms-hero-icon");
        iconBadge.setMinSize(48, 48);
        iconBadge.setMaxSize(48, 48);

        VBox titles = new VBox(2, title, sub);
        titles.setAlignment(Pos.CENTER_LEFT);
        HBox top = new HBox(14, iconBadge, titles);
        top.setAlignment(Pos.CENTER_LEFT);

        Label classLbl = Ui.styled(new Label("Selected Class"), "ms-class-label");
        classBox.setPromptText("Select a class");
        classBox.setPrefWidth(280);
        classBox.setMaxWidth(Double.MAX_VALUE);
        classBox.getStyleClass().add("ms-class-combo");
        HBox.setHgrow(classBox, Priority.ALWAYS);
        classBox.valueProperty().addListener((o, a, b) -> renderList(b));

        countPill.getStyleClass().add("ms-count");
        countPill.setMinWidth(96);
        countPill.setAlignment(Pos.CENTER);

        VBox classCol = new VBox(4, classLbl, classBox);
        classCol.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(classCol, Priority.ALWAYS);

        searchField.setPromptText("Search name or roll…");
        searchField.getStyleClass().add("ms-search");
        searchField.setPrefWidth(200);
        searchField.textProperty().addListener((o, a, b) -> applyFilter());

        HBox classPanel = new HBox(12, classCol, searchField, countPill);
        classPanel.setAlignment(Pos.BOTTOM_LEFT);
        classPanel.getStyleClass().add("ms-class-panel");
        classPanel.setPadding(new Insets(12));

        VBox hero = new VBox(16, top, classPanel);
        hero.getStyleClass().add("ms-hero");
        hero.setPadding(new Insets(22, 22, 18, 22));
        return hero;
    }

    // ─── New student panel ─────────────────────────────────────────────────

    private Node buildAddPanel() {
        Label heading = Ui.styled(new Label("New Student"), "card-title");
        Label hint = Ui.styled(new Label("Name + unique roll number for the selected class"), "muted");

        nameField.setPromptText("Student name");
        nameField.getStyleClass().add("ms-input");
        Ui.hgrow(nameField);

        rollField.setPromptText("Roll number");
        rollField.getStyleClass().add("ms-input");
        rollField.setPrefWidth(140);

        addBtn = Ui.soft("Add Student");
        addBtn.setMinWidth(130);
        addBtn.setOnAction(e -> addStudent());
        nameField.setOnAction(e -> rollField.requestFocus());
        rollField.setOnAction(e -> addStudent());

        HBox fields = new HBox(10, nameField, rollField, addBtn);
        fields.setAlignment(Pos.CENTER_LEFT);

        msg.getStyleClass().add("ms-msg");
        msg.setManaged(false);
        msg.setVisible(false);

        VBox panel = new VBox(12, heading, hint, fields, msg);
        panel.getStyleClass().addAll("card", "ms-panel");
        panel.setPadding(new Insets(18));
        return panel;
    }

    // ─── Student list ──────────────────────────────────────────────────────

    private Node buildListPanel() {
        Label heading = Ui.styled(new Label("Students"), "card-title");
        Label sub = Ui.styled(new Label("Rename keeps roll & marks · Delete removes marks too"), "muted");
        HBox head = new HBox(12, heading, Ui.grow(), sub);
        head.setAlignment(Pos.CENTER_LEFT);

        listBox.getChildren().add(Ui.emptyState("students", "Select a class",
                "Pick a class above to load its students."));
        listBox.setPadding(new Insets(4, 0, 4, 0));

        VBox panel = new VBox(12, head, listBox);
        panel.getStyleClass().addAll("card", "ms-list-panel");
        panel.setPadding(new Insets(16));
        VBox.setVgrow(listBox, Priority.ALWAYS);
        return panel;
    }

    // ─── Data ──────────────────────────────────────────────────────────────

    private void loadClasses() {
        Bg.run(() -> Supabase.from("classes").select("name,sort_order").order("sort_order", true).list(),
                arr -> {
                    List<String> names = new ArrayList<>();
                    for (JsonElement e : arr) names.add(e.getAsJsonObject().get("name").getAsString());
                    classBox.setItems(FXCollections.observableArrayList(names));
                    if (names.isEmpty()) {
                        showMsg("No classes found. Create classes from Manage Classes first.", true);
                    }
                },
                err -> showMsg("Could not load classes.", true));
    }

    private void renderList(String className) {
        all.clear();
        listBox.getChildren().setAll(centeredSpinner());
        if (className == null || className.isBlank()) {
            listBox.getChildren().setAll(Ui.emptyState("students", "Select a class",
                    "Pick a class above to load its students."));
            updateCount(0);
            return;
        }
        Bg.run(() -> Supabase.from("students").select("id,name,roll_number")
                        .eq("class_name", className).order("roll_number", true).list(),
                arr -> {
                    all.clear();
                    for (JsonElement e : arr) all.add(e.getAsJsonObject());
                    applyFilter();
                },
                err -> listBox.getChildren().setAll(
                        Ui.emptyState("students", "Couldn't load", "Check your connection and try again.")));
    }

    private void applyFilter() {
        String q = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();
        List<JsonObject> shown = new ArrayList<>();
        for (JsonObject s : all) {
            String name = str(s, "name").toLowerCase();
            String roll = str(s, "roll_number").toLowerCase();
            if (q.isEmpty() || name.contains(q) || roll.contains(q)) shown.add(s);
        }
        updateCount(all.size());
        listBox.getChildren().clear();
        if (all.isEmpty()) {
            listBox.getChildren().add(Ui.emptyState("student-entry", "No students in this class yet",
                    "Add the first student using the form above."));
            return;
        }
        if (shown.isEmpty()) {
            listBox.getChildren().add(Ui.emptyState("record-view", "No matches",
                    "Try a different search."));
            return;
        }
        for (JsonObject s : shown) listBox.getChildren().add(row(s));
        Anim.fadeIn(listBox, 200);
    }

    private void updateCount(int n) {
        countPill.setText(n + (n == 1 ? " student" : " students"));
    }

    private Node row(JsonObject s) {
        String name = str(s, "name");
        String roll = str(s, "roll_number");
        long id = s.get("id").getAsLong();

        Node avatar = Ui.avatar(name, 44);
        Label nm = new Label(name);
        nm.getStyleClass().add("ms-row-name");
        Label rl = Ui.pill("Roll " + roll, "neutral");
        VBox info = new VBox(4, nm, rl);
        info.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(info, Priority.ALWAYS);

        Button rename = Ui.outlined("Rename");
        rename.getStyleClass().add("ms-row-btn");
        rename.setOnAction(e -> renameStudent(id, name));

        Button del = Ui.danger("Delete");
        del.getStyleClass().add("ms-row-btn");
        del.setOnAction(e -> deleteStudent(name, id));

        HBox actions = new HBox(8, rename, del);
        actions.setAlignment(Pos.CENTER_RIGHT);

        HBox row = new HBox(14, avatar, info, actions);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().addAll("list-item", "ms-row");
        return row;
    }

    // ─── Actions (Android-aligned) ─────────────────────────────────────────

    private void addStudent() {
        String cls = classBox.getValue();
        String name = nameField.getText() == null ? "" : nameField.getText().trim();
        String rollStr = rollField.getText() == null ? "" : rollField.getText().trim();

        if (cls == null || cls.isBlank()) { showMsg("Select a class first.", true); return; }
        if (name.length() < 2) { showMsg("Please enter a valid name.", true); return; }
        if (rollStr.isEmpty()) { showMsg("Please enter roll number.", true); return; }

        final long roll;
        try {
            roll = Long.parseLong(rollStr);
            if (roll < 0) throw new NumberFormatException();
        } catch (NumberFormatException ex) {
            showMsg("Please enter a valid roll number.", true);
            return;
        }

        // Local duplicate check (same class).
        for (JsonObject s : all) {
            try {
                if (s.get("roll_number").getAsLong() == roll) {
                    showMsg("Roll number " + roll + " already exists in " + cls + ".", true);
                    return;
                }
            } catch (Exception ignored) {}
        }

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("name", name);
        row.put("class_name", cls);
        row.put("roll_number", roll);
        row.put("teacher_id", Session.get().email);
        row.put("teacher_name", Session.get().displayName);

        setAdding(true);
        showMsg("Adding…", false);
        Bg.run(() -> {
            // Server-side duplicate guard (race-safe).
            JsonArray existing = Supabase.from("students").select("id")
                    .eq("class_name", cls)
                    .eq("roll_number", roll)
                    .limit(1)
                    .list();
            if (existing != null && !existing.isEmpty()) {
                throw new RuntimeException("Roll number " + roll + " already exists in " + cls);
            }
            Supabase.insert("students", row);
            return null;
        }, v -> {
            setAdding(false);
            nameField.clear();
            rollField.clear();
            nameField.requestFocus();
            showMsg("Student added.", false);
            Toast.success("Student added");
            renderList(cls);
        }, e -> {
            setAdding(false);
            String m = e.getMessage() == null ? "Could not add student." : e.getMessage();
            if (m.contains("already exists") || m.contains("duplicate") || m.contains("23505")) {
                m = "Roll number " + roll + " already exists in " + cls + ".";
            }
            showMsg(m, true);
            Toast.error(m);
        });
    }

    /**
     * Android parity: only the name is updated. Roll number and all marks
     * (keyed by student_id) stay exactly the same.
     */
    private void renameStudent(long studentId, String currentName) {
        Optional<String> res = Ui.promptText(
                "Rename Student",
                "Only the name changes — this student's roll number and all entered marks stay exactly the same.",
                currentName,
                "Rename");
        if (res.isEmpty()) return;
        String newName = res.get().trim();
        if (newName.length() < 2) {
            Toast.error("Please enter a valid name");
            return;
        }
        if (newName.equals(currentName)) {
            Toast.info("Name unchanged");
            return;
        }

        Map<String, Object> patch = new LinkedHashMap<>();
        patch.put("name", newName);
        Bg.run(() -> Supabase.update("students", patch, "id=eq." + studentId),
                v -> {
                    Toast.success("Student renamed — marks kept");
                    renderList(classBox.getValue());
                },
                e -> {
                    Toast.error("Rename failed");
                    Ui.error("Rename failed", e.getMessage() != null ? e.getMessage()
                            : "Check students update policy.");
                });
    }

    private void deleteStudent(String name, long id) {
        boolean ok = Ui.confirm(
                "Delete Student",
                "Delete " + name + "?\n\nThis also permanently removes ALL marks entered for this student, "
                        + "in every subject. This cannot be undone.",
                true);
        if (!ok) return;
        Bg.run(() -> { Supabase.delete("students", "id=eq." + id); return null; },
                v -> {
                    Toast.success("Student deleted");
                    renderList(classBox.getValue());
                },
                e -> {
                    Toast.error("Delete failed");
                    Ui.error("Delete failed", e.getMessage());
                });
    }

    // ─── Helpers ───────────────────────────────────────────────────────────

    private void setAdding(boolean busy) {
        if (addBtn != null) {
            addBtn.setDisable(busy);
            addBtn.setText(busy ? "Adding…" : "Add Student");
        }
        nameField.setDisable(busy);
        rollField.setDisable(busy);
    }

    private void showMsg(String text, boolean error) {
        msg.setText(text);
        msg.getStyleClass().setAll(error ? "msg-error" : "msg-ok", "ms-msg");
        msg.setManaged(true);
        msg.setVisible(true);
    }

    private static Node centeredSpinner() {
        ProgressIndicator p = new ProgressIndicator();
        p.setMaxSize(40, 40);
        StackPane sp = new StackPane(p);
        sp.setPadding(new Insets(40));
        return sp;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }
}
