package com.bikash.digitalhss.desktop.ui;

import javafx.scene.Parent;

/**
 * A full-window screen (login, home shell, a feature page). Screens build their
 * own JavaFX node tree and are swapped in by the {@link Router}.
 */
public interface Screen {
    /** Human title shown in the window / header. */
    String title();

    /** Build (or return) the root node for this screen. */
    Parent getRoot();
}
