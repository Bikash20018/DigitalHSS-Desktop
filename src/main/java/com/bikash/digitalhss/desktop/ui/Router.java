package com.bikash.digitalhss.desktop.ui;

import com.bikash.digitalhss.desktop.Config;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Single-window navigation. Holds a back-stack of {@link Screen}s and swaps the
 * root node of a fixed container. This is the desktop analogue of the Android
 * activity stack + NavigationHelper.
 */
public final class Router {
    private static Router INSTANCE;

    private final Stage stage;
    private final StackPane container = new StackPane();
    private final Deque<Screen> stack = new ArrayDeque<>();
    private Scene scene;

    private Router(Stage stage) {
        this.stage = stage;
    }

    public static Router init(Stage stage) {
        INSTANCE = new Router(stage);
        return INSTANCE;
    }

    public static Router get() {
        return INSTANCE;
    }

    public StackPane getContainer() { return container; }
    public Stage getStage() { return stage; }
    public Scene getScene() { return scene; }
    public void setScene(Scene scene) { this.scene = scene; }

    /** Push a screen onto the stack and show it. */
    public void navigate(Screen screen) {
        stack.push(screen);
        show(screen);
    }

    /** Replace the entire stack with a single screen (e.g. after login/logout). */
    public void reset(Screen screen) {
        stack.clear();
        stack.push(screen);
        show(screen);
    }

    /** Pop the current screen; returns true if it navigated back. */
    public boolean back() {
        if (stack.size() <= 1) return false;
        stack.pop();
        show(stack.peek());
        return true;
    }

    public boolean canGoBack() {
        return stack.size() > 1;
    }

    private void show(Screen screen) {
        container.getChildren().setAll(screen.getRoot());
        stage.setTitle(Config.APP_NAME + " — " + screen.title());
    }
}
