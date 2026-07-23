package com.bikash.digitalhss.desktop.ui;

import javafx.scene.Parent;
import javafx.scene.Scene;

import java.util.prefs.Preferences;

/**
 * Light/dark theme switch. The entire palette lives in css/app.css as looked-up
 * colors on `.root`; adding the `dark` style class to the scene root swaps every
 * token at once. The choice persists across launches via {@link Preferences}.
 */
public final class Theme {
    private static final String KEY = "theme.dark";
    private static final Preferences PREFS = Preferences.userNodeForPackage(Theme.class);
    private static boolean dark = PREFS.getBoolean(KEY, false);

    private Theme() {}

    public static boolean isDark() { return dark; }

    /** Flip the theme, persist it, and restyle the live scene. */
    public static void toggle() {
        dark = !dark;
        PREFS.putBoolean(KEY, dark);
        Scene scene = Router.get() != null ? Router.get().getScene() : null;
        if (scene != null) apply(scene);
    }

    /** Sync the scene root's style class with the current theme. */
    public static void apply(Scene scene) {
        if (scene == null || scene.getRoot() == null) return;
        apply(scene.getRoot());
    }

    public static void apply(Parent root) {
        if (dark) {
            if (!root.getStyleClass().contains("dark")) root.getStyleClass().add("dark");
        } else {
            root.getStyleClass().remove("dark");
        }
    }
}
