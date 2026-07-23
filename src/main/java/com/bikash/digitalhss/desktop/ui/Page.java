package com.bikash.digitalhss.desktop.ui;

import javafx.scene.Node;

/**
 * A feature page hosted inside the {@link com.bikash.digitalhss.desktop.ui.screens.HomeShell}
 * content area (notices, results, books, manage students, …). Unlike a
 * {@link Screen}, a page keeps the surrounding shell (sidebar + top bar) visible.
 */
public interface Page {
    String title();
    String icon();      // emoji glyph for the nav item / tile
    Node build();
}
