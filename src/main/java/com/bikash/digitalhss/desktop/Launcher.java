package com.bikash.digitalhss.desktop;

/**
 * Plain launcher that is NOT a subclass of {@link javafx.application.Application}.
 * This lets JavaFX run from the classpath (no module-path) without the
 * "Error: JavaFX runtime components are missing" guard tripping.
 */
public final class Launcher {
    public static void main(String[] args) {
        App.main(args);
    }
}
