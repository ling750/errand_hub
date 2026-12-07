package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.model.User;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
import javafx.scene.text.Font;
import javafx.stage.Stage;

/**
 * JavaFX shell for Campus Errand Hub. Owns the single shared
 * ErrandHubService instance and swaps the scene between login and the
 * role dashboards; all processing happens in the backend facade.
 */
public class ErrandHubApp extends Application {

    private static ErrandHubService sharedHub;

    private ErrandHubService hub;
    private Stage stage;
    private User currentUser;

    /** Called by Main so both frontends share one service instance. */
    public static void launchGui(ErrandHubService hub) {
        sharedHub = hub;
        Application.launch(ErrandHubApp.class);
    }

    @Override
    public void start(Stage stage) {
        this.hub = sharedHub;
        this.stage = stage;
        loadDisplayFonts();
        stage.setTitle("Campus Errand Hub");
        stage.setMinWidth(820);
        stage.setMinHeight(560);
        showLogin();
        stage.show();
    }

    /**
     * Registers the bundled display font (Plus Jakarta Sans) with the
     * JavaFX font system so CSS can use it by family name. Fails soft:
     * if a file is missing, CSS falls back to Segoe UI via its font
     * stack, so the app still runs.
     */
    private void loadDisplayFonts() {
        String[] files = {"/fonts/PlusJakartaSans-Regular.ttf",
                "/fonts/PlusJakartaSans-Bold.ttf"};
        for (String file : files) {
            try {
                java.io.InputStream in = getClass().getResourceAsStream(file);
                if (in != null) {
                    Font.loadFont(in, 12);
                    in.close();
                }
            } catch (Exception ex) {
                // font is decorative; Segoe UI fallback keeps the app usable
            }
        }
    }

    /** Shows the login/register screen. */
    public void showLogin() {
        currentUser = null;
        LoginView login = new LoginView(this, hub);
        stage.setScene(buildScene(login.getRoot()));
    }

    /** Shows the dashboard matching the logged-in user's active role. */
    public void showDashboard(User user) {
        currentUser = user;
        Pane root;
        if (user.isRunnerRoleActive()) {
            root = new RunnerDashboard(this, hub, user).getRoot();
        } else {
            root = new RequesterDashboard(this, hub, user).getRoot();
        }
        stage.setScene(buildScene(root));
    }

    /** Returns the logged-in user, or null on the login screen. */
    public User getCurrentUser() {
        return currentUser;
    }

    private Scene buildScene(Pane root) {
        BorderPane wrapper = new BorderPane(root);
        Scene scene = new Scene(wrapper, 900, 600);
        scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
        return scene;
    }
}
