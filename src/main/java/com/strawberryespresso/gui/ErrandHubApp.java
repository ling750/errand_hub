package com.strawberryespresso.gui;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.model.User;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.Pane;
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
        stage.setTitle("Campus Errand Hub");
        stage.setMinWidth(820);
        stage.setMinHeight(560);
        showLogin();
        stage.show();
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
