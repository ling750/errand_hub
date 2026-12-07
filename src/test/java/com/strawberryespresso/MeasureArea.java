package com.strawberryespresso;

import com.strawberryespresso.controller.ErrandHubService;
import com.strawberryespresso.gui.ErrandHubApp;
import com.strawberryespresso.gui.RequesterDashboard;
import com.strawberryespresso.model.User;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.stage.Stage;

/** Measures the description TextArea's rendered height in the post form. */
public class MeasureArea extends Application {
    @Override
    public void start(Stage stage) {
        ErrandHubService hub = new ErrandHubService();
        User huiling = hub.login("huiling", "pass123");
        RequesterDashboard rq = new RequesterDashboard(new StubApp(), hub, huiling);
        Scene scene = new Scene(rq.getRoot(), 900, 600);
        scene.getStylesheets().add(getClass().getResource("/errandhub.css").toExternalForm());
        stage.setScene(scene);
        stage.show();
        for (javafx.scene.Node n : rq.getRoot().lookupAll(".button")) {
            if (n instanceof Button b && "Post errands".equals(b.getText())) {
                b.fire();
                break;
            }
        }
        scene.getRoot().applyCss();
        scene.getRoot().layout();
        for (javafx.scene.Node n : rq.getRoot().lookupAll(".text-area")) {
            System.out.println("textarea height=" + ((javafx.scene.layout.Region) n).getHeight());
        }
        Platform.exit();
    }
    private static final class StubApp extends ErrandHubApp {
        @Override public void showDashboard(User user) { }
    }
    public static void main(String[] args) { launch(args); }
}
