package com.bikash.digitalhss.desktop.ui.screens;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.backend.Supabase;
import com.bikash.digitalhss.desktop.ui.Anim;
import com.bikash.digitalhss.desktop.ui.Icons;
import com.bikash.digitalhss.desktop.ui.Menu;
import com.bikash.digitalhss.desktop.ui.Page;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Landing dashboard: hero greeting, live school stats, quick actions and the
 * full tool grid — modern desktop take on the Android home experience.
 */
public class DashboardPage implements Page {

    private static final List<String> QUICK_TITLES = List.of(
            "Enter Marks", "Manage Students", "Record View", "View Reports",
            "Manage Classes", "Feedback Replies");

    private final List<Menu.Section> sections;
    private final Consumer<Menu.Item> opener;
    private final String accessSummary;
    private final int openFeedbackCount;

    private final Label studentsNum = statNum();
    private final Label classesNum = statNum();
    private final Label subjectsNum = statNum();

    public DashboardPage(List<Menu.Section> sections, Consumer<Menu.Item> opener,
                         String accessSummary, int openFeedbackCount) {
        this.sections = sections;
        this.opener = opener;
        this.accessSummary = accessSummary;
        this.openFeedbackCount = openFeedbackCount;
    }

    @Override public String title() { return "Dashboard"; }
    @Override public String icon()  { return "dashboard"; }

    @Override
    public Node build() {
        VBox root = new VBox(22, hero(), statRow(), quickActions(), allTools());
        root.setPadding(new Insets(2, 2, 20, 2));
        loadStats();
        Anim.enter(root);
        return root;
    }

    // ── Hero ───────────────────────────────────────────────────────────────

