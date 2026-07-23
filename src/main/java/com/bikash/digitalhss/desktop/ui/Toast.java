package com.bikash.digitalhss.desktop.ui;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.paint.Color;
import javafx.util.Duration;

/**
 * Lightweight non-blocking notifications, anchored bottom-right of the window.
 * Use instead of modal {@link javafx.scene.control.Alert}s for transient
 * success/info feedback so the user's flow is never interrupted.
 */
public final class Toast {
    private Toast() {}

    public static void success(String message) { show(message, "check", "#4ade80"); }
    public static void info(String message)    { show(message, "notifications", "#7ec3ff"); }
    public static void error(String message)   { show(message, "feedback", "#ff8a8a"); }

    private static void show(String message, String icon, String iconColor) {
        StackPane host = Router.get() != null ? Router.get().getContainer() : null;
        if (host == null) return;

        Label text = new Label(message);
        text.setWrapText(true);
        text.setMaxWidth(380);
        HBox box = new HBox(10, Icons.node(icon, 17, Color.web(iconColor)), text);
        box.setAlignment(Pos.CENTER_LEFT);
        box.getStyleClass().add("toast");
        box.setMaxWidth(Region.USE_PREF_SIZE);
        box.setMaxHeight(Region.USE_PREF_SIZE);

        StackPane.setAlignment(box, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(box, new Insets(0, 24, 24, 0));
        box.setMouseTransparent(true);
        host.getChildren().add(box);

        box.setOpacity(0);
        box.setTranslateY(16);
        FadeTransition in = new FadeTransition(Duration.millis(180), box);
        in.setToValue(1);
        TranslateTransition up = new TranslateTransition(Duration.millis(180), box);
        up.setToY(0);
        PauseTransition stay = new PauseTransition(Duration.millis(2600));
        FadeTransition out = new FadeTransition(Duration.millis(260), box);
        out.setToValue(0);
        SequentialTransition seq = new SequentialTransition(
                new javafx.animation.ParallelTransition(in, up), stay, out);
        seq.setOnFinished(e -> host.getChildren().remove(box));
        seq.play();
    }
}
