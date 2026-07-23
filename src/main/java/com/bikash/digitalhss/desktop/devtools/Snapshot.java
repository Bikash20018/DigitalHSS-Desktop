package com.bikash.digitalhss.desktop.devtools;

import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.ui.Menu;
import com.bikash.digitalhss.desktop.ui.Router;
import com.bikash.digitalhss.desktop.ui.screens.HomeShell;

import java.util.ArrayList;
import java.util.List;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.ComboBox;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;
import javafx.util.Duration;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;

/**
 * Dev tool: renders the (teacher) home shell offscreen and writes a PNG so we can
 * visually verify the UI without a live login. Run via the Gradle `snapshot` task.
 * Output path is taken from system property `snap.out` (default packaging/shot.png).
 */
public class Snapshot extends Application {
    @Override
    public void start(Stage stage) {
        Router.init(stage);
        Session s = Session.get();
        s.isTeacher = true;
        s.displayName = "Bikash Sir";
        s.email = "teacher@hss.edu";
        s.idToken = "preview";

        boolean login = Boolean.getBoolean("snap.login");
        HomeShell shell = login ? null : new HomeShell();
        javafx.scene.Parent rootNode = login
                ? new com.bikash.digitalhss.desktop.ui.screens.LoginScreen().getRoot()
                : shell.getRoot();
        // Mirror the real app: the router container is the scene root, so
        // overlays (command palette, toasts) land on top of the page.
        Router.get().getContainer().getChildren().setAll(rootNode);
        Scene scene = new Scene(Router.get().getContainer(),
                Integer.getInteger("snap.w", 1180), Integer.getInteger("snap.h", 800));
        scene.getStylesheets().add(Snapshot.class.getResource("/css/app.css").toExternalForm());
        // -Psnap.dark / -Pdark renders the dark theme without touching saved prefs.
        if (Boolean.getBoolean("snap.dark")) scene.getRoot().getStyleClass().add("dark");
        stage.setScene(scene);
        stage.setOpacity(0); // keep it offscreen-ish; we only want the snapshot
        stage.show();

        // Optionally open a specific teacher page (flat index across Menu sections).
        int pageIdx = Integer.getInteger("snap.page", -1);
        if (!login && pageIdx >= 0) {
            List<Menu.Item> items = new ArrayList<>();
            for (Menu.Section sec : Menu.teacher()) items.addAll(sec.items);
            if (pageIdx < items.size()) shell.openItem(items.get(pageIdx));
        }

        // Optionally render with the command palette open.
        if (!login && Boolean.getBoolean("snap.palette")) shell.openPalette();

        // Optionally auto-select the first item of every unselected ComboBox, in
        // passes, so cascading pickers (class -> subject) populate one after the
        // other and data-driven pages like the report ledger fill in.
        if (Boolean.getBoolean("snap.combo")) {
            for (int ms : new int[]{2500, 4200, 5900}) {
                PauseTransition pre = new PauseTransition(Duration.millis(ms));
                pre.setOnFinished(ev -> {
                    List<ComboBox<?>> combos = new ArrayList<>();
                    collectCombos(scene.getRoot(), combos);
                    for (ComboBox<?> cb : combos)
                        if (cb.getSelectionModel().isEmpty() && !cb.getItems().isEmpty())
                            selectFirst(cb);
                });
                pre.play();
            }
        }

        PauseTransition pause = new PauseTransition(Duration.millis(
                Integer.getInteger("snap.delay", 900)));
        pause.setOnFinished(e -> {
            try {
                WritableImage img = scene.snapshot(null);
                int w = (int) img.getWidth(), h = (int) img.getHeight();
                BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
                PixelReader pr = img.getPixelReader();
                for (int y = 0; y < h; y++)
                    for (int x = 0; x < w; x++)
                        out.setRGB(x, y, pr.getArgb(x, y));
                File file = new File(System.getProperty("snap.out", "packaging/shot.png"));
                ImageIO.write(out, "png", file);
                System.out.println("Snapshot written: " + file.getAbsolutePath());
            } catch (Exception ex) {
                ex.printStackTrace();
            } finally {
                Platform.exit();
            }
        });
        pause.play();
    }

    @SuppressWarnings("unchecked")
    private static <T> void selectFirst(ComboBox<T> cb) {
        cb.getSelectionModel().select((T) cb.getItems().get(0));
    }

    /** Depth-first collection of every ComboBox in the scene graph. */
    private static void collectCombos(javafx.scene.Node node, List<ComboBox<?>> out) {
        if (node instanceof ComboBox<?> cb) out.add(cb);
        if (node instanceof javafx.scene.Parent p)
            for (javafx.scene.Node child : p.getChildrenUnmodifiable())
                collectCombos(child, out);
    }

    /** Entry point that does NOT extend Application (classpath-launch friendly). */
    public static void run(String[] args) {
        Application.launch(Snapshot.class, args);
    }
}
