package com.bikash.digitalhss.desktop.ui.screens;

import com.bikash.digitalhss.desktop.Config;
import com.bikash.digitalhss.desktop.backend.FirebaseAuth;
import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.ui.Icons;
import com.bikash.digitalhss.desktop.ui.Router;
import com.bikash.digitalhss.desktop.ui.Screen;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.util.Bg;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.PauseTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Circle;
import javafx.scene.text.TextAlignment;
import javafx.util.Duration;

/**
 * Professional desktop split-panel login.
 * Left: branded hero with school logo, feature list.
 * Right: clean sign-in form.
 * Smooth staggered entrance animations.
 */
public class LoginScreen implements Screen {

    private boolean passwordRevealed = false;
    private final Label msg = new Label();
    private TextField emailField;
    private PasswordField passField;
    private TextField passVisible;
    private Button submit;

    @Override public String title() { return "Sign in"; }

    @Override
    public Parent getRoot() {
        // BorderPane: hero gets its exact prefWidth on the left; form fills the rest
        BorderPane root = new BorderPane();
        root.getStyleClass().add("ls-root");

        Region    hero     = buildHero();
        StackPane formPane = buildFormPane();
        root.setLeft(hero);
        root.setCenter(formPane);

        // 1 – root fades in immediately
        root.setOpacity(0);
        fade(root, 0, 1, 0, 220);

        // 2 – hero slides from the left
        slideX(hero, -32, 0, 0, 1, 0, 540);

        // 3 – form lifts from below, slight delay
        slideY(formPane, 22, 0, 0, 1, 100, 560);

        return root;
    }

    // ═══════════════════════════ Left hero ═══════════════════════════

    private Region buildHero() {
        StackPane hero = new StackPane();
        hero.getStyleClass().add("ls-hero");
        hero.setPrefWidth(460);
        hero.setMinWidth(360);
        hero.setMaxWidth(520);

        // Decorative translucent circles
        hero.getChildren().addAll(
                decoCircle(260, 0.065, -130, -175),
                decoCircle(170, 0.055,  210,  245),
                decoCircle(90,  0.045,  170, -250)
        );

        // School logo inside a frosted badge
        StackPane badge = new StackPane(Ui.schoolLogo(96));
        badge.getStyleClass().add("ls-hero-badge");
        badge.setMaxSize(118, 118);
        badge.setMinSize(118, 118);

        // Text stack
        Label appName = styled("ls-hero-title",  Config.APP_NAME);
        Label portal  = styled("ls-hero-portal", "Teacher Portal");
        Label school  = styled("ls-hero-school", Config.SCHOOL_NAME);
        school.setWrapText(true);
        school.setTextAlignment(TextAlignment.CENTER);
        school.setMaxWidth(300);

        // Accent divider
        Region div = new Region();
        div.setPrefWidth(56); div.setPrefHeight(2);
        div.setMaxWidth(56);  div.setMaxHeight(2);
        div.setStyle("-fx-background-color:rgba(255,255,255,0.25);-fx-background-radius:2;");
        div.setMouseTransparent(true);

        // Feature rows
        VBox features = new VBox(11,
                featureRow("Manage students, classes & subjects"),
                featureRow("Enter marks & publish results"),
                featureRow("Generate report cards & ledgers"));
        features.setPadding(new Insets(4, 0, 0, 0));

        VBox content = new VBox(11, badge, appName, portal, school, div, features);
        content.setAlignment(Pos.CENTER);
        content.setMaxWidth(360);
        content.setMaxHeight(Region.USE_PREF_SIZE); // prevent StackPane stretching vertically
        content.setPadding(new Insets(52));

        // Version chip at bottom
        Label ver = styled("ls-hero-ver", "v" + Config.APP_VERSION);
        StackPane.setAlignment(ver, Pos.BOTTOM_CENTER);
        StackPane.setMargin(ver, new Insets(0, 0, 22, 0));

        hero.getChildren().addAll(content, ver);
        StackPane.setAlignment(content, Pos.CENTER);
        return hero;
    }

    private Circle decoCircle(double r, double opacity, double tx, double ty) {
        Circle c = new Circle(r, Color.web("white", opacity));
        c.setTranslateX(tx); c.setTranslateY(ty);
        c.setMouseTransparent(true);
        c.setManaged(false); // exclude from layout size so hero pref-width drives layout
        return c;
    }

