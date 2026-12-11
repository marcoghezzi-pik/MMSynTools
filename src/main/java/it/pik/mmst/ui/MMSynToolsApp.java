package it.pik.mmst.ui;

import it.pik.mmst.ui.controller.MainViewController;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.stage.Stage;

import java.net.URL;

/**
 * Main JavaFX Application class for MMSynTools.
 */
public class MMSynToolsApp extends Application {

    private MainViewController mainView;

    @Override
    public void start(Stage primaryStage) {
        mainView = new MainViewController();
        Scene scene = new Scene(mainView, 1280, 840);

        URL cssUrl = getClass().getResource("/css/mmst-dark.css");
        if (cssUrl != null) {
            scene.getStylesheets().add(cssUrl.toExternalForm());
        }

        primaryStage.setTitle("MMSynTools - Financial Monitor & Algorithmic Trading Workstation");
        primaryStage.setScene(scene);
        primaryStage.setOnCloseRequest(e -> shutdownController());
        primaryStage.show();
    }

    @Override
    public void stop() {
        shutdownController();
    }

    private void shutdownController() {
        if (mainView != null) {
            mainView.shutdown();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}
