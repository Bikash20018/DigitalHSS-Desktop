package com.bikash.digitalhss.desktop.ui.screens;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.CommandPalette;
import com.bikash.digitalhss.desktop.ui.Icons;
import com.bikash.digitalhss.desktop.ui.Menu;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Router;
import com.bikash.digitalhss.desktop.ui.Screen;
import com.bikash.digitalhss.desktop.ui.Theme;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The logged-in home: persistent sidebar (grouped by section) + top bar, with a
 * swappable content area. Replaces the Android MainActivity grid dashboard with a
 * single desktop window driven by {@link Menu}.
 */
public class HomeShell implements Screen {
    private final List<Menu.Section> sections;
    private final StackPane content = new StackPane();
    private final VBox navBox = new VBox(2);
    private final Label crumb = new Label();
    private final Label accessLabel = Ui.styled(new Label("Access: Loading..."), "muted");
    private final Map<Menu.Item, Button> navButtons = new IdentityHashMap<>();
    private Button dashButton;
    private Button activeNav;
    private boolean showingDashboard;
    private boolean adminAccess;
    private String accessSummary = "Access: Loading...";
    private int openFeedbackCount;

    public HomeShell() {
        this.sections = Menu.forRole(Session.get().isTeacher);
    }

    @Override
    public String title() { return Session.get().isTeacher ? "Teacher home" : "Home"; }

    @Override
    public Parent getRoot() {
        BorderPane root = new BorderPane();
        root.setLeft(buildSidebar());
        root.setTop(buildTopBar());
        content.getStyleClass().add("shell-content");
        content.setPadding(new Insets(24, 26, 24, 26));
        root.setCenter(content);
        loadTeacherHomeMeta();
        openDashboard();

        // Global shortcuts, registered once the shell is attached to a scene.
        root.sceneProperty().addListener((o, oldScene, scene) -> {
            if (scene == null) return;
            scene.getAccelerators().put(KeyCombination.keyCombination("Shortcut+K"), this::openPalette);
            scene.getAccelerators().put(KeyCombination.keyCombination("Shortcut+D"), this::openDashboard);
        });
        return root;
    }

    /** Open the Ctrl+K command palette (public so devtools can render it). */
    public void openPalette() {
        CommandPalette.open(visibleSections(), this::openItem, this::openDashboard);
    }

    private Region buildSidebar() {
        Session s = Session.get();
        StackPane logo = new StackPane(Ui.schoolLogo(32));
        logo.setMinSize(44, 44); logo.setMaxSize(44, 44);
        logo.getStyleClass().add("brand-logo");
        Label brand = Ui.styled(new Label(Config.APP_NAME), "brand");
        Label brandSub = Ui.styled(new Label(s.isTeacher ? "Teacher portal" : "Student portal"), "brand-sub");
        HBox head = new HBox(12, logo, new VBox(2, brand, brandSub));
        head.setAlignment(Pos.CENTER_LEFT);
        head.setPadding(new Insets(22, 16, 16, 16));

        dashButton = navItem("dashboard", "Dashboard", this::openDashboard);
        rebuildNav();
        navBox.setPadding(new Insets(4, 12, 12, 12));
        navBox.setSpacing(3);

        ScrollPane sc = new ScrollPane(navBox);
        sc.setFitToWidth(true);
        sc.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sc.getStyleClass().add("nav-scroll");
        sc.setStyle("-fx-background:transparent;-fx-background-color:transparent;");
        VBox.setVgrow(sc, Priority.ALWAYS);

        Label foot = Ui.styled(new Label("v" + Config.APP_VERSION + "  ·  " + Config.SCHOOL_NAME), "side-foot");
        foot.setWrapText(true);
        foot.setPadding(new Insets(10, 16, 16, 16));
        foot.setMaxWidth(248);

        VBox side = new VBox(head, sc, foot);
        side.getStyleClass().add("sidebar");
        side.setPrefWidth(258);
        side.setMinWidth(258);
        return side;
    }

