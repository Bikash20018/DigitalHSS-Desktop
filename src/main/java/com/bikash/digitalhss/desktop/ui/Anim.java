package com.bikash.digitalhss.desktop.ui;

import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.ParallelTransition;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.util.Duration;

/** Small, reusable entrance animations so screens feel smooth and alive. */
public final class Anim {
    private Anim() {}

    /** Fade a node in. */
    public static void fadeIn(Node node, int ms) {
        node.setOpacity(0);
        FadeTransition f = new FadeTransition(Duration.millis(ms), node);
        f.setFromValue(0);
        f.setToValue(1);
        f.setInterpolator(Interpolator.EASE_OUT);
        f.play();
    }

    /** Fade + lift a node into place (the standard page/content entrance). */
    public static void fadeInUp(Node node, double dy, int ms) {
        node.setOpacity(0);
        node.setTranslateY(dy);
        FadeTransition f = new FadeTransition(Duration.millis(ms), node);
        f.setFromValue(0);
        f.setToValue(1);
        TranslateTransition t = new TranslateTransition(Duration.millis(ms), node);
        t.setFromY(dy);
        t.setToY(0);
        ParallelTransition p = new ParallelTransition(f, t);
        p.setInterpolator(Interpolator.EASE_OUT);
        p.play();
    }

    /** Standard content entrance used by the shell on every navigation. */
    public static void enter(Node node) {
        fadeInUp(node, 12, 300);
    }

    /** Slightly longer, smoother entrance for larger dashboard layouts. */
    public static void enterSlow(Node node) {
        fadeInUp(node, 16, 380);
    }
}
