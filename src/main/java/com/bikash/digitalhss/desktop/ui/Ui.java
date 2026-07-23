package com.bikash.digitalhss.desktop.ui;

import com.bikash.digitalhss.desktop.App;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Window;

import java.io.InputStream;
import java.util.Optional;

/** Small factory helpers so screen code stays declarative and consistent. */
public final class Ui {
    private Ui() {}

    // Palette for name-based avatar tints (ported from the web app's avColor).
    private static final String[] AV_COLORS = {
            "#1565C0", "#00897B", "#E58A00", "#2E7D32", "#7B1FA2", "#D81B60",
            "#00838F", "#558B2F", "#5E35B1", "#C62828", "#0277BD", "#6D4C41"
    };

    /**
     * A consistent page header: an accent icon badge + title + subtitle. Every
     * inside-dashboard page starts with this so the app feels cohesive.
     */
    public static Node pageHeader(String iconKey, String accent, String title, String subtitle) {
        StackPane badge = new StackPane(Icons.node(iconKey, 24, Color.web(accent)));
        badge.setMinSize(52, 52);
        badge.setMaxSize(52, 52);
        badge.setStyle(
                "-fx-background-color:" + accent + "18;"
                        + "-fx-background-radius:16;"
                        + "-fx-border-color:" + accent + "33;"
                        + "-fx-border-radius:16;"
                        + "-fx-border-width:1;");
        Label t = styled(new Label(title), "page-title");
        Label s = styled(new Label(subtitle), "page-sub");
        s.setWrapText(true);
        VBox text = new VBox(2, t, s);
        text.setAlignment(Pos.CENTER_LEFT);
        HBox h = new HBox(14, badge, text);
        h.setAlignment(Pos.CENTER_LEFT);
        h.setPadding(new Insets(0, 0, 8, 0));
        return h;
    }

    /** A colored circular avatar showing the first initial of {@code name}. */
    public static StackPane avatar(String name, double size) {
        String n = name == null ? "" : name.trim();
        String initial = n.isEmpty() ? "?" : n.substring(0, 1).toUpperCase();
        String color = AV_COLORS[Math.abs(hash(n)) % AV_COLORS.length];
        Label l = new Label(initial);
        l.setStyle("-fx-text-fill:white;-fx-font-weight:800;-fx-font-size:" + (size * 0.42) + "px;");
        StackPane sp = new StackPane(l);
        sp.setMinSize(size, size);
        sp.setMaxSize(size, size);
        sp.setStyle("-fx-background-color:" + color + ";-fx-background-radius:" + (size / 2) + ";");
        return sp;
    }

    /** A small status pill. kind = success | danger | warn | info | neutral. */
    public static Label pill(String text, String kind) {
        return styled(new Label(text), "pill", "pill-" + kind);
    }

    /** A centered empty / no-data state. */
    public static VBox emptyState(String iconKey, String title, String subtitle) {
        Node glyph = Icons.node(iconKey, 52, Color.web("#c2cbdd"));
        Label t = styled(new Label(title), "h2");
        Label s = muted(subtitle);
        s.setWrapText(true);
        VBox v = new VBox(12, glyph, t, s);
        v.setAlignment(Pos.CENTER);
        v.setPadding(new Insets(56, 24, 56, 24));
        return v;
    }

    private static int hash(String s) {
        int h = 0;
        for (int i = 0; i < s.length(); i++) h = (h * 31 + s.charAt(i));
        return h;
    }

    public static Label h1(String text) { return styled(new Label(text), "h1"); }
    public static Label h2(String text) { return styled(new Label(text), "h2"); }
    public static Label muted(String text) { return styled(new Label(text), "muted"); }
    public static Label body(String text) { Label l = new Label(text); l.setWrapText(true); return l; }

    public static Node schoolLogo(double size) {
        try (InputStream in = App.class.getResourceAsStream("/logo_school.png")) {
            if (in != null) {
                ImageView v = new ImageView(new Image(in));
                v.setFitWidth(size);
                v.setFitHeight(size);
                v.setPreserveRatio(true);
                v.setSmooth(true);
                return v;
            }
        } catch (Exception ignored) {
        }
        return Icons.node("school", size, Color.web("#1565C0"));
    }

    public static Button primary(String text) { return styled(new Button(text), "btn", "btn-primary"); }
    public static Button outlined(String text) { return styled(new Button(text), "btn", "btn-outline"); }
    public static Button ghost(String text) { return styled(new Button(text), "btn", "btn-ghost"); }
    /** Soft teal action button (matches Android manage-students accent). */
    public static Button soft(String text) { return styled(new Button(text), "btn", "btn-soft"); }
    /** Soft danger / delete action. */
    public static Button danger(String text) { return styled(new Button(text), "btn", "btn-danger"); }

    public static VBox card(Node... children) {
        VBox v = new VBox(12, children);
        v.getStyleClass().add("card");
        v.setPadding(new Insets(18));
        return v;
    }