    private Region buildTopBar() {
        Session s = Session.get();
        crumb.getStyleClass().setAll("crumb");
        accessLabel.getStyleClass().setAll("access-chip");
        accessLabel.setGraphic(Icons.node("assign", 14, Color.web("#1565C0")));
        accessLabel.setGraphicTextGap(7);
        accessLabel.setMaxWidth(300);
        Tooltip accessTip = new Tooltip();
        accessTip.textProperty().bind(accessLabel.textProperty());
        Tooltip.install(accessLabel, accessTip);

        // Command-palette trigger, styled like a modern pill search.
        Label kbd = Ui.styled(new Label("Ctrl K"), "kbd");
        Label searchText = new Label("Search tools…");
        searchText.setGraphic(Icons.node("search", 15, Color.web("#64748b")));
        searchText.setGraphicTextGap(8);
        searchText.setStyle("-fx-text-fill: -muted-color;");
        HBox search = new HBox(22, searchText, kbd);
        search.setAlignment(Pos.CENTER_LEFT);
        search.getStyleClass().add("searchbar");
        search.setPrefWidth(240);
        search.setOnMouseClicked(e -> openPalette());

        // Light/dark toggle.
        Button themeBtn = new Button();
        themeBtn.getStyleClass().add("icon-btn");
        themeBtn.setTooltip(new Tooltip("Toggle dark mode"));
        Runnable syncThemeIcon = () -> themeBtn.setGraphic(
                Icons.node(Theme.isDark() ? "sun" : "moon", 17, Color.web("#64748b")));
        syncThemeIcon.run();
        themeBtn.setOnAction(e -> {
            Theme.toggle();
            syncThemeIcon.run();
            // Refresh access chip icon contrast for the new theme.
            accessLabel.setGraphic(Icons.node("assign", 14,
                    Theme.isDark() ? Color.web("#60a5fa") : Color.web("#1565C0")));
        });

        // Signed-in user chip.
        String name = s.displayName != null ? s.displayName : s.email;
        Label user = new Label(name);
        user.getStyleClass().add("muted");
        HBox userChip = new HBox(9, Ui.avatar(name, 28), user);
        userChip.setAlignment(Pos.CENTER_LEFT);
        userChip.getStyleClass().add("user-chip");

        Button logout = Ui.outlined("Sign out");
        logout.setGraphic(Icons.node("logout", 15, Color.web("#1565C0")));
        logout.setGraphicTextGap(8);
        logout.setOnAction(e -> {
            if (Ui.confirm("Sign out", "Are you sure you want to sign out?")) {
                Session.get().clear();
                Router.get().reset(new LoginScreen());
            }
        });

        HBox bar = new HBox(12, crumb, Ui.grow(), search, accessLabel, themeBtn, userChip, logout);
        bar.setAlignment(Pos.CENTER_LEFT);
        bar.setPadding(new Insets(12, 22, 12, 22));
        bar.getStyleClass().add("topbar");
        return bar;
    }

    private void rebuildNav() {
        navBox.getChildren().clear();
        navButtons.clear();
        navBox.getChildren().add(dashButton);

        for (Menu.Section sec : visibleSections()) {
            navBox.getChildren().add(sectionLabel(sec.title));
            for (Menu.Item it : sec.items) {
                Button b = navItem(it.icon, navText(it), () -> openItem(it));
                navButtons.put(it, b);
                navBox.getChildren().add(b);
            }
        }
    }

    private List<Menu.Section> visibleSections() {
        List<Menu.Section> out = new ArrayList<>();
        for (Menu.Section sec : sections) {
            List<Menu.Item> items = sec.items.stream()
                    .filter(it -> !it.adminOnly || adminAccess)
                    .toList();
            if (!items.isEmpty()) out.add(new Menu.Section(sec.title, sec.accent, items));
        }
        return out;
    }

    private String navText(Menu.Item it) {
        if ("Feedback Replies".equals(it.title) && openFeedbackCount > 0) {
            return it.title + " (" + Math.min(openFeedbackCount, 99) + ")";
        }
        return it.title;
    }

    private Label sectionLabel(String text) {
        Label l = new Label(text.toUpperCase());
        l.getStyleClass().add("nav-section");
        l.setPadding(new Insets(14, 12, 4, 14));
        return l;
    }

    private Button navItem(String iconKey, String text, Runnable action) {
        Button b = new Button(text);
        b.setGraphic(Icons.node(iconKey, 18, Color.web("#E8EEF7")));
        b.setGraphicTextGap(12);
        b.getStyleClass().add("nav-item");
        b.setMaxWidth(Double.MAX_VALUE);
        b.setAlignment(Pos.CENTER_LEFT);
        if (action != null) b.setOnAction(e -> action.run());
        return b;
    }

