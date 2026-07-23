package com.bikash.digitalhss.desktop;

import com.bikash.digitalhss.desktop.backend.FirebaseAuth;
import com.bikash.digitalhss.desktop.backend.Session;
import com.bikash.digitalhss.desktop.ui.Router;
import com.bikash.digitalhss.desktop.ui.Ui;
import com.bikash.digitalhss.desktop.ui.screens.HomeShell;
import com.bikash.digitalhss.desktop.ui.screens.LoginScreen;
import com.bikash.digitalhss.desktop.util.Bg;
import javafx.application.Application;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.image.Image;
import javafx.scene.layout.VBox;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

import java.io.InputStream;

/** JavaFX entry point. Boots the router, attempts auto-login, then shows login or dashboard. */
public class App extends Application {

    @Override
    public void start(Stage stage) {
        Router router = Router.init(stage);

        Scene scene = new Scene(router.getContainer(), 1240, 840);
        scene.getStylesheets().add(cssUrl("/css/app.css"));
        com.bikash.digitalhss.desktop.ui.Theme.apply(scene);
        router.setScene(scene);

        stage.setScene(scene);
        stage.setTitle(Config.APP_NAME + " — " + Config.SCHOOL_NAME);
        stage.setMinWidth(960);
        stage.setMinHeight(640);
        loadIcon(stage);
        stage.show();

        String savedToken = Session.getSavedRefreshToken();
        if (savedToken != null && !savedToken.isBlank()) {
            showSplash(router);
            Bg.run(() -> FirebaseAuth.tryRefreshToken(savedToken),
                    ok -> router.reset(ok ? new HomeShell() : new LoginScreen()),
                    err -> router.reset(new LoginScreen()));
        } else {
            router.navigate(new LoginScreen());
        }
    }

    /** Full-screen branded splash shown while the token refresh runs. */
    private void showSplash(Router router) {
        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(44, 44);
        spinner.setStyle("-fx-progress-color: white;");

        VBox box = new VBox(20, Ui.schoolLogo(80), spinner);
        box.setAlignment(Pos.CENTER);

        StackPane splash = new StackPane(box);
        splash.setStyle("-fx-background-color: linear-gradient(from 0% 0% to 100% 100%, #1E88E5, #1565C0 55%, #0D47A1);");
        router.getContainer().getChildren().setAll(splash);
    }

    @Override
    public void stop() {
        Bg.shutdown();
    }

    private static String cssUrl(String path) {
        return App.class.getResource(path).toExternalForm();
    }

    private void loadIcon(Stage stage) {
        try (InputStream in = App.class.getResourceAsStream("/icon.png")) {
            if (in != null) stage.getIcons().add(new Image(in));
        } catch (Exception ignored) {}
    }

    public static void main(String[] args) {
        launch(args);
    }
}