    /**
     * Branded rename prompt — same flow as Android ManageStudents rename dialog:
     * title, explanatory message, single text field, confirm label.
     * Returns empty if cancelled or blank.
     */
    public static Optional<String> promptText(String title, String message,
                                              String initial, String confirmLabel) {
        Dialog<String> d = new Dialog<>();
        d.setTitle(title);
        d.initModality(Modality.APPLICATION_MODAL);
        Window owner = Router.get() != null ? Router.get().getStage() : null;
        if (owner != null) d.initOwner(owner);

        DialogPane pane = d.getDialogPane();
        pane.getStyleClass().add("hss-dialog");
        if (owner != null && owner.getScene() != null) {
            pane.getStylesheets().setAll(owner.getScene().getStylesheets());
            // Keep dark-mode tokens if the main scene is dark.
            if (owner.getScene().getRoot().getStyleClass().contains("dark")) {
                pane.getStyleClass().add("dark");
            }
        }

        Label titleL = styled(new Label(title), "dlg-title");
        Label msgL = styled(new Label(message), "dlg-msg");
        msgL.setWrapText(true);
        msgL.setMaxWidth(420);

        TextField field = new TextField(initial == null ? "" : initial);
        field.getStyleClass().add("dlg-field");
        field.setPrefWidth(420);
        if (initial != null && !initial.isEmpty()) {
            field.positionCaret(initial.length());
            field.selectAll();
        }

        VBox body = new VBox(12, titleL, msgL, field);
        body.setPadding(new Insets(6, 4, 4, 4));
        pane.setContent(body);
        pane.setHeader(null);
        pane.setGraphic(null);

        ButtonType ok = new ButtonType(confirmLabel, ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);
        pane.getButtonTypes().setAll(ok, cancel);

        Node okBtn = pane.lookupButton(ok);
        if (okBtn != null) okBtn.getStyleClass().addAll("btn", "btn-primary");
        Node cancelBtn = pane.lookupButton(cancel);
        if (cancelBtn != null) cancelBtn.getStyleClass().addAll("btn", "btn-ghost");

        field.setOnAction(e -> {
            if (okBtn instanceof Button b && !b.isDisabled()) b.fire();
        });

        d.setResultConverter(bt -> {
            if (bt == ok) {
                String v = field.getText() == null ? "" : field.getText().trim();
                return v.isEmpty() ? null : v;
            }
            return null;
        });

        // Focus the field after show.
        d.setOnShown(e -> field.requestFocus());
        return d.showAndWait().filter(s -> s != null && !s.isBlank());
    }

    /**
     * Confirm dialog with Android-style destructive copy. {@code danger} styles
     * the OK button red for delete flows.
     */
    public static boolean confirm(String header, String content, boolean danger) {
        Alert a = new Alert(Alert.AlertType.CONFIRMATION);
        a.setTitle(header);
        a.setHeaderText(header);
        a.setContentText(content);
        Window owner = Router.get() != null ? Router.get().getStage() : null;
        if (owner != null) {
            a.initOwner(owner);
            if (owner.getScene() != null) {
                a.getDialogPane().getStylesheets().setAll(owner.getScene().getStylesheets());
            }
        }
        a.getDialogPane().getStyleClass().add("hss-dialog");
        if (danger) {
            Button ok = (Button) a.getDialogPane().lookupButton(ButtonType.OK);
            if (ok != null) {
                ok.setText("Delete");
                ok.getStyleClass().addAll("btn", "btn-danger");
            }
        }
        return a.showAndWait().filter(b -> b.getButtonData().isDefaultButton()).isPresent();
    }

    public static VBox vbox(double spacing, Node... children) {
        VBox v = new VBox(spacing, children);
        return v;
    }

    public static HBox hbox(double spacing, Node... children) {
        HBox h = new HBox(spacing, children);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    public static Region grow() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        VBox.setVgrow(r, Priority.ALWAYS);
        return r;
    }

    public static void hgrow(Node n) { HBox.setHgrow(n, Priority.ALWAYS); }
    public static void vgrow(Node n) { VBox.setVgrow(n, Priority.ALWAYS); }

    @SafeVarargs
    public static <T extends Node> T styled(T node, String... classes) {
        node.getStyleClass().addAll(classes);
        return node;
    }

    public static void info(String header, String content) {
        alert(Alert.AlertType.INFORMATION, header, content);
    }

    public static void error(String header, String content) {
        alert(Alert.AlertType.ERROR, header, content);
    }

    public static boolean confirm(String header, String content) {
        return confirm(header, content, false);
    }

    private static void alert(Alert.AlertType type, String header, String content) {
        Alert a = new Alert(type);
        a.setTitle(header);
        a.setHeaderText(header);
        a.setContentText(content);
        Window owner = Router.get() != null ? Router.get().getStage() : null;
        if (owner != null) {
            a.initOwner(owner);
            if (owner.getScene() != null) {
                a.getDialogPane().getStylesheets().setAll(owner.getScene().getStylesheets());
            }
        }
        a.getDialogPane().getStyleClass().add("hss-dialog");
        a.showAndWait();
    }
}