    private void setActive(Button b) {
        if (activeNav != null) activeNav.getStyleClass().remove("nav-item-active");
        activeNav = b;
        if (b != null) b.getStyleClass().add("nav-item-active");
    }

    private void openDashboard() {
        showingDashboard = true;
        setActive(dashButton);
        show(new DashboardPage(visibleSections(), this::openItem, accessSummary, openFeedbackCount));
    }

    /** Open a menu item's page and mark its sidebar button active. */
    public void openItem(Menu.Item item) {
        if (item.adminOnly && !adminAccess) {
            com.bikash.digitalhss.desktop.ui.Toast.error("Admin access required — this tool needs full access.");
            return;
        }
        showingDashboard = false;
        setActive(navButtons.get(item));
        show(item.page.get());
    }

    private void show(Page page) {
        crumb.setText(page.title());
        Node node;
        try {
            node = page.build();
        } catch (Exception ex) {
            node = errorBox(ex);
        }
        ScrollPane sp = new ScrollPane(node);
        sp.setFitToWidth(true);
        sp.setStyle("-fx-background:transparent;-fx-background-color:transparent;");
        content.getChildren().setAll(sp);
        com.bikash.digitalhss.desktop.ui.Anim.enter(node);
    }

    private Node errorBox(Exception ex) {
        return Ui.card(Ui.h2("Couldn't open this page"),
                Ui.muted(ex.getMessage() != null ? ex.getMessage() : ex.toString()));
    }

    private void loadTeacherHomeMeta() {
        String email = Session.get().email;
        if (email == null || email.isBlank()) {
            accessSummary = "Access: Login required";
            accessLabel.setText(accessSummary);
            return;
        }

        Bg.run(() -> {
            JsonObject args = new JsonObject();
            args.addProperty("p_teacher_email", email.trim().toLowerCase());
            JsonArray rows = Supabase.rpc("get_teacher_subject_access", args).getAsJsonArray();
            int feedback = Supabase.from("student_feedback")
                    .select("id")
                    .eq("status", "open")
                    .limit(1000)
                    .list()
                    .size();
            return new TeacherHomeMeta(isAdmin(rows), accessSummary(rows), feedback);
        }, meta -> {
            boolean adminChanged = adminAccess != meta.admin;
            adminAccess = meta.admin;
            accessSummary = meta.accessSummary;
            openFeedbackCount = meta.openFeedbackCount;
            accessLabel.setText(accessSummary);
            rebuildNav();
            if (showingDashboard || adminChanged) openDashboard();
        }, err -> {
            accessSummary = "Access: Unable to load";
            accessLabel.setText(accessSummary);
            if (showingDashboard) openDashboard();
        });
    }

    private static boolean isAdmin(JsonArray rows) {
        for (JsonElement e : rows) {
            JsonObject row = e.getAsJsonObject();
            if (bool(row, "is_admin") && bool(row, "can_enter_marks") && bool(row, "active")) {
                return true;
            }
        }
        return false;
    }

    private static String accessSummary(JsonArray rows) {
        if (rows == null || rows.isEmpty()) return "Access: No subject assigned";
        Map<String, Set<String>> byClass = new LinkedHashMap<>();

        for (JsonElement e : rows) {
            JsonObject row = e.getAsJsonObject();
            if (!bool(row, "can_enter_marks") || !bool(row, "active")) continue;
            if (bool(row, "is_admin")) return "Access: Full Access";

            String className = str(row, "class_name");
            String subjectName = str(row, "subject_name");
            if (className.isBlank() || subjectName.isBlank()) continue;

            String displayClass = "*".equals(className) ? "All Classes" : "Class " + className;
            String displaySubject = "*".equals(subjectName) ? "All Subjects" : subjectName;
            byClass.computeIfAbsent(displayClass, k -> new LinkedHashSet<>()).add(displaySubject);
        }

        if (byClass.isEmpty()) return "Access: No subject assigned";
        List<String> parts = new ArrayList<>();
        byClass.forEach((cls, subjects) -> parts.add(cls + ": " + String.join(", ", subjects)));
        return "Access: " + String.join(" | ", parts);
    }

    private static boolean bool(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() && o.get(k).getAsBoolean();
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString().trim() : "";
    }

    private record TeacherHomeMeta(boolean admin, String accessSummary, int openFeedbackCount) {}
}