    private Node featureRow(String text) {
        Label tick = styled("ls-hero-tick", "✓");
        Label t    = styled("ls-hero-feat", text);
        t.setWrapText(true);
        HBox  row  = new HBox(10, tick, t);
        HBox.setHgrow(t, Priority.ALWAYS);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    // ═══════════════════════════ Right form ═══════════════════════════

    private StackPane buildFormPane() {
        StackPane pane = new StackPane();
        pane.getStyleClass().add("ls-form-pane");

        // Headings
        Label heading = styled("ls-heading", "Welcome back");
        Label subhead = styled("ls-subhead", "Sign in to your teacher account");

        // Fields
        emailField = new TextField();
        emailField.setPromptText("you@example.com");
        emailField.setOnAction(e -> doSubmit());
        VBox emailBox = field("Email address", iconRow("mail", emailField));

        VBox passBox  = field("Password", buildPassRow());

        // Message banner (hidden until needed)
        msg.setManaged(false);
        msg.setVisible(false);
        msg.setWrapText(true);

        // Primary button
        submit = Ui.primary("Sign In");
        submit.getStyleClass().add("btn-block");
        submit.setMaxWidth(Double.MAX_VALUE);
        submit.setOnAction(e -> doSubmit());

        // Footer
        Label footer = styled("ls-footer",
                Config.APP_NAME + "  ·  " + Config.SCHOOL_NAME + "  ·  v" + Config.APP_VERSION);
        footer.setWrapText(true);
        footer.setTextAlignment(TextAlignment.CENTER);

        VBox card = new VBox(6,
                heading, subhead,
                gap(16), msg,
                emailBox, passBox,
                gap(14), submit,
                gap(20), footer);
        card.setMaxWidth(400);
        card.setFillWidth(true);
        card.getStyleClass().add("ls-form-card");

        VBox wrap = new VBox(card);
        wrap.setAlignment(Pos.CENTER);
        wrap.setPadding(new Insets(40, 48, 32, 48));
        wrap.setMaxWidth(500);
        wrap.setMaxHeight(Region.USE_PREF_SIZE); // prevent StackPane stretching vertically

        pane.getChildren().add(wrap);
        return pane;
    }

    // ─── Password row with show/hide ───
    private VBox buildPassRow() {
        passField   = new PasswordField(); passField.setPromptText("Your password");
        passVisible = new TextField();     passVisible.setPromptText("Your password");
        passVisible.textProperty().bindBidirectional(passField.textProperty());
        passVisible.setManaged(false); passVisible.setVisible(false);
        passField.getStyleClass().add("inner-field");
        passVisible.getStyleClass().add("inner-field");
        passField.setOnAction(e -> doSubmit());
        passVisible.setOnAction(e -> doSubmit());

        StackPane stack = new StackPane(passField, passVisible);
        HBox.setHgrow(stack, Priority.ALWAYS);

        Button reveal = new Button("Show");
        reveal.getStyleClass().add("reveal-btn");
        reveal.setFocusTraversable(false);
        reveal.setOnAction(e -> {
            passwordRevealed = !passwordRevealed;
            passField.setManaged(!passwordRevealed);
            passField.setVisible(!passwordRevealed);
            passVisible.setManaged(passwordRevealed);
            passVisible.setVisible(passwordRevealed);
            reveal.setText(passwordRevealed ? "Hide" : "Show");
        });

        HBox box = new HBox(8, Icons.node("lock", 18, Color.web("#9aa6bd")), stack, reveal);
        box.getStyleClass().add("input-icon");
        box.setAlignment(Pos.CENTER_LEFT);
        wireFocus(box, passField);
        wireFocus(box, passVisible);
        return new VBox(box);
    }

    private HBox iconRow(String icon, TextField field) {
        field.getStyleClass().add("inner-field");
        HBox.setHgrow(field, Priority.ALWAYS);
        HBox box = new HBox(8, Icons.node(icon, 18, Color.web("#9aa6bd")), field);
        box.getStyleClass().add("input-icon");
        box.setAlignment(Pos.CENTER_LEFT);
        wireFocus(box, field);
        return box;
    }

    private void wireFocus(HBox box, Control ctrl) {
        ctrl.focusedProperty().addListener((o, was, now) -> {
            if (now) box.getStyleClass().add("input-icon-focused");
            else     box.getStyleClass().remove("input-icon-focused");
        });
    }

    private VBox field(String label, Node input) {
        Label l = Ui.styled(new Label(label), "field-label");
        VBox v = new VBox(7, l, input);
        v.setPadding(new Insets(6, 0, 0, 0));
        return v;
    }

    private Node gap(double h) {
        Region r = new Region(); r.setMinHeight(h); r.setMaxHeight(h); return r;
    }

    private Label styled(String cls, String text) {
        return Ui.styled(new Label(text), cls);
    }

    // ═══════════════════════════ Animation helpers ═══════════════════════════

    private void fade(Node n, double from, double to, double delayMs, double ms) {
        n.setOpacity(from);
        FadeTransition f = new FadeTransition(Duration.millis(ms), n);
        f.setFromValue(from); f.setToValue(to);
        f.setDelay(Duration.millis(delayMs));
        f.setInterpolator(Interpolator.EASE_OUT);
        f.play();
    }

    private void slideX(Node n, double fromX, double toX,
                        double fromOp, double toOp, double delayMs, double ms) {
        n.setTranslateX(fromX); n.setOpacity(fromOp);
        if (delayMs > 0) {
            PauseTransition p = new PauseTransition(Duration.millis(delayMs));
            p.setOnFinished(e -> runSlideX(n, fromX, toX, fromOp, toOp, ms));
            p.play();
        } else {
            runSlideX(n, fromX, toX, fromOp, toOp, ms);
        }
    }

    private void runSlideX(Node n, double fromX, double toX,
                           double fromOp, double toOp, double ms) {
        TranslateTransition t = new TranslateTransition(Duration.millis(ms), n);
        t.setFromX(fromX); t.setToX(toX);
        t.setInterpolator(Interpolator.EASE_OUT);
        FadeTransition f = new FadeTransition(Duration.millis(ms * 0.82), n);
        f.setFromValue(fromOp); f.setToValue(toOp);
        f.setInterpolator(Interpolator.EASE_OUT);
        new ParallelTransition(t, f).play();
    }

    private void slideY(Node n, double fromY, double toY,
                        double fromOp, double toOp, double delayMs, double ms) {
        n.setTranslateY(fromY); n.setOpacity(fromOp);
        PauseTransition p = new PauseTransition(Duration.millis(Math.max(0, delayMs)));
        p.setOnFinished(e -> {
            TranslateTransition t = new TranslateTransition(Duration.millis(ms), n);
            t.setFromY(fromY); t.setToY(toY);
            t.setInterpolator(Interpolator.EASE_OUT);
            FadeTransition f = new FadeTransition(Duration.millis(ms * 0.82), n);
            f.setFromValue(fromOp); f.setToValue(toOp);
            f.setInterpolator(Interpolator.EASE_OUT);
            new ParallelTransition(t, f).play();
        });
        p.play();
    }

    // ═══════════════════════════ Auth ═══════════════════════════

    private void doSubmit() {
        String email = emailField.getText().trim();
        String pass  = passField.getText();
        if (email.isEmpty() || pass.isEmpty()) {
            showError("Please enter your email and password.");
            return;
        }
        submit.setDisable(true);
        showInfo("Signing in…");
        Bg.run(() -> {
            Session s = FirebaseAuth.signIn(email, pass);
            s.isTeacher = true;
            if (s.displayName == null || s.displayName.isBlank())
                s.displayName = email.contains("@") ? email.substring(0, email.indexOf('@')) : email;
            s.save();
            return s;
        }, s -> {
            submit.setDisable(false);
            Router.get().reset(new HomeShell());
        }, err -> {
            submit.setDisable(false);
            showError(err.getMessage() != null ? err.getMessage() : "Sign-in failed. Check your connection.");
        });
    }

    private void showError(String t) { setMsg(t, "msg-error"); }
    private void showInfo(String t)  { setMsg(t, "muted"); }

    private void setMsg(String t, String cls) {
        msg.setText(t);
        msg.getStyleClass().setAll("login-msg", cls);
        msg.setManaged(true);
        msg.setVisible(true);
    }
}