    private Node hero() {
        Session s = Session.get();
        String name = s.displayName != null && !s.displayName.isBlank() ? s.displayName : "Teacher";

        Label hi = Ui.styled(new Label(timeGreeting() + ", " + name), "dash-hero-title");
        Label sub = Ui.styled(new Label(
                LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.US))
                        + "  ·  " + accessLine()), "dash-hero-sub");
        sub.setWrapText(true);
        sub.setMaxWidth(640);

        VBox text = new VBox(6, hi, sub);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(text, Priority.ALWAYS);

        Label exam = Ui.styled(new Label(Config.DEFAULT_EXAM_LABEL), "dash-hero-pill");
        Label school = Ui.styled(new Label(Config.SCHOOL_NAME), "dash-hero-pill");
        VBox pills = new VBox(8, exam, school);
        pills.setAlignment(Pos.CENTER_RIGHT);

        HBox row = new HBox(18, text, pills);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("dash-hero");
        return row;
    }

    private String accessLine() {
        if (accessSummary == null || accessSummary.isBlank()) return "Welcome back to your teacher portal";
        return accessSummary.replaceFirst("^Access: ", "");
    }

    private static String timeGreeting() {
        int h = LocalTime.now().getHour();
        if (h < 12) return "Good morning";
        if (h < 17) return "Good afternoon";
        return "Good evening";
    }

    // ── Stats ──────────────────────────────────────────────────────────────

    private Node statRow() {
        Node students = statCard("students", "#1565C0", studentsNum, "Students");
        Node classes = statCard("classes", "#EA580C", classesNum, "Classes");
        Node subjects = statCard("subjects", "#7C3AED", subjectsNum, "Subjects");

        Label fbNum = statNum();
        fbNum.setText(String.valueOf(openFeedbackCount));
        Node feedback = statCard("inbox", openFeedbackCount > 0 ? "#DC2626" : "#16A34A",
                fbNum, "Open feedback");
        feedback.setOnMouseClicked(e -> openByTitle("Feedback Replies"));
        feedback.setStyle("-fx-cursor: hand;");

        HBox row = new HBox(14, students, classes, subjects, feedback);
        for (Node n : row.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);
        return row;
    }

    private static Label statNum() {
        return Ui.styled(new Label("…"), "stat-num");
    }

    private Node statCard(String icon, String accent, Label num, String caption) {
        StackPane badge = new StackPane(Icons.node(icon, 20, Color.web(accent)));
        badge.setMinSize(46, 46);
        badge.setMaxSize(46, 46);
        badge.setStyle(
                "-fx-background-color:" + accent + "18;"
                        + "-fx-background-radius:14;"
                        + "-fx-border-color:" + accent + "33;"
                        + "-fx-border-radius:14;"
                        + "-fx-border-width:1;");

        Label cap = Ui.styled(new Label(caption), "stat-label");
        VBox text = new VBox(2, num, cap);
        HBox card = new HBox(14, badge, text);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().add("stat-card");
        card.setMaxWidth(Double.MAX_VALUE);
        return card;
    }

    private void loadStats() {
        Bg.run(() -> new int[]{
                Supabase.from("students").select("id").limit(20000).list().size(),
                Supabase.from("classes").select("id").limit(1000).list().size(),
                Supabase.from("subjects").select("id").limit(1000).list().size(),
        }, counts -> {
            studentsNum.setText(String.valueOf(counts[0]));
            classesNum.setText(String.valueOf(counts[1]));
            subjectsNum.setText(String.valueOf(counts[2]));
        }, err -> {
            studentsNum.setText("—");
            classesNum.setText("—");
            subjectsNum.setText("—");
        });
    }

    // ── Quick actions ──────────────────────────────────────────────────────

    private Node quickActions() {
        FlowPane flow = tileFlow();
        for (String title : QUICK_TITLES) {
            Menu.Item it = findByTitle(title);
            if (it != null) flow.getChildren().add(tile(it, 250));
        }
        if (flow.getChildren().isEmpty()) return new VBox();
        return new VBox(12, sectionHeader("bolt", "Quick actions"), flow);
    }

    // ── Full tool grid ─────────────────────────────────────────────────────

    private Node allTools() {
        VBox box = new VBox(12, sectionHeader("grid", "All tools"));
        for (Menu.Section sec : sections) {
            Label secLabel = Ui.styled(new Label(sec.title.toUpperCase()), "stat-label");
            secLabel.setPadding(new Insets(10, 0, 0, 4));
            FlowPane flow = tileFlow();
            for (Menu.Item it : sec.items) flow.getChildren().add(tile(it, 258));
            box.getChildren().addAll(secLabel, flow);
        }
        return box;
    }

    private Node sectionHeader(String icon, String text) {
        Label l = Ui.styled(new Label(text), "section-title");
        l.setGraphic(Icons.node(icon, 17, Color.web(Config.PRIMARY)));
        l.setGraphicTextGap(8);
        return l;
    }

    private static FlowPane tileFlow() {
        FlowPane flow = new FlowPane(14, 14);
        flow.setPrefWrapLength(1080);
        return flow;
    }

    private Node tile(Menu.Item it, double width) {
        StackPane badge = new StackPane(Icons.node(it.icon, 20, Color.web(it.accent)));
        badge.setMinSize(44, 44);
        badge.setMaxSize(44, 44);
        badge.setStyle(
                "-fx-background-color:" + it.accent + "18;"
                        + "-fx-background-radius:13;"
                        + "-fx-border-color:" + it.accent + "30;"
                        + "-fx-border-radius:13;"
                        + "-fx-border-width:1;");

        Label title = Ui.styled(new Label(it.title), "tile-title");
        Label sub = Ui.styled(new Label(it.subtitle), "tile-desc");
        sub.setWrapText(true);
        sub.setMaxWidth(width - 100);
        VBox text = new VBox(3, title, sub);
        HBox.setHgrow(text, Priority.ALWAYS);

        Label arrow = Ui.styled(new Label("›"), "tile-arrow");

        HBox tileBox = new HBox(12, badge, text, arrow);
        tileBox.setAlignment(Pos.CENTER_LEFT);
        tileBox.getStyleClass().add("tile");
        tileBox.setPrefWidth(width);
        tileBox.setOnMouseClicked(e -> opener.accept(it));
        return tileBox;
    }

    private Menu.Item findByTitle(String title) {
        for (Menu.Section sec : sections)
            for (Menu.Item it : sec.items)
                if (it.title.equals(title)) return it;
        return null;
    }

    private void openByTitle(String title) {
        Menu.Item it = findByTitle(title);
        if (it != null) opener.accept(it);
    }
}
